package de.intranda.goobi.plugins.structure;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.goobi.interfaces.IEadEntry;

import de.intranda.goobi.plugins.persistence.ArchiveRepository;

/**
 * Executes the operations that change the structure of a tree (add, delete, move, duplicate) and stores the result. The operations keep the order
 * numbers, hierarchy and parents of the in-memory nodes consistent and write only those nodes whose stored position actually changed.
 *
 * Checks that depend on the user, like locks and rights, are not part of this class, the caller has to do them before.
 */
public class StructureService implements Serializable {

    private static final long serialVersionUID = 1L;

    private final ArchiveRepository repository;

    public StructureService(ArchiveRepository repository) {
        this.repository = repository;
    }

    /**
     * Store a node that was created and attached to its parent in memory but not saved yet.
     *
     * @param containerId id of the archive the node belongs to
     * @param node the new node
     */
    public void addNode(Integer containerId, IEadEntry node) {
        repository.saveNode(containerId, node);
    }

    /**
     * Store new nodes with their children that were attached to their parents in memory, in a single batch.
     *
     * @param nodes the new nodes, each one is saved together with all of its children
     * @param containerId id of the archive the node belongs to
     */
    public void addNodes(Integer containerId, List<IEadEntry> nodes) {
        List<IEadEntry> toSave = new ArrayList<>();
        for (IEadEntry node : nodes) {
            toSave.addAll(node.getAllNodes());
        }
        for (IEadEntry node : toSave) {
            node.calculateFingerprint();
        }
        if (!toSave.isEmpty()) {
            repository.saveNodes(containerId, toSave);
        }
    }

    /**
     * Remove a node with all of its children. The root node cannot be deleted.
     *
     * @param containerId id of the archive the node belongs to
     * @param node the node to delete
     * @return the parent of the deleted node, null if nothing was deleted
     */
    public IEadEntry deleteNode(Integer containerId, IEadEntry node) {
        IEadEntry parent = node == null ? null : node.getParentNode();
        if (parent == null) {
            return null;
        }
        Snapshot before = Snapshot.of(parent.getAllNodes());

        parent.removeSubEntry(node);
        List<IEadEntry> deleted = node.getAllNodes();
        repository.deleteNodes(deleted);

        Set<IEadEntry> deletedSet = Collections.newSetFromMap(new IdentityHashMap<>());
        deletedSet.addAll(deleted);
        persistChanges(containerId, before, deletedSet);
        return parent;
    }

    /**
     * Move a node as last child below the destination.
     *
     * @param containerId id of the archive the node belongs to
     * @param node the node to move
     * @param destination the new parent
     * @return true if the node was moved
     */
    public boolean moveNode(Integer containerId, IEadEntry node, IEadEntry destination) {
        if (node == null || destination == null || node.getParentNode() == null) {
            return false;
        }
        IEadEntry oldParent = node.getParentNode();
        Snapshot before = Snapshot.of(union(oldParent.getAllNodes(), destination.getAllNodes()));

        attach(node, destination);

        persistChanges(containerId, before, Collections.emptySet());
        return true;
    }

    /**
     * Move a node one position up among its siblings.
     *
     * @param containerId id of the archive the node belongs to
     * @param node the node to move
     * @return true if the node was moved
     */
    public boolean moveUp(Integer containerId, IEadEntry node) {
        return swapWithSibling(containerId, node, -1);
    }

    /**
     * Move a node one position down among its siblings.
     *
     * @param containerId id of the archive the node belongs to
     * @param node the node to move
     * @return true if the node was moved
     */
    public boolean moveDown(Integer containerId, IEadEntry node) {
        return swapWithSibling(containerId, node, 1);
    }

    /**
     * Make a node the last child of its previous sibling.
     *
     * @param containerId id of the archive the node belongs to
     * @param node the node to move
     * @return true if the node was moved
     */
    public boolean moveHierarchyDown(Integer containerId, IEadEntry node) {
        if (node == null || node.getParentNode() == null || node.getOrderNumber().intValue() == 0) {
            return false;
        }
        IEadEntry previous = node.getParentNode().getSubEntryList().get(node.getOrderNumber().intValue() - 1);
        previous.setDisplayChildren(true);
        return moveNode(containerId, node, previous);
    }

