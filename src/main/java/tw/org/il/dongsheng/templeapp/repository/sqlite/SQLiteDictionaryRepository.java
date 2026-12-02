package tw.org.il.dongsheng.templeapp.repository.sqlite;

import tw.org.il.dongsheng.templeapp.model.DictionaryItem;
import tw.org.il.dongsheng.templeapp.model.LightType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

public class SQLiteDictionaryRepository {
    public static final String TYPE_LIGHT = "LIGHT";
    public static final String TYPE_DONATION_LIGHT = "DONATION_LIGHT";
    public static final String TYPE_DONATION_GHOST = "DONATION_GHOST";
    public static final String TYPE_DONATION_SUMMARY = "DONATION_SUMMARY";
    public static final String TYPE_DELETE_REASON = "DELETE_REASON";
    public static final String TYPE_SUPPLEMENT_REASON = "SUPPLEMENT_REASON";
    public static final List<String> HOUSEHOLD_LIGHT_CODES = List.of("7", "8", "9", "D", "E", "F", "G", "H", "J");
    public static final List<String> DONATION_LIGHT_CODES = List.of("1", "2", "3", "5", "K", "M", "T", "W", "Z");
    public static final List<String> DONATION_GHOST_CODES = List.of("1", "T");

    private final SQLiteDatabaseManager databaseManager;

