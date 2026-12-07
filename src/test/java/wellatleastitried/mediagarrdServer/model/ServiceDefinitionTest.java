package wellatleastitried.mediagarrdServer.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ServiceDefinitionTest {

    @Test
    void normalizesNameAndPaths() {
        ServiceDefinition service = new ServiceDefinition("  radarr ",
            Arrays.asList(" /srv/radarr/config/ ", null, "", "/srv/radarr/./data", "/srv/radarr/config"));

        assertEquals("radarr", service.name());
        assertEquals(List.of("/srv/radarr/config", "/srv/radarr/data"), service.paths());
    }

    @Test
    void treatsMissingFieldsAsEmpty() {
        ServiceDefinition service = new ServiceDefinition(null, null);

        assertEquals("", service.name());
        assertEquals(List.of(), service.paths());
    }

    @ParameterizedTest
    @ValueSource(strings = {"radarr", "Radarr-4K", "qbit.torrent", "a", "service_2"})
    void acceptsValidNames(String name) {
        assertDoesNotThrow(() -> new ServiceDefinition(name, List.of("/srv/data")).validate());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"../etc", "-radarr", ".hidden", "has space", "a/b", "xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"})
    void rejectsInvalidNames(String name) {
        assertThrows(IllegalArgumentException.class, () -> new ServiceDefinition(name, List.of("/srv/data")).validate());
    }

    @ParameterizedTest
    @ValueSource(strings = {"relative/path", "/", "/..", "/srv/bad\npath"})
    void rejectsInvalidPaths(String path) {
        assertThrows(IllegalArgumentException.class, () -> new ServiceDefinition("radarr", List.of(path)).validate());
    }

    @Test
    void requiresAtLeastOnePath() {
        assertThrows(IllegalArgumentException.class, () -> new ServiceDefinition("radarr", List.of(" ")).validate());
    }

    @Test
    void limitsThePathCountAndPathLength() {
        java.util.List<String> many = java.util.stream.IntStream.range(0, ServiceDefinition.MAX_PATHS + 1).mapToObj(i -> "/p" + i).toList();
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> new ServiceDefinition("svc", many).validate());
        String longPath = "/" + "a".repeat(ServiceDefinition.MAX_PATH_LENGTH);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
            () -> new ServiceDefinition("svc", java.util.List.of(longPath)).validate());
        new ServiceDefinition("svc", java.util.stream.IntStream.range(0, ServiceDefinition.MAX_PATHS).mapToObj(i -> "/p" + i).toList()).validate();
    }

    @Test
    void normalizesExcludesAndTreatsMissingAsEmpty() {
        ServiceDefinition service = new ServiceDefinition("plex", List.of("/srv/plex"), Arrays.asList(" /srv/plex/cache/ ", null, "", "/srv/plex/./cache"));

        assertEquals(List.of("/srv/plex/cache"), service.excludes());
        assertEquals(List.of(), new ServiceDefinition("plex", List.of("/srv/plex"), null).excludes());
        assertEquals(List.of(), new ServiceDefinition("plex", List.of("/srv/plex")).excludes());
    }

    @Test
    void acceptsExcludesInsideAServicePath() {
        assertDoesNotThrow(() -> new ServiceDefinition("plex", List.of("/srv/plex", "/etc/plex"), List.of("/srv/plex/cache", "/etc/plex/tmp/x")).validate());
    }

    @ParameterizedTest
    @ValueSource(strings = {"relative", "/", "/srv/plex", "/srv/other/cache", "/srv/plexcache", "/srv", "/srv/plex/bad\npath"})
    void rejectsInvalidExcludes(String exclude) {
        assertThrows(IllegalArgumentException.class, () -> new ServiceDefinition("plex", List.of("/srv/plex"), List.of(exclude)).validate());
    }

    @Test
    void rejectsAPathInsideAnExcludedPath() {
        assertThrows(IllegalArgumentException.class,
            () -> new ServiceDefinition("plex", List.of("/srv", "/srv/plex/cache/db"), List.of("/srv/plex/cache")).validate());
    }

    @Test
    void limitsTheExcludeCountAndLength() {
        List<String> many = java.util.stream.IntStream.range(0, ServiceDefinition.MAX_PATHS + 1).mapToObj(i -> "/srv/p" + i).toList();
        assertThrows(IllegalArgumentException.class, () -> new ServiceDefinition("svc", List.of("/srv"), many).validate());
        String longPath = "/srv/" + "a".repeat(ServiceDefinition.MAX_PATH_LENGTH);
        assertThrows(IllegalArgumentException.class, () -> new ServiceDefinition("svc", List.of("/srv"), List.of(longPath)).validate());
    }
}
