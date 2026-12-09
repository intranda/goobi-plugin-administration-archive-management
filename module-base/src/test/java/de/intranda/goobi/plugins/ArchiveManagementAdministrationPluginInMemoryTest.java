package de.intranda.goobi.plugins;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import org.easymock.EasyMock;
import org.goobi.beans.User;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IMetadataField;
import org.goobi.interfaces.INodeType;
import org.goobi.model.ExtendendValue;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.powermock.api.easymock.PowerMock;
import org.powermock.core.classloader.annotations.PowerMockIgnore;
import org.powermock.core.classloader.annotations.PrepareForTest;
import org.powermock.modules.junit4.PowerMockRunner;

import de.intranda.goobi.plugins.model.RecordGroup;
import de.intranda.goobi.plugins.persistence.ArchiveRepository;
import de.intranda.goobi.plugins.persistence.InMemoryArchiveRepository;
import de.sub.goobi.config.ConfigurationHelper;
import de.sub.goobi.helper.Helper;
import de.sub.goobi.persistence.managers.ProcessManager;
import io.goobi.workflow.api.vocabulary.VocabularyAPI;
import io.goobi.workflow.api.vocabulary.VocabularyAPIManager;
import io.goobi.workflow.api.vocabulary.VocabularyRecordAPI;
import io.goobi.workflow.api.vocabulary.hateoas.VocabularyRecordPageResult;
import io.goobi.workflow.api.vocabulary.helper.ExtendedVocabulary;
import io.goobi.workflow.api.vocabulary.helper.ExtendedVocabularyRecord;
import io.goobi.workflow.locking.LockingBean;
import jakarta.servlet.http.Part;

/**
 * Runs the plugin on top of a real (in-memory) repository instead of a mock. The tests change the tree through the plugin and check what was
 * actually stored by loading it from the repository again.
 */
@RunWith(PowerMockRunner.class)
@PrepareForTest({ ConfigurationHelper.class, VocabularyAPIManager.class, VocabularyAPI.class, ProcessManager.class, Helper.class })
@PowerMockIgnore({ "javax.management.*", "javax.net.ssl.*", "jdk.internal.reflect.*", "com.sun.org.apache.xerces.*", "javax.xml.*", "org.xml.*",
        "org.w3c.*" })
public class ArchiveManagementAdministrationPluginInMemoryTest {

    private static String resourcesFolder;

    private ArchiveRepository repository;

    @BeforeClass
    public static void setUpClass() {
        resourcesFolder = "src/test/resources/"; // for junit tests in eclipse
        if (!Files.exists(Paths.get(resourcesFolder))) {
            resourcesFolder = "target/test-classes/"; // to run mvn test from cli or in jenkins
        }
        System.setProperty("log4j.configurationFile", resourcesFolder + "log4j2.xml");
    }

    @Before
    public void setUp() throws Exception {
        repository = new InMemoryArchiveRepository();

        PowerMock.mockStatic(Helper.class);
        User user = new User();
        user.setSuperAdmin(true);
        user.setId(1);
        user.setNachname("lastname");
        user.setVorname("firstname");

        EasyMock.expect(Helper.getCurrentUser()).andReturn(user).anyTimes();
        for (int i = 0; i < 4; i++) {
            Helper.setFehlerMeldung(EasyMock.anyString());
        }

        EasyMock.expect(Helper.getTranslation(EasyMock.anyString())).andReturn("").anyTimes();
        PowerMock.replay(Helper.class);

        PowerMock.mockStatic(ConfigurationHelper.class);
        ConfigurationHelper configurationHelper = EasyMock.createMock(ConfigurationHelper.class);
        EasyMock.expect(ConfigurationHelper.getInstance()).andReturn(configurationHelper).anyTimes();
        EasyMock.expect(configurationHelper.getConfigurationFolder()).andReturn(resourcesFolder).anyTimes();
        EasyMock.expect(configurationHelper.useS3()).andReturn(false).anyTimes();

        PowerMock.mockStatic(VocabularyAPIManager.class);
        VocabularyAPIManager vocabularyAPIManager = EasyMock.createMock(VocabularyAPIManager.class);
        EasyMock.expect(VocabularyAPIManager.getInstance()).andReturn(vocabularyAPIManager).anyTimes();

        VocabularyAPI vocabularyAPI = EasyMock.createMock(VocabularyAPI.class);
        ExtendedVocabulary vocabulary = EasyMock.createMock(ExtendedVocabulary.class);
        EasyMock.expect(vocabulary.getId()).andReturn(1l).anyTimes();

        EasyMock.expect(vocabularyAPIManager.vocabularies()).andReturn(vocabularyAPI).anyTimes();
        EasyMock.expect(vocabularyAPI.findByName(EasyMock.anyString())).andReturn(vocabulary).anyTimes();

        VocabularyRecordAPI vocabularyRecordAPI = EasyMock.createMock(VocabularyRecordAPI.class);
        EasyMock.expect(vocabularyAPIManager.vocabularyRecords()).andReturn(vocabularyRecordAPI).anyTimes();

        ExtendedVocabularyRecord rec = EasyMock.createMock(ExtendedVocabularyRecord.class);
        EasyMock.expect(rec.getMainValue()).andReturn("val").anyTimes();

        VocabularyRecordPageResult recordPageResult = EasyMock.createMock(VocabularyRecordPageResult.class);
        EasyMock.expect(recordPageResult.getContent()).andReturn(Collections.singletonList(rec)).anyTimes();

        VocabularyRecordAPI.VocabularyRecordQueryBuilder queryBuilder = EasyMock.createMock(VocabularyRecordAPI.VocabularyRecordQueryBuilder.class);
        EasyMock.expect(queryBuilder.request()).andReturn(recordPageResult).anyTimes();

        EasyMock.expect(vocabularyRecordAPI.list(EasyMock.anyLong())).andReturn(queryBuilder).anyTimes();

        EasyMock.expect(vocabularyRecordAPI.getRecordMainValues(EasyMock.anyLong())).andReturn(Collections.singletonList("val")).anyTimes();
        EasyMock.replay(vocabularyAPI, vocabularyRecordAPI, vocabulary, rec);

        PowerMock.mockStatic(ProcessManager.class);
        ProcessManager.saveProcess(EasyMock.anyObject());
        PowerMock.replay(ProcessManager.class);

        EasyMock.replay(configurationHelper, vocabularyAPIManager);
        PowerMock.replay(ConfigurationHelper.class);
        PowerMock.replay(VocabularyAPIManager.class);
    }

