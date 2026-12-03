package de.intranda.goobi.plugins;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.apache.commons.configuration.ConfigurationException;
import org.apache.commons.lang3.StringUtils;
import org.goobi.beans.Batch;
import org.goobi.beans.Process;
import org.goobi.beans.Project;
import org.goobi.beans.Step;
import org.goobi.beans.User;
import org.goobi.interfaces.IArchiveManagementAdministrationPlugin;
import org.goobi.interfaces.IConfiguration;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IFieldValue;
import org.goobi.interfaces.IMetadataField;
import org.goobi.interfaces.INodeType;
import org.goobi.interfaces.IParameter;
import org.goobi.interfaces.IProcessTemplate;
import org.goobi.interfaces.IRecordGroup;
import org.goobi.interfaces.IValue;
import org.goobi.model.CorporateValue;
import org.goobi.model.ExtendendValue;
import org.goobi.model.PersonValue;
import org.goobi.production.cli.helper.StringPair;
import org.goobi.production.enums.PluginType;
import org.jdom2.Document;
import org.jdom2.Element;
import org.jdom2.output.Format;
import org.jdom2.output.XMLOutputter;

import de.intranda.goobi.plugins.ead.EadExporter;
import de.intranda.goobi.plugins.ead.EadImporter;
import de.intranda.goobi.plugins.ead.EadNamespaces;
import de.intranda.goobi.plugins.model.ArchiveManagementConfiguration;
import de.intranda.goobi.plugins.model.DuplicationConfiguration;
import de.intranda.goobi.plugins.model.DuplicationParameter;
import de.intranda.goobi.plugins.model.EadEntry;
import de.intranda.goobi.plugins.model.ProcessTemplate;
import de.intranda.goobi.plugins.model.RecordGroup;
import de.intranda.goobi.plugins.model.TitleComponent;
import de.intranda.goobi.plugins.persistence.ArchiveRepository;
import de.intranda.goobi.plugins.persistence.DbArchiveRepository;
import de.intranda.goobi.plugins.persistence.NodeDataParser;
import de.intranda.goobi.plugins.persistence.NodeInitializer;
import de.intranda.goobi.plugins.persistence.NodeSaveService;
import de.intranda.goobi.plugins.process.ProcessMetadataSync;
import de.intranda.goobi.plugins.structure.StructureService;
import de.intranda.goobi.plugins.vocabulary.ApiVocabularyFieldLoader;
import de.sub.goobi.config.ConfigurationHelper;
import de.sub.goobi.helper.BeanHelper;
import de.sub.goobi.helper.FacesContextHelper;
import de.sub.goobi.helper.Helper;
import de.sub.goobi.helper.ProcessTitleGenerator;
import de.sub.goobi.helper.ScriptThreadWithoutHibernate;
import de.sub.goobi.helper.StorageProvider;
import de.sub.goobi.helper.XmlTools;
import de.sub.goobi.helper.enums.ManipulationType;
import de.sub.goobi.helper.enums.StepStatus;
import de.sub.goobi.helper.exceptions.DAOException;
import de.sub.goobi.persistence.managers.MetadataManager;
import de.sub.goobi.persistence.managers.ProcessManager;
import de.sub.goobi.persistence.managers.ProjectManager;
import de.sub.goobi.validator.ExtendedDateTimeFormatLexer;
import de.sub.goobi.validator.ExtendedDateTimeFormatParser;
import io.goobi.workflow.api.vocabulary.APIException;
import io.goobi.workflow.api.vocabulary.VocabularyAPIManager;
import io.goobi.workflow.api.vocabulary.helper.ExtendedVocabulary;
import io.goobi.workflow.api.vocabulary.helper.ExtendedVocabularyRecord;
import io.goobi.workflow.locking.LockingBean;
import io.goobi.workflow.xslt.XsltToPdf;
import jakarta.faces.component.UIComponent;
import jakarta.faces.context.FacesContext;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;
import net.xeoh.plugins.base.annotations.PluginImplementation;
import ugh.dl.DigitalDocument;
import ugh.dl.DocStruct;
import ugh.dl.Fileformat;
import ugh.dl.Metadata;
import ugh.dl.Prefs;
import ugh.exceptions.DocStructHasNoTypeException;
import ugh.exceptions.PreferencesException;
import ugh.exceptions.UGHException;

@PluginImplementation
@Log4j2
public class ArchiveManagementAdministrationPlugin implements IArchiveManagementAdministrationPlugin {

    private static final long serialVersionUID = -6745728159636602782L;

    @Setter
    private boolean testMode;

    @Getter
    @Setter
    private String displayMode = "";

    @Getter
    private String title = "intranda_administration_archive_management";

    @Getter
    private PluginType type = PluginType.Administration;

    @Getter
    private String gui = "/uii/plugin_administration_archive_management.xhtml";

    @Getter
    @Setter
    private String databaseName;

    @Getter
    @Setter
    private transient IEadEntry rootElement = null;

    @Getter
    @Setter
    private transient RecordGroup recordGroup;

    private transient List<IEadEntry> flatEntryList;

    @Getter
    private transient IEadEntry selectedEntry;

    @Getter
    private transient List<IEadEntry> moveList;

    @Getter
    @Setter
    private transient IEadEntry destinationEntry;

    private transient EadNamespaces eadNamespaces;

    private transient EadImporter eadImporter;

    private transient EadExporter eadExporter;

    @Getter
    @Setter
    private String searchValue;

    @Getter
    @Setter
    private boolean displayIdentityStatementArea;

    @Getter
    @Setter
    private boolean displayContextArea;

    @Getter
    @Setter
    private boolean displayContentArea;

    @Getter
    @Setter
    private boolean displayAccessArea;

    @Getter
    @Setter
    private boolean displayMaterialsArea;

    @Getter
    @Setter
    private boolean displayNotesArea;

    @Getter
    @Setter
    private boolean displayControlArea;

    @Setter
    private Process processTemplate;
    private BeanHelper bhelp = new BeanHelper();

    private String username = "";

    @Getter
    @Setter
    private transient Part uploadFile;

    private List<IProcessTemplate> processTemplates = new ArrayList<>();
    @Getter
    @Setter
    private String selectedTemplate;

    @Getter
    @Setter
    private String selectedProject;

    private List<StringPair> projects = new ArrayList<>();

    // true if the selected file to upload already has an older version in the same path, false otherwise
    @Getter
    @Setter
    private boolean fileToUploadExists = false;

    private transient IConfiguration duplicationConfiguration = null;

    @Getter
    @Setter
    private List<StringPair> advancedSearch = new ArrayList<>();

    @Getter
    @Setter
    private boolean displayLinkedModal = false;

    @Getter
    @Setter
    private boolean displayCreateNodesModal = false;

    @Getter
    @Setter
    private boolean displayVocabularyModal = false;

    @Getter
    @Setter
    private transient IFieldValue fieldToLink;

    @Getter
    @Setter
    private transient IMetadataField selectedGroup;

    private transient List<IEadEntry> linkNodeList;

    @Getter
    @Setter
    private String numberOfNodes;
    @Getter
    @Setter
    private String nodeType;

    private transient List<IParameter> metadataToAdd;

    private boolean readOnlyMode = true;

    @Getter
    private boolean allowProcessCreation = false;

    @Getter
    private boolean allowFileUpload = false;

    @Getter
    private boolean allowCreation = false;

    @Getter
    private boolean allowVocabularyEdition = false;

    @Getter
    private boolean allowDeletion = false;

    private boolean allowAllInventories;
    private List<String> inventoryList = new ArrayList<>();

    @Getter
    private transient ExtendedVocabularyRecord newRecord;

    @Getter
    @Setter
    private transient IMetadataField vocabularyField;

    @Getter
    @Setter
    private boolean displayAllFields = false;

    @Getter
    @Setter
    private transient ArchiveManagementConfiguration config;

    private final ArchiveRepository repository;

    private final StructureService structureService;

    private final NodeSaveService nodeSaveService;

    private final ProcessMetadataSync processMetadataSync = new ProcessMetadataSync();

    /**
     * Constructor, stores the data in the database
     */
    public ArchiveManagementAdministrationPlugin() {
        this(new DbArchiveRepository());
    }

