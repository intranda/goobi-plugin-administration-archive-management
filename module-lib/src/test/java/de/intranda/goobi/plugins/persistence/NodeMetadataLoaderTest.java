package de.intranda.goobi.plugins.persistence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IMetadataField;
import org.goobi.interfaces.INodeType;
import org.junit.Before;
import org.junit.Test;

import de.intranda.goobi.plugins.model.ArchiveManagementConfiguration;
import de.intranda.goobi.plugins.model.EadEntry;
import de.intranda.goobi.plugins.model.EadMetadataField;
import de.intranda.goobi.plugins.model.NodeType;
import de.intranda.goobi.plugins.model.RecordGroup;

public class NodeMetadataLoaderTest {

    private InMemoryArchiveRepository repository;
    private NodeMetadataLoader loader;
    private RecordGroup container;
    private INodeType collection;
    private INodeType file;
    private INodeType part;
    private List<INodeType> nodeTypes;

    /** the node as it was saved, with its title */
    private IEadEntry savedRoot;

    @Before
    public void setUp() throws Exception {
        repository = new InMemoryArchiveRepository();
        container = new RecordGroup();
        container.setTitle("archive");
        repository.saveContainer(container);
        collection = new NodeType("collection", "Collection", "icon", 1, true, false, false, null);
        file = new NodeType("file", "File", "icon", 1, false, false, false, null);
        part = new NodeType("part", "Part", "icon", 1, false, false, true, null);
        nodeTypes = List.of(collection, file, part);

        ArchiveManagementConfiguration config = new ArchiveManagementConfiguration("src/test/resources/", field -> {
        });
        config.setConfiguredFields(new ArrayList<>(List.of(titleField(""))));
        loader = new NodeMetadataLoader(repository, config);

        savedRoot = node(null, "root-id", "Root", collection);
        IEadEntry child = node(savedRoot, "file-id", "File title", file);
        node(child, "part-id", "Part title", part);
        repository.saveNodes(container.getId(), savedRoot.getAllNodes());
    }

    private static IMetadataField titleField(String value) {
        IMetadataField field =
                new EadMetadataField("unittitle", 1, "unittitle", "text", false, true, true, "input", "metadataName", false, null, null,
                        false, null, null, false, null);
        field.addValue();
        field.getValues().get(0).setValue(value);
        return field;
    }

    private IEadEntry node(IEadEntry parent, String id, String title, INodeType type) {
        IEadEntry entry = new EadEntry(parent == null ? 0 : parent.getSubEntryList().size(), parent == null ? 0 : parent.getHierarchy() + 1);
        entry.setId(id);
        entry.setLabel(title);
        entry.setNodeType(type);
        List<IMetadataField> fields = new ArrayList<>();
        fields.add(titleField(title));
        entry.setIdentityStatementAreaList(fields);
        if (parent != null) {
            parent.addSubEntry(entry);
        }
        return entry;
    }

    /** a tree as it is read from the repository: without metadata */
    private IEadEntry freshTree() {
        return repository.loadTree(container.getId(), nodeTypes);
    }

    private static String titleOf(IEadEntry entry) {
        for (IMetadataField field : entry.getIdentityStatementAreaList()) {
            if ("unittitle".equals(field.getName())) {
                return field.getValues().get(0).getValue();
            }
        }
        return null;
    }

    @Test
    public void testLoadedTreeHasNoMetadataUntilANodeIsLoaded() {
        IEadEntry root = freshTree();

        assertTrue(root.getIdentityStatementAreaList().isEmpty());
        assertFalse(root.isMetadataLoaded());
    }

    @Test
    public void testLoadFillsTheConfiguredFieldsWithTheStoredValues() {
        IEadEntry child = freshTree().getSubEntryList().get(0);

        loader.load(child);

        assertEquals("File title", titleOf(child));
        assertTrue(child.isMetadataLoaded());
        assertNotNull(child.getFingerprint());
    }

    @Test
    public void testLoadReplacesValuesThatWereChangedInMemory() {
        IEadEntry child = freshTree().getSubEntryList().get(0);
        loader.load(child);
        child.getIdentityStatementAreaList().get(0).getValues().get(0).setValue("edited but not saved");

        loader.load(child);

        assertEquals("File title", titleOf(child));
    }

    @Test
    public void testLoadKeepsTheValidationStateOfAField() {
        IEadEntry child = freshTree().getSubEntryList().get(0);
        loader.load(child);
        IMetadataField field = child.getIdentityStatementAreaList().get(0);
        field.setValid(false);
        field.setValidationError("is wrong");

        loader.load(child);

        IMetadataField reloaded = child.getIdentityStatementAreaList().get(0);
        assertFalse(reloaded.isValid());
        assertEquals("is wrong", reloaded.getValidationError());
    }

    @Test
    public void testNodeThatWasNeverSavedIsLeftAsItIs() {
        IEadEntry unsaved = new EadEntry(0, 0);
        List<IMetadataField> fields = new ArrayList<>();
        fields.add(titleField("in memory only"));
        unsaved.setIdentityStatementAreaList(fields);

        loader.load(unsaved);

        assertEquals("in memory only", titleOf(unsaved));
    }

    @Test
    public void testAncestorsAreLoadedButNotTheNodeItself() {
        IEadEntry part = freshTree().getSubEntryList().get(0).getSubEntryList().get(0);

        loader.loadAncestors(part);

        assertEquals("File title", titleOf(part.getParentNode()));
        assertEquals("Root", titleOf(part.getParentNode().getParentNode()));
        assertTrue(part.getIdentityStatementAreaList().isEmpty());
    }

    @Test
    public void testAncestorsThatAreAlreadyLoadedAreNotLoadedAgain() {
        IEadEntry part = freshTree().getSubEntryList().get(0).getSubEntryList().get(0);
        IEadEntry parent = part.getParentNode();
        loader.load(parent);
        parent.getIdentityStatementAreaList().get(0).getValues().get(0).setValue("edited but not saved");

        loader.loadAncestors(part);

        assertEquals("edited but not saved", titleOf(parent));
    }

    @Test
    public void testChildrenImportedIntoTheProcessAreLoaded() {
        IEadEntry file = freshTree().getSubEntryList().get(0);
        IEadEntry part = file.getSubEntryList().get(0);
        file.setGoobiProcessTitle("process");
        part.setGoobiProcessTitle("process");

        loader.loadImportedChildren(file);

        assertEquals("Part title", titleOf(part));
    }

    @Test
    public void testChildrenOfOtherProcessesAreNotLoaded() {
        IEadEntry file = freshTree().getSubEntryList().get(0);
        IEadEntry part = file.getSubEntryList().get(0);
        file.setGoobiProcessTitle("process");
        part.setGoobiProcessTitle("another process");

        loader.loadImportedChildren(file);

        assertTrue(part.getIdentityStatementAreaList().isEmpty());
    }

    @Test
    public void testNodeDataIsLoadedForTheWholeTreeWithoutTheRepository() {
        // the data of the nodes is set the way the repository does it, afterwards the repository is not needed anymore
        IEadEntry root = freshTree();
        for (IEadEntry node : root.getAllNodes()) {
            node.setData(savedRoot.getAllNodes().stream().filter(n -> n.getId().equals(node.getId())).findFirst().orElseThrow().getDataAsXml());
        }

        loader.loadFromNodeData(root);

        assertEquals("Root", titleOf(root));
        assertEquals("File title", titleOf(root.getSubEntryList().get(0)));
        assertEquals("Part title", titleOf(root.getSubEntryList().get(0).getSubEntryList().get(0)));
    }
}