    @Test
    public void testThePluginCanBeSerializedWithTheSession() throws Exception {
        ArchiveManagementAdministrationPlugin plugin = pluginWithImportedSample();
        plugin.setSelectedEntry(plugin.getRootElement());

        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.io.ObjectOutputStream out = new java.io.ObjectOutputStream(bytes)) {
            out.writeObject(plugin);
        }
        Object restored;
        try (java.io.ObjectInputStream in = new java.io.ObjectInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))) {
            restored = in.readObject();
        }

        assertTrue(restored instanceof ArchiveManagementAdministrationPlugin);
    }

    @Test
    public void testListOfArchivesStaysUsableIfTheStorageFails() {
        InMemoryArchiveRepository failing = new InMemoryArchiveRepository() {
            private static final long serialVersionUID = 1L;

            @Override
            public java.util.List<org.goobi.interfaces.IRecordGroup> findAllContainers() {
                throw new de.intranda.goobi.plugins.persistence.ArchiveStorageException("database is gone", new RuntimeException());
            }
        };
        ArchiveManagementAdministrationPlugin plugin = new ArchiveManagementAdministrationPlugin(failing);

        assertTrue(plugin.getRecordGroups().isEmpty());
        assertTrue(plugin.getPossibleDatabases().isEmpty());
    }

    /** create the plugin and import the sample EAD file, the tree is stored in the repository */
    private ArchiveManagementAdministrationPlugin pluginWithImportedSample() {
        LockingBean.resetAllLocks();
        ArchiveManagementAdministrationPlugin plugin = new ArchiveManagementAdministrationPlugin(repository);
        plugin.setDatabaseName("sample");
        plugin.setUploadFile(prepareFileUpload());
        plugin.upload();
        return plugin;
    }

    /** the tree as it is stored, not as it is held by the plugin */
    private IEadEntry storedTree(ArchiveManagementAdministrationPlugin plugin) {
        return repository.loadTree(plugin.getRecordGroup().getId(), plugin.getConfig().getConfiguredNodes());
    }

    /** the node with the given id within the stored tree */
    private IEadEntry stored(ArchiveManagementAdministrationPlugin plugin, String id) {
        return storedTree(plugin).getAllNodes().stream().filter(n -> id.equals(n.getId())).findFirst().orElseThrow();
    }

    private static List<String> childIds(IEadEntry node) {
        List<String> ids = new ArrayList<>();
        for (IEadEntry child : node.getSubEntryList()) {
            ids.add(child.getId());
        }
        return ids;
    }

    @Test
    public void testDialogToCreateNodesStartsEmptyAgain() {
        ArchiveManagementAdministrationPlugin plugin = pluginWithImportedSample();
        plugin.setNumberOfNodes("5");
        plugin.setNodeType("folder");
        plugin.addMetadataRow();
        assertEquals(4, plugin.getMetadataToAdd().size());

        plugin.resetCreateNodesInput();

        assertEquals(null, plugin.getNumberOfNodes());
        assertEquals(null, plugin.getNodeType());
        assertEquals(3, plugin.getMetadataToAdd().size());
    }

    @Test
    public void testAreasConfiguredInShowGroupAreOpenedWhenAnArchiveIsLoaded() {
        ArchiveManagementAdministrationPlugin plugin = pluginWithImportedSample();

        // the test configuration shows the groups of level 1 and 3
        assertTrue(plugin.isAreaDisplayed(1));
        assertFalse(plugin.isAreaDisplayed(2));
        assertTrue(plugin.isAreaDisplayed(3));
        assertFalse(plugin.isAreaDisplayed(4));
        assertTrue(plugin.getDisplayedAreas().get("1"));
    }

    @Test
    public void testImportStoresTheWholeTree() {
        ArchiveManagementAdministrationPlugin plugin = pluginWithImportedSample();

        RecordGroup stored = repository.findContainerByTitle(plugin.getRecordGroup().getTitle());
        assertNotNull(stored);
        assertEquals(stored.getId(), plugin.getRecordGroup().getId());
        IEadEntry tree = storedTree(plugin);
        assertEquals(plugin.getRootElement().getAllNodes().size(), tree.getAllNodes().size());
        assertTrue(tree.getAllNodes().size() > 1);
        assertEquals(plugin.getRootElement().getId(), tree.getId());
    }

    @Test
    public void testAddedNodeIsStoredAsLastChild() {
        ArchiveManagementAdministrationPlugin plugin = pluginWithImportedSample();
        IEadEntry root = plugin.getRootElement();
        int before = storedTree(plugin).getAllNodes().size();
        int children = storedTree(plugin).getSubEntryList().size();
        plugin.setSelectedEntry(root);

        plugin.addNode();

        IEadEntry tree = storedTree(plugin);
        assertEquals(before + 1, tree.getAllNodes().size());
        assertEquals(children + 1, tree.getSubEntryList().size());
        assertEquals(plugin.getSelectedEntry().getId(), tree.getSubEntryList().get(children).getId());
    }

    @Test
    public void testMovingANodeDownIsStored() {
        ArchiveManagementAdministrationPlugin plugin = pluginWithImportedSample();
        // the root of the sample has a single child, which holds the siblings that can be moved
        IEadEntry parent = plugin.getRootElement().getSubEntryList().get(0);
        List<String> expected = childIds(parent);
        // the first two children swap places
        String first = expected.remove(0);
        expected.add(1, first);
        plugin.setSelectedEntry(parent.getSubEntryList().get(0));

        plugin.moveNodeDown();

        assertEquals(expected, childIds(stored(plugin, parent.getId())));
    }

    @Test
    public void testMovingANodeUpIsStored() {
        ArchiveManagementAdministrationPlugin plugin = pluginWithImportedSample();
        IEadEntry parent = plugin.getRootElement().getSubEntryList().get(0);
        List<String> expected = childIds(parent);
        String second = expected.remove(1);
        expected.add(0, second);
        plugin.setSelectedEntry(parent.getSubEntryList().get(1));

        plugin.moveNodeUp();

        assertEquals(expected, childIds(stored(plugin, parent.getId())));
    }

    @Test
    public void testDeletedNodeWithItsChildrenIsRemovedFromTheStorage() {
        ArchiveManagementAdministrationPlugin plugin = pluginWithImportedSample();
        IEadEntry parent = plugin.getRootElement().getSubEntryList().get(0);
        IEadEntry toDelete = parent.getSubEntryList().get(0);
        int removed = toDelete.getAllNodes().size();
        String deletedId = toDelete.getId();
        int before = storedTree(plugin).getAllNodes().size();
        int siblings = parent.getSubEntryList().size();
        plugin.setSelectedEntry(toDelete);

        plugin.deleteNode();

        IEadEntry tree = storedTree(plugin);
        assertEquals(before - removed, tree.getAllNodes().size());
        IEadEntry storedParent = stored(plugin, parent.getId());
        assertTrue(!childIds(storedParent).contains(deletedId));
        assertEquals(siblings - 1, storedParent.getSubEntryList().size());
        // the siblings that moved up are stored without a gap
        for (int i = 0; i < storedParent.getSubEntryList().size(); i++) {
            assertEquals(Integer.valueOf(i), storedParent.getSubEntryList().get(i).getOrderNumber());
        }
    }

    @Test
    public void testMovingANodeBelowItsPreviousSiblingIsStored() {
        ArchiveManagementAdministrationPlugin plugin = pluginWithImportedSample();
        IEadEntry parent = plugin.getRootElement().getSubEntryList().get(0);
        IEadEntry previous = parent.getSubEntryList().get(0);
        IEadEntry node = parent.getSubEntryList().get(1);
        String nodeId = node.getId();
        int childrenOfPrevious = previous.getSubEntryList().size();
        plugin.setSelectedEntry(node);

        plugin.moveHierarchyDown();

        IEadEntry storedPrevious = stored(plugin, previous.getId());
        assertEquals(childrenOfPrevious + 1, storedPrevious.getSubEntryList().size());
        assertEquals(nodeId, storedPrevious.getSubEntryList().get(childrenOfPrevious).getId());
        assertEquals(Integer.valueOf(3), storedPrevious.getSubEntryList().get(childrenOfPrevious).getHierarchy());
        // the siblings behind the moved node moved up and are stored without a gap
        IEadEntry storedParent = stored(plugin, parent.getId());
        for (int i = 0; i < storedParent.getSubEntryList().size(); i++) {
            assertEquals(Integer.valueOf(i), storedParent.getSubEntryList().get(i).getOrderNumber());
        }
    }

    @Test
    public void testEditedTitleIsStoredWhenTheNodeIsSaved() {
        ArchiveManagementAdministrationPlugin plugin = pluginWithImportedSample();
        IEadEntry node = plugin.getRootElement().getSubEntryList().get(0);
        plugin.setSelectedEntry(node);
        IMetadataField title = null;
        for (IMetadataField field : node.getIdentityStatementAreaList()) {
            if ("unittitle".equals(field.getName())) {
                title = field;
            }
        }
        assertNotNull(title);
        title.getValues().get(0).setValue("A changed title");

        plugin.updateSingleNode();

        List<?> stored = repository.loadMetadata(node.getDatabaseId()).get("unittitle");
        assertEquals("A changed title", ((ExtendendValue) stored.get(0)).getValue());
    }

    @Test
    public void testExportWritesEveryStoredNodeAndTheEditedTitle() {
        ArchiveManagementAdministrationPlugin plugin = pluginWithImportedSample();
        IEadEntry node = plugin.getRootElement().getSubEntryList().get(0);
        int nodes = storedTree(plugin).getAllNodes().size();
        plugin.setSelectedEntry(node);
        for (IMetadataField field : node.getIdentityStatementAreaList()) {
            if ("unittitle".equals(field.getName())) {
                field.getValues().get(0).setValue("Title written to the export");
            }
        }
        plugin.updateSingleNode();

        org.jdom2.Document document = plugin.createEadFile();

        org.jdom2.Element root = document.getRootElement();
        assertEquals("ead", root.getName());
        // every node except the root is a c element
        int components = 0;
        for (org.jdom2.Element ignored : root.getDescendants(new org.jdom2.filter.ElementFilter("c"))) {
            components++;
        }
        assertEquals(nodes - 1, components);
        assertTrue(new org.jdom2.output.XMLOutputter().outputString(document).contains("Title written to the export"));
    }

    @Test
    public void testDuplicatedNodeIsStoredWithItsChildrenAsLastSibling() {
        ArchiveManagementAdministrationPlugin plugin = pluginWithImportedSample();
        IEadEntry root = plugin.getRootElement();
        IEadEntry node = root.getSubEntryList().get(0);
        int subtree = node.getAllNodes().size();
        int before = storedTree(plugin).getAllNodes().size();
        int children = root.getSubEntryList().size();
        plugin.setSelectedEntry(node);

        plugin.duplicateNode();

        IEadEntry tree = storedTree(plugin);
        assertEquals(before + subtree, tree.getAllNodes().size());
        assertEquals(children + 1, tree.getSubEntryList().size());
        assertEquals(plugin.getSelectedEntry().getId(), tree.getSubEntryList().get(children).getId());
        assertEquals(Integer.valueOf(children), tree.getSubEntryList().get(children).getOrderNumber());
    }

    private Part prepareFileUpload() {
        Path eadSource = Paths.get(resourcesFolder + "EAD.XML");
        Part part = new Part() {
            @Override
            public void write(String fileName) throws IOException {
            }

            @Override
            public String getSubmittedFileName() {
                return "/path/to/sam ple.xml";
            }

            @Override
            public long getSize() {
                return 0;
            }

            @Override
            public String getName() {
                return getSubmittedFileName();
            }

            @Override
            public InputStream getInputStream() throws IOException {
                return Files.newInputStream(eadSource);
            }

            @Override
            public Collection<String> getHeaders(String name) {
                return null;
            }

            @Override
            public Collection<String> getHeaderNames() {
                return null;
            }

            @Override
            public String getHeader(String name) {
                return null;
            }

            @Override
            public String getContentType() {
                return null;
            }

            @Override
            public void delete() throws IOException {
            }
        };
        return part;
    }
}