    /**
     * Constructor with the repository to use
     *
     * @param repository access to the stored archive data
     */
    public ArchiveManagementAdministrationPlugin(ArchiveRepository repository) {
        this.repository = repository;
        this.structureService = new StructureService(repository);
        this.nodeSaveService = new NodeSaveService(repository);
        try {

            repository.initialize();

        } catch (APIException e) {
            // api is not running
        }
        advancedSearch.add(new StringPair());
        advancedSearch.add(new StringPair());
        advancedSearch.add(new StringPair());
        advancedSearch.add(new StringPair());
        advancedSearch.add(new StringPair());
        try {
            config = new ArchiveManagementConfiguration(ConfigurationHelper.getInstance().getConfigurationFolder(),
                    new ApiVocabularyFieldLoader());

            User user = Helper.getCurrentUser();
            if (user != null) {
                username = user.getNachVorname();

                // role for read access: Plugin_Administration_Archive_Management
                // role for write access: Plugin_Administration_Archive_Management_Write
                // role for file upload access: Plugin_Administration_Archive_Management_Upload
                // role for creation access: Plugin_Administration_Archive_Management_New
                // role to edit vocabularies: Plugin_Administration_Archive_Management_Vocabulary
                // role to access all: Plugin_Administration_Archive_Management_All_Inventories
                // role to access the inventory 'XYZ':  Plugin_Administration_Archive_Management_Inventory_XYZ
                // role for process creation: Plugin_Administration_Archive_Management_Process
                // role to delete inventory: Plugin_Administration_Archive_Management_Delete

                if ((user.isSuperAdmin() || user.getAllUserRoles().contains("Plugin_Administration_Archive_Management_Write"))) {
                    readOnlyMode = false;
                }

                if (user.isSuperAdmin() || (user.getAllUserRoles().contains("Plugin_Administration_Archive_Management_Process"))) {
                    allowProcessCreation = true;
                }

                if (user.isSuperAdmin() || (user.getAllUserRoles().contains("Plugin_Administration_Archive_Management_Upload"))) {
                    allowFileUpload = true;
                }

                if (user.isSuperAdmin() || (user.getAllUserRoles().contains("Plugin_Administration_Archive_Management_New"))) {
                    allowCreation = true;
                }
                if (user.isSuperAdmin() || (user.getAllUserRoles().contains("Plugin_Administration_Archive_Management_Vocabulary"))) {
                    allowVocabularyEdition = true;
                }

                if (user.isSuperAdmin() || (user.getAllUserRoles().contains("Plugin_Administration_Archive_Management_Delete"))) {
                    allowDeletion = true;
                }

                if (user.isSuperAdmin() || (user.getAllUserRoles().contains("Plugin_Administration_Archive_Management_All_Inventories"))) {
                    allowAllInventories = true;
                } else {
                    for (String role : user.getAllUserRoles()) {
                        if (role.startsWith("Plugin_Administration_Archive_Management_Inventory_")) {
                            inventoryList.add(role.replace("Plugin_Administration_Archive_Management_Inventory_", ""));
                        }
                    }
                }
            }
            config.readExportConfiguration();
            displayIdentityStatementArea = config.isDisplayIdentityStatementArea();
            displayContextArea = config.isDisplayContextArea();
            displayContentArea = config.isDisplayContentArea();
            displayAccessArea = config.isDisplayAccessArea();
            displayMaterialsArea = config.isDisplayMaterialsArea();
            displayNotesArea = config.isDisplayNotesArea();
            displayControlArea = config.isDisplayControlArea();

        } catch (ConfigurationException e2) {
            log.error(e2);
        }
    }

    public String checkDBConnection() {
        getPossibleDatabases();
        return null;
    }

    /**
     * fieldType Get the database names and file names from the basex databases
     *
     * @return
     */

    @Override
    public List<String> getPossibleDatabases() {
        List<IRecordGroup> allRecordGroups = getRecordGroups();

        List<String> databases = new ArrayList<>();
        for (IRecordGroup rec : allRecordGroups) {
            // allow access if username is null (api request), access is granted to all or to the specific record
            if (StringUtils.isBlank(username) || allowAllInventories || inventoryList.contains(rec.getTitle())) {
                databases.add(rec.getTitle());
            }
        }
        return databases;
    }

    @Override
    public List<IRecordGroup> getRecordGroups() {
        return repository.findAllContainers();
    }

    /**
     * Get the database names without file names from the basex databases
     *
     * @return
     */

    public List<String> getPossibleDatabaseNames() {
        List<String> databases = new ArrayList<>();
        List<IRecordGroup> allRecordGroups = getRecordGroups();

        for (IRecordGroup rec : allRecordGroups) {
            databases.add(rec.getTitle());
        }

        if (databases.isEmpty()) {
            Helper.setFehlerMeldung("plugin_administration_archive_databaseMustBeCreated");
        }

        return databases;
    }

    /**
     * open the selected database and load the file
     */

    /**
     * Discard state and lazily-cached objects that belong to a previously loaded archive, so they are rebuilt against the archive that is loaded
     * next. Must be called from every entry point that switches the active archive ({@link #loadSelectedDatabase()}, {@link #createNewDatabase()},
     * {@link #cancelEdition()}).
     */
    private void resetLoadedArchiveState() {
        duplicationConfiguration = null;
        linkNodeList = null;
        searchValue = null;
        flatEntryList = null;
    }

    @Override
    public void loadSelectedDatabase() {

        try {
            // open selected database
            if (StringUtils.isNotBlank(databaseName)) {
                recordGroup = repository.findContainerByTitle(databaseName);
                // get field definitions from config file
                config.readConfiguration(databaseName);
                // discard state and caches that belong to a previously loaded archive
                resetLoadedArchiveState();
                rootElement = repository.loadTree(recordGroup.getId(), config.getConfiguredNodes());
                loadMetadataForNode(rootElement);
                rootElement.setDisplayChildren(true);
            } else {
                Helper.setFehlerMeldung("plugin_administration_archive_creation_noRecordGroupSelected");

                //this may write an error message if necessary
                if (!getPossibleDatabaseNames().isEmpty()) {
                    List<String> databases = getPossibleDatabases();

                    if (databases.isEmpty()) {
                        Helper.setFehlerMeldung("plugin_administration_archive_databaseFileMustBeCreated");
                    }
                }
                databaseName = null;
            }
        } catch (Exception e) {
            log.error(e);
            Helper.setFehlerMeldung("plugin_administration_archive_databaseCannotBeLoaded");
            databaseName = null;
        }
    }

    @Override
    public void createNewDatabase() {
        if (StringUtils.isNotBlank(databaseName)) {

            config.readConfiguration(databaseName);
            if (repository.findContainerByTitle(databaseName) != null) {
                Helper.setFehlerMeldung("plugin_administration_archive_recordGroupExists");
                databaseName = null;
                displayMode = "createArchive";
                return;
            }

            // discard state and caches that belong to a previously loaded archive
            resetLoadedArchiveState();

            recordGroup = new RecordGroup();
            recordGroup.setTitle(databaseName);
            repository.saveContainer(recordGroup);

            rootElement = new EadEntry(0, 0);
            rootElement.setId("id_" + UUID.randomUUID());

            rootElement.setDisplayChildren(true);
            for (INodeType type : config.getConfiguredNodes()) {
                if (type.isRootNode()) {
                    rootElement.setNodeType(type);
                    break;
                }
            }

            nodeSaveService.save(recordGroup.getId(), rootElement);
            loadMetadataForNode(rootElement);

            selectedEntry = rootElement;

            displayMode = "";
            getDuplicationConfiguration();
        } else {
            //this may write an error message if necessary
            List<String> databases = getPossibleDatabaseNames();

            if (!databases.isEmpty() && StringUtils.isBlank(databaseName)) {
                Helper.setFehlerMeldung("plugin_administration_archive_creation_selectDatabase");
            }
        }
    }

    private EadNamespaces namespaces() {
        if (eadNamespaces == null) {
            eadNamespaces = new EadNamespaces(() -> config.getNameSpaceRead());
        }
        return eadNamespaces;
    }

    private EadImporter eadImporter() {
        if (eadImporter == null) {
            eadImporter = new EadImporter(() -> config, nodeSaveService, namespaces());
        }
        return eadImporter;
    }

    private EadExporter eadExporter() {
        if (eadExporter == null) {
            eadExporter = new EadExporter(() -> config, namespaces());
        }
        return eadExporter;
    }

    /**
     * the export of the main element is recorded in the history of the node
     */
    private Consumer<IEadEntry> historyRecorder() {
        return node -> nodeSaveService.recordChangeAndSave(recordGroup.getId(), node, username);
    }

    public void addMetadata(Element currentElement, IEadEntry node, Element xmlRootElement, boolean updateHistory) {
        eadExporter().addMetadata(currentElement, node, xmlRootElement, updateHistory ? historyRecorder() : null);
    }

    public Element createElement(Element currentElement, String xpath, String value) {
        return eadExporter().createElement(currentElement, xpath, value);
    }

    /*
     * get root node from ead document
     */
    public void parseEadFile(Document document, Integer recordGroupId) {
        rootElement = eadImporter().parse(document, recordGroupId);

        getDuplicationConfiguration();
    }

    /*
     * get root node from ead document
     */
    public void parseEadFile(Document document) {
        parseEadFile(document, null);
    }

    public void resetFlatList() {
        flatEntryList = null;
    }

    public void expandAll() {
        if (rootElement != null) {
            for (IEadEntry node : rootElement.getAllNodes()) {
                if (node.isHasChildren()) {
                    node.setDisplayChildren(true);
                }
            }
            flatEntryList = null;
        }
    }

    public void collapseAll() {
        if (rootElement != null) {
            rootElement.setDisplayChildren(true);
            for (IEadEntry child : rootElement.getSubEntryList()) {
                for (IEadEntry node : child.getAllNodes()) {
                    node.setDisplayChildren(false);
                }
            }
            flatEntryList = null;
        }
    }

    /**
     * Get the hierarchical tree as a flat list
     *
     * @return
     */

    public List<IEadEntry> getFlatEntryList() {
        if (flatEntryList == null && rootElement != null) {
            flatEntryList = new LinkedList<>();
            flatEntryList.addAll(rootElement.getAsFlatList());
        }
        return flatEntryList;
    }

