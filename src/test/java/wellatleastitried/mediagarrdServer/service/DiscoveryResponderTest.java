package wellatleastitried.mediagarrdServer.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import wellatleastitried.mediagarrdServer.MediaGarrdProperties;

class DiscoveryResponderTest {

    private static final String NONCE = "0123456789abcdef0123456789abcdef";
    private static final byte[] PROBE = padded("MEDIAGARRD-DISCOVER 1 " + NONCE, 64);

    private final AtomicLong clock = new AtomicLong();
    private final MediaGarrdProperties properties = new MediaGarrdProperties();
    private DiscoveryResponder responder;

    @AfterEach
    void stop() {
        if (responder != null) {
            responder.stop();
        }
    }

    private static byte[] padded(String text, int length) {
        return String.format("%-" + length + "s", text).getBytes(StandardCharsets.US_ASCII);
    }

    private DiscoveryResponder responder() {
        properties.setDiscoveryPort(0);
        responder = new DiscoveryResponder(properties, 38471, clock::get);
        return responder;
    }

    private static InetAddress address(String text) throws Exception {
        return InetAddress.getByName(text);
    }

    @Test
    void repliesWithTheNonceSchemeAndAdvertisedPort() throws Exception {
        byte[] reply = responder().respondTo(address("192.168.1.20"), PROBE, PROBE.length);

        assertEquals("MEDIAGARRD-HERE 1 " + NONCE + " http 38471", new String(reply, StandardCharsets.US_ASCII));
        assertTrue(reply.length <= PROBE.length);
        assertTrue(reply.length < 512);
    }

    @Test
    void advertisedPortOverridesTheServerPort() throws Exception {
        properties.setDiscoveryAdvertisedPort(9000);

        byte[] reply = responder().respondTo(address("10.0.0.5"), PROBE, PROBE.length);

        assertTrue(new String(reply, StandardCharsets.US_ASCII).endsWith(" http 9000"));
    }

    @Test
    void doesNotReplyWhenTheReplyWouldBeLargerThanTheProbe() throws Exception {
        byte[] unpadded = ("MEDIAGARRD-DISCOVER 1 " + NONCE).getBytes(StandardCharsets.US_ASCII);

        assertNull(responder().respondTo(address("192.168.1.20"), unpadded, unpadded.length));
        assertNotNull(responder().respondTo(address("192.168.1.20"), padded(new String(unpadded), 64), 64));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "hello", "MEDIAGARRD-DISCOVER 2 0123456789abcdef0123456789abcdef",
        "MEDIAGARRD-DISCOVER 1 0123456789ABCDEF0123456789abcdef", "MEDIAGARRD-DISCOVER 1 0123456789abcdef0123456789abcde",
        "MEDIAGARRD-DISCOVER 1 0123456789abcdef0123456789abcdef0", "MEDIAGARRD-DISCOVER 1 0123456789abcdef0123456789abcdef x",
        "xMEDIAGARRD-DISCOVER 1 0123456789abcdef0123456789abcdef", "MEDIAGARRD-HERE 1 0123456789abcdef0123456789abcdef http 1"
    })
    void ignoresMalformedProbes(String probe) throws Exception {
        byte[] data = padded(probe, 64);

        assertNull(responder().respondTo(address("192.168.1.20"), data, data.length));
    }

    @Test
    void ignoresOversizedDatagrams() throws Exception {
        byte[] data = padded("MEDIAGARRD-DISCOVER 1 " + NONCE, DiscoveryResponder.MAX_PROBE_LENGTH + 1);

        assertNull(responder().respondTo(address("192.168.1.20"), data, data.length));
        assertNotNull(responder().respondTo(address("192.168.1.20"), data, DiscoveryResponder.MAX_PROBE_LENGTH));
    }

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "10.1.2.3", "172.16.0.4", "192.168.0.9", "169.254.3.4", "::1", "fe80::1", "fd12:3456::1", "fc00::2"})
    void answersLocalAndPrivateSources(String source) throws Exception {
        assertNotNull(responder().respondTo(address(source), PROBE, PROBE.length));
    }

    @ParameterizedTest
    @ValueSource(strings = {"8.8.8.8", "1.1.1.1", "2001:4860:4860::8888", "0.0.0.0", "224.0.0.1", "ff02::1"})
    void ignoresPublicSources(String source) throws Exception {
        assertNull(responder().respondTo(address(source), PROBE, PROBE.length));
    }

    @Test
    void limitsEachSourceAndRefillsOverTime() throws Exception {
        responder();
        InetAddress source = address("192.168.1.20");

        for (int i = 0; i < 5; i++) {
            assertNotNull(responder.respondTo(source, PROBE, PROBE.length));
        }
        assertNull(responder.respondTo(source, PROBE, PROBE.length));
        assertNotNull(responder.respondTo(address("192.168.1.21"), PROBE, PROBE.length));

        clock.addAndGet(2_000_000_000L);
        assertNotNull(responder.respondTo(source, PROBE, PROBE.length));
    }

    @Test
    void limitsAllSourcesTogether() throws Exception {
        responder();
        int answered = 0;
        for (int i = 0; i < 200; i++) {
            if (responder.respondTo(address("10.0." + (i / 200) + "." + (i + 1)), PROBE, PROBE.length) != null) {
                answered++;
            }
        }

        assertEquals(50, answered);
    }

    @Test
    void answersOverUdpAndStopsCleanly() throws Exception {
        responder().start();
        int port = responder.boundPort();
        assertTrue(port > 0);

        try (DatagramSocket client = new DatagramSocket()) {
            client.setSoTimeout(3000);
            client.send(new DatagramPacket(PROBE, PROBE.length, InetAddress.getLoopbackAddress(), port));
            DatagramPacket packet = new DatagramPacket(new byte[512], 512);
            client.receive(packet);
            assertEquals("MEDIAGARRD-HERE 1 " + NONCE + " http 38471", new String(packet.getData(), 0, packet.getLength(), StandardCharsets.US_ASCII));

            byte[] junk = "not a probe".getBytes(StandardCharsets.US_ASCII);
            client.setSoTimeout(300);
            client.send(new DatagramPacket(junk, junk.length, InetAddress.getLoopbackAddress(), port));
            assertThrows(SocketTimeoutException.class, () -> client.receive(packet));
        }

        responder.stop();
        assertEquals(-1, responder.boundPort());
    }

    @Test
    void doesNotBindWhenDisabled() {
        properties.setDiscoveryEnabled(false);

        responder().start();

        assertEquals(-1, responder.boundPort());
    }

    @Test
    void aBusyPortDoesNotFailStartup() throws Exception {
        try (DatagramSocket taken = new DatagramSocket(0)) {
            properties.setDiscoveryPort(taken.getLocalPort());
            responder = new DiscoveryResponder(properties, 38471, clock::get);

            responder.start();

            assertFalse(responder.boundPort() > 0);
        }
    }
}
