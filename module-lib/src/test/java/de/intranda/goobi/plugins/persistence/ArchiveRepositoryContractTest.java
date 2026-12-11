package de.intranda.goobi.plugins.persistence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IMetadataField;
import org.goobi.interfaces.INodeType;
import org.goobi.interfaces.IRecordGroup;
import org.goobi.interfaces.IValue;
import org.goobi.model.ExtendendValue;
import org.junit.Before;
import org.junit.Test;

import de.intranda.goobi.plugins.model.EadEntry;
import de.intranda.goobi.plugins.model.EadMetadataField;
import de.intranda.goobi.plugins.model.NodeType;
import de.intranda.goobi.plugins.model.RecordGroup;

/**
 * What every {@link ArchiveRepository} has to do. A new implementation extends this class and provides itself in {@link #createRepository()}.
 */
public abstract class ArchiveRepositoryContractTest {

    protected abstract ArchiveRepository createRepository();

    protected ArchiveRepository repository;

    private INodeType collection;
    private INodeType file;
    private List<INodeType> nodeTypes;

    @Before
    public void setUpRepository() {
        repository = createRepository();
        repository.initialize();
        collection = new NodeType("collection", "ruleset", "icon", 1, true, false, false, null);
        file = new NodeType("file", "ruleset", "icon", 1, false, false, false, null);
        nodeTypes = List.of(collection, file);
    }

    // helpers

    protected RecordGroup container(String title) {
        RecordGroup container = new RecordGroup();
        container.setTitle(title);
        repository.saveContainer(container);
        return container;
    }

    /** create a node below the parent (or a root node) with a title, nothing is saved yet */
    protected IEadEntry node(IEadEntry parent, String uuid, String title) {
        IEadEntry entry = new EadEntry(parent == null ? 0 : parent.getSubEntryList().size(), parent == null ? 0 : parent.getHierarchy() + 1);
        entry.setId(uuid);
        entry.setLabel(title);
        entry.setNodeType(parent == null ? collection : file);
        IMetadataField titleField = new EadMetadataField("unittitle", 1, "xpath", "text", false, true, true, "input", "metadataName", false,
                "required", "regex", true, "viaf", "viaf", false, null);
        titleField.addValue();
        titleField.getValues().get(0).setValue(title);
        List<IMetadataField> fields = new ArrayList<>();
        fields.add(titleField);
        entry.setIdentityStatementAreaList(fields);
        if (parent != null) {
            parent.addSubEntry(entry);
        }
        return entry;
    }

    /** root with the children a (with child a1) and b, saved */
    private IEadEntry saveSampleTree(RecordGroup container) {
        IEadEntry root = node(null, "root-id", "Root");
        IEadEntry a = node(root, "a-id", "Alpha");
        node(a, "a1-id", "Alpha one");
        node(root, "b-id", "Beta");
        repository.saveNodes(container.getId(), root.getAllNodes());
        return root;
    }

    private static IEadEntry child(IEadEntry parent, String uuid) {
        return parent.getSubEntryList().stream().filter(e -> uuid.equals(e.getId())).findFirst().orElseThrow();
    }

    // containers

    @Test
    public void testSavedContainerGetsAnIdAndCanBeFoundByTitle() {
        RecordGroup container = container("first");

        assertNotNull(container.getId());
        RecordGroup found = repository.findContainerByTitle("first");
        assertEquals(container.getId(), found.getId());
        assertEquals("first", found.getTitle());
    }

    @Test
    public void testUnknownContainerIsNull() {
        assertNull(repository.findContainerByTitle("missing"));
    }

    @Test
    public void testSavingAnExistingContainerRenamesIt() {
        RecordGroup container = container("old");
        container.setTitle("new");
        repository.saveContainer(container);

        assertNull(repository.findContainerByTitle("old"));
        assertEquals(container.getId(), repository.findContainerByTitle("new").getId());
        assertEquals(1, repository.findAllContainers().size());
    }