    @Override
    public void setSelectedEntry(IEadEntry entry) {

        if (selectedEntry != null) {
            // auto save current node - if not, remove this line
            updateSingleNode();
            selectedEntry.setSelected(false);
            // unlock last entry and its children
            List<IEadEntry> entriesToUnlock = selectedEntry.getAllNodes();
            for (IEadEntry e : entriesToUnlock) {
                LockingBean.freeObject(e.getId());
            }
        }
        // deselect the old entry
        selectedEntry = null;

        // replace the node with the latest version from basex
        IEadEntry updatedEntry = updateNode(entry);
        if (updatedEntry == null) {
            return;
        }
        entry = updatedEntry;
        entry.setSelected(true);

        // check if entry or any of its children is locked by another person
        List<IEadEntry> entriesToLock = entry.getAllNodes();
        for (IEadEntry e : entriesToLock) {
            if (LockingBean.isLockedByAnotherUser(e.getId(), username)) {
                Helper.setFehlerMeldung("Someone is working on this node or its children");
                return;
            }
        }

        // lock new node, if no-one is working on it or its children
        for (IEadEntry e : entriesToLock) {
            if (!LockingBean.lockObject(e.getId(), username)) {
                // this error cannot not occur
            }
        }

        this.selectedEntry = entry;
    }

    private IEadEntry updateNode(IEadEntry entry) {
        if (!testMode) {
            loadMetadataForNode(entry);
            loadMetadataForAncestors(entry);
        }
        return entry;
    }

    /**
     * Initialize the metadata of all ancestors of the given node, as fields configured with {@code inheritValueFromParent} take their value from the
     * closest ancestor holding a value. Nodes are created without their metadata, only the root node and the selected node are initialized when an
     * archive is opened.
     */
    private void loadMetadataForAncestors(IEadEntry entry) {
        IEadEntry ancestor = entry.getParentNode();
        while (ancestor != null) {
            if (!ancestor.isMetadataLoaded()) {
                loadMetadataForNode(ancestor);
            }
            ancestor = ancestor.getParentNode();
        }
    }

    @Override
    public void addNode() {
        IEadEntry entry = createNode(selectedEntry);
        if (entry != null) {
            structureService.addNode(recordGroup.getId(), entry);
            setSelectedEntry(entry);

            resetFlatList();
        }
    }

    @Override
    public IEadEntry addNodeWithoutSaving(IEadEntry parentNode) {
        return createNode(parentNode);
    }

    @Override
    public void saveNodes(List<IEadEntry> nodes) {
        if (recordGroup != null && nodes != null && !nodes.isEmpty()) {
            nodeSaveService.saveAll(recordGroup.getId(), nodes);
        }
    }

    /**
     * create a new node as last child of the given parent node. The node is neither stored nor selected, the caller decides about both.
     */
    private IEadEntry createNode(IEadEntry parentNode) {
        if (parentNode == null) {
            return null;
        }
        EadEntry entry = new EadEntry(parentNode.isHasChildren() ? parentNode.getSubEntryList().size() : 0, parentNode.getHierarchy() + 1);
        entry.setId("id_" + UUID.randomUUID());
        // initial metadata values
        List<IValue> titleData = new ArrayList<>();
        if (StringUtils.isNotBlank(config.getNodeDefaultTitle())) {
            titleData.add(new ExtendendValue(null, config.getNodeDefaultTitle(), null, null));
            entry.setLabel(config.getNodeDefaultTitle());
        }
        for (IMetadataField emf : config.getConfiguredFields()) {
            if (emf.isGroup()) {
                NodeInitializer.loadGroupMetadata(entry, emf, null);
            } else if (emf.getXpath().contains("unittitle")) {
                IMetadataField toAdd = NodeInitializer.addFieldToEntry(entry, emf, titleData);
                NodeInitializer.addFieldToNode(entry, toAdd);
            } else {
                NodeInitializer.addFieldToEntry(entry, emf, null);
            }
        }
        entry.setNodeType(parentNode.getNodeType());
        parentNode.addSubEntry(entry);
        parentNode.setDisplayChildren(true);
        parentNode.calculateFingerprint();
        return entry;
    }

    @Override
    public void deleteNode() {
        if (selectedEntry != null) {
            // the root node cannot be deleted
            IEadEntry parentNode = structureService.deleteNode(recordGroup.getId(), selectedEntry);
            if (parentNode == null) {
                return;
            }
            selectedEntry = null;
            // select the parent node
            setSelectedEntry(parentNode);
            flatEntryList = null;
        }

    }

    /**
     * upload the selected file
     */
    public void upload() {
        if (uploadFile == null) {
            Helper.setFehlerMeldung("plugin_administration_archive_missing_Data");
            return;
        }

        String uploadedFileName = processUploadedFileName(uploadFile);
        databaseName = uploadedFileName;
        config.readConfiguration(databaseName);

        // open document, parse it
        try (InputStream input = uploadFile.getInputStream()) {
            Document document = XmlTools.readDocumentFromStream(input);
            if (document != null) {

                Element mainElement = document.getRootElement();
                if ("collection".equals(mainElement.getName())) {
                    mainElement = mainElement.getChildren().get(0);
                }

                if (!"ead".equals(mainElement.getName())) {
                    // file is not an ead file
                    String message = "plugin_administration_archive_notEadFile";
                    throw new FileNotFoundException(message);
                }
                // check, if uploaded file was used before
                recordGroup = repository.findContainerByTitle(uploadedFileName);
                if (recordGroup == null) {
                    recordGroup = new RecordGroup();
                    recordGroup.setTitle(uploadedFileName);
                } else {
                    // replace existing records
                    repository.deleteAllNodes(recordGroup.getId());
                }
                repository.saveContainer(recordGroup);
                parseEadFile(document, recordGroup.getId());
            }
        } catch (IOException e) {
            log.error(e);
        }

        // save nodes
        databaseName = recordGroup.getTitle();
        displayMode = "";
        // update existing process ids if the uploaded EAD file has an older version
        if (fileToUploadExists) {
            log.debug("updating existing processes' ids");
            updateGoobiIds();
        }
    }

    /**
     * check the existence of the selected file and save it to the private field fileToUploadExists
     *
     * @param ctx FacesContext
     * @param comp UIComponent
     * @param value Object
     */
    public void checkExistenceOfSelectedFile(FacesContext ctx, UIComponent comp, Object value) {
        log.debug("checking existence of the selected file");
        Part file = (Part) value;

        String uploadedFileName = processUploadedFileName(file);

        IRecordGroup rg = repository.findContainerByTitle(uploadedFileName);

        fileToUploadExists = rg != null;
    }

    /**
     * process the file name of the selected file in such way that the file name is assured to contain no white spaces as well as it has the correct
     * extension .xml
     *
     * @param file the selected file as a jakarta.servlet.http.Part object
     * @return the corrected file name as a string
     */
    private String processUploadedFileName(Part file) {
        if (file == null) {
            return "";
        }

        String uploadedFileName = Paths.get(file.getSubmittedFileName()).getFileName().toString(); // MSIE fix.

        // filename must end with xml
        if (!uploadedFileName.toLowerCase().endsWith(".xml")) {
            uploadedFileName = uploadedFileName + ".xml";
        }
        // remove whitespaces from filename
        uploadedFileName = uploadedFileName.replace(" ", "_");

        return uploadedFileName;
    }

    public void prepareMoveNode() {

        // abort if no node is selected
        if (selectedEntry == null) {
            displayMode = "";
            return;
        }

        // abort if root node is selected
        if (selectedEntry.getParentNode() == null) {
            displayMode = "";
            return;
        }

        // abort if first and only child of root node is selected
        if (selectedEntry.getParentNode().getParentNode() == null && selectedEntry.getParentNode().getSubEntryList().size() == 1) {
            displayMode = "";
            return;
        }

        // provide new flat list
        // mark parent of current node as not selectable
        // don't show child nodes of selected node
        moveList = rootElement.getMoveToDestinationList(selectedEntry);
    }

    public void moveNode() {
        if (isDestinationLockedByAnotherUser()) {
            return;
        }
        structureService.moveNode(recordGroup.getId(), selectedEntry, destinationEntry);
        finishMove();
    }

    /**
     * abort a move if the new parent is locked
     */
    private boolean isDestinationLockedByAnotherUser() {
        if (LockingBean.isLockedByAnotherUser(destinationEntry.getId(), username)) {
            Helper.setFehlerMeldung("plugin_administration_archive_destinationLocked");
            return true;
        }
        return false;
    }

    private void finishMove() {
        setSelectedEntry(selectedEntry);
        displayMode = "";
        flatEntryList = null;
    }

    public void moveNodeUp() {
        if (selectedEntry != null && structureService.moveUp(recordGroup.getId(), selectedEntry)) {
            flatEntryList = null;
        }
    }

    public void moveNodeDown() {
        if (selectedEntry != null && structureService.moveDown(recordGroup.getId(), selectedEntry)) {
            flatEntryList = null;
        }
    }

    public void moveHierarchyDown() {
        // abort if no node is selected
        if (selectedEntry == null) {
            return;
        }
        // abort if root node is selected
        if (selectedEntry.getParentNode() == null) {
            return;
        }

        // abort if selected node is first child of parent
        if (selectedEntry.getOrderNumber().intValue() == 0) {
            return;
        }

        // find previous sibling
        IEadEntry previousNode = selectedEntry.getParentNode().getSubEntryList().get(selectedEntry.getOrderNumber().intValue() - 1);
        // move node to prev.
        destinationEntry = previousNode;
        destinationEntry.setDisplayChildren(true);
        moveNode();
    }

    public void moveHierarchyUp() {
        // abort if no node is selected, the root node is selected or a child of the root node is selected
        if (selectedEntry == null || selectedEntry.getParentNode() == null || selectedEntry.getParentNode().getParentNode() == null) {
            return;
        }

        // the node becomes a sibling of its parent, so the parent of its parent has to be free
        destinationEntry = selectedEntry.getParentNode().getParentNode();
        if (isDestinationLockedByAnotherUser()) {
            return;
        }
        structureService.moveHierarchyUp(recordGroup.getId(), selectedEntry);
        finishMove();
    }