    public SQLiteDictionaryRepository(SQLiteDatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public void createTable() throws SQLException {
        try (Connection connection = databaseManager.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS dictionary_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        category_id INTEGER,
                        parent_item_id INTEGER,
                        code TEXT,
                        name TEXT NOT NULL,
                        description TEXT,
                        amount INTEGER DEFAULT 0,
                        direction TEXT DEFAULT '+',
                        default_amount INTEGER DEFAULT 0,
                        enabled INTEGER NOT NULL DEFAULT 1,
                        sort_order INTEGER,
                        source_table TEXT,
                        source_id INTEGER,
                        created_by TEXT,
                        created_at TEXT DEFAULT CURRENT_TIMESTAMP,
                        updated_by TEXT,
                        updated_at TEXT DEFAULT CURRENT_TIMESTAMP,
                        item_type TEXT,
                        UNIQUE(category_id, code)
                    )
                    """);
            addColumnIfMissing(connection, "dictionary_items", "parent_item_id", "INTEGER");
            addColumnIfMissing(connection, "dictionary_items", "direction", "TEXT DEFAULT '+'");
            addColumnIfMissing(connection, "dictionary_items", "default_amount", "INTEGER DEFAULT 0");
            addColumnIfMissing(connection, "dictionary_items", "item_type", "TEXT");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS dictionary_audits (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        target_table TEXT NOT NULL,
                        target_id INTEGER,
                        action TEXT NOT NULL,
                        old_value TEXT,
                        new_value TEXT,
                        changed_by TEXT,
                        changed_at TEXT DEFAULT CURRENT_TIMESTAMP
                    )
                    """);
            statement.execute("CREATE INDEX IF NOT EXISTS idx_dictionary_items_parent ON dictionary_items(parent_item_id)");
        }
    }

    public void migrateFromLegacy() throws SQLException {
        createTable();
    }

    public List<DictionaryItem> findEnabledItemsByType(String type) throws SQLException {
        if (TYPE_LIGHT.equals(type)) {
            return findItems("WHERE parent_item_id IS NULL AND enabled = 1 AND (item_type = 'LIGHT' OR code IN ("
                    + String.join(",", Collections.nCopies(HOUSEHOLD_LIGHT_CODES.size(), "?")) + "))",
                    new ArrayList<>(HOUSEHOLD_LIGHT_CODES));
        }
        return findEnabledItemsByCodes(codesForType(type));
    }

    public List<DictionaryItem> findHouseholdLightTypes() throws SQLException {
        return findItems("WHERE parent_item_id IS NULL AND (item_type = 'LIGHT' OR code IN ("
                + String.join(",", Collections.nCopies(HOUSEHOLD_LIGHT_CODES.size(), "?")) + "))",
                new ArrayList<>(HOUSEHOLD_LIGHT_CODES));
    }

    public List<DictionaryItem> findAllItems() throws SQLException {
        createTable();
        String sql = """
                SELECT i.id, NULL AS category_code, i.parent_item_id, i.code, i.name, i.description, i.amount, i.direction, i.default_amount, i.enabled, i.sort_order, i.item_type
                FROM dictionary_items i
                ORDER BY COALESCE(i.sort_order, i.id), i.id
                """;
        List<DictionaryItem> items = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                items.add(mapItem(resultSet));
            }
        }
        return items;
    }

    public List<DictionaryItem> findItemsByType(String type) throws SQLException {
        return findItemsByCodes(codesForType(type));
    }

    public List<DictionaryItem> findItemsByItemType(String itemType) throws SQLException {
        return findItems("WHERE item_type = ?", itemType);
    }

    public List<DictionaryItem> findEnabledItemsByItemType(String type) throws SQLException {
        return findItems("WHERE item_type = ? AND enabled = 1", type);
    }

    public List<DictionaryItem> findChildrenByType(String type, Integer parentItemId) throws SQLException {
        return findItems("WHERE item_type = ? AND parent_item_id = ?", List.of(type, parentItemId));
    }

    public List<DictionaryItem> findRootsByType(String type) throws SQLException {
        return findItems("WHERE item_type = ? AND parent_item_id IS NULL", type);
    }

    public List<DictionaryItem> findItemsByTypeAndParent(String type, Integer parentItemId) throws SQLException {
        return parentItemId == null ? findRootItems() : findChildren(parentItemId);
    }

    public List<DictionaryItem> findRootItems() throws SQLException {
        return findItems("WHERE parent_item_id IS NULL", null);
    }

    public List<DictionaryItem> findEnabledRootItems() throws SQLException {
        return findItems("WHERE parent_item_id IS NULL AND enabled = 1", null);
    }

    public List<DictionaryItem> findChildren(Integer parentItemId) throws SQLException {
        return findItems("WHERE parent_item_id = ?", parentItemId);
    }

    public List<DictionaryItem> findEnabledChildren(Integer parentItemId) throws SQLException {
        return findItems("WHERE parent_item_id = ? AND enabled = 1", parentItemId);
    }

    public List<DictionaryItem> findEnabledItemsByCodes(Collection<String> codes) throws SQLException {
        return findItemsByCodes(codes, true);
    }

    public List<DictionaryItem> findItemsByCodes(Collection<String> codes) throws SQLException {
        return findItemsByCodes(codes, false);
    }

    private List<DictionaryItem> findItemsByCodes(Collection<String> codes, boolean enabledOnly) throws SQLException {
        if (codes == null || codes.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", Collections.nCopies(codes.size(), "?"));
        String where = "WHERE parent_item_id IS NULL AND code IN (" + placeholders + ")"
                + (enabledOnly ? " AND enabled = 1" : "");
        return findItems(where, new ArrayList<>(codes));
    }

    private List<DictionaryItem> findItems(String where, Object parameter) throws SQLException {
        createTable();
        String sql = """
                SELECT id, NULL AS category_code, parent_item_id, code, name, description, amount, direction, default_amount, enabled, sort_order, item_type
                FROM dictionary_items
                """ + where + " ORDER BY COALESCE(sort_order, id), id";
        List<DictionaryItem> items = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (parameter instanceof Collection<?> parameters) {
                int index = 1;
                for (Object value : parameters) statement.setObject(index++, value);
            } else if (parameter != null) {
                statement.setObject(1, parameter);
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) items.add(mapItem(resultSet));
            }
        }
        return items;
    }

    private List<String> codesForType(String type) {
        return switch (type) {
            case TYPE_LIGHT -> HOUSEHOLD_LIGHT_CODES;
            case TYPE_DONATION_LIGHT -> DONATION_LIGHT_CODES;
            case TYPE_DONATION_GHOST -> DONATION_GHOST_CODES;
            default -> List.of();
        };
    }

    public DictionaryItem saveItem(DictionaryItem item, String changedBy) throws SQLException {
        createTable();
        String sql = """
                INSERT INTO dictionary_items (category_id, parent_item_id, code, name, description, amount, direction, default_amount, enabled, sort_order, created_by, updated_by, updated_at, item_type)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, ?)
                """;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setObject(1, null);
            statement.setObject(2, item.getParentItemId());
            statement.setString(3, item.getCode());
            statement.setString(4, item.getName());
            statement.setString(5, item.getDescription());
            statement.setObject(6, item.getAmount());
            statement.setString(7, item.getDirection());
            statement.setObject(8, item.getDefaultAmount());
            statement.setInt(9, item.isEnabled() ? 1 : 0);
            statement.setObject(10, item.getSortOrder());
            statement.setString(11, changedBy);
            statement.setString(12, changedBy);
            statement.setString(13, item.getItemType());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    item.setId(keys.getInt(1));
                }
            }
        }
        saveAudit("dictionary_items", item.getId(), "CREATE", null, item.getName(), changedBy);
        return item;
    }

    public boolean updateItem(DictionaryItem item, String changedBy) throws SQLException {
        createTable();
        DictionaryItem before = findItemById(item.getId());
        String sql = """
                UPDATE dictionary_items
                SET parent_item_id = ?, code = ?, name = ?, description = ?, amount = ?, direction = ?, default_amount = ?, enabled = ?, sort_order = ?, updated_by = ?, updated_at = CURRENT_TIMESTAMP, item_type = ?
                WHERE id = ?
                """;
        boolean updated;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, item.getParentItemId());
            statement.setString(2, item.getCode());
            statement.setString(3, item.getName());
            statement.setString(4, item.getDescription());
            statement.setObject(5, item.getAmount());
            statement.setString(6, item.getDirection());
            statement.setObject(7, item.getDefaultAmount());
            statement.setInt(8, item.isEnabled() ? 1 : 0);
            statement.setObject(9, item.getSortOrder());
            statement.setString(10, changedBy);
            statement.setString(11, item.getItemType());
            statement.setObject(12, item.getId());
            updated = statement.executeUpdate() > 0;
        }
        if (updated) {
            saveAudit("dictionary_items", item.getId(), "UPDATE", before == null ? null : before.toString(), item.toString(), changedBy);
        }
        return updated;
    }

    public void reassignItemId(int oldId, int newId) throws SQLException {
        if (oldId == newId) return;
        try (Connection connection = databaseManager.getConnection();
             Statement statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            try {
                statement.execute("PRAGMA defer_foreign_keys = ON");
                try (PreparedStatement updateChildren = connection.prepareStatement(
                        "UPDATE dictionary_items SET parent_item_id = ? WHERE parent_item_id = ?");
                     PreparedStatement updateItem = connection.prepareStatement(
                             "UPDATE dictionary_items SET id = ? WHERE id = ?");
                     PreparedStatement updateAudits = connection.prepareStatement(
                             "UPDATE dictionary_audits SET target_id = ? WHERE target_table = 'dictionary_items' AND target_id = ?")) {
                    updateChildren.setInt(1, newId);
                    updateChildren.setInt(2, oldId);
                    updateChildren.executeUpdate();
                    updateItem.setInt(1, newId);
                    updateItem.setInt(2, oldId);
                    if (updateItem.executeUpdate() == 0) throw new SQLException("找不到待更新的本機詞彙項目");
                    updateAudits.setInt(1, newId);
                    updateAudits.setInt(2, oldId);
                    updateAudits.executeUpdate();
                }
                try (PreparedStatement sequence = connection.prepareStatement(
                        "UPDATE sqlite_sequence SET seq = MAX(seq, ?) WHERE name = 'dictionary_items'")) {
                    sequence.setInt(1, newId);
                    sequence.executeUpdate();
                }
                connection.commit();
            } catch (SQLException ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    public DictionaryItem findItemById(Integer id) throws SQLException {
        if (id == null) {
            return null;
        }
        createTable();
        String sql = """
                SELECT i.id, NULL AS category_code, i.parent_item_id, i.code, i.name, i.description, i.amount, i.direction, i.default_amount, i.enabled, i.sort_order, i.item_type
                FROM dictionary_items i
                WHERE i.id = ?
                """;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return mapItem(resultSet);
                }
            }
        }
        return null;
    }

    public LightType toLightType(DictionaryItem item) {
        Integer amount = item.getDefaultAmount() == null ? item.getAmount() : item.getDefaultAmount();
        return new LightType(item.getId(), item.getCode(), item.getName(), amount, item.isEnabled(), item.getSortOrder());
    }

    private void addColumnIfMissing(Connection connection, String tableName, String columnName, String columnDefinition) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("PRAGMA table_info(" + tableName + ")");
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                if (columnName.equalsIgnoreCase(resultSet.getString("name"))) {
                    return;
                }
            }
        }
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + tableName + " ADD COLUMN " + columnName + " " + columnDefinition);
        }
    }

    private void saveAudit(String table, Integer targetId, String action, String oldValue, String newValue, String changedBy) throws SQLException {
        String sql = """
                INSERT INTO dictionary_audits (target_table, target_id, action, old_value, new_value, changed_by)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, table);
            statement.setObject(2, targetId);
            statement.setString(3, action);
            statement.setString(4, oldValue);
            statement.setString(5, newValue);
            statement.setString(6, changedBy);
            statement.executeUpdate();
        }
    }

    private DictionaryItem mapItem(ResultSet resultSet) throws SQLException {
        return new DictionaryItem(
                resultSet.getInt("id"),
                resultSet.getString("category_code"),
                resultSet.getString("code"),
                resultSet.getString("name"),
                resultSet.getString("description"),
                (Integer) resultSet.getObject("amount"),
                resultSet.getString("direction"),
                (Integer) resultSet.getObject("default_amount"),
                resultSet.getInt("enabled") == 1,
                (Integer) resultSet.getObject("sort_order"),
                resultSet.getObject("parent_item_id") == null ? null : resultSet.getInt("parent_item_id"),
                resultSet.getString("item_type")
        );
    }
}
