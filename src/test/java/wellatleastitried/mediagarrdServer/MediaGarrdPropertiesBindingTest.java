package wellatleastitried.mediagarrdServer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
    "mediagarrd.backup-root=${java.io.tmpdir}/mediagarrd-binding-test/backups",
    "mediagarrd.database-path=${java.io.tmpdir}/mediagarrd-binding-test/mediagarrd.db",
    "mediagarrd.helper-image=alpine:3",
    "mediagarrd.github-api-base-url=http://127.0.0.1:1",
    "mediagarrd.discovery-port=0"
})
class MediaGarrdPropertiesBindingTest {

    @Autowired
    private MediaGarrdProperties properties;

    @Test
    void bindsApplicationProperties() {
        String tmp = System.getProperty("java.io.tmpdir");

        assertEquals(Duration.ofHours(12), properties.getBackupInterval());
        assertEquals(10, properties.getRetentionCount());
        assertEquals(tmp + "/mediagarrd-binding-test/backups", properties.getBackupRoot());
        assertEquals(tmp + "/mediagarrd-binding-test/mediagarrd.db", properties.getDatabasePath());
        assertEquals(1, properties.getCompressionLevel());
        assertEquals("alpine:3", properties.getHelperImage());
        assertEquals("MediaGarrd/Server", properties.getUpdateRepository());
        assertEquals("http://127.0.0.1:1", properties.getGithubApiBaseUrl());
        assertTrue(properties.isDiscoveryEnabled());
        assertEquals(0, properties.getDiscoveryPort());
        assertNull(properties.getDiscoveryAdvertisedPort());
    }
}