    public void searchAdvanced() {
        resetSearch();
        List<Integer> searchResults = new ArrayList<>();
        for (StringPair p : advancedSearch) {
            if (StringUtils.isNotBlank(p.getOne()) && StringUtils.isNotBlank(p.getTwo())) {
                // filter the node list, return only fields containing the data
                searchResults = repository.search(recordGroup.getId(), p.getOne(), p.getTwo(), searchResults);
            }
        }

        // finally mark all found nodes
        for (IEadEntry entry : rootElement.getAllNodes()) {
            if (searchResults.contains(entry.getDatabaseId())) {
                entry.markAsFound();
            }
        }

        flatEntryList = rootElement.getSearchList();
    }

    public void search() {
        if (StringUtils.isNotBlank(searchValue)) {
            // hide all elements
            rootElement.resetFoundList();
            // search in all/some metadata fields of all elements?

            List<Integer> searchResults = repository.search(recordGroup.getId(), null, searchValue, null);

            for (IEadEntry entry : rootElement.getAllNodes()) {
                if (searchResults.contains(entry.getDatabaseId())) {
                    entry.markAsFound();
                }
            }

            // fill flatList with displayable fields
            flatEntryList = rootElement.getSearchList();
        } else {
            resetSearch();
        }

    }

    public void resetSearch() {
        searchValue = null;
        rootElement.resetFoundList();
        flatEntryList = null;
    }

    public List<IProcessTemplate> getProcessTemplates() {
        if (processTemplates.isEmpty()) {
            StringBuilder sql = new StringBuilder();
            sql.append("select ProzesseID, Titel, ProjekteID from prozesse where IstTemplate = true ");
            if (!config.isShowProjectSelection()) {
                sql.append("and ProjekteID in (select projekteId from projektbenutzer where BenutzerID=");
                sql.append(Helper.getCurrentUser().getId());
                sql.append(") ");
            }
            sql.append("order by titel;");

            @SuppressWarnings("unchecked")
            List<Object> rawData = ProcessManager.runSQL(sql.toString());
            for (int i = 0; i < rawData.size(); i++) {
                Object[] rowData = (Object[]) rawData.get(i);
                String processId = (String) rowData[0];
                String processTitle = (String) rowData[1];
                String projectId = (String) rowData[2];
                processTemplates.add(new ProcessTemplate(processId, processTitle, projectId));
            }
        }
        return processTemplates;
    }

    public List<StringPair> getProjectNames() {
        if (projects.isEmpty()) {
            StringBuilder sql = new StringBuilder();
            sql.append("select ProjekteID, Titel from projekte where ProjekteID in (select projekteId from projektbenutzer where BenutzerID=");
            sql.append(Helper.getCurrentUser().getId());
            sql.append(") order by titel;");
            @SuppressWarnings("unchecked")
            List<Object> rawData = ProcessManager.runSQL(sql.toString());
            for (int i = 0; i < rawData.size(); i++) {
                Object[] rowData = (Object[]) rawData.get(i);
                String processId = (String) rowData[0];
                String processTitle = (String) rowData[1];
                projects.add(new StringPair(processId, processTitle));
            }
        }
        return projects;
    }

    public Process createProcess() {
        // abort if no node is selected
        if (selectedEntry == null) {
            return null;
        }
        if (selectedEntry.getNodeType() == null) {
            return null;
        }

        // some node types create their process in the parent node
        IEadEntry processEntry = getNodeForProcessCreation(selectedEntry);
        if (StringUtils.isNotBlank(processEntry.getGoobiProcessTitle())) {
            String message = "The node " + processEntry.getLabel() + " is already linked to the process " + processEntry.getGoobiProcessTitle() + ".";
            log.error(message);
            Helper.setFehlerMeldung(message);
            return null;
        }
        if (!testMode) {
            // the metadata of the parent node and of the imported child nodes may not be loaded yet
            if (processEntry != selectedEntry) {
                loadMetadataForNode(processEntry);
            }
            for (IEadEntry child : processEntry.getChildrenForProcessCreation()) {
                if (child != selectedEntry) {
                    loadMetadataForNode(child);
                }
            }
        }

        Integer processTemplateId = null;
        if (StringUtils.isBlank(selectedTemplate)) {
            processTemplateId = processEntry.getNodeType().getProcessTemplateId();
        } else {
            processTemplateId = Integer.parseInt(selectedTemplate);
        }

        // load process template
        processTemplate = ProcessManager.getProcessById(processTemplateId);
        if (processTemplate == null) {
            return null;
        }

        Prefs prefs = processTemplate.getRegelsatz().getPreferences();

        Fileformat fileformat = processMetadataSync.createFileformat(processEntry, processTemplate);
        DigitalDocument digDoc = null;
        try {
            digDoc = fileformat.getDigitalDocument();
        } catch (PreferencesException e) {
            log.error(e);
        }

        // generate process title via ProcessTitleGenerator
        ProcessTitleGenerator titleGenerator = prepareTitleGenerator(digDoc.getLogicalDocStruct(), processEntry);

        // check if the generated process name is unique
        // if it is not unique, then get the full uuid version name from the generator
        // check its uniqueness again, if still not, report the failure and abort
        String processTitle = titleGenerator.generateTitle();
        if (ProcessManager.getNumberOfProcessesWithTitle(processTitle) > 0) {
            String message1 = "A process named " + processTitle + " already exists. Trying to get an alternative title.";
            log.debug(message1);
            Helper.setMeldung(message1);
            processTitle = titleGenerator.getAlternativeTitle();
            if (ProcessManager.getNumberOfProcessesWithTitle(processTitle) > 0) {
                // title is not unique in this scenario, abort
                String message2 = "Uniqueness of the generated process name is not guaranteed, aborting.";
                log.error(message2);
                Helper.setFehlerMeldung(message2);
                return null;
            }
        }
        log.debug("processTitle = " + processTitle);

        try {
            DocStruct physical = digDoc.createDocStruct(prefs.getDocStrctTypeByName("BoundBook"));
            digDoc.setPhysicalDocStruct(physical);
            Metadata imageFiles = new Metadata(prefs.getMetadataTypeByName("pathimagefiles"));
            imageFiles.setValue(processTitle + "_media");
            physical.addMetadata(imageFiles);
        } catch (DocStructHasNoTypeException | UGHException e) {
            log.error(e);
        }
        // set project based on selection
        if (config.isShowProjectSelection() && StringUtils.isNotBlank(selectedProject)) {
            try {
                Integer projectId = Integer.parseInt(selectedProject);

                Project p = ProjectManager.getProjectById(projectId);
                processTemplate.setProjekt(p);
            } catch (DAOException e) {
                log.error(e);
            }
        }

        // create process based on configured process template
        Process process = bhelp.createAndSaveNewProcess(processTemplate, processTitle, fileformat);

        // save current node
        processEntry.setGoobiProcessTitle(processTitle);
        nodeSaveService.save(recordGroup.getId(), processEntry);
        // link the imported child nodes to the same process
        for (IEadEntry child : processEntry.getChildrenForProcessCreation()) {
            child.setGoobiProcessTitle(processTitle);
            nodeSaveService.saveProcessLink(child);
        }

        // start any open automatic tasks
        for (Step s : process.getSchritteList()) {
            if (StepStatus.OPEN.equals(s.getBearbeitungsstatusEnum()) && s.isTypAutomatisch()) {
                ScriptThreadWithoutHibernate myThread = new ScriptThreadWithoutHibernate(s);
                myThread.startOrPutToQueue();
            }
        }
        return process;
    }

    /**
     * Get the node a process is created for. This is the given node itself or its parent node, if the node type of the given node is configured
     * with {@code createProcessForParent}.
     *
     * @param entry selected node
     * @return node to create the process for
     */
    IEadEntry getNodeForProcessCreation(IEadEntry entry) {
        IEadEntry parent = entry.getParentNode();
        if (entry.getNodeType().isCreateProcessForParent() && parent != null && parent.getNodeType() != null) {
            return parent;
        }
        return entry;
    }

    /**
     * prepare a ProcessTitleGenerator object suitable for this scenario
     *
     * @param docstruct logical element of the new process
     * @param processEntry node the process is created for
     *
     * @return ProcessTitleGenerator object
     */
    private ProcessTitleGenerator prepareTitleGenerator(DocStruct docstruct, IEadEntry processEntry) {

        ProcessTitleGenerator titleGenerator = new ProcessTitleGenerator();
        titleGenerator.setSeparator(config.getSeparator());
        titleGenerator.setBodyTokenLengthLimit(config.getLengthLimit());
        for (TitleComponent comp : config.getTitleParts()) {
            // set title type
            ManipulationType manipulationType = null;
            // check for special types
            switch (comp.getType().toLowerCase()) {
                case "camelcase", "camel_case", "camelcaselenghtlimited", "camel_case_lenght_limited":
                    if (config.getLengthLimit() > 0) {
                        manipulationType = ManipulationType.CAMEL_CASE_LENGTH_LIMITED;
                    } else {
                        manipulationType = ManipulationType.CAMEL_CASE;
                    }

                    break;
                case "afterlastseparator", "after_last_separator":
                    manipulationType = ManipulationType.AFTER_LAST_SEPARATOR;
                    break;
                case "beforefirstseparator", "before_first_separator":
                    manipulationType = ManipulationType.BEFORE_FIRST_SEPARATOR;
                    break;
                case "normal":
                default:
                    manipulationType = ManipulationType.NORMAL;
            }

            // get actual value
            String val = null;
            if (StringUtils.isNotBlank(comp.getValue())) {
                // static text
                val = comp.getValue();
            } else {
                // get value from metadata
                String metadataName = comp.getName();

                for (Metadata md : docstruct.getAllMetadata()) {
                    if (md.getType().getName().equals(metadataName)) {
                        val = md.getValue();
                        break;
                    }
                }
            }
            if (StringUtils.isNotBlank(val)) {
                titleGenerator.addToken(val, manipulationType);
            }
        }

        if (StringUtils.isBlank(titleGenerator.generateTitle())) {
            // default title, if nothing is configured
            IEadEntry idEntry = config.isUseIdFromParent() ? processEntry.getParentNode() : processEntry;
            String valueOfFirstToken = idEntry.getId();
            titleGenerator.addToken(valueOfFirstToken, ManipulationType.BEFORE_FIRST_SEPARATOR);

            ManipulationType labelTokenType = config.getLengthLimit() > 0 ? ManipulationType.CAMEL_CASE_LENGTH_LIMITED : ManipulationType.CAMEL_CASE;
            String label = processEntry.getLabel();
            titleGenerator.addToken(label, labelTokenType);
        }
        return titleGenerator;
    }

