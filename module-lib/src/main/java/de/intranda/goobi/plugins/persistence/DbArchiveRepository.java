package de.intranda.goobi.plugins.persistence;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.apache.commons.dbutils.QueryRunner;
import org.apache.commons.dbutils.ResultSetHandler;
import org.apache.commons.dbutils.handlers.BeanHandler;
import org.apache.commons.dbutils.handlers.BeanListHandler;
import org.apache.commons.lang3.StringUtils;
import org.goobi.interfaces.IEadEntry;
import org.goobi.interfaces.INodeType;
import org.goobi.interfaces.IRecordGroup;
import org.goobi.interfaces.IValue;

import de.intranda.goobi.plugins.model.EadEntry;
import de.intranda.goobi.plugins.model.RecordGroup;
import de.sub.goobi.persistence.managers.DatabaseVersion;
import de.sub.goobi.persistence.managers.MySQLHelper;
import lombok.extern.log4j.Log4j2;

/**
 * {@link ArchiveRepository} that keeps the nodes in the tables {@code archive_record_group} and {@code archive_record_node}. Holds no state, so one
 * instance can be shared.
 */
@Log4j2
public class DbArchiveRepository implements ArchiveRepository {

    private static final long serialVersionUID = 2861873896714636026L;

    /**
     * Guards the assignment of new node ids, which is read as max(id)+1. It is static, so it is shared by all instances: a plugin restored from a
     * persisted session holds its own instance, but writes to the same table.
     */
    static final Object ID_ASSIGNMENT_LOCK = new Object();

    /**
     * number of nodes that are written with a single insert statement
     */
    private static final int SAVE_BATCH_SIZE = 50;

    @Override
    public void initialize() {
        StringBuilder sql = new StringBuilder();
        sql.append("CREATE TABLE IF NOT EXISTS archive_record_group ( ");
        sql.append("id INT(11)  unsigned NOT NULL AUTO_INCREMENT, ");
        sql.append("title VARCHAR(255),  ");
        sql.append("PRIMARY KEY (id)  ");
        sql.append(") ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4; ");
        try {
            DatabaseVersion.runSql(sql.toString());
        } catch (SQLException e) {
            log.error(e);
        }
        sql = new StringBuilder();
        sql.append("CREATE TABLE IF NOT EXISTS archive_record_node ( ");
        sql.append("id int(11) PRIMARY KEY, ");
        sql.append("uuid varchar(255), ");
        sql.append("archive_record_group_id INT(11), ");
        sql.append("hierarchy int(11), ");
        sql.append("order_number int(11), ");
        sql.append("node_type varchar(255), ");
        sql.append("sequence varchar(255), ");
        sql.append("processtitle varchar(255), ");
        sql.append("parent_id int(11), ");
        sql.append("label text, ");
        sql.append("data text, ");
        sql.append("KEY label (label(768)), ");
        sql.append("KEY archive_record_group_id (archive_record_group_id), ");
        sql.append("KEY sequence (sequence), ");
        sql.append("KEY parent_id (parent_id) ");
        sql.append(") ENGINE = InnoDB DEFAULT CHARACTER SET = utf8mb4; ");

        try {
            DatabaseVersion.runSql(sql.toString());
        } catch (SQLException e) {
            log.error(e);
        }
    }

    @Override
    public void saveContainer(RecordGroup grp) {
        try (Connection connection = MySQLHelper.getInstance().getConnection()) {
            QueryRunner run = new QueryRunner();
            // insert as new
            String sql = "INSERT INTO archive_record_group (id, title) VALUES (?, ?) ON DUPLICATE KEY UPDATE title = VALUES(title)";
            Integer id = run.insert(connection, sql, MySQLHelper.resultSetToIntegerHandler, grp.getId(), grp.getTitle());
            if (id != null) {
                grp.setId(id);
            }

        } catch (SQLException e) {
            throw new ArchiveStorageException("Failed to save container", e);
        }
    }

