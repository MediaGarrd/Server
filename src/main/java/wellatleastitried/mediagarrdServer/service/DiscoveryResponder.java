package wellatleastitried.mediagarrdServer.service;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import wellatleastitried.mediagarrdServer.MediaGarrdProperties;

@Service
public class DiscoveryResponder {

    private static final Logger LOGGER = LoggerFactory.getLogger(DiscoveryResponder.class);

    static final int MAX_PROBE_LENGTH = 128;
    private static final Pattern PROBE = Pattern.compile("MEDIAGARRD-DISCOVER 1 ([0-9a-f]{32}) *");
    private static final String SCHEME = "http";
    private static final int MAX_TRACKED_SOURCES = 1024;

    static final class TokenBucket {

        private final double capacity;
        private final double perNano;
        private final LongSupplier nanos;
        private double tokens;
        private long last;

        TokenBucket(double capacity, double perSecond, LongSupplier nanos) {
            this.capacity = capacity;
            this.perNano = perSecond / 1_000_000_000d;
            this.nanos = nanos;
            this.tokens = capacity;
            this.last = nanos.getAsLong();
        }

        synchronized boolean tryTake() {
            long now = nanos.getAsLong();
            tokens = Math.min(capacity, tokens + (now - last) * perNano);
            last = now;
            if (tokens < 1) {
                return false;
            }
            tokens -= 1;
            return true;
        }

        synchronized boolean isFull() {
            long now = nanos.getAsLong();
            return Math.min(capacity, tokens + (now - last) * perNano) >= capacity;
        }
    }

    private final MediaGarrdProperties properties;
    private final int advertisedPort;
    private final LongSupplier nanos;
    private final TokenBucket global;
    private final Map<InetAddress, TokenBucket> perSource = new HashMap<>();
    private volatile DatagramSocket socket;
    private Thread thread;

    @Autowired
    public DiscoveryResponder(MediaGarrdProperties properties, Environment environment) {
        this(properties, environment.getProperty("server.port", Integer.class, 8080), System::nanoTime);
    }

    DiscoveryResponder(MediaGarrdProperties properties, int serverPort, LongSupplier nanos) {
        this.properties = properties;
        this.advertisedPort = properties.getDiscoveryAdvertisedPort() != null ? properties.getDiscoveryAdvertisedPort() : serverPort;
        this.nanos = nanos;
        this.global = new TokenBucket(50, 20, nanos);
    }

    @PostConstruct
    public synchronized void start() {
        if (!properties.isDiscoveryEnabled()) {
            LOGGER.info("Discovery responder disabled");
            return;
        }
        if (advertisedPort < 1 || advertisedPort > 65535) {
            LOGGER.warn("Discovery responder not started, the advertised port {} is not a valid port", advertisedPort);
            return;
        }
        try {
            DatagramSocket bound = new DatagramSocket(null);
            try {
                bound.bind(new InetSocketAddress(properties.getDiscoveryPort()));
            } catch (IOException | RuntimeException e) {
                bound.close();
                throw e;
            }
            socket = bound;
            thread = new Thread(() -> listen(bound), "mediagarrd-discovery");
            thread.setDaemon(true);
            thread.start();
            LOGGER.info("Discovery responder listening on udp/{}, advertising {}", bound.getLocalPort(), advertisedPort);
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Discovery responder not started, unable to bind udp/{}: {}", properties.getDiscoveryPort(), e.toString());
        }
    }

    @PreDestroy
    public synchronized void stop() {
        DatagramSocket current = socket;
        socket = null;
        if (current != null) {
            current.close();
        }
        if (thread != null) {
            try {
                thread.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            thread = null;
        }
    }

    int boundPort() {
        DatagramSocket current = socket;
        return current == null ? -1 : current.getLocalPort();
    }

    private void listen(DatagramSocket bound) {
        byte[] buffer = new byte[512];
        DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
        while (!bound.isClosed()) {
            try {
                packet.setLength(buffer.length);
                bound.receive(packet);
                byte[] reply = respondTo(packet.getAddress(), packet.getData(), packet.getLength());
                if (reply != null && packet.getPort() > 0) {
                    bound.send(new DatagramPacket(reply, reply.length, packet.getAddress(), packet.getPort()));
                }
            } catch (SocketException e) {
                if (!bound.isClosed()) {
                    LOGGER.warn("Discovery responder stopped after a socket error: {}", e.toString());
                }
                return;
            } catch (IOException | RuntimeException e) {
                LOGGER.debug("Discovery responder ignored a datagram: {}", e.toString());
            }
        }
    }

    byte[] respondTo(InetAddress source, byte[] data, int length) {
        if (length > MAX_PROBE_LENGTH || !isPermittedSource(source)) {
            return null;
        }
        var matcher = PROBE.matcher(new String(data, 0, length, StandardCharsets.US_ASCII));
        if (!matcher.matches()) {
            return null;
        }
        byte[] reply = ("MEDIAGARRD-HERE 1 " + matcher.group(1) + " " + SCHEME + " " + advertisedPort).getBytes(StandardCharsets.US_ASCII);
        if (reply.length > length || !allow(source)) {
            return null;
        }
        return reply;
    }

    static boolean isPermittedSource(InetAddress address) {
        if (address == null || address.isAnyLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        if (address.isLoopbackAddress() || address.isLinkLocalAddress() || address.isSiteLocalAddress()) {
            return true;
        }
        return address instanceof Inet6Address && (address.getAddress()[0] & 0xFE) == 0xFC;
    }

    private boolean allow(InetAddress source) {
        TokenBucket bucket;
        synchronized (perSource) {
            if (perSource.size() >= MAX_TRACKED_SOURCES) {
                perSource.values().removeIf(TokenBucket::isFull);
            }
            if (perSource.size() >= MAX_TRACKED_SOURCES) {
                return false;
            }
            bucket = perSource.computeIfAbsent(source, key -> new TokenBucket(5, 1, nanos));
        }
        return bucket.tryTake() && global.tryTake();
    }
}