    public void downloadDocket() {
        if (selectedEntry == null) {
            return;
        }
        if (StringUtils.isBlank(selectedEntry.getGoobiProcessTitle())) {
            return;
        }
        Process process = ProcessManager.getProcessByExactTitle(selectedEntry.getGoobiProcessTitle());

        if (process.getBatch() == null) {
            process.downloadDocket();
        } else {
            // load all processes of the batch

            List<Process> docket = ProcessManager.getProcesses(null, " istTemplate = false AND batchID = " + process.getBatch().getBatchId(), 0,
                    Integer.MAX_VALUE, null);
            if (docket.size() == 1) {
                process.downloadDocket();
            } else {
                FacesContext facesContext = FacesContextHelper.getCurrentFacesContext();
                Path xsltfile = Paths.get(ConfigurationHelper.getInstance().getXsltFolder(), "docket_multipage.xsl");
                HttpServletResponse response = (HttpServletResponse) facesContext.getExternalContext().getResponse();
                String fileName = "batch_docket" + ".pdf";
                ServletContext servletContext = (ServletContext) facesContext.getExternalContext().getContext();
                String contentType = servletContext.getMimeType(fileName);
                response.setContentType(contentType);
                response.setHeader("Content-Disposition", "attachment;filename=\"" + fileName + "\"");

                try {
                    ServletOutputStream out = response.getOutputStream();
                    XsltToPdf ern = new XsltToPdf();
                    ern.startExport(docket, out, xsltfile.toString());
                    out.flush();
                } catch (IOException e) {
                    log.error("IOException while exporting run note", e);
                }

                facesContext.responseComplete();
            }

        }

    }

    public void downloadArchive() {
        // validate
        validateArchive();
        if (selectedEntry != null) {
            // save current element
            nodeSaveService.save(recordGroup.getId(), selectedEntry);
        }
        Document document = createEadFile();

        //  write document to servlet output stream
        String downloadFileName = recordGroup.getTitle().replace(" ", "_");
        if (!downloadFileName.endsWith(".xml")) {
            downloadFileName = downloadFileName + ".xml";
        }
        FacesContext facesContext = FacesContextHelper.getCurrentFacesContext();
        if (!facesContext.getResponseComplete()) {
            HttpServletResponse response = (HttpServletResponse) facesContext.getExternalContext().getResponse();
            ServletContext servletContext = (ServletContext) facesContext.getExternalContext().getContext();
            String contentType = servletContext.getMimeType(downloadFileName);
            response.setContentType(contentType);

            response.setHeader("Content-Disposition", "attachment;filename=\"" + downloadFileName + "\"");

            try {
                ServletOutputStream out = response.getOutputStream();
                XMLOutputter outputter = new XMLOutputter(Format.getPrettyFormat());
                outputter.output(document, out);
                out.flush();
            } catch (IOException e) {
                log.error("IOException while exporting run note", e);
            }

            facesContext.responseComplete();
        }
    }

    @Override
    public Document createEadFile() {
        config.readConfiguration(databaseName);
        // reload all nodes from db to get every change
        rootElement = repository.loadTree(recordGroup.getId(), config.getConfiguredNodes());

        return eadExporter().createDocument(rootElement, historyRecorder());
    }

    @Override
    public Document createEadFileForNodeAndAncestors(IEadEntry entry) {

        // clone node and its ancestors
        IEadEntry newEntry = entry.copyWithAncestors();

        while (newEntry.getParentNode() != null) {
            newEntry = newEntry.getParentNode();
        }

        return eadExporter().createDocument(newEntry, historyRecorder());
    }

    @Override
    public String saveArchiveAndLeave() {
        // save current node
        if (selectedEntry != null) {
            // update node history, if node was changed
            nodeSaveService.saveEdited(recordGroup.getId(), selectedEntry, username);
        }

        return cancelEdition();

    }

    @Override
    public String cancelEdition() {
        // reset current settings
        if (selectedEntry != null) {
            List<IEadEntry> entriesToUnlock = selectedEntry.getAllNodes();
            for (IEadEntry e : entriesToUnlock) {
                LockingBean.freeObject(e.getId());
            }
        }

        databaseName = null;
        selectedEntry = null;
        rootElement = null;
        displayMode = "";
        resetLoadedArchiveState();
        config.setConfiguredFields(null);
        displayIdentityStatementArea = false;
        displayContextArea = false;
        displayContentArea = false;
        displayAccessArea = false;
        displayMaterialsArea = false;
        displayNotesArea = false;
        displayControlArea = false;
        processTemplate = null;

        // return to start screen
        return "";
    }

    public void validateArchive() {

        Map<String, List<String>> valueMap = new HashMap<>();

        validateNode(rootElement, valueMap);

    }

    private void validateNode(IEadEntry node, Map<String, List<String>> valueMap) {
        node.setValid(true);
        for (IMetadataField emf : node.getIdentityStatementAreaList()) {
            validateMetadataField(node, valueMap, emf);
        }
        for (IMetadataField emf : node.getContextAreaList()) {
            validateMetadataField(node, valueMap, emf);
        }
        for (IMetadataField emf : node.getContentAndStructureAreaAreaList()) {
            validateMetadataField(node, valueMap, emf);
        }
        for (IMetadataField emf : node.getAccessAndUseAreaList()) {
            validateMetadataField(node, valueMap, emf);
        }
        for (IMetadataField emf : node.getAlliedMaterialsAreaList()) {
            validateMetadataField(node, valueMap, emf);
        }
        for (IMetadataField emf : node.getNotesAreaList()) {
            validateMetadataField(node, valueMap, emf);
        }
        for (IMetadataField emf : node.getDescriptionControlAreaList()) {
            validateMetadataField(node, valueMap, emf);
        }

        for (IEadEntry child : node.getSubEntryList()) {
            validateNode(child, valueMap);
        }

    }

    private void validateMetadataField(IEadEntry node, Map<String, List<String>> valueMap, IMetadataField emf) {
        emf.setValid(true);
        if (emf.getValidationType() != null) {
            if (emf.getValidationType().contains("date")) {
                for (IFieldValue fv : emf.getValues()) {
                    if (StringUtils.isNotBlank(fv.getValue())) {
                        CharStream in = CharStreams.fromString(fv.getValue());
                        ExtendedDateTimeFormatLexer lexer = new ExtendedDateTimeFormatLexer(in);
                        lexer.removeErrorListeners();
                        CommonTokenStream tokens = new CommonTokenStream(lexer);
                        ExtendedDateTimeFormatParser parser = new ExtendedDateTimeFormatParser(tokens);
                        parser.removeErrorListeners();
                        parser.edtf();
                        if (parser.getNumberOfSyntaxErrors() > 0) {
                            emf.setValid(false);
                            node.setValid(false);
                        }
                    }
                }
            }
            if (emf.getValidationType().contains("unique")) {
                for (IFieldValue fv : emf.getValues()) {
                    if (StringUtils.isNotBlank(fv.getValue())) {
                        List<String> values = valueMap.get(emf.getName());
                        if (values == null) {
                            values = new ArrayList<>();
                            valueMap.put(emf.getName(), values);
                        }
                        if (values.contains(fv.getValue())) {
                            emf.setValid(false);
                            node.setValid(false);
                        } else {
                            values.add(fv.getValue());
                        }
                    }
                }

            }
            if (emf.getValidationType().contains("required")) {
                boolean filled = false;
                for (IFieldValue fv : emf.getValues()) {
                    if (StringUtils.isNotBlank(fv.getValue())) {
                        filled = true;
                    }
                }
                if (!filled) {
                    emf.setValid(false);
                    node.setValid(false);
                }
            }
            if (emf.getValidationType().contains("regex")) {
                String regex = emf.getRegularExpression();
                for (IFieldValue fv : emf.getValues()) {
                    if (StringUtils.isNotBlank(fv.getValue()) && !fv.getValue().matches(regex)) {
                        emf.setValid(false);
                        node.setValid(false);
                    }
                }
            }

            // list validation
            if (emf.getValidationType().contains("list")) {
                List<String> possibleValues = emf.getSelectItemList();

                for (IFieldValue fv : emf.getValues()) {

                    if (!fv.getMultiselectSelectedValues().isEmpty()) {
                        for (String value : fv.getMultiselectSelectedValues()) {
                            if (!possibleValues.contains(value)) {
                                emf.setValid(false);
                                node.setValid(false);
                            }
                        }
                    } else if (StringUtils.isNotBlank(fv.getValue()) && !possibleValues.contains(fv.getValue())) {
                        emf.setValid(false);
                        node.setValid(false);
                    }

                }
            }
        }

    }

