package de.intranda.goobi.plugins.processlink;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.easymock.Capture;
import org.easymock.EasyMock;
import org.goobi.beans.Process;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IMetadataField;
import org.goobi.interfaces.INodeType;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.powermock.api.easymock.PowerMock;
import org.powermock.core.classloader.annotations.PowerMockIgnore;
import org.powermock.core.classloader.annotations.PrepareForTest;
import org.powermock.modules.junit4.PowerMockRunner;

import de.intranda.goobi.plugins.model.ArchiveManagementConfiguration;
import de.intranda.goobi.plugins.model.EadEntry;
import de.intranda.goobi.plugins.model.EadMetadataField;
import de.intranda.goobi.plugins.model.NodeType;
import de.intranda.goobi.plugins.model.RecordGroup;
import de.intranda.goobi.plugins.persistence.InMemoryArchiveRepository;
import de.intranda.goobi.plugins.persistence.NodeSaveService;
import de.sub.goobi.helper.Helper;
import de.sub.goobi.persistence.managers.MetadataManager;
import de.sub.goobi.persistence.managers.ProcessManager;

@RunWith(PowerMockRunner.class)
@PrepareForTest({ ProcessManager.class, MetadataManager.class, Helper.class })
@PowerMockIgnore({ "javax.management.*", "javax.net.ssl.*", "jdk.internal.reflect.*", "com.sun.org.apache.xerces.*", "javax.xml.*", "org.xml.*",
        "org.w3c.*" })
public class ProcessLinkServiceTest {

    private InMemoryArchiveRepository repository;
    private ProcessLinkService service;
    private ArchiveManagementConfiguration config;
    private RecordGroup container;
    private INodeType nodeType;
    private List<INodeType> nodeTypes;

    private IEadEntry root;
    private IEadEntry linked;
    private IEadEntry unlinked;
    private IEadEntry orphan;

    @Before
    public void setUp() {
        PowerMock.mockStatic(Helper.class);
        Helper.setMeldung(EasyMock.anyString());
        EasyMock.expectLastCall().anyTimes();
        Helper.setFehlerMeldung(EasyMock.anyString());
        EasyMock.expectLastCall().anyTimes();
        // the messages are asked for with the key and the values to insert
        EasyMock.expect(Helper.getTranslation("plugin_administration_archive_processLinkRemoved", "deleted", "label of orphan-id"))
                .andReturn("link removed")
                .anyTimes();
        EasyMock.expect(Helper.getTranslation("plugin_administration_archive_processLinked", "label of unlinked-id", "process_17"))
                .andReturn("node linked")
                .anyTimes();
        PowerMock.replay(Helper.class);

        config = EasyMock.createMock(ArchiveManagementConfiguration.class);
        EasyMock.expect(config.getIdentifierNodeName()).andReturn("id").anyTimes();
        EasyMock.expect(config.getIdentifierMetadataName()).andReturn("NodeId").anyTimes();
        EasyMock.replay(config);

        repository = new InMemoryArchiveRepository();
        service = new ProcessLinkService(config, repository, new NodeSaveService(repository));
        container = new RecordGroup();
        container.setTitle("archive");
        repository.saveContainer(container);
        nodeType = new NodeType("file", "ruleset", "icon", 1, false, false, false, null);
        nodeTypes = List.of(nodeType);

        // root
        // |- linked (process "existing")
        // |- unlinked
        // |- orphan (process "deleted", the process does not exist anymore)
        root = node(null, "root-id");
        linked = node(root, "linked-id");
        linked.setGoobiProcessTitle("existing");
        unlinked = node(root, "unlinked-id");
        orphan = node(root, "orphan-id");
        orphan.setGoobiProcessTitle("deleted");
        repository.saveNodes(container.getId(), root.getAllNodes());
    }

    private IEadEntry node(IEadEntry parent, String id) {
        IEadEntry entry = new EadEntry(parent == null ? 0 : parent.getSubEntryList().size(), parent == null ? 0 : parent.getHierarchy() + 1);
        entry.setId(id);
        entry.setLabel("label of " + id);
        entry.setNodeType(nodeType);
        if (parent != null) {
            parent.addSubEntry(entry);
        }
        return entry;
    }

    private void processesExist(String... titles) {
        PowerMock.mockStatic(ProcessManager.class);
        for (String title : List.of("existing", "deleted")) {
            EasyMock.expect(ProcessManager.countProcessTitle(title, null)).andReturn(List.of(titles).contains(title) ? 1 : 0).anyTimes();
        }
        PowerMock.replay(ProcessManager.class);
    }