    @Test
    public void testContainersAreOrderedByTitle() {
        container("b");
        container("c");
        container("a");

        List<String> titles = new ArrayList<>();
        for (IRecordGroup group : repository.findAllContainers()) {
            titles.add(((RecordGroup) group).getTitle());
        }
        assertEquals(List.of("a", "b", "c"), titles);
    }

    @Test
    public void testNoContainersWhenNothingWasSaved() {
        assertTrue(repository.findAllContainers().isEmpty());
    }

    // nodes

    @Test
    public void testLoadedTreeHasStructureAndStoredValues() {
        RecordGroup container = container("archive");
        IEadEntry saved = saveSampleTree(container);

        IEadEntry root = repository.loadTree(container.getId(), nodeTypes);

        assertEquals(saved.getDatabaseId(), root.getDatabaseId());
        assertEquals("root-id", root.getId());
        assertEquals("Root", root.getLabel());
        assertEquals(Integer.valueOf(0), root.getHierarchy());
        assertEquals("collection", root.getNodeType().getNodeName());
        assertNull(root.getParentNode());
        assertEquals(2, root.getSubEntryList().size());

        IEadEntry a = root.getSubEntryList().get(0);
        IEadEntry b = root.getSubEntryList().get(1);
        assertEquals("a-id", a.getId());
        assertEquals("b-id", b.getId());
        assertEquals(Integer.valueOf(0), a.getOrderNumber());
        assertEquals(Integer.valueOf(1), b.getOrderNumber());
        assertEquals(Integer.valueOf(1), a.getHierarchy());
        assertSame(root, a.getParentNode());
        assertEquals("file", a.getNodeType().getNodeName());

        IEadEntry a1 = a.getSubEntryList().get(0);
        assertEquals("a1-id", a1.getId());
        assertEquals(Integer.valueOf(2), a1.getHierarchy());
        assertSame(a, a1.getParentNode());
        // the sequence is derived from the order numbers of the ancestors, root (0) and a (0)
        assertEquals("0.0", a1.getSequence());
        assertEquals(saved.getAllNodes().size(), root.getAllNodes().size());
    }

    @Test
    public void testLoadedTreeIsIndependentOfTheSavedObjects() {
        RecordGroup container = container("archive");
        IEadEntry saved = saveSampleTree(container);

        IEadEntry loaded = repository.loadTree(container.getId(), nodeTypes);

        assertNotSame(saved, loaded);
        // metadata is loaded on demand, not with the tree
        assertTrue(loaded.getIdentityStatementAreaList().isEmpty());
    }

    private static void assertNotSame(Object unexpected, Object actual) {
        assertTrue(unexpected != actual);
    }

    @Test
    public void testEmptyContainerHasNoTree() {
        RecordGroup container = container("empty");
        assertNull(repository.loadTree(container.getId(), nodeTypes));
    }

    @Test
    public void testNodesGetDistinctIdsAcrossContainers() {
        RecordGroup first = container("first");
        RecordGroup second = container("second");
        IEadEntry one = node(null, "one", "One");
        IEadEntry two = node(null, "two", "Two");

        repository.saveNode(first.getId(), one);
        repository.saveNode(second.getId(), two);

        assertNotNull(one.getDatabaseId());
        assertNotNull(two.getDatabaseId());
        assertNotEquals(one.getDatabaseId(), two.getDatabaseId());
        assertEquals("one", repository.loadTree(first.getId(), nodeTypes).getId());
        assertEquals("two", repository.loadTree(second.getId(), nodeTypes).getId());
    }

    @Test
    public void testNewParentAndChildrenSavedTogetherAreLinked() {
        RecordGroup container = container("archive");
        IEadEntry root = node(null, "root-id", "Root");
        IEadEntry a = node(root, "a-id", "Alpha");
        IEadEntry a1 = node(a, "a1-id", "Alpha one");

        repository.saveNodes(container.getId(), List.of(a1, root, a));

        IEadEntry loaded = repository.loadTree(container.getId(), nodeTypes);
        assertEquals("a1-id", loaded.getSubEntryList().get(0).getSubEntryList().get(0).getId());
        assertEquals(3, loaded.getAllNodes().size());
    }

