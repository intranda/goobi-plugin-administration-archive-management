package de.intranda.goobi.plugins.processcreation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.easymock.Capture;
import org.easymock.EasyMock;
import org.goobi.beans.Process;
import org.goobi.beans.Project;
import org.goobi.beans.Ruleset;
import org.goobi.interfaces.IEadEntry;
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
import de.intranda.goobi.plugins.model.NodeType;
import de.intranda.goobi.plugins.model.RecordGroup;
import de.intranda.goobi.plugins.model.TitleComponent;
import de.intranda.goobi.plugins.persistence.InMemoryArchiveRepository;
import de.intranda.goobi.plugins.persistence.NodeSaveService;
import de.intranda.goobi.plugins.process.ProcessMetadataSync;
import de.sub.goobi.config.ConfigurationHelper;
import de.sub.goobi.helper.BeanHelper;
import de.sub.goobi.helper.Helper;
import de.sub.goobi.persistence.managers.ProcessManager;
import de.sub.goobi.persistence.managers.ProjectManager;
import ugh.dl.DigitalDocument;
import ugh.dl.Fileformat;
import ugh.dl.Prefs;

@RunWith(PowerMockRunner.class)
@PrepareForTest({ ProcessManager.class, ProjectManager.class, Helper.class, ConfigurationHelper.class })
@PowerMockIgnore({ "javax.management.*", "javax.net.ssl.*", "jdk.internal.reflect.*", "com.sun.org.apache.xerces.*", "javax.xml.*", "org.xml.*",
        "org.w3c.*" })
public class ProcessCreationServiceTest {

    private InMemoryArchiveRepository repository;
    private ArchiveManagementConfiguration config;
    private ProcessMetadataSync processMetadataSync;
    private BeanHelper beanHelper;
    private ProcessCreationService service;
    private RecordGroup container;

    private INodeType collection;
    private INodeType file;
    private INodeType part;

    private IEadEntry root;
    private IEadEntry node;
    private IEadEntry partOfNode;

    private Process template;
    private Process newProcess;
    private Capture<String> createdTitle;

