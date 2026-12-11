package de.intranda.goobi.plugins.persistence;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

import org.apache.commons.lang3.StringUtils;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.INodeType;
import org.goobi.interfaces.IRecordGroup;
import org.goobi.interfaces.IValue;
import org.goobi.model.ExtendendValue;

import de.intranda.goobi.plugins.model.EadEntry;
import de.intranda.goobi.plugins.model.RecordGroup;

/**
 * {@link ArchiveRepository} that keeps everything in memory. It stores copies of the persisted fields of a node, not the node objects, and builds new
 * objects when a tree is loaded, so it behaves like a real storage: what is not saved is not found after loading.
 *
 * Meant for tests and as the reference for what an implementation has to do. Searching is a plain, case-insensitive substring match, it is not
 * identical to the database search for every input.
 */
public class InMemoryArchiveRepository implements ArchiveRepository {

    private static final long serialVersionUID = 1L;

    /** the fields of a node that are written to the storage */
    private static final class Row implements java.io.Serializable {

        private static final long serialVersionUID = 1L;

        int id;
        int containerId;
        String uuid;
        int hierarchy;
        int orderNumber;
        String nodeType;
        String sequence;
        String processTitle;
        Integer parentId;
        String label;
        String data;
    }

    private final Map<Integer, RecordGroup> containers = new LinkedHashMap<>();
    private final Map<Integer, Row> rows = new TreeMap<>();
    private int nextContainerId = 1;

    @Override
    public void initialize() {
        // nothing to prepare
    }

    @Override
    public synchronized List<IRecordGroup> findAllContainers() {
        List<IRecordGroup> result = new ArrayList<>();
        containers.values()
                .stream()
                .sorted(Comparator.comparing(RecordGroup::getTitle))
                .forEach(c -> result.add(new RecordGroup(c.getId(), c.getTitle())));
        return result;
    }

    @Override
    public synchronized RecordGroup findContainerByTitle(String title) {
        return containers.values()
                .stream()
                .filter(c -> Objects.equals(c.getTitle(), title))
                .findFirst()
                .map(c -> new RecordGroup(c.getId(), c.getTitle()))
                .orElse(null);
    }

    @Override
    public synchronized void saveContainer(RecordGroup container) {
        if (container.getId() == null) {
            container.setId(nextContainerId++);
        }
        containers.put(container.getId(), new RecordGroup(container.getId(), container.getTitle()));
        nextContainerId = Math.max(nextContainerId, container.getId() + 1);
    }

    @Override
    public synchronized void deleteContainer(String title) {
        RecordGroup container = findContainerByTitle(title);
        if (container != null) {
            deleteAllNodes(container.getId());
            containers.remove(container.getId());
        }
    }

    @Override
    public synchronized IEadEntry loadTree(int containerId, List<INodeType> nodeTypes) {
        List<Row> containerRows = new ArrayList<>();
        for (Row row : rows.values()) {
            if (row.containerId == containerId) {
                containerRows.add(row);
            }
        }
        containerRows.sort(Comparator.comparingInt((Row r) -> r.hierarchy).thenComparingInt(r -> r.orderNumber));

        Map<Integer, IEadEntry> entries = new HashMap<>();
        IEadEntry root = null;
        for (Row row : containerRows) {
            IEadEntry entry = new EadEntry(row.orderNumber, row.hierarchy);
            entry.setDatabaseId(row.id);
            entry.setId(row.uuid);
            for (INodeType type : nodeTypes) {
                if (type.getNodeName().equals(row.nodeType)) {
                    entry.setNodeType(type);
                }
            }
            entry.setSequence(row.sequence);
            entry.setGoobiProcessTitle(row.processTitle);
            entry.setLabel(row.label);
            entry.setData(row.data);
            entries.put(row.id, entry);

            if (row.parentId == null) {
                root = entry;
            } else if (entries.containsKey(row.parentId)) {
                IEadEntry parent = entries.get(row.parentId);
                entry.setParentNode(parent);
                parent.getSubEntryList().add(entry);
            }
        }
        return root;
    }

    @Override
    public synchronized Map<String, List<IValue>> loadMetadata(int nodeId) {
        Row row = rows.get(nodeId);
        return row == null ? new HashMap<>() : NodeDataParser.parse(row.data);
    }

    @Override
    public synchronized void saveNode(Integer containerId, IEadEntry node) {
        saveNodes(containerId, List.of(node));
    }