    @Override
    public List<IRecordGroup> findAllContainers() {
        try (Connection connection = MySQLHelper.getInstance().getConnection()) {
            QueryRunner run = new QueryRunner();
            return run.query(connection, "SELECT * FROM archive_record_group ORDER BY title", new BeanListHandler<>(RecordGroup.class));
        } catch (SQLException e) {
            throw new ArchiveStorageException("Failed to find all containers", e);
        }
    }

    @Override
    public RecordGroup findContainerByTitle(String title) {
        try (Connection connection = MySQLHelper.getInstance().getConnection()) {
            QueryRunner run = new QueryRunner();
            return run.query(connection, "SELECT * FROM archive_record_group WHERE title = ?", new BeanHandler<>(RecordGroup.class), title);
        } catch (SQLException e) {
            throw new ArchiveStorageException("Failed to find container by title", e);
        }
    }

    @Override
    public void saveNode(Integer archiveId, IEadEntry node) {
        List<IEadEntry> list = new ArrayList<>();
        list.add(node);
        saveNodes(archiveId, list);
    }

    @Override
    public void updateProcessLink(IEadEntry node) {
        String sql = "update archive_record_node set processtitle = ? where id = ?";
        try (Connection connection = MySQLHelper.getInstance().getConnection()) {
            QueryRunner run = new QueryRunner();
            run.update(connection, sql, node.getGoobiProcessTitle(), node.getDatabaseId());
        } catch (SQLException e) {
            throw new ArchiveStorageException("Failed to update process link", e);
        }
    }

    @Override
    public void saveNodes(Integer archiveId, List<IEadEntry> nodes) {
        synchronized (ID_ASSIGNMENT_LOCK) {
            writeNodes(archiveId, nodes);
        }
    }

    private void writeNodes(Integer archiveId, List<IEadEntry> nodes) {
        String insertSql =
                "INSERT INTO archive_record_node (id, uuid, archive_record_group_id, hierarchy, order_number, node_type, sequence, processtitle, "
                        + "parent_id,label, data) VALUES ";

        // get next free id
        String nextIdSql = "SELECT max(id) +1 from archive_record_node";
        try (Connection connection = MySQLHelper.getInstance().getConnection()) {
            QueryRunner run = new QueryRunner();
            int nextAutoIncrementDbID = run.query(connection, nextIdSql, MySQLHelper.resultSetToIntegerHandler);
            // assign new ids to all entries without id
            for (IEadEntry node : nodes) {
                if (node.getDatabaseId() == null) {
                    node.setDatabaseId(nextAutoIncrementDbID++);
                }
            }
        } catch (SQLException e) {
            throw new ArchiveStorageException("Failed to assign ids to new nodes", e);
        }

        log.debug("Save {} records", nodes.size());

        for (int from = 0; from < nodes.size(); from += SAVE_BATCH_SIZE) {
            List<IEadEntry> batch = nodes.subList(from, Math.min(from + SAVE_BATCH_SIZE, nodes.size()));
            List<Object> parameters = new ArrayList<>();
            String values = createNodeValues(archiveId, batch, parameters);

            String sql = insertSql + values
                    + "ON DUPLICATE KEY UPDATE  uuid = VALUES(uuid), hierarchy = VALUES(hierarchy), order_number = VALUES(order_number), "
                    + "node_type =  VALUES(node_type), sequence = VALUES(sequence), processtitle = VALUES(processtitle), "
                    + "processtitle = VALUES(processtitle), parent_id = VALUES(parent_id), label = VALUES(label), data = VALUES(data)";

            try (Connection connection = MySQLHelper.getInstance().getConnection()) {
                QueryRunner run = new QueryRunner();
                run.update(connection, sql, parameters.toArray());
            } catch (SQLException e) {
                throw new ArchiveStorageException("Failed to write nodes", e);
            }
        }
    }