    @Before
    public void setUp() throws Exception {
        PowerMock.mockStatic(Helper.class);
        Helper.setMeldung(EasyMock.anyString());
        EasyMock.expectLastCall().anyTimes();
        Helper.setFehlerMeldung(EasyMock.anyString());
        EasyMock.expectLastCall().anyTimes();
        // the message about an existing title is asked for with the key and the title
        EasyMock.expect(Helper.getTranslation(EasyMock.eq("plugin_administration_archive_processTitleExists"), EasyMock.anyString()))
                .andReturn("title exists")
                .anyTimes();
        PowerMock.replay(Helper.class);

        // the title generator and the project bean read the configuration of the workflow
        PowerMock.mockStatic(ConfigurationHelper.class);
        ConfigurationHelper configurationHelper = EasyMock.createMock(ConfigurationHelper.class);
        EasyMock.expect(ConfigurationHelper.getInstance()).andReturn(configurationHelper).anyTimes();
        EasyMock.expect(configurationHelper.getProcessTitleReplacementRegex()).andReturn("[\\W]").anyTimes();
        EasyMock.replay(configurationHelper);
        PowerMock.replay(ConfigurationHelper.class);

        config = EasyMock.createMock(ArchiveManagementConfiguration.class);
        EasyMock.expect(config.getSeparator()).andReturn("_").anyTimes();
        EasyMock.expect(config.getLengthLimit()).andReturn(0).anyTimes();
        EasyMock.expect(config.getTitleParts()).andReturn(new ArrayList<TitleComponent>()).anyTimes();
        EasyMock.expect(config.isUseIdFromParent()).andReturn(false).anyTimes();
        EasyMock.replay(config);

        repository = new InMemoryArchiveRepository();
        container = new RecordGroup();
        container.setTitle("archive");
        repository.saveContainer(container);

        collection = new NodeType("collection", "Collection", "icon", 1, true, false, false, null);
        file = new NodeType("file", "File", "icon", 1, false, true, false, null);
        part = new NodeType("part", "Part", "icon", 1, false, true, true, null);

        root = node(null, "root-id", "Root", collection);
        node = node(root, "node-id", "My Label", file);
        partOfNode = node(node, "part-id", "A part", part);

        // the file format of the new process, an empty document without logical element
        Prefs prefs = new Prefs();
        Fileformat fileformat = EasyMock.createMock(Fileformat.class);
        EasyMock.expect(fileformat.getDigitalDocument()).andReturn(new DigitalDocument()).anyTimes();
        EasyMock.replay(fileformat);
        processMetadataSync = EasyMock.createMock(ProcessMetadataSync.class);
        template = EasyMock.createMock(Process.class);
        Ruleset ruleset = EasyMock.createMock(Ruleset.class);
        EasyMock.expect(ruleset.getPreferences()).andReturn(prefs).anyTimes();
        EasyMock.expect(template.getRegelsatz()).andReturn(ruleset).anyTimes();
        EasyMock.expect(processMetadataSync.createFileformat(EasyMock.anyObject(), EasyMock.same(template))).andReturn(fileformat).anyTimes();
        EasyMock.replay(processMetadataSync, ruleset);

        newProcess = EasyMock.createMock(Process.class);
        EasyMock.expect(newProcess.getSchritteList()).andReturn(Collections.emptyList()).anyTimes();
        EasyMock.replay(newProcess);
        beanHelper = EasyMock.createMock(BeanHelper.class);
        createdTitle = EasyMock.newCapture();
        EasyMock.expect(beanHelper.createAndSaveNewProcess(EasyMock.same(template), EasyMock.capture(createdTitle), EasyMock.anyObject()))
                .andReturn(newProcess)
                .anyTimes();
        EasyMock.replay(beanHelper);

        service = new ProcessCreationService(() -> config, new NodeSaveService(repository), processMetadataSync, beanHelper);
    }

    private IEadEntry node(IEadEntry parent, String id, String label, INodeType type) {
        IEadEntry entry = new EadEntry(parent == null ? 0 : parent.getSubEntryList().size(), parent == null ? 0 : parent.getHierarchy() + 1);
        entry.setId(id);
        entry.setLabel(label);
        entry.setNodeType(type);
        if (parent != null) {
            parent.addSubEntry(entry);
        }
        return entry;
    }

    private void saveTree() {
        repository.saveNodes(container.getId(), root.getAllNodes());
    }

    private String storedLinkOf(String nodeId) {
        IEadEntry tree = repository.loadTree(container.getId(), List.of(collection, file, part));
        return tree.getAllNodes().stream().filter(n -> nodeId.equals(n.getId())).findFirst().orElseThrow().getGoobiProcessTitle();
    }

    private void titleCounts(int... counts) {
        PowerMock.mockStatic(ProcessManager.class);
        for (int count : counts) {
            EasyMock.expect(ProcessManager.getNumberOfProcessesWithTitle(EasyMock.anyString())).andReturn(count);
        }
        PowerMock.replay(ProcessManager.class);
        EasyMock.replay(template);
    }

    @Test
    public void testNodeIsItsOwnProcessNodeUnlessItsTypeCreatesTheProcessInTheParent() {
        assertSame(node, service.getNodeForProcessCreation(node));
        assertSame(node, service.getNodeForProcessCreation(partOfNode));
        // the root has no parent, even if its type asked for it
        INodeType rootOfParts = new NodeType("part", "Part", "icon", 1, true, true, true, null);
        IEadEntry alone = node(null, "alone", "Alone", rootOfParts);
        assertSame(alone, service.getNodeForProcessCreation(alone));
    }