    @Test
    public void testSavingANodeAgainUpdatesIt() {
        RecordGroup container = container("archive");
        IEadEntry root = saveSampleTree(container);
        IEadEntry b = child(root, "b-id");
        b.setLabel("Beta changed");
        b.setGoobiProcessTitle("process");

        repository.saveNode(container.getId(), b);

        IEadEntry loaded = repository.loadTree(container.getId(), nodeTypes);
        assertEquals(4, loaded.getAllNodes().size());
        IEadEntry loadedB = child(loaded, "b-id");
        assertEquals("Beta changed", loadedB.getLabel());
        assertEquals("process", loadedB.getGoobiProcessTitle());
        assertEquals(b.getDatabaseId(), loadedB.getDatabaseId());
    }

    @Test
    public void testMetadataIsStoredWithTheNode() {
        RecordGroup container = container("archive");
        IEadEntry root = saveSampleTree(container);

        Map<String, List<IValue>> metadata = repository.loadMetadata(child(root, "a-id").getDatabaseId());

        List<IValue> titles = metadata.get("unittitle");
        assertEquals(1, titles.size());
        assertEquals("Alpha", ((ExtendendValue) titles.get(0)).getValue());
    }

    @Test
    public void testMetadataOfUnknownNodeIsEmpty() {
        assertTrue(repository.loadMetadata(987654).isEmpty());
    }

    @Test
    public void testUpdatingTheStructureKeepsTheMetadata() {
        RecordGroup container = container("archive");
        IEadEntry root = saveSampleTree(container);
        IEadEntry a = child(root, "a-id");
        IEadEntry b = child(root, "b-id");

        // move b below a, change its title in memory but only write the position
        root.removeSubEntry(b);
        a.addSubEntry(b);
        a.reOrderElements();
        b.updateHierarchy();
        b.getIdentityStatementAreaList().get(0).getValues().get(0).setValue("not saved");
        repository.updateStructure(container.getId(), List.of(b));

        IEadEntry loaded = repository.loadTree(container.getId(), nodeTypes);
        assertEquals(1, loaded.getSubEntryList().size());
        IEadEntry loadedB = child(loaded.getSubEntryList().get(0), "b-id");
        assertEquals(Integer.valueOf(2), loadedB.getHierarchy());
        assertEquals(Integer.valueOf(1), loadedB.getOrderNumber());
        assertEquals("Beta", ((ExtendendValue) repository.loadMetadata(b.getDatabaseId()).get("unittitle").get(0)).getValue());
    }

    @Test
    public void testProcessLinkIsStoredWithoutTouchingTheRest() {
        RecordGroup container = container("archive");
        IEadEntry root = saveSampleTree(container);
        IEadEntry a = child(root, "a-id");
        a.setGoobiProcessTitle("linked_process");
        a.setLabel("not saved");

        repository.updateProcessLink(a);

        IEadEntry loadedA = child(repository.loadTree(container.getId(), nodeTypes), "a-id");
        assertEquals("linked_process", loadedA.getGoobiProcessTitle());
        assertEquals("Alpha", loadedA.getLabel());
    }

    @Test
    public void testDeletedNodesAreGone() {
        RecordGroup container = container("archive");
        IEadEntry root = saveSampleTree(container);
        IEadEntry a = child(root, "a-id");
        root.removeSubEntry(a);

        repository.deleteNodes(a.getAllNodes());

        IEadEntry loaded = repository.loadTree(container.getId(), nodeTypes);
        assertEquals(2, loaded.getAllNodes().size());
        assertTrue(repository.loadMetadata(a.getDatabaseId()).isEmpty());
    }

    @Test
    public void testDeletingNodesThatWereNeverSavedIsIgnored() {
        RecordGroup container = container("archive");
        saveSampleTree(container);

        repository.deleteNodes(List.of(node(null, "unsaved", "Unsaved")));

        assertEquals(4, repository.loadTree(container.getId(), nodeTypes).getAllNodes().size());
    }

