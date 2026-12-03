package de.intranda.goobi.plugins.structure;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.apache.commons.lang3.StringUtils;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IMetadataField;
import org.goobi.interfaces.INodeType;
import org.goobi.interfaces.IParameter;
import org.goobi.interfaces.IValue;
import org.goobi.model.CorporateValue;
import org.goobi.model.ExtendendValue;
import org.goobi.model.PersonValue;

import de.intranda.goobi.plugins.model.ArchiveManagementConfiguration;
import de.intranda.goobi.plugins.model.EadEntry;
import de.intranda.goobi.plugins.persistence.NodeInitializer;

/**
 * Creates new nodes below a parent node and fills their configured fields. The new nodes are attached to their parent but neither stored nor
 * selected, the caller decides about both.
 */
public class NodeFactory {

    private final Supplier<ArchiveManagementConfiguration> configuration;

    /**
     * @param configuration the configuration to use, asked for every time as the configuration can be read again
     */
    public NodeFactory(Supplier<ArchiveManagementConfiguration> configuration) {
        this.configuration = configuration;
    }

    private ArchiveManagementConfiguration config() {
        return configuration.get();
    }

    private static EadEntry newEntry(IEadEntry parentNode) {
        EadEntry entry = new EadEntry(parentNode.isHasChildren() ? parentNode.getSubEntryList().size() : 0, parentNode.getHierarchy() + 1);
        entry.setId("id_" + UUID.randomUUID());
        return entry;
    }

    /**
     * Create a new node as last child of the given parent node. The node gets the node type of its parent and the configured default title.
     *
     * @return the new node, null if there is no parent
     */
    public IEadEntry createChild(IEadEntry parentNode) {
        if (parentNode == null) {
            return null;
        }
        EadEntry entry = newEntry(parentNode);
        // initial metadata values
        List<IValue> titleData = new ArrayList<>();
        if (StringUtils.isNotBlank(config().getNodeDefaultTitle())) {
            titleData.add(new ExtendendValue(null, config().getNodeDefaultTitle(), null, null));
            entry.setLabel(config().getNodeDefaultTitle());
        }
        for (IMetadataField emf : config().getConfiguredFields()) {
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

    /**
     * Create several new nodes as last children of the given parent node. The fields are filled according to the parameters: a generated id, a text
     * or a counter that is increased from node to node.
     *
     * @param parentNode the parent of the new nodes
     * @param nodeType the node type of the new nodes
     * @param count number of nodes to create
     * @param parameters how to fill the fields, by field name
     * @return the new nodes in their order
     */
    public List<IEadEntry> createChildren(IEadEntry parentNode, INodeType nodeType, int count, List<IParameter> parameters) {
        List<IEadEntry> createdNodes = new ArrayList<>();
        for (int counter = 0; counter < count; counter++) {
            IEadEntry entry = newEntry(parentNode);
            entry.setNodeType(nodeType);
            parentNode.addSubEntry(entry);
            createdNodes.add(entry);

            // initialize all metadata fields
            for (IMetadataField emf : config().getConfiguredFields()) {
                if (emf.isGroup()) {
                    NodeInitializer.loadGroupMetadata(entry, emf, null);
                } else {
                    IParameter configuredField = null;
                    for (IParameter param : parameters) {
                        if (emf.getName().equals(param.getFieldName())) {
                            configuredField = param;
                        }
                    }
                    List<IValue> metadataValues = new ArrayList<>();
                    if (configuredField != null) {
                        metadataValues.add(createValue(emf, configuredField, counter));
                    }

                    IMetadataField toAdd = NodeInitializer.addFieldToEntry(entry, emf, metadataValues);
                    NodeInitializer.addFieldToNode(entry, toAdd);
                }
            }
        }
        return createdNodes;
    }

    private static IValue createValue(IMetadataField emf, IParameter configuredField, int counter) {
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

        if ("person".equalsIgnoreCase(emf.getFieldType())) {
            return new PersonValue(emf.getName(), value, "", null, null);
        } else if ("corporate".equalsIgnoreCase(emf.getFieldType())) {
            return new CorporateValue(emf.getName(), value, "", "", null, null);
        }
        return new ExtendendValue(emf.getName(), value, null, null);
    }
}