    @Override
    public synchronized void saveNodes(Integer containerId, List<IEadEntry> nodes) {
        // assign ids to all new nodes first, as a node can be saved together with its new parent
        int nextId = rows.isEmpty() ? 1 : ((TreeMap<Integer, Row>) rows).lastKey() + 1;
        for (IEadEntry node : nodes) {
            if (node.getDatabaseId() == null) {
                node.setDatabaseId(nextId++);
            }
        }
        for (IEadEntry node : nodes) {
            Row row = rows.computeIfAbsent(node.getDatabaseId(), id -> new Row());
            row.id = node.getDatabaseId();
            row.containerId = containerId;
            row.uuid = node.getId();
            row.hierarchy = node.getHierarchy();
            row.orderNumber = node.getOrderNumber();
            row.nodeType = node.getNodeType() == null ? "" : node.getNodeType().getNodeName();
            row.sequence = node.getSequence();
            row.processTitle = node.getGoobiProcessTitle();
            row.parentId = node.getParentNode() == null ? null : node.getParentNode().getDatabaseId();
            row.label = node.getLabel();
            row.data = node.getDataAsXml();
        }
    }

    @Override
    public synchronized void updateStructure(Integer containerId, List<IEadEntry> nodes) {
        for (IEadEntry node : nodes) {
            Row row = rows.computeIfAbsent(node.getDatabaseId(), id -> new Row());
            row.id = node.getDatabaseId();
            row.containerId = row.containerId == 0 ? containerId : row.containerId;
            row.hierarchy = node.getHierarchy();
            row.orderNumber = node.getOrderNumber();
            row.sequence = node.getSequence();
            row.parentId = node.getParentNode() == null ? null : node.getParentNode().getDatabaseId();
        }
    }

    @Override
    public synchronized void updateProcessLink(IEadEntry node) {
        Row row = rows.get(node.getDatabaseId());
        if (row != null) {
            row.processTitle = node.getGoobiProcessTitle();
        }
    }

    @Override
    public synchronized void deleteNodes(List<IEadEntry> nodes) {
        for (IEadEntry node : nodes) {
            if (node.getDatabaseId() != null) {
                rows.remove(node.getDatabaseId());
            }
        }
    }

    @Override
    public synchronized void deleteAllNodes(Integer containerId) {
        rows.values().removeIf(row -> row.containerId == containerId);
    }

    @Override
    public synchronized List<Integer> search(int containerId, String field, String value, List<Integer> restrictTo) {
        boolean restricted = restrictTo != null && !restrictTo.isEmpty();
        if (StringUtils.isBlank(value) && !restricted) {
            return new ArrayList<>();
        }
        String needle = StringUtils.defaultString(value).toLowerCase(Locale.ROOT);
        List<Integer> hits = new ArrayList<>();
        for (Row row : rows.values()) {
            if (row.containerId != containerId || restricted && !restrictTo.contains(row.id)) {
                continue;
            }
            if (matches(row, field, needle)) {
                hits.add(row.id);
            }
        }
        return hits;
    }

    private boolean matches(Row row, String field, String needle) {
        if (StringUtils.isBlank(field)) {
            return StringUtils.defaultString(row.data).toLowerCase(Locale.ROOT).contains(needle);
        }
        for (String text : valuesOf(row, field)) {
            if (text.toLowerCase(Locale.ROOT).contains(needle)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public synchronized String findMetadataValue(String field, Integer containerId, String nodeUuid) {
        for (Row row : rows.values()) {
            if (row.containerId == containerId && Objects.equals(row.uuid, nodeUuid)) {
                return String.join(" ", valuesOf(row, field));
            }
        }
        return null;
    }

    @Override
    public synchronized Integer findNodeByField(String field, String value, Integer containerId) {
        for (Row row : rows.values()) {
            if (containerId != null && row.containerId != containerId) {
                continue;
            }
            if (Objects.equals(String.join(" ", valuesOf(row, field)), value)) {
                return row.id;
            }
        }
        return null;
    }

    private static List<String> valuesOf(Row row, String field) {
        List<String> texts = new ArrayList<>();
        List<IValue> values = NodeDataParser.parse(row.data).get(field);
        if (values != null) {
            for (IValue value : values) {
                if (value instanceof ExtendendValue extended && extended.getValue() != null) {
                    texts.add(extended.getValue());
                }
            }
        }
        return texts;
    }
}
