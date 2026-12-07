package wellatleastitried.mediagarrdServer.utilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class BraceExpansionTest {

    static Stream<Arguments> expansions() {
        return Stream.of(
            Arguments.of("/srv/plain", List.of("/srv/plain")),
            Arguments.of("/srv/app/{config,data}", List.of("/srv/app/config", "/srv/app/data")),
            Arguments.of("/srv/{a,b}/{x,y}", List.of("/srv/a/x", "/srv/a/y", "/srv/b/x", "/srv/b/y")),
            Arguments.of("/srv/{a,b{1,2}}/z", List.of("/srv/a/z", "/srv/b1/z", "/srv/b2/z")),
            Arguments.of("/x/{a,}", List.of("/x/a", "/x/")),
            Arguments.of("/{,}", List.of("/", "/")),
            Arguments.of("{/a,/b}", List.of("/a", "/b")),
            Arguments.of("/srv/{x}", List.of("/srv/{x}")),
            Arguments.of("/srv/{}", List.of("/srv/{}")),
            Arguments.of("/srv/{{a,b}}", List.of("/srv/{a}", "/srv/{b}")),
            Arguments.of("/srv/\\{a,b\\}", List.of("/srv/{a,b}")),
            Arguments.of("/srv/{a\\,b,c}", List.of("/srv/a,b", "/srv/c")),
            Arguments.of("/srv/a\\\\b", List.of("/srv/a\\b")),
            Arguments.of("/srv/a\\b", List.of("/srv/a\\b")));
    }

    @ParameterizedTest
    @MethodSource("expansions")
    void expandsLikeBash(String pattern, List<String> expected) {
        assertEquals(expected, BraceExpansion.expand(pattern, 32));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/srv/{a,b", "/srv/a,b}", "/srv/}{", "/srv/{a,{b,c}"})
    void rejectsUnbalancedBraces(String pattern) {
        assertThrows(IllegalArgumentException.class, () -> BraceExpansion.expand(pattern, 32));
    }

    @Test
    void stopsAsSoonAsTheLimitIsExceeded() {
        assertEquals(32, BraceExpansion.expand("/{a,b}{a,b}{a,b}{a,b}{a,b}", 32).size());
        assertThrows(IllegalArgumentException.class, () -> BraceExpansion.expand("/{a,b}{a,b}{a,b}{a,b}{a,b}{a,b}", 32));
        assertThrows(IllegalArgumentException.class, () -> BraceExpansion.expand("/" + "{a,b}".repeat(200), 32));
        assertThrows(IllegalArgumentException.class, () -> BraceExpansion.expand("/{a,b,c,d,e,f,g,h,i,j}{a,b,c,d,e,f,g,h,i,j}", 32));
    }
}
