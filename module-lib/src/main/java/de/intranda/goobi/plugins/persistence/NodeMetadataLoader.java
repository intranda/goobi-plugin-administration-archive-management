package de.intranda.goobi.plugins.persistence;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.IMetadataField;
import org.goobi.interfaces.IValue;

import de.intranda.goobi.plugins.model.ArchiveManagementConfiguration;

/**
 * Initializes the metadata of nodes. A tree is loaded without the metadata of its nodes, as it is only needed for the nodes that are shown or used.
 */
public class NodeMetadataLoader {

    private final ArchiveRepository repository;

    private final Supplier<ArchiveManagementConfiguration> configuration;

    /**
     * @param repository where the stored metadata of the nodes is read from
     * @param configuration the configuration to use, asked for every time as the configuration can be read again
     */
    public NodeMetadataLoader(ArchiveRepository repository, Supplier<ArchiveManagementConfiguration> configuration) {
        this.repository = repository;
        this.configuration = configuration;
    }

    private ArchiveManagementConfiguration config() {
        return configuration.get();
    }

    /**
     * Replace the metadata of a node with the stored one. The state of the validation of a field is kept. Nodes that were never saved are left as
     * they are.
     */
    public void load(IEadEntry entry) {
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

            for (IMetadataField emf : config().getConfiguredFields()) {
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

    /**
     * Initialize the metadata of all ancestors of the given node, as fields configured with {@code inheritValueFromParent} take their value from the
     * closest ancestor holding a value. Nodes are created without their metadata, only the root node and the selected node are initialized when an
     * archive is opened.
     */
    public void loadAncestors(IEadEntry entry) {
        IEadEntry ancestor = entry.getParentNode();
        while (ancestor != null) {
            if (!ancestor.isMetadataLoaded()) {
                load(ancestor);
            }
            ancestor = ancestor.getParentNode();
        }
    }

    /**
     * Load the metadata of all child nodes stored as sub elements in the process of the given node.
     */
    public void loadImportedChildren(IEadEntry entry) {
        for (IEadEntry child : entry.getChildrenForProcessCreation()) {
            if (child.isPartOfParentProcess()) {
                load(child);
            }
        }
    }


    /**
     * Initialize the metadata of a node and of all of its descendants from the data they carry, without asking the repository.
     */
    public void loadFromNodeData(IEadEntry root) {
        List<IEadEntry> allNodes = root.getAllNodes();

        for (IEadEntry entry : allNodes) {
            Map<String, List<IValue>> metadata = NodeDataParser.parse(entry.getData());
            entry.getIdentityStatementAreaList().clear();
            entry.getContextAreaList().clear();
            entry.getContentAndStructureAreaAreaList().clear();
            entry.getAccessAndUseAreaList().clear();
            entry.getAlliedMaterialsAreaList().clear();
            entry.getNotesAreaList().clear();
            entry.getDescriptionControlAreaList().clear();
            for (IMetadataField emf : config().getConfiguredFields()) {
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

    private static Map<String, IMetadataField> collectFieldsByName(IEadEntry entry) {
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
}
