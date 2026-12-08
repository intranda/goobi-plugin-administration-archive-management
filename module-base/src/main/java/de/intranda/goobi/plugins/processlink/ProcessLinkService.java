package de.intranda.goobi.plugins.processlink;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import org.apache.commons.lang3.StringUtils;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IFieldValue;
import org.goobi.interfaces.IMetadataField;

import de.intranda.goobi.plugins.model.ArchiveManagementConfiguration;
import de.intranda.goobi.plugins.persistence.ArchiveRepository;
import de.intranda.goobi.plugins.persistence.NodeSaveService;
import de.sub.goobi.helper.Helper;
import de.sub.goobi.persistence.managers.MetadataManager;
import de.sub.goobi.persistence.managers.ProcessManager;
import lombok.extern.log4j.Log4j2;

/**
 * Keeps the links between nodes and the processes of the workflow up to date: removes links to processes that do not exist anymore and links nodes to
 * processes that carry the identifier of the node.
 */
@Log4j2
public class ProcessLinkService {

    private final ArchiveManagementConfiguration configuration;

    private final ArchiveRepository repository;

    private final NodeSaveService nodeSaveService;

    /**
     * @param configuration the configuration to use; it is read again in place when another archive is opened
     * @param repository used to read the identifier of nodes that is stored as metadata
     * @param nodeSaveService used to store the links
     */
    public ProcessLinkService(ArchiveManagementConfiguration configuration, ArchiveRepository repository,
            NodeSaveService nodeSaveService) {
        this.configuration = configuration;
        this.repository = repository;
        this.nodeSaveService = nodeSaveService;
    }

    private ArchiveManagementConfiguration config() {
        return configuration;
    }

    /**
     * Remove the link to a process from every node whose process does not exist anymore, in the given node and all of its children.
     *
     * @param containerId the record group the nodes belong to
     * @param currentEntry the node to start with
     * @return the identifiers of all leaf nodes that are not linked to a process, as they are stored in the processes
     */
    public List<String> removeInvalidLinks(Integer containerId, IEadEntry currentEntry) {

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
                    Helper.setMeldung(
                            Helper.getTranslation("plugin_administration_archive_processLinkRemoved", strProcessTitle, currentEntry.getLabel()));
                }
            } catch (Exception e) {
                Helper.setFehlerMeldung(
                        Helper.getTranslation("plugin_administration_archive_processLinkError", Objects.toString(e.getMessage(), e.toString())));
                log.error(e);
            }
        }

        if (currentEntry.isHasChildren()) {

            for (IEadEntry childEntry : currentEntry.getSubEntryList()) {
                lstNodesWithoutIds.addAll(removeInvalidLinks(containerId, childEntry));
            }
        } else if (goobiProcessTitle == null) {
            // default option, use id to match nodes
            if ("id".equalsIgnoreCase(config().getIdentifierNodeName())) {
                lstNodesWithoutIds.add(currentEntry.getId());
            } else {
                // otherwise find configured metadata
                String value = repository.findMetadataValue(config().getIdentifierNodeName(), containerId, currentEntry.getId());
                if (StringUtils.isNotBlank(value)) {
                    lstNodesWithoutIds.add(value);

                }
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
    public List<String> assignProcessLinks(List<String> lstNodesWithoutIds, IEadEntry root, Consumer<IEadEntry> metadataLoader) {

        List<String> lstNodesWithNewIds = new ArrayList<>();

        if (lstNodesWithoutIds.isEmpty()) {
            return lstNodesWithNewIds;
        }

        List<Integer> lstProcessIds = findProcessIds(lstNodesWithoutIds);

        if (lstProcessIds == null || lstProcessIds.isEmpty()) {
            return lstNodesWithNewIds;
        }

        //otherwise
        for (Integer processId : lstProcessIds) {

            String strNodeId = MetadataManager.getMetadataValue(processId, config().getIdentifierMetadataName());
            IEadEntry node = getNodeWithId(strNodeId, root, metadataLoader);
            if (node != null) {
                String strProcessTitle = ProcessManager.getProcessById(processId).getTitel();
                node.setGoobiProcessTitle(strProcessTitle);
                lstNodesWithNewIds.add(node.getLabel());
                Helper.setMeldung(Helper.getTranslation("plugin_administration_archive_processLinked", node.getLabel(), strProcessTitle));
                nodeSaveService.saveProcessLink(node);
            }
        }

        return lstNodesWithNewIds;
    }

    private IEadEntry getNodeWithId(String strNodeId, IEadEntry node, Consumer<IEadEntry> metadataLoader) {
        metadataLoader.accept(node);
        if ("id".equalsIgnoreCase(config().getIdentifierNodeName())) {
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
                IEadEntry found = getNodeWithId(strNodeId, child, metadataLoader);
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
        if (config().getIdentifierNodeName().equals(field.getName())) {
            for (IFieldValue fv : field.getValues()) {
                //TODO person, corp
                if (strNodeId.equals(fv.getValue())) {
                    return true;
                }
            }
        }
        return false;
    }

    public List<Integer> findProcessIds(List<String> lstNodesWithoutIds) {

        List<Integer> processIds = new ArrayList<>();

        StringBuilder strSQLNodes = new StringBuilder("('").append(lstNodesWithoutIds.get(0).replace("'", "''")).append("'");

        for (int i = 1; i < lstNodesWithoutIds.size(); i++) {

            strSQLNodes.append(", ").append("'").append(lstNodesWithoutIds.get(i).replace("'", "''")).append("'");
        }
        strSQLNodes.append(")");

        StringBuilder sql = new StringBuilder();

        sql.append("SELECT processid FROM metadata WHERE name = '" + config().getIdentifierMetadataName().replace("'", "''") + "' and value in ");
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
}
