package tw.org.il.dongsheng.templeapp.repository.sqlite;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

/** Adds stable upload identities to local auxiliary and audit rows. */
public final class SQLiteAuxiliarySyncRepository {
    private static final List<String> AUDIT_TABLES = List.of(
            "app_user_audits",
            "dictionary_audits",
            "donation_audits",
            "donation_supplement_audits",
            "household_light_audits",
            "light_number_audits",
            "merit_category_audits",
            "system_settings_audits"
    );

    private final SQLiteDatabaseManager databaseManager;

    public SQLiteAuxiliarySyncRepository(SQLiteDatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public void ensureSyncUuids() throws SQLException {
        new SQLiteDonationRepository(databaseManager).createTable();
        try (Connection connection = databaseManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                ensureColumn(connection, "merit_box_openings");
                fillMissingUuids(connection, "merit_box_openings");
                for (String table : AUDIT_TABLES) {
                    ensureColumn(connection, table);
                    fillMissingUuids(connection, table);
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

    private void ensureColumn(Connection connection, String table) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (resultSet.next()) {
                if ("sync_uuid".equalsIgnoreCase(resultSet.getString("name"))) return;
            }
        }
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("ALTER TABLE " + table + " ADD COLUMN sync_uuid TEXT");
        }
    }

    private void fillMissingUuids(Connection connection, String table) throws SQLException {
        try (Statement select = connection.createStatement();
             ResultSet resultSet = select.executeQuery(
                     "SELECT id FROM " + table + " WHERE sync_uuid IS NULL OR TRIM(sync_uuid) = ''");
             PreparedStatement update = connection.prepareStatement(
                     "UPDATE " + table + " SET sync_uuid = ? WHERE id = ?")) {
            while (resultSet.next()) {
                update.setString(1, UUID.randomUUID().toString());
                update.setObject(2, resultSet.getObject("id"));
                update.addBatch();
            }
            update.executeBatch();
        }
    }
}