    @Test
    public void testCreatedProcessIsLinkedToTheNodeAndItsImportedChildrenAndStored() {
        saveTree();
        titleCounts(0);

        Process process = service.createProcess(container.getId(), node, template, null);

        assertSame(newProcess, process);
        String title = createdTitle.getValue();
        assertTrue(title, title.contains("node-id") && title.contains("MyLabel"));
        assertEquals(title, node.getGoobiProcessTitle());
        assertEquals(title, storedLinkOf("node-id"));
        // the part is imported as sub element into the process of its parent and linked to the same process
        assertEquals(title, partOfNode.getGoobiProcessTitle());
        assertEquals(title, storedLinkOf("part-id"));
        assertNull(storedLinkOf("root-id"));
    }

    @Test
    public void testAlternativeTitleIsUsedWhenTheFirstOneExists() {
        saveTree();
        titleCounts(1, 0);

        Process process = service.createProcess(container.getId(), node, template, null);

        assertSame(newProcess, process);
        // the alternative title contains the full uuid of the node, not a shortened form
        assertTrue(createdTitle.getValue(), createdTitle.getValue().contains("node-id"));
        assertEquals(createdTitle.getValue(), storedLinkOf("node-id"));
    }

    @Test
    public void testNoProcessIsCreatedIfNoUniqueTitleCanBeFound() {
        saveTree();
        titleCounts(1, 1);

        Process process = service.createProcess(container.getId(), node, template, null);

        assertNull(process);
        assertNull(node.getGoobiProcessTitle());
        assertNull(storedLinkOf("node-id"));
        assertTrue(!createdTitle.hasCaptured());
    }

    @Test
    public void testSelectedProjectIsSetInTheTemplate() throws Exception {
        saveTree();
        PowerMock.mockStatic(ProcessManager.class);
        EasyMock.expect(ProcessManager.getNumberOfProcessesWithTitle(EasyMock.anyString())).andReturn(0);
        PowerMock.replay(ProcessManager.class);
        PowerMock.mockStatic(ProjectManager.class);
        Project project = EasyMock.createMock(Project.class);
        EasyMock.expect(ProjectManager.getProjectById(5)).andReturn(project);
        PowerMock.replay(ProjectManager.class);
        template.setProjekt(project);
        EasyMock.expectLastCall().once();
        EasyMock.replay(template);

        service.createProcess(container.getId(), node, template, 5);

        EasyMock.verify(template);
    }

    @Test
    public void testProcessTemplatesAreReadForAllProjectsOrForTheProjectsOfTheUser() {
        PowerMock.mockStatic(ProcessManager.class);
        Capture<String> sql = EasyMock.newCapture(org.easymock.CaptureType.ALL);
        List<Object> rows = new ArrayList<>();
        rows.add(new Object[] { "3", "Template", "7" });
        EasyMock.expect(ProcessManager.runSQL(EasyMock.capture(sql))).andReturn(rows).times(2);
        PowerMock.replay(ProcessManager.class);

        var all = service.findProcessTemplates(true, 11);
        service.findProcessTemplates(false, 11);

        assertEquals(1, all.size());
        assertEquals("3", all.get(0).getTemplateId());
        assertEquals("Template", all.get(0).getTemplateName());
        assertEquals("7", all.get(0).getProjectId());
        assertTrue(!sql.getValues().get(0).contains("projektbenutzer"));
        assertTrue(sql.getValues().get(1).contains("BenutzerID=11"));
    }

    @Test
    public void testProjectsOfTheUserAreRead() {
        PowerMock.mockStatic(ProcessManager.class);
        Capture<String> sql = EasyMock.newCapture();
        List<Object> rows = new ArrayList<>();
        rows.add(new Object[] { "7", "Project" });
        EasyMock.expect(ProcessManager.runSQL(EasyMock.capture(sql))).andReturn(rows);
        PowerMock.replay(ProcessManager.class);

        var projects = service.findProjects(11);

        assertEquals(1, projects.size());
        assertEquals("7", projects.get(0).getOne());
        assertEquals("Project", projects.get(0).getTwo());
        assertTrue(sql.getValue().contains("BenutzerID=11"));
    }
}
