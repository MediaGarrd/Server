package wellatleastitried.mediagarrdServer.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import wellatleastitried.mediagarrdServer.model.ServiceDefinition;
import wellatleastitried.mediagarrdServer.service.PathCoverage.Item;
import wellatleastitried.mediagarrdServer.service.PathCoverage.Owner;

class PathCoverageTest {

    private static Item item(String service, String path) {
        return new Item(new ServiceDefinition(service, List.of(path)), 0);
    }

    @Test
    void anAncestorOwnsEveryDescendantAndSiblingsStaySeparate() {
        Item a = item("a", "/srv/a");
        Item inner = item("b", "/srv/a/b/c");
        Item middle = item("c", "/srv/a/b");
        Item sibling = item("d", "/srv/ab");

        List<Owner> owners = PathCoverage.plan(List.of(inner, a, sibling, middle));

        assertEquals(List.of(a, sibling), owners.stream().map(Owner::item).toList());
        assertEquals(List.of(inner, middle), owners.get(0).covered());
        assertEquals(List.of(), owners.get(1).covered());
    }

    @Test
    void equalPathsAreOwnedByTheServiceThatSortsFirst() {
        Item b = item("b", "/srv/x");
        Item a = item("a", "/srv/x");

        List<Owner> owners = PathCoverage.plan(List.of(b, a));

        assertEquals(List.of(a), owners.stream().map(Owner::item).toList());
        assertEquals(List.of(b), owners.get(0).covered());
    }

    private static Item itemWithExcludes(String service, String path, String... excludes) {
        return new Item(new ServiceDefinition(service, List.of(path), List.of(excludes)), 0);
    }

    @Test
    void anOwnerDoesNotCoverAPathThatOverlapsOneOfItsExcludes() {
        Item owner = itemWithExcludes("a", "/srv", "/srv/media/photos/cache");
        Item inside = item("b", "/srv/media/photos");
        Item below = item("c", "/srv/media/photos/cache/thumbs");
        Item unrelated = item("d", "/srv/media/music");

        List<Owner> owners = PathCoverage.plan(List.of(owner, inside, below, unrelated));

        assertEquals(List.of(owner, inside), owners.stream().map(Owner::item).toList());
        assertEquals(List.of(unrelated), owners.get(0).covered());
        assertEquals(List.of(below), owners.get(1).covered());
        assertEquals(List.of(owner, below), PathCoverage.plan(List.of(owner, below)).stream().map(Owner::item).toList());
    }

    @Test
    void anExcludeTheCandidatesServiceAlsoHasDoesNotStopCoverage() {
        Item owner = new Item(new ServiceDefinition("a", List.of("/srv/plex", "/srv/plex/data"), List.of("/srv/plex/data/cache")), 0);
        Item nested = new Item(owner.service(), 1);

        List<Owner> owners = PathCoverage.plan(List.of(owner, nested));

        assertEquals(List.of(owner), owners.stream().map(Owner::item).toList());
        assertEquals(List.of(nested), owners.get(0).covered());
    }
}