    public void updateAreaDisplay(int level) {
        switch (level) {
            case 1:
                displayIdentityStatementArea = true;
                break;
            case 2:
                displayContextArea = true;
                break;
            case 3:
                displayContentArea = true;
                break;
            case 4:
                displayAccessArea = true;
                break;
            case 5:
                displayMaterialsArea = true;
                break;
            case 6:
                displayNotesArea = true;
                break;
            case 7:
                displayControlArea = true;
                break;
            default:
        }
    }

    //Create process for all leaves of the selected node which do not have processes
    public void createProcesses() {

        // abort if no node is selected
        if (selectedEntry == null) {
            Helper.setFehlerMeldung("plugin_administration_archive_please_select_node");
            return;
        }
        if (selectedEntry.getNodeType() == null) {
            return;
        }

        List<Process> processList = new ArrayList<>();
        createProcessesForChildren(selectedEntry, processList);
        // if more than one process was created, put them into a batch
        if (processList.size() > 1) {
            Batch batch = new Batch();
            ProcessManager.saveBatch(batch);
            for (Process proc : processList) {
                proc.setBatch(batch);
                try {
                    ProcessManager.saveProcess(proc);
                } catch (DAOException e) {
                    log.error(e);
                }
            }
        }
    }

    private void createProcessesForChildren(IEadEntry currentEntry, List<Process> processList) {

        setSelectedEntry(currentEntry);
        if (!currentEntry.isHasChildren() && currentEntry.getGoobiProcessTitle() == null) {
            try {
                Process proc = createProcess();
                if (proc != null) {
                    processList.add(proc);
                    Helper.setMeldung("Created " + currentEntry.getGoobiProcessTitle() + " for " + currentEntry.getLabel());
                }
            } catch (Exception e) {
                Helper.setFehlerMeldung(e.getMessage());
                log.error(e);
            }
        } else if (currentEntry.isHasChildren()) {

            for (IEadEntry childEntry : currentEntry.getSubEntryList()) {
                createProcessesForChildren(childEntry, processList);
            }
        }
    }

    public void updateGoobiIds() {

        IEadEntry selected = getSelectedEntry();
        if (selected == null) {
            selectedEntry = rootElement;
            selected = rootElement;
        }
        List<String> lstNodesWithoutIds = removeInvalidProcessIds();

        checkGoobiProcessesForArchiveRefs(lstNodesWithoutIds);

        setSelectedEntry(selected);
    }

    /**
     * Remove goobi ids for processes which have been deleted
     *
     * @return A list of all node ids which have no valid goobi Id
     */
    public List<String> removeInvalidProcessIds() {

        List<String> lstNodesWithoutIds = new ArrayList<>();

        // abort if no node is selected
        if (selectedEntry == null) {
            Helper.setFehlerMeldung("plugin_administration_archive_please_select_node");
            return lstNodesWithoutIds;
        }
        if (selectedEntry.getNodeType() == null) {
            return lstNodesWithoutIds;
        }

        lstNodesWithoutIds = removeInvalidProcessIdsForChildren(selectedEntry);

        return lstNodesWithoutIds;
    }

    private List<String> removeInvalidProcessIdsForChildren(IEadEntry currentEntry) {

        List<String> lstNodesWithoutIds = new ArrayList<>();

        String goobiProcessTitle = currentEntry.getGoobiProcessTitle();

        // check if process exists, otherwise remove link
        // nodes with children can be linked too, if their children are configured with createProcessForParent
        if (goobiProcessTitle != null) {
            try {
                String strProcessTitle = currentEntry.getGoobiProcessTitle();
                if (ProcessManager.countProcessTitle(strProcessTitle, null) == 0) {
                    currentEntry.setGoobiProcessTitle(null);
                    nodeSaveService.saveProcessLink(currentEntry);
                    Helper.setMeldung("Removing " + strProcessTitle + " from " + currentEntry.getLabel());
                }
            } catch (Exception e) {
                Helper.setFehlerMeldung(e.getMessage());
                log.error(e);
            }
        }

        if (currentEntry.isHasChildren()) {

            for (IEadEntry childEntry : currentEntry.getSubEntryList()) {
                lstNodesWithoutIds.addAll(removeInvalidProcessIdsForChildren(childEntry));
            }
        } else if (goobiProcessTitle == null) {
            // default option, use id to match nodes
            if ("id".equalsIgnoreCase(config.getIdentifierNodeName())) {
                lstNodesWithoutIds.add(currentEntry.getId());
            } else {
                // otherwise find configured metadata
                String value = repository.findMetadataValue(config.getIdentifierNodeName(), recordGroup.getId(), currentEntry.getId());
                if (StringUtils.isNotBlank(value)) {
                    lstNodesWithoutIds.add(value);

                }
                //                IMetadataField metadataField = null;
                //                for (IMetadataField field : currentEntry.getIdentityStatementAreaList()) {
                //                    if (field.getName().equals(identifierNodeName)) {
                //                        metadataField = field;
                //                    }
                //                }
                //
                //                for (IMetadataField field : currentEntry.getContextAreaList()) {
                //                    if (field.getName().equals(identifierNodeName)) {
                //                        metadataField = field;
                //                    }
                //                }
                //                for (IMetadataField field : currentEntry.getContentAndStructureAreaAreaList()) {
                //                    if (field.getName().equals(identifierNodeName)) {
                //                        metadataField = field;
                //                    }
                //                }
                //                for (IMetadataField field : currentEntry.getAccessAndUseAreaList()) {
                //                    if (field.getName().equals(identifierNodeName)) {
                //                        metadataField = field;
                //                    }
                //                }
                //                for (IMetadataField field : currentEntry.getAlliedMaterialsAreaList()) {
                //                    if (field.getName().equals(identifierNodeName)) {
                //                        metadataField = field;
                //                    }
                //                }
                //                for (IMetadataField field : currentEntry.getNotesAreaList()) {
                //                    if (field.getName().equals(identifierNodeName)) {
                //                        metadataField = field;
                //                    }
                //                }
                //                for (IMetadataField field : currentEntry.getDescriptionControlAreaList()) {
                //                    if (field.getName().equals(identifierNodeName)) {
                //                        metadataField = field;
                //                    }
                //                }
                //                if (metadataField != null) {
                //                    lstNodesWithoutIds.add(metadataField.getValues().get(0).getValue());
                //                }
            }
        }

        return lstNodesWithoutIds;
    }

    /**
     * For each node id in the list, find if there is a goobi process with that id as metadatum, and if so set the goobi id in the node.
     *
     * @param lstNodesWithoutIds
     * @return A list of labels for any nodes which have been given a new goobi id
     */
    private List<String> checkGoobiProcessesForArchiveRefs(List<String> lstNodesWithoutIds) {

        List<String> lstNodesWithNewIds = new ArrayList<>();

        if (lstNodesWithoutIds.isEmpty()) {
            return lstNodesWithNewIds;
        }

        List<Integer> lstProcessIds = getProcessWithNodeIds(lstNodesWithoutIds);

        if (lstProcessIds == null || lstProcessIds.isEmpty()) {
            return lstNodesWithNewIds;
        }

        //otherwise
        for (Integer processId : lstProcessIds) {

            String strNodeId = MetadataManager.getMetadataValue(processId, config.getIdentifierMetadataName());
            IEadEntry node = getNodeWithId(strNodeId, rootElement);
            if (node != null) {
                String strProcessTitle = ProcessManager.getProcessById(processId).getTitel();
                node.setGoobiProcessTitle(strProcessTitle);
                lstNodesWithNewIds.add(node.getLabel());
                Helper.setMeldung("Node '" + node.getLabel() + "' has been given Goobi process ID: " + strProcessTitle);
                nodeSaveService.saveProcessLink(node);
            }
        }

        return lstNodesWithNewIds;
    }

    private IEadEntry getNodeWithId(String strNodeId, IEadEntry node) {
        loadMetadataForNode(node);
        if ("id".equalsIgnoreCase(config.getIdentifierNodeName())) {
            if (node.getId() != null && node.getId().contentEquals(strNodeId)) {
                return node;
            }
        } else {
            for (IMetadataField field : node.getIdentityStatementAreaList()) {

                if (findMatchingNode(strNodeId, field)) {
                    return node;
                }
            }

            for (IMetadataField field : node.getContextAreaList()) {
                if (findMatchingNode(strNodeId, field)) {
                    return node;
                }
            }
            for (IMetadataField field : node.getContentAndStructureAreaAreaList()) {
                if (findMatchingNode(strNodeId, field)) {
                    return node;
                }
            }
            for (IMetadataField field : node.getAccessAndUseAreaList()) {
                if (findMatchingNode(strNodeId, field)) {
                    return node;
                }
            }
            for (IMetadataField field : node.getAlliedMaterialsAreaList()) {
                if (findMatchingNode(strNodeId, field)) {
                    return node;
                }
            }
            for (IMetadataField field : node.getNotesAreaList()) {
                if (findMatchingNode(strNodeId, field)) {
                    return node;
                }
            }
            for (IMetadataField field : node.getDescriptionControlAreaList()) {
                if (findMatchingNode(strNodeId, field)) {
                    return node;
                }
            }
        }

        if (node.getSubEntryList() != null) {
            for (IEadEntry child : node.getSubEntryList()) {
                IEadEntry found = getNodeWithId(strNodeId, child);
                if (found != null) {
                    return found;
                }
            }
        }

        //otherwise
        return null;
    }

