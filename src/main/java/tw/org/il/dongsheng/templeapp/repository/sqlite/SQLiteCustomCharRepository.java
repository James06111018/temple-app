package tw.org.il.dongsheng.templeapp.repository.sqlite;

import tw.org.il.dongsheng.templeapp.model.CustomChar;
import tw.org.il.dongsheng.templeapp.repository.CustomCharRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SQLiteCustomCharRepository implements CustomCharRepository {
    private static final String TABLE_NAME = "custom_chars";

    private static final String[] DEFAULT_CHARS = {
            "喆", "栢", "峯", "啓", "羣", "尢", "娣", "妍", "衍", "瑅",
            "咊", "淮", "珉", "僖", "彣", "緒", "綉", "梡", "咏", "沛",
            "臻", "頡", "粮", "枣", "牟", "廍", "沂", "焜", "仔", "趂",
            "叁", "苙", "丞", "栃", "眞", "温"
    };

    private final SQLiteDatabaseManager databaseManager;

    public SQLiteCustomCharRepository(SQLiteDatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    @Override
    public void createTable() throws SQLException {
        String sql = "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "code TEXT NOT NULL UNIQUE," +
                "char_value TEXT," +
                "note TEXT," +
                "enabled INTEGER DEFAULT 1," +
                "updated_at TEXT DEFAULT CURRENT_TIMESTAMP" +
                ")";

        try (Connection connection = databaseManager.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    @Override
    public void seedDefaults() throws SQLException {
        createTable();
        String sql = "INSERT OR IGNORE INTO " + TABLE_NAME + " (code, char_value, note, enabled) VALUES (?, ?, ?, 1)";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < DEFAULT_CHARS.length; i++) {
                statement.setString(1, codeAt(i));
                statement.setString(2, DEFAULT_CHARS[i]);
                statement.setString(3, "");
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    @Override
    public List<CustomChar> findEnabled() throws SQLException {
        return findByQuery("SELECT id, code, char_value, note, enabled FROM " + TABLE_NAME + " WHERE enabled = 1 ORDER BY code");
    }

    @Override
    public List<CustomChar> findAll() throws SQLException {
        return findByQuery("SELECT id, code, char_value, note, enabled FROM " + TABLE_NAME + " ORDER BY code");
    }

    @Override
    public CustomChar saveOrUpdate(String code, String charValue, String note, boolean enabled) throws SQLException {
        createTable();
        String normalizedCode = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        if (normalizedCode.isEmpty()) {
            throw new IllegalArgumentException("造字代碼不可為空");
        }
        String sql = """
                INSERT INTO custom_chars (code, char_value, note, enabled, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)
                ON CONFLICT(code) DO UPDATE SET
                    char_value = excluded.char_value,
                    note = excluded.note,
                    enabled = excluded.enabled,
                    updated_at = CURRENT_TIMESTAMP
                """;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, normalizedCode);
            statement.setString(2, charValue == null ? "" : charValue);
            statement.setString(3, note == null ? "" : note.trim());
            statement.setInt(4, enabled ? 1 : 0);
            statement.executeUpdate();
        }
        return findByCode(normalizedCode);
    }

    @Override
    public void upsertFromCloud(List<CustomChar> remoteChars) throws SQLException {
        createTable();
        if (remoteChars == null || remoteChars.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO custom_chars (code, char_value, note, enabled, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)
                ON CONFLICT(code) DO UPDATE SET
                    char_value = excluded.char_value,
                    note = excluded.note,
                    enabled = excluded.enabled,
                    updated_at = CURRENT_TIMESTAMP
                """;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            connection.setAutoCommit(false);
            try {
                for (CustomChar customChar : remoteChars) {
                    if (customChar.getCode() == null || customChar.getCode().isBlank()) {
                        continue;
                    }
                    statement.setString(1, customChar.getCode().trim().toUpperCase(Locale.ROOT));
                    statement.setString(2, customChar.getCharValue() == null ? "" : customChar.getCharValue());
                    statement.setString(3, customChar.getNote() == null ? "" : customChar.getNote());
                    statement.setInt(4, customChar.isEnabled() ? 1 : 0);
                    statement.addBatch();
                }
                statement.executeBatch();
                connection.commit();
            } catch (SQLException ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    @Override
    public String nextAvailableCode() throws SQLException {
        createTable();
        int maxCode = 0xFA3F;
        String sql = "SELECT code FROM " + TABLE_NAME;
        try (Connection connection = databaseManager.getConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            while (resultSet.next()) {
                String raw = resultSet.getString(1);
                if (raw == null) {
                    continue;
                }
                try {
                    int parsed = Integer.parseInt(raw.trim(), 16);
                    if (parsed >= 0xFA40 && parsed <= 0xFEFF && parsed > maxCode) {
                        maxCode = parsed;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return String.format("%04X", maxCode + 1);
    }

    private CustomChar findByCode(String code) throws SQLException {
        List<CustomChar> matches = findByQuery(
                "SELECT id, code, char_value, note, enabled FROM " + TABLE_NAME + " WHERE code = ?",
                code
        );
        return matches.isEmpty() ? null : matches.get(0);
    }

    private List<CustomChar> findByQuery(String sql, String... params) throws SQLException {
        createTable();
        List<CustomChar> chars = new ArrayList<>();

        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                statement.setString(i + 1, params[i]);
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    chars.add(new CustomChar(
                            resultSet.getInt("id"),
                            resultSet.getString("code"),
                            resultSet.getString("char_value"),
                            resultSet.getString("note"),
                            resultSet.getInt("enabled") == 1
                    ));
                }
            }
        }

        return chars;
    }

    private String codeAt(int index) {
        return String.format("FA%02X", 0x40 + index);
    }
}
