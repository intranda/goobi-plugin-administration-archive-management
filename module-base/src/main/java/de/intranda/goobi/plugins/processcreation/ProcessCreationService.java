package de.intranda.goobi.plugins.processcreation;

import java.util.ArrayList;
import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.goobi.beans.Process;
import org.goobi.beans.Project;
import org.goobi.beans.Step;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IProcessTemplate;
import org.goobi.production.cli.helper.StringPair;

import de.intranda.goobi.plugins.model.ArchiveManagementConfiguration;
import de.intranda.goobi.plugins.model.ProcessTemplate;
import de.intranda.goobi.plugins.model.TitleComponent;
import de.intranda.goobi.plugins.persistence.NodeSaveService;
import de.intranda.goobi.plugins.process.ProcessMetadataSync;
import de.sub.goobi.helper.BeanHelper;
import de.sub.goobi.helper.Helper;
import de.sub.goobi.helper.ProcessTitleGenerator;
import de.sub.goobi.helper.ScriptThreadWithoutHibernate;
import de.sub.goobi.helper.enums.ManipulationType;
import de.sub.goobi.helper.enums.StepStatus;
import de.sub.goobi.helper.exceptions.DAOException;
import de.sub.goobi.persistence.managers.ProcessManager;
import de.sub.goobi.persistence.managers.ProjectManager;
import lombok.extern.log4j.Log4j2;
import ugh.dl.DigitalDocument;
import ugh.dl.DocStruct;
import ugh.dl.Fileformat;
import ugh.dl.Metadata;
import ugh.dl.Prefs;
import ugh.exceptions.DocStructHasNoTypeException;
import ugh.exceptions.PreferencesException;
import ugh.exceptions.UGHException;

/**
 * Creates processes of the workflow for nodes: chooses the node a process belongs to, generates the title of the process, creates it from a process
 * template and links the nodes to it.
 */
@Log4j2
public class ProcessCreationService {

    private final ArchiveManagementConfiguration configuration;

    private final NodeSaveService nodeSaveService;

    private final ProcessMetadataSync processMetadataSync;

    private final BeanHelper beanHelper;

    /**
     * @param configuration the configuration to use; it is read again in place when another archive is opened
     * @param nodeSaveService used to store the links to the new process
     * @param processMetadataSync used to create the metadata file of the new process
     * @param beanHelper used to create and save the process
     */
    public ProcessCreationService(ArchiveManagementConfiguration configuration, NodeSaveService nodeSaveService,
            ProcessMetadataSync processMetadataSync, BeanHelper beanHelper) {
        this.configuration = configuration;
        this.nodeSaveService = nodeSaveService;
        this.processMetadataSync = processMetadataSync;
        this.beanHelper = beanHelper;
    }

    private ArchiveManagementConfiguration config() {
        return configuration;
    }

    /**
     * Find the process templates the user may use.
     *
     * @param allProjects true to list the templates of all projects, false to list only those of the projects the user belongs to
     * @param userId id of the user
     * @return the usable process templates
     */
    public List<IProcessTemplate> findProcessTemplates(boolean allProjects, int userId) {
        List<IProcessTemplate> templates = new ArrayList<>();
        StringBuilder sql = new StringBuilder();
        sql.append("select ProzesseID, Titel, ProjekteID from prozesse where IstTemplate = true ");
        if (!allProjects) {
            sql.append("and ProjekteID in (select projekteId from projektbenutzer where BenutzerID=");
            sql.append(userId);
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
            templates.add(new ProcessTemplate(processId, processTitle, projectId));
        }
        return templates;
    }

    /**
     * Find the projects the user belongs to, as pairs of project id and title.
     *
     * @param userId id of the user
     * @return pairs of project id and title
     */
    public List<StringPair> findProjects(int userId) {
        List<StringPair> projects = new ArrayList<>();
        StringBuilder sql = new StringBuilder();
        sql.append("select ProjekteID, Titel from projekte where ProjekteID in (select projekteId from projektbenutzer where BenutzerID=");
        sql.append(userId);
        sql.append(") order by titel;");
        @SuppressWarnings("unchecked")
        List<Object> rawData = ProcessManager.runSQL(sql.toString());
        for (int i = 0; i < rawData.size(); i++) {
            Object[] rowData = (Object[]) rawData.get(i);
            String processId = (String) rowData[0];
            String processTitle = (String) rowData[1];
            projects.add(new StringPair(processId, processTitle));
        }
        return projects;
    }

    /**
     * Create a process for a node, based on a process template. The metadata of the node, and of the child nodes that are imported into the process,
     * is written into the new process, and the nodes are linked to it. Open automatic tasks of the new process are started.
     *
     * @param containerId the record group the node belongs to
     * @param processEntry the node the process is created for, with loaded metadata
     * @param processTemplate the template to create the process from
     * @param projectId the project of the new process, null to keep the project of the template
     * @return the new process, null if the title of the process could not be made unique
     */
    public Process createProcess(Integer containerId, IEadEntry processEntry, Process processTemplate, Integer projectId) {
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
            log.debug("A process named {} already exists. Trying to get an alternative title.", processTitle);
            Helper.setMeldung(Helper.getTranslation("plugin_administration_archive_processTitleExists", processTitle));
            processTitle = titleGenerator.getAlternativeTitle();
            if (ProcessManager.getNumberOfProcessesWithTitle(processTitle) > 0) {
                // title is not unique in this scenario, abort
                log.error("Uniqueness of the generated process name is not guaranteed, aborting.");
                Helper.setFehlerMeldung("plugin_administration_archive_processTitleNotUnique");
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
        if (projectId != null) {
            try {
                Project p = ProjectManager.getProjectById(projectId);
                processTemplate.setProjekt(p);
            } catch (DAOException e) {
                log.error(e);
            }
        }

        // create process based on configured process template
        Process process = beanHelper.createAndSaveNewProcess(processTemplate, processTitle, fileformat);

        // save current node
        processEntry.setGoobiProcessTitle(processTitle);
        nodeSaveService.save(containerId, processEntry);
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
     * Get the node a process is created for. This is the given node itself or its parent node, if the node type of the given node is configured with
     * {@code createProcessForParent}.
     *
     * @param entry selected node
     * @return node to create the process for
     */
    public IEadEntry getNodeForProcessCreation(IEadEntry entry) {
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
        titleGenerator.setSeparator(config().getSeparator());
        titleGenerator.setBodyTokenLengthLimit(config().getLengthLimit());
        for (TitleComponent comp : config().getTitleParts()) {
            // set title type
            ManipulationType manipulationType = null;
            // check for special types
            switch (comp.getType().toLowerCase()) {
                case "camelcase", "camel_case", "camelcaselenghtlimited", "camel_case_lenght_limited":
                    if (config().getLengthLimit() > 0) {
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
            IEadEntry idEntry = config().isUseIdFromParent() ? processEntry.getParentNode() : processEntry;
            String valueOfFirstToken = idEntry.getId();
            titleGenerator.addToken(valueOfFirstToken, ManipulationType.BEFORE_FIRST_SEPARATOR);

            ManipulationType labelTokenType =
                    config().getLengthLimit() > 0 ? ManipulationType.CAMEL_CASE_LENGTH_LIMITED : ManipulationType.CAMEL_CASE;
            String label = processEntry.getLabel();
            titleGenerator.addToken(label, labelTokenType);
        }
        return titleGenerator;
    }
}
