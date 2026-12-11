package de.intranda.goobi.plugins.persistence;

import java.io.Serializable;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IFieldValue;
import org.goobi.interfaces.IMetadataField;
import org.goobi.interfaces.IValue;
import org.goobi.model.ExtendendValue;
import org.goobi.model.GroupValue;

import de.intranda.goobi.plugins.model.FieldValue;

/**
 * Stores the content of nodes: their metadata, the process they are linked to and the change history that belongs to an edit. The positions of nodes
 * are written by {@link de.intranda.goobi.plugins.structure.StructureService}.
 *
 * Checks that depend on the user, like locks and rights, are not part of this class, the caller has to do them before.
 */
public class NodeSaveService implements Serializable {

    private static final long serialVersionUID = 1L;

    private static final DateTimeFormatter EVENT_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ArchiveRepository repository;

    private final Clock clock;

    public NodeSaveService(ArchiveRepository repository) {
        this(repository, Clock.systemDefaultZone());
    }

    NodeSaveService(ArchiveRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * Store a node as it is.
     *
     * @param containerId id of the archive the node belongs to
     * @param node the node to store
     */
    public void save(Integer containerId, IEadEntry node) {
        repository.saveNode(containerId, node);
    }

    /**
     * Store several nodes as they are, in a single batch.
     *
     * @param containerId id of the archive the node belongs to
     * @param nodes the nodes to store
     */
    public void saveAll(Integer containerId, List<IEadEntry> nodes) {
        repository.saveNodes(containerId, nodes);
    }

    /**
     * Store a node that was edited by a user. If its content changed since the last time its fingerprint was calculated, the change is recorded in
     * the history of the node first.
     *
     * @param user name of the user that edited the node
     * @param containerId id of the archive the node belongs to
     * @param node the edited node
     */
    public void saveEdited(Integer containerId, IEadEntry node, String user) {
        String oldFingerprint = node.getFingerprint();
        node.calculateFingerprint();
        String newFingerprint = node.getFingerprint();

        if (StringUtils.isNotBlank(oldFingerprint) && StringUtils.isNotBlank(newFingerprint) && !oldFingerprint.equals(newFingerprint)) {
            recordChange(node, user);
        }
        repository.saveNode(containerId, node);
    }

    /**
     * Record a change in the history of the node and store it, regardless of whether the content changed.
     *
     * @param user name of the user that changed the node
     * @param containerId id of the archive the node belongs to
     * @param node the changed node
     */
    public void recordChangeAndSave(Integer containerId, IEadEntry node, String user) {
        recordChange(node, user);
        repository.saveNode(containerId, node);
    }

    /**
     * Store the process the node is linked to.
     *
     * @param node the node with the process link
     */
    public void saveProcessLink(IEadEntry node) {
        repository.updateProcessLink(node);
    }

    private void recordChange(IEadEntry node, String user) {
        // set maintenancestatus
        for (IMetadataField field : node.getIdentityStatementAreaList()) {
            if ("maintenancestatus".equals(field.getName())) {
                IFieldValue value = field.getValues().get(0);
                if (StringUtils.isBlank(value.getValue())) {
                    value.setValue("revised");
                }
            }
        }
        for (IMetadataField field : node.getIdentityStatementAreaList()) {
            // maintenancehistory
            if ("maintenancehistory".equals(field.getName())) {
                GroupValue newHistoryEvent = new GroupValue();
                newHistoryEvent.setGroupName(field.getName());

                List<IValue> val = new ArrayList<>();
                val.add(new ExtendendValue("eventtype", "revised", null, null));
                newHistoryEvent.getSubfields().put("eventtype", val);

                String date = EVENT_TIME_FORMAT.format(LocalDateTime.now(clock));
                val = new ArrayList<>();
                val.add(new ExtendendValue("eventdatetime", date, null, null));
                newHistoryEvent.getSubfields().put("eventdatetime", val);

                val = new ArrayList<>();
                val.add(new ExtendendValue("agent", user, null, null));
                newHistoryEvent.getSubfields().put("agent", val);
                List<IValue> grps = new ArrayList<>();
                grps.add(newHistoryEvent);
                NodeInitializer.addGroupData(field, grps);
                break;
            }
        }

        // add current user to editor list
        for (IMetadataField field : node.getDescriptionControlAreaList()) {
            if ("editorName".equals(field.getName())) {
                boolean match = false;
                for (IFieldValue value : field.getValues()) {
                    if (user.equals(value.getValue())) {
                        match = true;
                    }
                }
                if (!match) {
                    IFieldValue val = new FieldValue(field);
                    val.setValue(user);
                    field.addFieldValue(val);
                }
            }
        }
    }
}
