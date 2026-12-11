package de.intranda.goobi.plugins.persistence;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.INodeType;
import org.goobi.interfaces.IRecordGroup;
import org.goobi.interfaces.IValue;

import de.intranda.goobi.plugins.model.RecordGroup;

/**
 * Access to the stored archive data. The plugin, the jobs and the node initialization only use this interface, so that the way the data is stored can
 * be replaced without touching them.
 *
 * A container is a record group (an archive), a node is one entry within it.
 *
 * If the storage cannot be read or written, the methods throw an {@link ArchiveStorageException}. The only exception is {@link #initialize()}, which
 * is called whenever the plugin is created and must not keep the plugin from loading.
 */
public interface ArchiveRepository extends Serializable {

    /**
     * Prepare the storage, e.g. create missing tables. Can be called repeatedly. Problems are logged, not thrown.
     */
    void initialize();

    // containers

    /**
     * @return all containers ordered by title, empty if none exists
     */
    List<IRecordGroup> findAllContainers();

    /**
     * @param title title of the container
     * @return the container with the given title or null if there is none
     */
    RecordGroup findContainerByTitle(String title);

    /**
     * Save the container. A new container gets its id assigned.
     *
     * @param container the container to save
     */
    void saveContainer(RecordGroup container);

    /**
     * Delete the container with the given title together with all of its nodes.
     *
     * @param title title of the container
     */
    void deleteContainer(String title);

    // nodes

    /**
     * Load all nodes of a container as a tree, without their metadata.
     *
     * @param containerId id of the container
     * @param nodeTypes the configured node types, used to resolve the type of each node by name
     * @return the root node or null if the container is empty
     */
    IEadEntry loadTree(int containerId, List<INodeType> nodeTypes);

    /**
     * Load the metadata of a single node.
     *
     * @param nodeId database id of the node
     * @return the values by metadata name, empty if the node does not exist or has none
     */
    Map<String, List<IValue>> loadMetadata(int nodeId);

    /**
     * Save a node with its metadata. A node without database id gets one assigned.
     *
     * @param containerId id of the archive the node belongs to
     * @param node the node to save
     */
    void saveNode(Integer containerId, IEadEntry node);

    /**
     * Save several nodes with their metadata. Nodes without database id get one assigned.
     *
     * @param containerId id of the archive the node belongs to
     * @param nodes the nodes to save
     */
    void saveNodes(Integer containerId, List<IEadEntry> nodes);

    /**
     * Save only the position of the nodes (parent, hierarchy, order, sequence), not their metadata.
     *
     * @param containerId id of the archive the node belongs to
     * @param nodes the nodes to update
     */
    void updateStructure(Integer containerId, List<IEadEntry> nodes);

    /**
     * Save the process a node is linked to.
     *
     * @param node the node with the process link
     */
    void updateProcessLink(IEadEntry node);

    /**
     * Delete the given nodes. Nodes that were never saved are ignored.
     *
     * @param nodes the nodes to delete
     */
    void deleteNodes(List<IEadEntry> nodes);

    /**
     * Delete all nodes of a container but keep the container.
     *
     * @param containerId id of the container
     */
    void deleteAllNodes(Integer containerId);

    // search

    /**
     * Search the nodes of a container, either in the given metadata field or, if none is given, in all data of the nodes.
     *
     * @param containerId id of the container
     * @param field name of the field to search in, all data is searched if blank
     * @param value the value to search for
     * @param restrictTo database ids of the nodes the hits are limited to, no limit if null or empty
     * @return database ids of the matching nodes
     */
    List<Integer> search(int containerId, String field, String value, List<Integer> restrictTo);

    /**
     * Read one metadata value of a node, addressed by the id stored with the node.
     *
     * @param field name of the metadata field
     * @param containerId id of the archive the node belongs to
     * @param nodeUuid id stored with the node
     * @return the value or null if not found
     */
    String findMetadataValue(String field, Integer containerId, String nodeUuid);

    /**
     * Find a node by the exact value of one of its metadata fields, e.g. by the identifier it carries in an external system.
     *
     * @param field name of the metadata field
     * @param value the value, has to match completely (case sensitive)
     * @param containerId id of the container to search in, all containers if null
     * @return database id of the first matching node or null if there is none. The id type is subject to change with the stable record ids, use it
     *         only to pass it back to this repository.
     */
    Integer findNodeByField(String field, String value, Integer containerId);
}