    @Test
    public void testDeleteAllNodesKeepsTheContainerAndOtherContainers() {
        RecordGroup first = container("first");
        RecordGroup second = container("second");
        saveSampleTree(first);
        saveSampleTree(second);

        repository.deleteAllNodes(first.getId());

        assertNull(repository.loadTree(first.getId(), nodeTypes));
        assertNotNull(repository.findContainerByTitle("first"));
        assertEquals(4, repository.loadTree(second.getId(), nodeTypes).getAllNodes().size());
    }

    @Test
    public void testDeletingAContainerRemovesItsNodes() {
        RecordGroup first = container("first");
        RecordGroup second = container("second");
        saveSampleTree(first);
        saveSampleTree(second);

        repository.deleteContainer("first");

        assertNull(repository.findContainerByTitle("first"));
        assertNull(repository.loadTree(first.getId(), nodeTypes));
        assertEquals(4, repository.loadTree(second.getId(), nodeTypes).getAllNodes().size());
    }

    // search

    @Test
    public void testSearchInAllData() {
        RecordGroup container = container("archive");
        IEadEntry root = saveSampleTree(container);

        List<Integer> hits = repository.search(container.getId(), null, "alpha", null);

        assertEquals(2, hits.size());
        assertTrue(hits.contains(child(root, "a-id").getDatabaseId()));
        assertTrue(hits.contains(child(child(root, "a-id"), "a1-id").getDatabaseId()));
    }

    @Test
    public void testSearchInOneField() {
        RecordGroup container = container("archive");
        IEadEntry root = saveSampleTree(container);

        List<Integer> hits = repository.search(container.getId(), "unittitle", "Beta", null);

        assertEquals(List.of(child(root, "b-id").getDatabaseId()), hits);
        assertTrue(repository.search(container.getId(), "otherfield", "Beta", null).isEmpty());
    }

    @Test
    public void testSearchCanBeRestrictedToEarlierHits() {
        RecordGroup container = container("archive");
        IEadEntry root = saveSampleTree(container);
        List<Integer> earlier = List.of(child(child(root, "a-id"), "a1-id").getDatabaseId(), child(root, "b-id").getDatabaseId());

        List<Integer> hits = repository.search(container.getId(), null, "alpha", earlier);

        assertEquals(List.of(child(child(root, "a-id"), "a1-id").getDatabaseId()), hits);
    }

    @Test
    public void testSearchFindsNothingForABlankValue() {
        RecordGroup container = container("archive");
        saveSampleTree(container);

        assertTrue(repository.search(container.getId(), null, "", null).isEmpty());
        assertTrue(repository.search(container.getId(), null, null, null).isEmpty());
    }

    @Test
    public void testSearchStaysInTheContainer() {
        RecordGroup first = container("first");
        RecordGroup second = container("second");
        saveSampleTree(first);
        saveSampleTree(second);

        assertEquals(2, repository.search(first.getId(), null, "alpha", null).size());
        assertTrue(repository.search(container("third").getId(), null, "alpha", null).isEmpty());
    }

    @Test
    public void testFindMetadataValueByNodeId() {
        RecordGroup container = container("archive");
        saveSampleTree(container);

        assertEquals("Beta", repository.findMetadataValue("unittitle", container.getId(), "b-id"));
        assertNull(repository.findMetadataValue("unittitle", container.getId(), "missing-id"));
    }

    @Test
    public void testNodeIsFoundByTheExactValueOfAField() {
        RecordGroup container = container("archive");
        saveSampleTree(container);
        IEadEntry loaded = repository.loadTree(container.getId(), nodeTypes);
        Integer betaId = child(loaded, "b-id").getDatabaseId();

        assertEquals(betaId, repository.findNodeByField("unittitle", "Beta", container.getId()));
        assertEquals(betaId, repository.findNodeByField("unittitle", "Beta", null));
    }

    @Test
    public void testNodeIsNotFoundByPartOfAValueOrInAnotherContainer() {
        RecordGroup container = container("archive");
        RecordGroup other = container("other");
        saveSampleTree(container);

        assertNull(repository.findNodeByField("unittitle", "Bet", container.getId()));
        assertNull(repository.findNodeByField("unittitle", "Beta", other.getId()));
        assertNull(repository.findNodeByField("unknown", "Beta", null));
    }
}