    private String storedLinkOf(String nodeId) {
        IEadEntry tree = repository.loadTree(container.getId(), nodeTypes);
        return tree.getAllNodes().stream().filter(n -> nodeId.equals(n.getId())).findFirst().orElseThrow().getGoobiProcessTitle();
    }

    @Test
    public void testLinkToAProcessThatDoesNotExistAnymoreIsRemovedAndStored() {
        processesExist("existing");

        service.removeInvalidLinks(container.getId(), root);

        assertNull(orphan.getGoobiProcessTitle());
        assertNull(storedLinkOf("orphan-id"));
        assertEquals("existing", linked.getGoobiProcessTitle());
        assertEquals("existing", storedLinkOf("linked-id"));
    }

    @Test
    public void testLeafNodesWithoutLinkAreReportedWithTheirId() {
        processesExist("existing");

        List<String> withoutLink = service.removeInvalidLinks(container.getId(), root);

        // the node whose link was removed counts as unlinked only from the next run on
        assertEquals(List.of("unlinked-id"), withoutLink);
    }

    @Test
    public void testNodesWithoutLinkAreReportedWithTheConfiguredMetadataValue() {
        processesExist("existing");
        config = EasyMock.createMock(ArchiveManagementConfiguration.class);
        EasyMock.expect(config.getIdentifierNodeName()).andReturn("shelfmark").anyTimes();
        EasyMock.replay(config);
        service = new ProcessLinkService(config, repository, new NodeSaveService(repository));
        IMetadataField shelfmark = new EadMetadataField("shelfmark", 1, "xpath", "text", false, true, true, "input", "metadataName", false, null,
                null, false, null, null, false, null);
        shelfmark.addValue();
        shelfmark.getValues().get(0).setValue("Sig. 42");
        List<IMetadataField> fields = new ArrayList<>();
        fields.add(shelfmark);
        unlinked.setIdentityStatementAreaList(fields);
        repository.saveNode(container.getId(), unlinked);

        List<String> withoutLink = service.removeInvalidLinks(container.getId(), root);

        assertEquals(List.of("Sig. 42"), withoutLink);
    }

    @Test
    public void testProcessWithTheIdOfANodeIsLinkedToIt() {
        PowerMock.mockStatic(ProcessManager.class);
        PowerMock.mockStatic(MetadataManager.class);
        List<Object> rows = new ArrayList<>();
        rows.add(new Object[] { "17" });
        EasyMock.expect(ProcessManager.runSQL(EasyMock.anyString())).andReturn(rows);
        EasyMock.expect(MetadataManager.getMetadataValue(17, "NodeId")).andReturn("unlinked-id");
        Process process = EasyMock.createMock(Process.class);
        EasyMock.expect(process.getTitel()).andReturn("process_17");
        EasyMock.replay(process);
        EasyMock.expect(ProcessManager.getProcessById(17)).andReturn(process);
        PowerMock.replay(ProcessManager.class, MetadataManager.class);
        List<IEadEntry> loaded = new ArrayList<>();

        List<String> linkedLabels = service.assignProcessLinks(List.of("unlinked-id"), root, loaded::add);

        assertEquals(List.of("label of unlinked-id"), linkedLabels);
        assertEquals("process_17", unlinked.getGoobiProcessTitle());
        assertEquals("process_17", storedLinkOf("unlinked-id"));
        // the metadata of the nodes is loaded while searching, to compare the configured identifier
        assertTrue(loaded.contains(root));
    }

    @Test
    public void testNothingIsLinkedWithoutCandidatesOrProcesses() {
        PowerMock.mockStatic(ProcessManager.class);
        EasyMock.expect(ProcessManager.runSQL(EasyMock.anyString())).andReturn(new ArrayList<>());
        PowerMock.replay(ProcessManager.class);

        assertTrue(service.assignProcessLinks(new ArrayList<>(), root, n -> {
        }).isEmpty());
        assertTrue(service.assignProcessLinks(List.of("unknown"), root, n -> {
        }).isEmpty());
        assertNull(unlinked.getGoobiProcessTitle());
    }

    @Test
    public void testQuotesInIdentifiersAreEscapedInTheQuery() {
        PowerMock.mockStatic(ProcessManager.class);
        Capture<String> sql = EasyMock.newCapture();
        EasyMock.expect(ProcessManager.runSQL(EasyMock.capture(sql))).andReturn(new ArrayList<>());
        PowerMock.replay(ProcessManager.class);

        service.findProcessIds(List.of("O'Brien", "plain"));

        assertTrue(sql.getValue(), sql.getValue().contains("('O''Brien', 'plain')"));
        assertTrue(sql.getValue(), sql.getValue().contains("name = 'NodeId'"));
    }
}