    /**
     * create the values clause for the given nodes and collect the parameters that belong to it.
     *
     * Label and metadata of every node are passed as parameters, so each node contributes two placeholders and two parameters. They have to be
     * collected for every node, not only for the last one of a batch, otherwise the statement is rejected because of a wrong parameter count.
     */
    static String createNodeValues(Integer archiveId, List<IEadEntry> nodes, List<Object> parameters) {
        StringBuilder values = new StringBuilder();
        for (IEadEntry entry : nodes) {
            if (values.length() > 0) {
                values.append(", ");
            }
            Integer parentId = null;
            if (entry.getParentNode() != null) {
                parentId = entry.getParentNode().getDatabaseId();
            }

            values.append("(");
            values.append(entry.getDatabaseId());
            values.append(", '");
            values.append(entry.getId());
            values.append("', ");
            values.append(archiveId);
            values.append(", ");
            values.append(entry.getHierarchy());
            values.append(", ");
            values.append(entry.getOrderNumber());
            values.append(", '");
            values.append(entry.getNodeType() == null ? "" : entry.getNodeType().getNodeName());
            values.append("', '");
            values.append(entry.getSequence());
            if (entry.getGoobiProcessTitle() == null) {
                values.append("', null, ");
            } else {
                values.append("', '");
                values.append(entry.getGoobiProcessTitle());
                values.append("', ");
            }
            values.append(parentId);
            values.append(", ?, ? )");

            parameters.add(entry.getLabel());
            parameters.add(entry.getDataAsXml());
        }
        return values.toString();
    }

    @Override
    public void updateStructure(Integer archiveId, List<IEadEntry> nodes) {
        String insertSql = "INSERT INTO archive_record_node (id, hierarchy, order_number, sequence, parent_id) VALUES ";

        StringBuilder values = new StringBuilder();
        for (int i = 0; i < nodes.size(); i++) {
            IEadEntry entry = nodes.get(i);
            if (values.length() > 0) {
                values.append(", ");
            }
            Integer parentId = null;
            if (entry.getParentNode() != null) {
                parentId = entry.getParentNode().getDatabaseId();
            }

            values.append("(");
            values.append(entry.getDatabaseId());
            values.append(", ");
            values.append(entry.getHierarchy());
            values.append(", ");
            values.append(entry.getOrderNumber());
            values.append(", '");
            values.append(entry.getSequence());
            values.append("', ");
            values.append(parentId);
            values.append(")");
            // save every 50 records or when we reached the last one
            if (i % 50 == 49 || i + 1 == nodes.size()) {
                StringBuilder sql = new StringBuilder(insertSql);
                sql.append(values.toString());
                sql.append(
                        "ON DUPLICATE KEY UPDATE hierarchy = VALUES(hierarchy), order_number = VALUES(order_number), sequence = VALUES(sequence), "
                                + "parent_id = VALUES(parent_id)");
                try (Connection connection = MySQLHelper.getInstance().getConnection()) {
                    QueryRunner run = new QueryRunner();
                    run.update(connection, sql.toString());
                } catch (SQLException e) {
                    throw new ArchiveStorageException("Failed to update structure", e);
                }
                // reset values
                values = new StringBuilder();
            }
        }

    }

    @Override
    public IEadEntry loadTree(int recordGroupId, List<INodeType> nodeTypes) {

        try (Connection connection = MySQLHelper.getInstance().getConnection()) {
            QueryRunner run = new QueryRunner();
            return run.query(connection,
                    "SELECT * FROM archive_record_node WHERE archive_record_group_id = ? ORDER BY hierarchy, sequence, order_number",
                    nodeHandler(nodeTypes), recordGroupId);
        } catch (SQLException e) {
            throw new ArchiveStorageException("Failed to load the tree", e);
        }
    }

    @Override
    public Map<String, List<IValue>> loadMetadata(int id) {
        try (Connection connection = MySQLHelper.getInstance().getConnection()) {
            QueryRunner run = new QueryRunner();
            return run.query(connection,
                    "SELECT data FROM archive_record_node WHERE id = ?",
                    RESULT_SET_METADATA_HANDLER, id);

        } catch (SQLException e) {
            throw new ArchiveStorageException("Failed to load metadata", e);
        }
    }

    private static final ResultSetHandler<Map<String, List<IValue>>> RESULT_SET_METADATA_HANDLER = new ResultSetHandler<>() {

        @Override
        public Map<String, List<IValue>> handle(ResultSet rs) throws SQLException {
            if (rs.next()) {
                String data = rs.getString("data");
                return NodeDataParser.parse(data);
            }
            return Collections.emptyMap();
        }
    };