    /**
     * Make a node a sibling of its parent, placed directly after it. Nodes directly below the root cannot be moved up.
     *
     * @param containerId id of the archive the node belongs to
     * @param node the node to move
     * @return true if the node was moved
     */
    public boolean moveHierarchyUp(Integer containerId, IEadEntry node) {
        if (node == null || node.getParentNode() == null || node.getParentNode().getParentNode() == null) {
            return false;
        }
        IEadEntry oldParent = node.getParentNode();
        IEadEntry newParent = oldParent.getParentNode();
        Snapshot before = Snapshot.of(newParent.getAllNodes());

        attach(node, newParent);
        // move node to one position after the old parent
        int target = oldParent.getOrderNumber().intValue() + 1;
        if (node.getOrderNumber().intValue() != target) {
            Collections.swap(newParent.getSubEntryList(), node.getOrderNumber(), target);
            newParent.reOrderElements();
            newParent.updateHierarchy();
        }

        persistChanges(containerId, before, Collections.emptySet());
        return true;
    }

    /**
     * Insert a copy of a node, with its children, as last sibling of the node and store it. The order numbers of the siblings are made gapless, so
     * siblings whose stored position changed because of that are written too.
     *
     * @param copy the already created copy, not attached to a parent yet
     * @param containerId id of the archive the node belongs to
     * @param original the copied node
     */
    public void addCopyAsLastSibling(Integer containerId, IEadEntry original, IEadEntry copy) {
        IEadEntry parent = original.getParentNode();
        Snapshot before = Snapshot.of(parent.getAllNodes());

        parent.addSubEntry(copy);
        parent.reOrderElements();

        addNodes(containerId, Collections.singletonList(copy));
        persistChanges(containerId, before, Collections.emptySet());
    }

    private boolean swapWithSibling(Integer containerId, IEadEntry node, int direction) {
        if (node == null || node.getParentNode() == null) {
            return false;
        }
        IEadEntry parent = node.getParentNode();
        int size = parent.getSubEntryList().size();
        int index = node.getOrderNumber().intValue();
        int otherIndex = index + direction;
        if (size == 1 || otherIndex < 0 || otherIndex >= size) {
            return false;
        }
        Snapshot before = Snapshot.of(parent.getAllNodes());

        IEadEntry other = parent.getSubEntryList().get(otherIndex);
        int otherOrder = other.getOrderNumber();
        other.setOrderNumber(node.getOrderNumber());
        node.setOrderNumber(otherOrder);
        parent.sortElements();
        parent.updateHierarchy();

        persistChanges(containerId, before, Collections.emptySet());
        return true;
    }

    private void attach(IEadEntry node, IEadEntry destination) {
        IEadEntry oldParent = node.getParentNode();
        oldParent.removeSubEntry(node);
        oldParent.updateHierarchy();
        destination.addSubEntry(node);
        destination.reOrderElements();
        node.updateHierarchy();
    }

    private void persistChanges(Integer containerId, Snapshot before, Set<IEadEntry> ignore) {
        List<IEadEntry> changed = before.changedNodes(ignore);
        if (!changed.isEmpty()) {
            repository.updateStructure(containerId, changed);
        }
    }

    private static List<IEadEntry> union(List<IEadEntry> first, List<IEadEntry> second) {
        Set<IEadEntry> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<IEadEntry> result = new ArrayList<>();
        for (List<IEadEntry> list : List.of(first, second)) {
            for (IEadEntry entry : list) {
                if (seen.add(entry)) {
                    result.add(entry);
                }
            }
        }
        return result;
    }

    /**
     * The stored position of nodes at one point in time: parent, hierarchy, order number and sequence, exactly the values that are written when the
     * structure is saved. Comparing it with the current state tells which nodes have to be written.
     */
    private static final class Snapshot {

        private final Map<IEadEntry, String> positions = new IdentityHashMap<>();
        private final List<IEadEntry> order;

        private Snapshot(List<IEadEntry> nodes) {
            this.order = new ArrayList<>(nodes);
            for (IEadEntry node : nodes) {
                positions.put(node, position(node));
            }
        }

        static Snapshot of(List<IEadEntry> nodes) {
            return new Snapshot(nodes);
        }

        List<IEadEntry> changedNodes(Set<IEadEntry> ignore) {
            List<IEadEntry> changed = new ArrayList<>();
            for (IEadEntry node : order) {
                if (!ignore.contains(node) && !positions.get(node).equals(position(node))) {
                    changed.add(node);
                }
            }
            return changed;
        }

        private static String position(IEadEntry node) {
            IEadEntry parent = node.getParentNode();
            return (parent == null ? "" : String.valueOf(parent.getDatabaseId())) + "|" + node.getHierarchy() + "|" + node.getOrderNumber() + "|"
                    + node.getSequence();
        }
    }
}