    private boolean findMatchingNode(String strNodeId, IMetadataField field) {
        if (strNodeId == null) {
            return false;
        }
        if (config.getIdentifierNodeName().equals(field.getName())) {
            for (IFieldValue fv : field.getValues()) {
                //TODO person, corp
                if (strNodeId.equals(fv.getValue())) {
                    return true;
                }
            }
        }
        return false;
    }

    public List<Integer> getProcessWithNodeIds(List<String> lstNodesWithoutIds) {

        List<Integer> processIds = new ArrayList<>();

        StringBuilder strSQLNodes = new StringBuilder("('").append(lstNodesWithoutIds.get(0).replace("'", "''")).append("'");

        for (int i = 1; i < lstNodesWithoutIds.size(); i++) {

            strSQLNodes.append(", ").append("'").append(lstNodesWithoutIds.get(i).replace("'", "''")).append("'");
        }
        strSQLNodes.append(")");

        StringBuilder sql = new StringBuilder();

        sql.append("SELECT processid FROM metadata WHERE name = '" + config.getIdentifierMetadataName().replace("'", "''") + "' and value in ");
        sql.append(strSQLNodes.toString());
        sql.append(" order by processid;");
        @SuppressWarnings("unchecked")
        List<Object> rawData = ProcessManager.runSQL(sql.toString());
        for (int i = 0; i < rawData.size(); i++) {
            Object[] rowData = (Object[]) rawData.get(i);
            String processid = (String) rowData[0];
            processIds.add(Integer.parseInt(processid));
        }

        return processIds;
    }

    /**
     * duplicate selected node and insert it as the last sibling
     */

    public void duplicateNode() {
        // abort if no node is selected
        if (selectedEntry == null) {
            return;
        }
        if (selectedEntry.getNodeType() == null) {
            return;
        }
        // abort if root node is selected
        if (selectedEntry.getParentNode() == null) {
            return;
        }
        IEadEntry copy = selectedEntry.deepCopy(duplicationConfiguration);
        if (copy != null) {
            // add the copy as the last sibling
            structureService.addCopyAsLastSibling(recordGroup.getId(), selectedEntry, copy);

            setSelectedEntry(copy);

            resetFlatList();
        }
    }

    public void duplicateEadFile() {

        if (selectedEntry != null) {
            // save current data
            // update node history, if node was changed
            nodeSaveService.saveEdited(recordGroup.getId(), selectedEntry, username);
        }
        // create new recordGroup
        RecordGroup clonedRecordGroup = new RecordGroup();
        clonedRecordGroup.setTitle(recordGroup.getTitle() + " - copy");

        // load all metadata and all nodes for current record group
        loadMetadataForAllNodes();

        // duplicate rootElement and its children
        IEadEntry newRootElement = rootElement.deepCopy(getDuplicationConfiguration());

        // save new data
        repository.saveContainer(clonedRecordGroup);
        nodeSaveService.saveAll(clonedRecordGroup.getId(), newRootElement.getAllNodes());
    }

    public void duplicateEadFileFromOverview() {
        // load selected file
        loadSelectedDatabase();
        // duplicate
        duplicateEadFile();

        // stay in overview
        databaseName = null;
    }

    public IConfiguration getDuplicationConfiguration() {
        if (duplicationConfiguration == null && rootElement != null) {
            duplicationConfiguration = new DuplicationConfiguration(rootElement);
        }
        return duplicationConfiguration;
    }

    /**
     * Replace an existing node in the EAD document in <baseX with the selected node.
     *
     * The method searches for a node with the same id in the selected XML file and replaces the complete node and its children with the new content
     *
     */

    @Override
    public void updateSingleNode() {
        if (selectedEntry != null) {
            if (selectedEntry.getNodeType() == null && config.getConfiguredNodes() != null) {
                selectedEntry.setNodeType(config.getConfiguredNodes().get(0));
            }
            // update node history, if node was changed
            nodeSaveService.saveEdited(recordGroup.getId(), selectedEntry, username);
        }
    }

    /**
     * Copy the metadata of the selected node into its process. If the process contains sub elements of child nodes, their metadata is copied as
     * well.
     */
    public void updateProcessWithNodeMetadata() {
        if (selectedEntry == null) {
            return;
        }
        loadMetadataForChildrenInProcess(selectedEntry);
        processMetadataSync.updateProcessWithNodeMetadata(selectedEntry);
    }

    /**
     * Import the metadata of the process into the selected node. If the process contains sub elements of child nodes, their metadata is imported
     * into the child nodes as well.
     */
    public void updateNodeWithProcessMetadata() {
        if (selectedEntry == null) {
            return;
        }
        loadMetadataForChildrenInProcess(selectedEntry);
        List<IEadEntry> children = selectedEntry.getChildrenInSameProcess();
        Map<IEadEntry, String> fingerprints = new HashMap<>();
        for (IEadEntry child : children) {
            child.calculateFingerprint();
            fingerprints.put(child, child.getFingerprint());
        }

        processMetadataSync.updateNodeWithProcessMetadata(selectedEntry);

        // the selected node is saved when it gets deselected, the child nodes must be saved here
        for (IEadEntry child : children) {
            child.calculateFingerprint();
            if (!child.getFingerprint().equals(fingerprints.get(child))) {
                nodeSaveService.recordChangeAndSave(recordGroup.getId(), child, username);
            }
        }
    }

    /**
     * Load the metadata of all child nodes stored as sub elements in the process of the given node.
     */
    private void loadMetadataForChildrenInProcess(IEadEntry entry) {
        if (testMode) {
            return;
        }
        for (IEadEntry child : entry.getChildrenForProcessCreation()) {
            if (child.isPartOfParentProcess()) {
                loadMetadataForNode(child);
            }
        }
    }

    private void loadMetadataForNode(IEadEntry entry) {
        // clear old, outdated metadata
        if (entry.getDatabaseId() != null) {
            Map<String, IMetadataField> previousFieldsByName = collectFieldsByName(entry);

            entry.getIdentityStatementAreaList().clear();
            entry.getContextAreaList().clear();
            entry.getContentAndStructureAreaAreaList().clear();
            entry.getAccessAndUseAreaList().clear();
            entry.getAlliedMaterialsAreaList().clear();
            entry.getNotesAreaList().clear();
            entry.getDescriptionControlAreaList().clear();

            Map<String, List<IValue>> metadata = repository.loadMetadata(entry.getDatabaseId());

            for (IMetadataField emf : config.getConfiguredFields()) {
                if (emf.isGroup()) {
                    List<IValue> groups = metadata.get(emf.getName());
                    NodeInitializer.loadGroupMetadata(entry, emf, groups);
                } else {
                    List<IValue> values = metadata.get(emf.getName());
                    IMetadataField toAdd = NodeInitializer.addFieldToEntry(entry, emf, values);
                    IMetadataField previousField = previousFieldsByName.get(emf.getName());
                    if (previousField != null) {
                        toAdd.setValid(previousField.isValid());
                        toAdd.setValidationError(previousField.getValidationError());
                    }
                    NodeInitializer.addFieldToNode(entry, toAdd);
                }
            }
            entry.calculateFingerprint();
        }
    }

    private Map<String, IMetadataField> collectFieldsByName(IEadEntry entry) {
        Map<String, IMetadataField> fields = new HashMap<>();
        for (IMetadataField emf : entry.getIdentityStatementAreaList()) {
            fields.put(emf.getName(), emf);
        }
        for (IMetadataField emf : entry.getContextAreaList()) {
            fields.put(emf.getName(), emf);
        }
        for (IMetadataField emf : entry.getContentAndStructureAreaAreaList()) {
            fields.put(emf.getName(), emf);
        }
        for (IMetadataField emf : entry.getAccessAndUseAreaList()) {
            fields.put(emf.getName(), emf);
        }
        for (IMetadataField emf : entry.getAlliedMaterialsAreaList()) {
            fields.put(emf.getName(), emf);
        }
        for (IMetadataField emf : entry.getNotesAreaList()) {
            fields.put(emf.getName(), emf);
        }
        for (IMetadataField emf : entry.getDescriptionControlAreaList()) {
            fields.put(emf.getName(), emf);
        }
        return fields;
    }

    private void loadMetadataForAllNodes() {

        List<IEadEntry> allNodes = rootElement.getAllNodes();

        for (IEadEntry entry : allNodes) {
            Map<String, List<IValue>> metadata = NodeDataParser.parse(entry.getData());
            entry.getIdentityStatementAreaList().clear();
            entry.getContextAreaList().clear();
            entry.getContentAndStructureAreaAreaList().clear();
            entry.getAccessAndUseAreaList().clear();
            entry.getAlliedMaterialsAreaList().clear();
            entry.getNotesAreaList().clear();
            entry.getDescriptionControlAreaList().clear();
            for (IMetadataField emf : config.getConfiguredFields()) {
                List<IValue> values = metadata.get(emf.getName());
                if (emf.isGroup()) {
                    NodeInitializer.loadGroupMetadata(entry, emf, values);
                } else {
                    IMetadataField toAdd = NodeInitializer.addFieldToEntry(entry, emf, values);
                    NodeInitializer.addFieldToNode(entry, toAdd);
                }
            }
        }
    }

    // link nodes to other nodes