    private static ResultSetHandler<IEadEntry> nodeHandler(List<INodeType> nodeTypes) {
        return new ResultSetHandler<>() {

            @Override
            public IEadEntry handle(ResultSet rs) throws SQLException {
                IEadEntry lastElement = null;
                IEadEntry rootElement = null;
                while (rs.next()) {

                    int id = rs.getInt("id");
                    String uuid = rs.getString("uuid");

                    int hierarchy = rs.getInt("hierarchy");
                    int orderNumber = rs.getInt("order_number");
                    String nodeTypeName = rs.getString("node_type");
                    String sequence = rs.getString("sequence");
                    String processtitle = rs.getString("processtitle");
                    Integer parentId = rs.getInt("parent_id");
                    if (rs.wasNull()) {
                        parentId = null;
                    }
                    String label = rs.getString("label");

                    String data = rs.getString("data");

                    IEadEntry currentEntry = new EadEntry(orderNumber, hierarchy);

                    currentEntry.setDatabaseId(id);
                    currentEntry.setId(uuid);
                    for (INodeType nt : nodeTypes) {
                        if (nt.getNodeName().equals(nodeTypeName)) {
                            currentEntry.setNodeType(nt);
                        }
                    }
                    currentEntry.setSequence(sequence);
                    currentEntry.setGoobiProcessTitle(processtitle);
                    currentEntry.setLabel(label);
                    currentEntry.setData(data);

                    if (parentId == null) {
                        rootElement = currentEntry;
                    } else if (parentId == lastElement.getDatabaseId().intValue()) {
                        // new element is a child of the last one
                        currentEntry.setParentNode(lastElement);
                        lastElement.getSubEntryList().add(currentEntry);
                    } else if (parentId == lastElement.getParentNode().getDatabaseId().intValue()) {
                        // new element is a sibling of last one
                        currentEntry.setParentNode(lastElement.getParentNode());
                        lastElement.getParentNode().getSubEntryList().add(currentEntry);
                    } else {
                        // use sequence number to find correct parent element
                        String[] parts = sequence.split("\\.");

                        IEadEntry e = rootElement;

                        for (int i = 1; i < parts.length; i++) {
                            String partNumber = parts[i];
                            int ordnerNum = Integer.parseInt(partNumber);
                            for (IEadEntry sub : e.getSubEntryList()) {
                                if (sub.getOrderNumber().intValue() == ordnerNum) {
                                    e = sub;
                                    break;
                                }
                            }
                        }
                        // add it as sub element, after we found the parent
                        e.getSubEntryList().add(currentEntry);
                        currentEntry.setParentNode(e);
                    }
                    lastElement = currentEntry;
                }
                return rootElement;
            }
        };
    }

    @Override
    public void deleteNodes(List<IEadEntry> nodesToDelete) {
        // create id list
        StringBuilder identifierList = new StringBuilder();
        for (IEadEntry e : nodesToDelete) {
            if (e.getDatabaseId() != null) {
                if (identifierList.length() > 0) {
                    identifierList.append(", ");
                }
                identifierList.append(e.getDatabaseId());
            }
        }
        if (identifierList.length() > 0) {
            String sql = "DELETE FROM archive_record_node WHERE id IN (" + identifierList.toString() + ")";
            try (Connection connection = MySQLHelper.getInstance().getConnection()) {
                QueryRunner run = new QueryRunner();
                run.execute(connection, sql);
            } catch (SQLException e1) {
                throw new ArchiveStorageException("Failed to delete nodes", e1);
            }

        }
    }

