package de.intranda.goobi.plugins.structure;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.goobi.interfaces.IEadEntry;
import org.junit.Before;
import org.junit.Test;

import de.intranda.goobi.plugins.model.EadEntry;
import de.intranda.goobi.plugins.persistence.ArchiveRepository;
import de.intranda.goobi.plugins.persistence.ArchiveStorageException;

public class StructureServiceTest {

    private static final int CONTAINER = 7;

    /** names of the repository methods that were called, in order */
    private List<String> calls;
    /** the nodes that were passed to the repository, per call */
    private List<List<IEadEntry>> written;

    private StructureService service;

    private IEadEntry root;
    private IEadEntry a;
    private IEadEntry a1;
    private IEadEntry b;
    private IEadEntry b1;
    private IEadEntry c;
    private IEadEntry c1;
    private IEadEntry c2;

    @Before
    public void setUp() {
        calls = new ArrayList<>();
        written = new ArrayList<>();
        ArchiveRepository repository = (ArchiveRepository) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] { ArchiveRepository.class }, (proxy, method, args) -> {
                    calls.add(method.getName());
                    for (Object arg : args == null ? new Object[0] : args) {
                        if (arg instanceof List<?> list) {
                            @SuppressWarnings("unchecked")
                            List<IEadEntry> nodes = (List<IEadEntry>) list;
                            written.add(new ArrayList<>(nodes));
                        }
                    }
                    return null;
                });
        service = new StructureService(repository);

        // root
        // |- a (0): a1
        // |- b (1): b1
        // |- c (2): c1, c2
        root = node(null, 1, "root");
        a = node(root, 2, "a");
        a1 = node(a, 3, "a1");
        b = node(root, 4, "b");
        b1 = node(b, 5, "b1");
        c = node(root, 6, "c");
        c1 = node(c, 7, "c1");
        c2 = node(c, 8, "c2");
    }

    private IEadEntry node(IEadEntry parent, int databaseId, String id) {
        IEadEntry entry = new EadEntry(parent == null ? 0 : parent.getSubEntryList().size(), parent == null ? 0 : parent.getHierarchy() + 1);
        entry.setDatabaseId(databaseId);
        entry.setId(id);
        if (parent != null) {
            parent.addSubEntry(entry);
        }
        return entry;
    }

    private Set<IEadEntry> lastWritten() {
        assertFalse("nothing was written", written.isEmpty());
        Set<IEadEntry> set = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        set.addAll(written.get(written.size() - 1));
        return set;
    }

    private static Set<IEadEntry> identitySet(List<IEadEntry> nodes) {
        Set<IEadEntry> set = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        set.addAll(nodes);
        return set;
    }

    private static Set<IEadEntry> setOf(IEadEntry... entries) {
        Set<IEadEntry> set = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        set.addAll(List.of(entries));
        return set;
    }

    @Test
    public void testMoveUpWritesOnlyTheSwappedNodesAndTheirChildren() {
        assertTrue(service.moveUp(CONTAINER, c));

        assertEquals(List.of(a, c, b), root.getSubEntryList());
        assertEquals(Integer.valueOf(0), a.getOrderNumber());
        assertEquals(Integer.valueOf(2), b.getOrderNumber());
        assertEquals(Integer.valueOf(1), c.getOrderNumber());
        assertEquals(List.of("updateStructure"), calls);
        // a and a1 are untouched, the children of b and c get a new sequence because the order of their parents changed
        assertEquals(setOf(b, c, b1, c1, c2), lastWritten());
    }

    @Test
    public void testMoveUpFirstChildDoesNothing() {
        assertFalse(service.moveUp(CONTAINER, a));
        assertTrue(calls.isEmpty());
    }

    @Test
    public void testMoveDownLastChildDoesNothing() {
        assertFalse(service.moveDown(CONTAINER, c));
        assertTrue(calls.isEmpty());
    }

    @Test
    public void testMoveDownSwapsWithFollowingSibling() {
        assertTrue(service.moveDown(CONTAINER, a));

        assertEquals(Integer.valueOf(1), a.getOrderNumber());
        assertEquals(Integer.valueOf(0), b.getOrderNumber());
        assertEquals(setOf(a, b, a1, b1), lastWritten());
    }

    @Test
    public void testRootAndNullCannotBeMoved() {
        assertFalse(service.moveUp(CONTAINER, root));
        assertFalse(service.moveDown(CONTAINER, null));
        assertFalse(service.moveNode(CONTAINER, root, a));
        assertFalse(service.moveHierarchyDown(CONTAINER, root));
        assertFalse(service.moveHierarchyUp(CONTAINER, a));
        assertTrue(calls.isEmpty());
    }

    @Test
    public void testMoveNodeWritesMovedSubtreeAndFollowingSiblingsOfOldParent() {
        // move b below a: c moves up one position because b is removed
        assertTrue(service.moveNode(CONTAINER, b, a));

        assertSame(a, b.getParentNode());
        assertEquals(Integer.valueOf(1), b.getOrderNumber());
        assertEquals(Integer.valueOf(2), b.getHierarchy());
        assertEquals(Integer.valueOf(1), c.getOrderNumber());
        // a and a1 stay as they are, the moved node with its child and c with its children changed
        assertEquals(setOf(b, b1, c, c1, c2), lastWritten());
    }

    @Test
    public void testMoveNodeWritesSiblingsAtDestinationWhoseOrderGotRenumbered() {
        // the children of the destination have a gap in their order numbers
        IEadEntry x = node(a, 9, "x");
        IEadEntry y = node(a, 10, "y");
        x.setOrderNumber(2);
        y.setOrderNumber(5);

        assertTrue(service.moveNode(CONTAINER, c, a));

        assertEquals(Integer.valueOf(0), a1.getOrderNumber());
        assertEquals(Integer.valueOf(1), x.getOrderNumber());
        assertEquals(Integer.valueOf(2), y.getOrderNumber());
        assertEquals(Integer.valueOf(3), c.getOrderNumber());
        Set<IEadEntry> writtenNodes = lastWritten();
        assertTrue("renumbered sibling has to be written", writtenNodes.contains(x));
        assertTrue("renumbered sibling has to be written", writtenNodes.contains(y));
        assertTrue(writtenNodes.contains(c));
    }

    @Test
    public void testMoveHierarchyDownMakesNodeLastChildOfPreviousSibling() {
        assertTrue(service.moveHierarchyDown(CONTAINER, c));

        assertSame(b, c.getParentNode());
        assertEquals(b.getSubEntryList().size() - 1, c.getOrderNumber().intValue());
        assertTrue(b.isDisplayChildren());
        assertEquals(List.of("updateStructure"), calls);
    }

    @Test
    public void testMoveHierarchyDownFirstChildDoesNothing() {
        assertFalse(service.moveHierarchyDown(CONTAINER, a));
        assertTrue(calls.isEmpty());
    }

    @Test
    public void testMoveHierarchyUpPlacesNodeDirectlyAfterOldParentWithASingleWrite() {
        assertTrue(service.moveHierarchyUp(CONTAINER, c2));

        assertSame(root, c2.getParentNode());
        assertEquals(Integer.valueOf(1), c2.getHierarchy());
        assertEquals(c.getOrderNumber().intValue() + 1, c2.getOrderNumber().intValue());
        assertEquals(List.of("updateStructure"), calls);
        assertTrue(lastWritten().contains(c2));
    }

    @Test
    public void testDeleteNodeRemovesSubtreeAndWritesOnlyShiftedSiblings() {
        IEadEntry parent = service.deleteNode(CONTAINER, a);

        assertSame(root, parent);
        assertEquals(List.of("deleteNodes", "updateStructure"), calls);
        // the deleted nodes are not written again
        assertEquals(setOf(a, a1), new HashSet<>(deletedNodes()));
        assertEquals(setOf(b, b1, c, c1, c2), lastWritten());
        assertEquals(Integer.valueOf(0), b.getOrderNumber());
        assertEquals(Integer.valueOf(1), c.getOrderNumber());
    }

    @Test
    public void testDeleteLastNodeNeedsNoStructureUpdate() {
        service.deleteNode(CONTAINER, c);

        assertEquals(List.of("deleteNodes"), calls);
    }

    @Test
    public void testRootCannotBeDeleted() {
        assertNull(service.deleteNode(CONTAINER, root));
        assertNull(service.deleteNode(CONTAINER, null));
        assertTrue(calls.isEmpty());
    }

    @Test
    public void testAddCopyAsLastSiblingHasNoGapInOrderNumbers() {
        IEadEntry copy = new EadEntry(0, 1);
        copy.setId("copy");
        IEadEntry copyChild = new EadEntry(0, 2);
        copyChild.setId("copyChild");
        copy.addSubEntry(copyChild);

        service.addCopyAsLastSibling(CONTAINER, b, copy);

        assertSame(root, copy.getParentNode());
        assertEquals(Integer.valueOf(3), copy.getOrderNumber());
        assertEquals(List.of("saveNodes"), calls);
        assertEquals(setOf(copy, copyChild), lastWritten());
    }

    @Test
    public void testAddCopyAsLastSiblingWritesSiblingsThatMovedBecauseOfAGap() {
        // data written by older versions can have gaps in the order numbers
        c.setOrderNumber(5);
        c.updateHierarchy();
        IEadEntry copy = new EadEntry(0, 1);
        copy.setId("copy");

        service.addCopyAsLastSibling(CONTAINER, b, copy);

        assertEquals(Integer.valueOf(2), c.getOrderNumber());
        assertEquals(Integer.valueOf(3), copy.getOrderNumber());
        assertEquals(List.of("saveNodes", "updateStructure"), calls);
        // c and its children changed their stored position, the copy is stored by the first call
        assertEquals(setOf(c, c1, c2), identitySet(written.get(1)));
    }

    @Test
    public void testAddNodesSavesAllNodesWithChildrenInOneBatch() {
        IEadEntry n1 = new EadEntry(3, 1);
        IEadEntry n2 = new EadEntry(4, 1);
        IEadEntry n2child = new EadEntry(0, 2);
        n2.addSubEntry(n2child);

        service.addNodes(CONTAINER, List.of(n1, n2));

        assertEquals(List.of("saveNodes"), calls);
        assertEquals(setOf(n1, n2, n2child), lastWritten());
    }

    @Test
    public void testAddNodesWithoutNodesWritesNothing() {
        service.addNodes(CONTAINER, Collections.emptyList());
        assertTrue(calls.isEmpty());
    }

    @Test
    public void testStorageErrorIsReportedToTheCaller() {
        ArchiveRepository failing =
                (ArchiveRepository) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { ArchiveRepository.class },
                        (proxy, method, args) -> {
                            throw new ArchiveStorageException("database is gone", new RuntimeException());
                        });
        StructureService failingService = new StructureService(failing);

        try {
            failingService.moveUp(CONTAINER, c);
            fail("the error of the storage has to reach the caller");
        } catch (ArchiveStorageException expected) {
            assertEquals("database is gone", expected.getMessage());
        }
    }

    private List<IEadEntry> deletedNodes() {
        // the first list that was passed to the repository belongs to deleteNodes
        return written.get(0);
    }
}