    public List<IEadEntry> getLinkNodeList() {
        if (isDisplayLinkedModal() && linkNodeList == null) {
            linkNodeList = rootElement.getAllNodes();
        }

        return linkNodeList;
    }

    public void linkNode() {
        String idToLink = destinationEntry.getId();
        fieldToLink.setValue(idToLink);
        displayLinkedModal = false;
    }

    public void addGroup() {
        NodeInitializer.addGroupData(selectedGroup, null);
    }

    public void showAllFields() {
        if (selectedEntry != null) {

            if (displayAllFields) {
                hideAllFields();
            } else {

                displayIdentityStatementArea = true;
                displayContextArea = true;
                displayContentArea = true;
                displayAccessArea = true;
                displayMaterialsArea = true;
                displayNotesArea = true;
                displayControlArea = true;

                for (IMetadataField field : selectedEntry.getIdentityStatementAreaList()) {
                    field.setShowField(true);
                }
                for (IMetadataField field : selectedEntry.getContextAreaList()) {
                    field.setShowField(true);
                }
                for (IMetadataField field : selectedEntry.getContentAndStructureAreaAreaList()) {
                    field.setShowField(true);
                }
                for (IMetadataField field : selectedEntry.getAccessAndUseAreaList()) {
                    field.setShowField(true);
                }
                for (IMetadataField field : selectedEntry.getAlliedMaterialsAreaList()) {
                    field.setShowField(true);
                }
                for (IMetadataField field : selectedEntry.getNotesAreaList()) {
                    field.setShowField(true);
                }
                for (IMetadataField field : selectedEntry.getDescriptionControlAreaList()) {
                    field.setShowField(true);
                }
            }
        }
        displayAllFields = !displayAllFields;
    }

    public void hideAllFields() {
        if (selectedEntry != null) {
            displayIdentityStatementArea = false;
            displayContextArea = false;
            displayContentArea = false;
            displayAccessArea = false;
            displayMaterialsArea = false;
            displayNotesArea = false;
            displayControlArea = false;

            for (IMetadataField field : selectedEntry.getIdentityStatementAreaList()) {
                if (!field.isFilled()) {
                    field.setShowField(false);
                }
            }
            for (IMetadataField field : selectedEntry.getContextAreaList()) {
                if (!field.isFilled()) {
                    field.setShowField(false);
                }
            }
            for (IMetadataField field : selectedEntry.getContentAndStructureAreaAreaList()) {
                if (!field.isFilled()) {
                    field.setShowField(false);
                }
            }
            for (IMetadataField field : selectedEntry.getAccessAndUseAreaList()) {
                if (!field.isFilled()) {
                    field.setShowField(false);
                }
            }
            for (IMetadataField field : selectedEntry.getAlliedMaterialsAreaList()) {
                if (!field.isFilled()) {
                    field.setShowField(false);
                }
            }
            for (IMetadataField field : selectedEntry.getNotesAreaList()) {
                if (!field.isFilled()) {
                    field.setShowField(false);
                }
            }
            for (IMetadataField field : selectedEntry.getDescriptionControlAreaList()) {
                if (!field.isFilled()) {
                    field.setShowField(false);
                }
            }
        }
    }

    // add multiple nodes to current node

    public List<IParameter> getMetadataToAdd() {
        if (metadataToAdd == null && rootElement != null) {
            metadataToAdd = new ArrayList<>();
            metadataToAdd.add(new DuplicationParameter(""));
            metadataToAdd.add(new DuplicationParameter(""));
            metadataToAdd.add(new DuplicationParameter(""));
        }
        return metadataToAdd;
    }

    public void addMetadataRow() {
        metadataToAdd.add(new DuplicationParameter(""));
    }

    public void removeMetadataRow(IParameter row) {
        metadataToAdd.remove(row);
    }

    public void addNodes() {
        if (selectedEntry != null) {
            INodeType selectedNodeType = null;
            for (INodeType node : config.getConfiguredNodes()) {
                if (node.getNodeName().equals(nodeType)) {
                    selectedNodeType = node;
                }
            }
            int nodes = Integer.parseInt(numberOfNodes);
            List<IEadEntry> createdNodes = new ArrayList<>();
            for (int counter = 0; counter < nodes; counter++) {
                IEadEntry entry =
                        new EadEntry(selectedEntry.isHasChildren() ? selectedEntry.getSubEntryList().size() : 0,
                                selectedEntry.getHierarchy() + 1);
                entry.setId("id_" + UUID.randomUUID());
                entry.setNodeType(selectedNodeType);
                selectedEntry.addSubEntry(entry);
                createdNodes.add(entry);

                // initialize all metadata fields
                for (IMetadataField emf : config.getConfiguredFields()) {
                    if (emf.isGroup()) {
                        NodeInitializer.loadGroupMetadata(entry, emf, null);
                    } else {
                        IParameter configuredField = null;
                        for (IParameter param : metadataToAdd) {
                            if (emf.getName().equals(param.getFieldName())) {
                                configuredField = param;
                            }
                        }
                        List<IValue> metadataValues = new ArrayList<>();
                        if (configuredField != null) {
                            String value = null;
                            switch (configuredField.getFieldType()) {
                                case "generated":
                                    value = "id_" + UUID.randomUUID();
                                    break;
                                case "text":
                                    value = configuredField.getPrefix();
                                    break;
                                case "counter":
                                    value = configuredField.getPrefix()
                                            + String.format(configuredField.getCounterFormat(), configuredField.getCounterStartValue() + counter);
                                    break;
                                default:
                                    break;
                            }

                            IValue val = null;
                            if ("person".equalsIgnoreCase(emf.getFieldType())) {
                                val = new PersonValue(emf.getName(), value, "", null, null);
                            } else if ("corporate".equalsIgnoreCase(emf.getFieldType())) {
                                val = new CorporateValue(emf.getName(), value, "", "", null, null);
                            } else {
                                val = new ExtendendValue(emf.getName(), value, null, null);
                            }
                            metadataValues.add(val);
                        }

                        IMetadataField toAdd = NodeInitializer.addFieldToEntry(entry, emf, metadataValues);
                        NodeInitializer.addFieldToNode(entry, toAdd);
                    }
                }
            }
            structureService.addNodes(recordGroup.getId(), createdNodes);

            selectedEntry.setDisplayChildren(true);
            resetFlatList();
        }

    }

    public boolean isReadOnlyModus() {
        return readOnlyMode;
    }

    public void eadExport() {
        List<String> exportFolders = config.getExportConfiguration().get(databaseName);
        if (exportFolders == null || exportFolders.isEmpty()) {
            exportFolders = config.getExportConfiguration().get("*");
            if (exportFolders == null || exportFolders.isEmpty()) {
                Helper.setFehlerMeldung("plugin_administration_archive_eadExportNotConfigured");
                databaseName = null;
                return;
            }
        }

        Document document = createEadFile();
        XMLOutputter outputter = new XMLOutputter(Format.getPrettyFormat());

        for (String exportFolder : exportFolders) {
            Path folder = Paths.get(exportFolder);
            if (!StorageProvider.getInstance().isFileExists(folder)) {
                try {
                    StorageProvider.getInstance().createDirectories(folder);
                } catch (IOException e) {
                    log.error(e);
                }
            }
            try {
                // export into temporary file, copy temp file to destination, remove temp file
                String filename = databaseName.replace(" ", "_");
                if (!filename.endsWith(".xml")) {
                    filename = filename + ".xml";
                }

                Path downloadFile = Paths.get(exportFolder, filename);
                Path tempFile = StorageProvider.getInstance().createTemporaryFile(databaseName.replace(" ", "_"), "xml");
                outputter.output(document, Files.newOutputStream(tempFile));
                StorageProvider.getInstance().copyFile(tempFile, downloadFile);
                StorageProvider.getInstance().deleteFile(tempFile);
            } catch (IOException e) {
                log.error(e);
            }
        }
    }

    public void eadExportFromOverview() {
        recordGroup = repository.findContainerByTitle(databaseName);
        eadExport();
        databaseName = null;
    }

    public void initializeRecord() {
        try {
            ExtendedVocabulary vocabulary = VocabularyAPIManager.getInstance().vocabularies().findByName(vocabularyField.getVocabularyName());
            newRecord = VocabularyAPIManager.getInstance().vocabularyRecords().createEmptyRecord(vocabulary.getId(), null, false);
        } catch (Exception e) {
            // configured vocabulary does not exist or vocabulary server is down
            newRecord = null;
            displayVocabularyModal = false;
        }
    }

    public void addEntry() {
        // save new record
        VocabularyAPIManager.getInstance().vocabularyRecords().save(newRecord);

        // populate new item list
        config.loadVocabulary(vocabularyField);

        // update template field
        for (IMetadataField template : config.getConfiguredFields()) {
            if (template.getName().equals(vocabularyField.getName())) {
                template.setSelectItemList(vocabularyField.getSelectItemList());
            }

        }
    }

    public void deleteSelectedDatabase() {
        if (allowDeletion) {
            if (StringUtils.isBlank(databaseName) || "null".equals(databaseName)) {
                // show error text
                databaseName = null;
                Helper.setFehlerMeldung("plugin_administration_archive_noArchiveSelected");
                return;
            }
            // delete selected data
            repository.deleteContainer(databaseName);
            // clean current selection
            databaseName = null;
        }
    }

    public void clearAdvancedSearch() {
        for (StringPair sp : advancedSearch) {
            sp.setOne("");
            sp.setTwo("");
        }
    }

    public void abortFileUpload() {
        uploadFile = null;
    }

}