    /**
     * Search the nodes of a record group, either in the given metadata field or, if none is given, in all data of the nodes. The hits can be
     * restricted to a given set of nodes to refine a previous search.
     *
     * @param recordGroupId id of the record group
     * @param fieldName name of the field to search in, all data is searched if blank
     * @param searchValue the value to search for, no hits for a blank value
     * @param restrictTo database ids of the nodes the hits are limited to, no limit if null or empty
     * @return database ids of the matching nodes
     */
    @Override
    public List<Integer> search(int recordGroupId, String fieldName, String searchValue, List<Integer> restrictTo) {
        boolean restricted = restrictTo != null && !restrictTo.isEmpty();
        // a blank value finds nothing in an unrestricted search, but does not narrow down an already restricted one
        if (StringUtils.isBlank(searchValue) && !restricted) {
            return Collections.emptyList();
        }
        String escapedSearchValue = MySQLHelper.escapeSql(searchValue);

        StringBuilder sql = new StringBuilder();
        sql.append("select id from archive_record_node WHERE archive_record_group_id = ? AND ");
        if (StringUtils.isBlank(fieldName)) {
            sql.append("data like '%");
        } else {
            sql.append("  ExtractValue(data, '/xml/").append(fieldName).append("') like '%");
        }
        sql.append(escapedSearchValue);
        sql.append("%'");

        if (restricted) {
            sql.append(" AND id in (");
            StringBuilder ids = new StringBuilder();
            for (Integer id : restrictTo) {
                if (ids.length() > 0) {
                    ids.append(",");
                }
                ids.append(id);
            }
            sql.append(ids.toString());
            sql.append(")");
        }
        try (Connection connection = MySQLHelper.getInstance().getConnection()) {
            QueryRunner run = new QueryRunner();
            return run.query(connection, sql.toString(), MySQLHelper.resultSetToIntegerListHandler, recordGroupId);
        } catch (SQLException e) {
            throw new ArchiveStorageException("Failed to search", e);
        }
    }

    @Override
    public void deleteAllNodes(Integer id) {
        String sql = "DELETE FROM archive_record_node WHERE archive_record_group_id = ?";
        try (Connection connection = MySQLHelper.getInstance().getConnection()) {
            QueryRunner run = new QueryRunner();
            run.execute(connection, sql, id);
        } catch (SQLException e1) {
            throw new ArchiveStorageException("Failed to delete all nodes", e1);
        }
    }

    @Override
    public void deleteContainer(String recordGroupName) {

        try (Connection connection = MySQLHelper.getInstance().getConnection()) {
            QueryRunner run = new QueryRunner();
            run.execute(connection,
                    "delete from archive_record_node where archive_record_group_id in (select id from archive_record_group where title = ? )",
                    recordGroupName);
            run.execute(connection, "delete from archive_record_group where title = ?", recordGroupName);
        } catch (SQLException e1) {
            throw new ArchiveStorageException("Failed to delete container", e1);
        }

    }

    @Override
    public String findMetadataValue(String metadataName, Integer recordGroupId, String nodeId) {
        StringBuilder sql = new StringBuilder();

        sql.append("select ExtractValue(data, '/xml/");
        sql.append(metadataName);
        sql.append("') from archive_record_node where archive_record_group_id= ? and uuid = ? ");
        try (Connection connection = MySQLHelper.getInstance().getConnection()) {
            QueryRunner run = new QueryRunner();
            return run.query(connection, sql.toString(), MySQLHelper.resultSetToStringHandler, recordGroupId, nodeId);

        } catch (SQLException e) {
            throw new ArchiveStorageException("Failed to find metadata value", e);
        }
    }

    @Override
    public Integer findNodeByField(String field, String value, Integer containerId) {
        StringBuilder sql = new StringBuilder();
        sql.append("select id from archive_record_node WHERE ExtractValue(data, '/xml/").append(field).append("') = ?");
        if (containerId != null) {
            sql.append(" AND archive_record_group_id = ?");
        }
        try (Connection connection = MySQLHelper.getInstance().getConnection()) {
            QueryRunner run = new QueryRunner();
            if (containerId != null) {
                return run.query(connection, sql.toString(), MySQLHelper.resultSetToIntegerHandler, value, containerId);
            }
            return run.query(connection, sql.toString(), MySQLHelper.resultSetToIntegerHandler, value);
        } catch (SQLException e) {
            throw new ArchiveStorageException("Failed to find node by field", e);
        }
    }

}
