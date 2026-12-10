package tw.org.il.dongsheng.templeapp.sync;

import tw.org.il.dongsheng.templeapp.model.CustomChar;
import tw.org.il.dongsheng.templeapp.model.Donation;
import tw.org.il.dongsheng.templeapp.model.AppFunction;
import tw.org.il.dongsheng.templeapp.model.AppRole;
import tw.org.il.dongsheng.templeapp.model.LightMember;
import tw.org.il.dongsheng.templeapp.model.MeritBoxOpening;
import tw.org.il.dongsheng.templeapp.model.MeritCategory;
import tw.org.il.dongsheng.templeapp.model.DictionaryItem;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteCustomCharRepository;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteDatabaseManager;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteDonationRepository;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class PostgresRemoteSyncGateway implements RemoteSyncGateway {
    private static final int BATCH_SIZE = 500;
    private static final Map<String, List<String>> AUDIT_TABLE_COLUMNS = auditTableColumns();
    private static final DateTimeFormatter LOCAL_TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final String jdbcUrl;
    private final String username;
    private final String password;

    public PostgresRemoteSyncGateway(String jdbcUrl, String username, String password) {
        this.jdbcUrl = jdbcUrl;
        this.username = username;
        this.password = password;
    }

    /** Downloads shared reference data from Neon into the local SQLite cache. */
    public void pullReferenceData(SQLiteDatabaseManager databaseManager) throws SQLException {
        try (Connection remote = openConnection(); Connection local = databaseManager.getConnection()) {
            local.setAutoCommit(false);
            try {
                try (Statement statement = local.createStatement()) {
                    statement.execute("PRAGMA defer_foreign_keys = ON");
                    statement.executeUpdate("DELETE FROM dictionary_items");
                }
                copyTable(remote, local, "dictionary_items", "id, parent_item_id, code, name, description, amount, direction, default_amount, enabled, sort_order, source_table, source_id, created_by, created_at, updated_by, updated_at, item_type");
                copyTable(remote, local, "system_settings", "id, setting_group, setting_key, setting_value, updated_by, updated_at");
                local.commit();
            } catch (SQLException ex) {
                local.rollback();
                throw ex;
            }
        }
    }

    public void pullDictionaryItems(SQLiteDatabaseManager databaseManager) throws SQLException {
        try (Connection remote = openConnection(); Connection local = databaseManager.getConnection()) {
            local.setAutoCommit(false);
            try {
                try (Statement statement = local.createStatement()) {
                    statement.execute("PRAGMA defer_foreign_keys = ON");
                    statement.executeUpdate("DELETE FROM dictionary_items");
                }
                copyTable(remote, local, "dictionary_items", "id, parent_item_id, code, name, description, amount, direction, default_amount, enabled, sort_order, source_table, source_id, created_by, created_at, updated_by, updated_at, item_type");
                local.commit();
            } catch (SQLException ex) {
                local.rollback();
                throw ex;
            }
        }
    }

    /** Downloads missing donation_audits rows from Neon into local SQLite by sync_uuid. */
    public void pullDonationAudits(SQLiteDatabaseManager databaseManager) throws SQLException {
        new SQLiteDonationRepository(databaseManager).createTable();
        String remoteSql = """
                SELECT sync_uuid::text AS sync_uuid,
                       donation_id, member_id, action, changed_by, changed_at, snapshot,
                       member_name_at_change, before_recorded, before_receipt_no, before_donate_date,
                       before_amount, before_donate_type, before_creator, after_recorded,
                       after_receipt_no, after_donate_date, after_amount, after_donate_type,
                       after_creator, reason, supplement_receipt_no
                FROM donation_audits
                WHERE sync_uuid IS NOT NULL
                ORDER BY id
                """;
        String insertSql = """
                INSERT INTO donation_audits (
                    sync_uuid, donation_id, member_id, action, changed_by, changed_at, snapshot,
                    member_name_at_change, before_recorded, before_receipt_no, before_donate_date,
                    before_amount, before_donate_type, before_creator, after_recorded,
                    after_receipt_no, after_donate_date, after_amount, after_donate_type,
                    after_creator, reason, supplement_receipt_no
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection remote = openConnection(); Connection local = databaseManager.getConnection()) {
            Set<String> existingUuids = new HashSet<>();
            try (Statement query = local.createStatement();
                 ResultSet rows = query.executeQuery(
                         "SELECT sync_uuid FROM donation_audits WHERE sync_uuid IS NOT NULL AND TRIM(sync_uuid) <> ''")) {
                while (rows.next()) {
                    existingUuids.add(rows.getString(1));
                }
            }
            local.setAutoCommit(false);
            try (PreparedStatement select = remote.prepareStatement(remoteSql);
                 ResultSet rows = select.executeQuery();
                 PreparedStatement insert = local.prepareStatement(insertSql)) {
                int count = 0;
                while (rows.next()) {
                    String syncUuid = rows.getString("sync_uuid");
                    if (syncUuid == null || syncUuid.isBlank() || existingUuids.contains(syncUuid)) {
                        continue;
                    }
                    insert.setString(1, syncUuid);
                    insert.setObject(2, rows.getObject("donation_id"));
                    insert.setObject(3, rows.getObject("member_id"));
                    insert.setString(4, rows.getString("action"));
                    insert.setString(5, rows.getString("changed_by"));
                    insert.setString(6, timestampToString(rows.getTimestamp("changed_at")));
                    insert.setString(7, rows.getString("snapshot"));
                    insert.setString(8, rows.getString("member_name_at_change"));
                    insert.setInt(9, rows.getInt("before_recorded"));
                    insert.setString(10, rows.getString("before_receipt_no"));
                    insert.setString(11, rows.getString("before_donate_date"));
                    insert.setObject(12, rows.getObject("before_amount"));
                    insert.setString(13, rows.getString("before_donate_type"));
                    insert.setString(14, rows.getString("before_creator"));
                    insert.setInt(15, rows.getInt("after_recorded"));
                    insert.setString(16, rows.getString("after_receipt_no"));
                    insert.setString(17, rows.getString("after_donate_date"));
                    insert.setObject(18, rows.getObject("after_amount"));
                    insert.setString(19, rows.getString("after_donate_type"));
                    insert.setString(20, rows.getString("after_creator"));
                    insert.setString(21, rows.getString("reason"));
                    insert.setString(22, rows.getString("supplement_receipt_no"));
                    insert.addBatch();
                    existingUuids.add(syncUuid);
                    if (++count % BATCH_SIZE == 0) insert.executeBatch();
                }
                if (count % BATCH_SIZE != 0) insert.executeBatch();
                local.commit();
            } catch (SQLException ex) {
                local.rollback();
                throw ex;
            } finally {
                local.setAutoCommit(true);
            }
        }
    }

    /** Bidirectional sync for custom_chars by code, preserving newly created entries on both sides. */
    public void syncCustomChars(SQLiteDatabaseManager databaseManager) throws SQLException {
        SQLiteCustomCharRepository localRepo = new SQLiteCustomCharRepository(databaseManager);
        localRepo.createTable();
        localRepo.seedDefaults();
        List<CustomChar> localChars = localRepo.findAll();

        String upsertRemoteSql = """
                INSERT INTO custom_chars (code, char_value, note, enabled, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)
                ON CONFLICT (code) DO UPDATE SET
                    char_value = CASE
                        WHEN EXCLUDED.char_value IS NOT NULL AND EXCLUDED.char_value <> '' THEN EXCLUDED.char_value
                        ELSE custom_chars.char_value
                    END,
                    note = COALESCE(NULLIF(EXCLUDED.note, ''), custom_chars.note),
                    enabled = EXCLUDED.enabled,
                    updated_at = CURRENT_TIMESTAMP
                """;
        String selectRemoteSql = "SELECT id, code, char_value, note, enabled FROM custom_chars ORDER BY code";

        try (Connection remote = openConnection()) {
            remote.setAutoCommit(false);
            try {
                if (!localChars.isEmpty()) {
                    try (PreparedStatement statement = remote.prepareStatement(upsertRemoteSql)) {
                        for (CustomChar item : localChars) {
                            statement.setString(1, item.getCode());
                            statement.setString(2, item.getCharValue() == null ? "" : item.getCharValue());
                            statement.setString(3, item.getNote() == null ? "" : item.getNote());
                            statement.setInt(4, item.isEnabled() ? 1 : 0);
                            statement.addBatch();
                        }
                        statement.executeBatch();
                    }
                }
                remote.commit();
            } catch (SQLException ex) {
                remote.rollback();
                throw ex;
            } finally {
                remote.setAutoCommit(true);
            }

            List<CustomChar> remoteChars = new ArrayList<>();
            try (PreparedStatement select = remote.prepareStatement(selectRemoteSql);
                 ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    remoteChars.add(new CustomChar(
                            rows.getInt("id"),
                            rows.getString("code"),
                            rows.getString("char_value"),
                            rows.getString("note"),
                            rows.getInt("enabled") == 1
                    ));
                }
            }
            localRepo.upsertFromCloud(remoteChars);
        }
    }

    /** Uploads a single custom_chars entry immediately to Neon. */
    public void pushCustomChar(CustomChar item) throws SQLException {
        if (item == null || item.getCode() == null || item.getCode().isBlank()) {
            return;
        }
        String sql = """
                INSERT INTO custom_chars (code, char_value, note, enabled, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)
                ON CONFLICT (code) DO UPDATE SET
                    char_value = EXCLUDED.char_value,
                    note = EXCLUDED.note,
                    enabled = EXCLUDED.enabled,
                    updated_at = CURRENT_TIMESTAMP
                """;
        try (Connection remote = openConnection();
             PreparedStatement statement = remote.prepareStatement(sql)) {
            statement.setString(1, item.getCode().trim().toUpperCase(java.util.Locale.ROOT));
            statement.setString(2, item.getCharValue() == null ? "" : item.getCharValue());
            statement.setString(3, item.getNote() == null ? "" : item.getNote());
            statement.setInt(4, item.isEnabled() ? 1 : 0);
            statement.executeUpdate();
        }
    }

    /** Saves one shared dictionary item immediately and returns its cloud ID. */
    public int pushDictionaryItem(DictionaryItem item, String changedBy, boolean newItem) throws SQLException {
        String columns = """
                parent_item_id, code, name, description, amount, direction, default_amount,
                enabled, sort_order, created_by, created_at, updated_by, updated_at, item_type
                """;
        String insertId = newItem ? "" : "id, ";
        String values = newItem
                ? "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, ?, CURRENT_TIMESTAMP, ?)"
                : "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, ?, CURRENT_TIMESTAMP, ?)";
        String conflict = newItem ? """
                ON CONFLICT (item_type, (COALESCE(parent_item_id, 0::bigint)), code)
                WHERE code IS NOT NULL
                """ : "ON CONFLICT (id)";
        String update = """
                DO UPDATE SET
                    parent_item_id = EXCLUDED.parent_item_id,
                    code = EXCLUDED.code,
                    item_type = EXCLUDED.item_type,
                    name = EXCLUDED.name,
                    description = EXCLUDED.description,
                    amount = EXCLUDED.amount,
                    direction = EXCLUDED.direction,
                    default_amount = EXCLUDED.default_amount,
                    enabled = EXCLUDED.enabled,
                    sort_order = EXCLUDED.sort_order,
                    updated_by = EXCLUDED.updated_by,
                    updated_at = CURRENT_TIMESTAMP
                RETURNING id
                """;
        String sql = """
                INSERT INTO dictionary_items (
                    %s%s
                ) %s %s %s
                """.formatted(insertId, columns, values, conflict, update);
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            int index = 1;
            if (!newItem) statement.setInt(index++, item.getId());
            statement.setObject(index++, item.getParentItemId());
            statement.setString(index++, item.getCode());
            statement.setString(index++, item.getName());
            statement.setString(index++, item.getDescription());
            statement.setObject(index++, item.getAmount());
            statement.setString(index++, item.getDirection());
            statement.setObject(index++, item.getDefaultAmount());
            statement.setInt(index++, item.isEnabled() ? 1 : 0);
            statement.setObject(index++, item.getSortOrder());
            statement.setString(index++, changedBy);
            statement.setString(index++, changedBy);
            statement.setString(index, item.getItemType());
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) throw new SQLException("雲端未回傳詞彙項目 ID");
                return resultSet.getInt(1);
            }
        }
    }

    private void copyTable(Connection remote, Connection local, String table, String columns) throws SQLException {
        String[] names = columns.split(", ");
        String placeholders = String.join(", ", java.util.Collections.nCopies(names.length, "?"));
        try (PreparedStatement select = remote.prepareStatement("SELECT " + columns + " FROM " + table);
             ResultSet rows = select.executeQuery();
             PreparedStatement insert = local.prepareStatement("INSERT OR REPLACE INTO " + table + " (" + columns + ") VALUES (" + placeholders + ")")) {
            while (rows.next()) {
                for (int i = 0; i < names.length; i++) insert.setObject(i + 1, rows.getObject(i + 1));
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }

    @Override
    public RemoteSnapshot fetchChanges(String sinceToken) {
        try (Connection connection = openConnection()) {
            List<LightMember> members = fetchMembers(connection, sinceToken);
            List<Donation> donations = fetchDonations(connection, sinceToken);
            List<LightNumberSyncRow> lightNumbers = fetchLightNumbers(connection, sinceToken);
            List<HouseholdLightSyncRow> householdLightRecords = fetchHouseholdLightRecords(connection, sinceToken);
            List<DonationSupplementSyncRow> donationSupplements = fetchDonationSupplements(connection, sinceToken);
            String nextToken = latestToken(members, donations, lightNumbers, householdLightRecords, donationSupplements, sinceToken);
            return new RemoteSnapshot(nextToken, members, donations, lightNumbers, householdLightRecords, donationSupplements);
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to fetch remote changes.", ex);
        }
    }

    @Override
    public void pushMembers(List<LightMember> members) {
        if (members == null || members.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO light_members (
                    uuid, name, phone, city, dist, address, zip_code, birth_date, lunar_birth_date, age, zodiac, zodiac_year,
                    birth_time, note, contact_person, id_number, sort_order, ding, kou, is_mail, gender, is_deleted,
                    updated_at, deleted_at, version, device_id, sync_status
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (uuid) DO UPDATE SET
                    name = EXCLUDED.name,
                    phone = EXCLUDED.phone,
                    city = EXCLUDED.city,
                    dist = EXCLUDED.dist,
                    address = EXCLUDED.address,
                    zip_code = EXCLUDED.zip_code,
                    birth_date = EXCLUDED.birth_date,
                    lunar_birth_date = EXCLUDED.lunar_birth_date,
                    age = EXCLUDED.age,
                    zodiac = EXCLUDED.zodiac,
                    zodiac_year = EXCLUDED.zodiac_year,
                    birth_time = EXCLUDED.birth_time,
                    note = EXCLUDED.note,
                    contact_person = EXCLUDED.contact_person,
                    id_number = EXCLUDED.id_number,
                    sort_order = EXCLUDED.sort_order,
                    ding = EXCLUDED.ding,
                    kou = EXCLUDED.kou,
                    is_mail = EXCLUDED.is_mail,
                    gender = EXCLUDED.gender,
                    is_deleted = EXCLUDED.is_deleted,
                    updated_at = EXCLUDED.updated_at,
                    deleted_at = EXCLUDED.deleted_at,
                    version = EXCLUDED.version,
                    device_id = EXCLUDED.device_id,
                    sync_status = EXCLUDED.sync_status
                """;
        executeBatch(sql, members, this::bindMember, "Failed to push members.");
    }

    @Override
    public void pushDonations(List<Donation> donations) {
        if (donations == null || donations.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO donations (
                    uuid, member_id, receipt_no, donate_date, extra_no, amount, summary, donate_note, other_note,
                    donor_no, light_no, should_pay, donate_type, creator, is_deleted, updated_at, deleted_at, version,
                    device_id, sync_status
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (uuid) DO UPDATE SET
                    member_id = EXCLUDED.member_id,
                    receipt_no = EXCLUDED.receipt_no,
                    donate_date = EXCLUDED.donate_date,
                    extra_no = EXCLUDED.extra_no,
                    amount = EXCLUDED.amount,
                    summary = EXCLUDED.summary,
                    donate_note = EXCLUDED.donate_note,
                    other_note = EXCLUDED.other_note,
                    donor_no = EXCLUDED.donor_no,
                    light_no = EXCLUDED.light_no,
                    should_pay = EXCLUDED.should_pay,
                    donate_type = EXCLUDED.donate_type,
                    creator = EXCLUDED.creator,
                    is_deleted = EXCLUDED.is_deleted,
                    updated_at = EXCLUDED.updated_at,
                    deleted_at = EXCLUDED.deleted_at,
                    version = EXCLUDED.version,
                    device_id = EXCLUDED.device_id,
                    sync_status = EXCLUDED.sync_status
                """;
        executeBatch(sql, donations, this::bindDonation, "Failed to push donations.");
    }

    @Override
    public void pushLightNumbers(List<LightNumberSyncRow> lightNumbers) {
        if (lightNumbers == null || lightNumbers.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO light_numbers (
                    id, management_type, light_type, serial_number, member_id, principal_name, status,
                    created_by, created_at, updated_by, updated_at, registered_at, deleted_by, deleted_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (management_type, light_type, serial_number) DO UPDATE SET
                    member_id = EXCLUDED.member_id,
                    principal_name = EXCLUDED.principal_name,
                    status = EXCLUDED.status,
                    created_by = EXCLUDED.created_by,
                    created_at = EXCLUDED.created_at,
                    updated_by = EXCLUDED.updated_by,
                    updated_at = EXCLUDED.updated_at,
                    registered_at = EXCLUDED.registered_at,
                    deleted_by = EXCLUDED.deleted_by,
                    deleted_at = EXCLUDED.deleted_at
                """;
        executeBatch(sql, lightNumbers, this::bindLightNumber, "Failed to push light numbers.");
    }

    @Override
    public void pushHouseholdLightRecords(List<HouseholdLightSyncRow> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO household_light_records (
                    id, member_id, light_type_id, roc_year, light_no, note,
                    created_by, created_at, updated_by, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (member_id, light_type_id, roc_year) DO UPDATE SET
                    light_no = EXCLUDED.light_no,
                    note = EXCLUDED.note,
                    created_by = EXCLUDED.created_by,
                    created_at = EXCLUDED.created_at,
                    updated_by = EXCLUDED.updated_by,
                    updated_at = EXCLUDED.updated_at
                """;
        executeBatch(sql, records, this::bindHouseholdLight, "Failed to push household light records.");
    }

    @Override
    public void pushDonationSupplements(List<DonationSupplementSyncRow> supplements) {
        if (supplements == null || supplements.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO donation_supplements (
                    id, donation_id, supplement_date, supplement_no, source_type,
                    created_by, created_at, updated_by, updated_at, is_deleted
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (donation_id) DO UPDATE SET
                    supplement_date = EXCLUDED.supplement_date,
                    supplement_no = EXCLUDED.supplement_no,
                    source_type = EXCLUDED.source_type,
                    created_by = EXCLUDED.created_by,
                    created_at = EXCLUDED.created_at,
                    updated_by = EXCLUDED.updated_by,
                    updated_at = EXCLUDED.updated_at,
                    is_deleted = EXCLUDED.is_deleted
                """;
        executeBatch(sql, supplements, this::bindDonationSupplement, "Failed to push donation supplements.");
    }

    @Override
    public void pushAuxiliaryData(SQLiteDatabaseManager localDatabaseManager) throws SQLException {
        try (Connection local = localDatabaseManager.getConnection(); Connection remote = openConnection()) {
            remote.setAutoCommit(false);
            try {
                pushSystemSettings(local, remote);
                pushMeritCategories(local, remote);
                pushMeritBoxOpenings(local, remote);
                for (Map.Entry<String, List<String>> entry : AUDIT_TABLE_COLUMNS.entrySet()) {
                    pushAuditTable(local, remote, entry.getKey(), entry.getValue());
                }
                remote.commit();
            } catch (SQLException | RuntimeException ex) {
                remote.rollback();
                if (ex instanceof SQLException sqlException) throw sqlException;
                throw new SQLException("同步設定、功德箱或異動記錄失敗。", ex);
            } finally {
                remote.setAutoCommit(true);
            }
        }
    }

    private void pushSystemSettings(Connection local, Connection remote) throws SQLException {
        String updateSql = """
                UPDATE system_settings
                SET setting_value = ?, updated_by = ?, updated_at = CURRENT_TIMESTAMP
                WHERE setting_group = ? AND setting_key = ?
                """;
        String insertSql = """
                INSERT INTO system_settings (setting_group, setting_key, setting_value, updated_by, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)
                ON CONFLICT (setting_group, setting_key) DO NOTHING
                """;
        try (Statement query = local.createStatement();
             ResultSet rows = query.executeQuery("SELECT setting_group, setting_key, setting_value, updated_by, updated_at FROM system_settings");
             PreparedStatement update = remote.prepareStatement(updateSql);
             PreparedStatement insert = remote.prepareStatement(insertSql)) {
            int count = 0;
            while (rows.next()) {
                String group = rows.getString("setting_group");
                String key = rows.getString("setting_key");
                update.setString(1, rows.getString("setting_value"));
                update.setString(2, rows.getString("updated_by"));
                update.setString(3, group);
                update.setString(4, key);
                if (update.executeUpdate() == 0) {
                    insert.setString(1, group);
                    insert.setString(2, key);
                    insert.setString(3, rows.getString("setting_value"));
                    insert.setString(4, rows.getString("updated_by"));
                    insert.addBatch();
                }
                if (++count % BATCH_SIZE == 0) insert.executeBatch();
            }
            insert.executeBatch();
        }
    }

    private void pushMeritCategories(Connection local, Connection remote) throws SQLException {
        String sql = """
                INSERT INTO merit_categories (code, name, is_delete, created_by, updated_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?::timestamptz, COALESCE(?::timestamptz, CURRENT_TIMESTAMP))
                ON CONFLICT (code) DO UPDATE SET
                    name = EXCLUDED.name,
                    is_delete = EXCLUDED.is_delete,
                    updated_by = EXCLUDED.updated_by,
                    updated_at = EXCLUDED.updated_at
                """;
        try (Statement query = local.createStatement();
             ResultSet rows = query.executeQuery("SELECT code, name, is_delete, created_by, updated_by, created_at, updated_at FROM merit_categories");
             PreparedStatement insert = remote.prepareStatement(sql)) {
            int count = 0;
            while (rows.next()) {
                insert.setString(1, rows.getString("code"));
                insert.setString(2, rows.getString("name"));
                insert.setInt(3, rows.getInt("is_delete"));
                insert.setString(4, rows.getString("created_by"));
                insert.setString(5, rows.getString("updated_by"));
                insert.setTimestamp(6, toTimestamp(rows.getObject("created_at")));
                insert.setTimestamp(7, toTimestamp(rows.getObject("updated_at")));
                insert.addBatch();
                if (++count % BATCH_SIZE == 0) insert.executeBatch();
            }
            if (count % BATCH_SIZE != 0) insert.executeBatch();
        }
    }

    private void pushMeritBoxOpenings(Connection local, Connection remote) throws SQLException {
        alignExistingOpeningUuids(local, remote);
        String sql = """
                INSERT INTO merit_box_openings (
                    sync_uuid, opening_date, serial_no, amount, opener, note,
                    category_code, category_name, created_by, created_at
                ) VALUES (?::uuid, ?::date, ?, ?, ?, ?, ?, ?, ?, ?::timestamptz)
                ON CONFLICT (sync_uuid) DO NOTHING
                """;
        try (Statement query = local.createStatement();
             ResultSet rows = query.executeQuery("""
                     SELECT sync_uuid, opening_date, serial_no, amount, opener, note,
                            category_code, category_name, created_by, created_at
                     FROM merit_box_openings
                     """);
             PreparedStatement insert = remote.prepareStatement(sql)) {
            int count = 0;
            while (rows.next()) {
                bindAuxiliaryRow(insert, rows, List.of(
                        "sync_uuid", "opening_date", "serial_no", "amount", "opener", "note",
                        "category_code", "category_name", "created_by", "created_at"
                ));
                insert.addBatch();
                if (++count % BATCH_SIZE == 0) insert.executeBatch();
            }
            if (count % BATCH_SIZE != 0) insert.executeBatch();
        }
    }

    private void alignExistingOpeningUuids(Connection local, Connection remote) throws SQLException {
        Map<Long, List<String>> cloudById = new LinkedHashMap<>();
        Map<Long, String> cloudUuidById = new LinkedHashMap<>();
        try (Statement query = remote.createStatement();
             ResultSet rows = query.executeQuery("""
                     SELECT id, sync_uuid, opening_date, serial_no, amount, opener, note,
                            category_code, category_name, created_by
                     FROM merit_box_openings
                     """)) {
            while (rows.next()) {
                long id = rows.getLong("id");
                cloudUuidById.put(id, rows.getString("sync_uuid"));
                cloudById.put(id, List.of(
                        value(rows.getObject("opening_date")),
                        value(rows.getObject("serial_no")),
                        value(rows.getObject("amount")),
                        value(rows.getObject("opener")),
                        value(rows.getObject("note")),
                        value(rows.getObject("category_code")),
                        value(rows.getObject("category_name")),
                        value(rows.getObject("created_by"))
                ));
            }
        }
        try (Statement query = local.createStatement();
             ResultSet rows = query.executeQuery("""
                     SELECT id, opening_date, serial_no, amount, opener, note,
                            category_code, category_name, created_by
                     FROM merit_box_openings
                     """);
             PreparedStatement update = local.prepareStatement(
                     "UPDATE merit_box_openings SET sync_uuid = ? WHERE id = ?")) {
            while (rows.next()) {
                long id = rows.getLong("id");
                List<String> cloudValues = cloudById.get(id);
                String cloudUuid = cloudUuidById.get(id);
                if (cloudValues == null || cloudUuid == null) continue;
                List<String> localValues = List.of(
                        value(rows.getObject("opening_date")),
                        value(rows.getObject("serial_no")),
                        value(rows.getObject("amount")),
                        value(rows.getObject("opener")),
                        value(rows.getObject("note")),
                        value(rows.getObject("category_code")),
                        value(rows.getObject("category_name")),
                        value(rows.getObject("created_by"))
                );
                if (Objects.equals(cloudValues, localValues)) {
                    update.setString(1, cloudUuid);
                    update.setLong(2, id);
                    update.addBatch();
                }
            }
            update.executeBatch();
        }
    }

    private String value(Object value) {
        return value == null ? "" : value.toString();
    }

    private void pushAuditTable(Connection local, Connection remote, String table, List<String> columns)
            throws SQLException {
        List<String> sourceColumns = new ArrayList<>();
        sourceColumns.add("sync_uuid");
        sourceColumns.addAll(columns);
        String names = String.join(", ", sourceColumns);
        List<String> placeholders = new ArrayList<>();
        placeholders.add("?::uuid");
        for (String column : columns) {
            placeholders.add("changed_at".equals(column) ? "?::timestamptz" : "?");
        }
        String sql = "INSERT INTO " + table + " (" + names + ") VALUES ("
                + String.join(", ", placeholders) + ") ON CONFLICT (sync_uuid) DO NOTHING";
        try (Statement query = local.createStatement();
             ResultSet rows = query.executeQuery("SELECT " + names + " FROM " + table);
             PreparedStatement insert = remote.prepareStatement(sql)) {
            int count = 0;
            while (rows.next()) {
                bindAuxiliaryRow(insert, rows, sourceColumns);
                insert.addBatch();
                if (++count % BATCH_SIZE == 0) insert.executeBatch();
            }
            if (count % BATCH_SIZE != 0) insert.executeBatch();
        }
    }

    private void bindAuxiliaryRow(PreparedStatement statement, ResultSet row, List<String> columns)
            throws SQLException {
        for (int index = 0; index < columns.size(); index++) {
            String column = columns.get(index);
            Object value = row.getObject(column);
            if ("created_at".equals(column) || "updated_at".equals(column) || "changed_at".equals(column)) {
                statement.setTimestamp(index + 1, toTimestamp(value));
            } else {
                statement.setObject(index + 1, value);
            }
        }
    }

    private static Map<String, List<String>> auditTableColumns() {
        Map<String, List<String>> tables = new LinkedHashMap<>();
        tables.put("app_user_audits", List.of("user_id", "action", "changed_by", "changed_at", "snapshot"));
        tables.put("dictionary_audits", List.of("target_table", "target_id", "action", "old_value", "new_value", "changed_by", "changed_at"));
        tables.put("donation_audits", List.of(
                "donation_id", "member_id", "action", "changed_by", "changed_at", "snapshot",
                "member_name_at_change", "before_recorded", "before_receipt_no", "before_donate_date",
                "before_amount", "before_donate_type", "before_creator", "after_recorded",
                "after_receipt_no", "after_donate_date", "after_amount", "after_donate_type",
                "after_creator", "reason", "supplement_receipt_no"));
        tables.put("donation_supplement_audits", List.of("supplement_id", "donation_id", "action", "changed_by", "changed_at", "snapshot"));
        tables.put("household_light_audits", List.of("target_table", "target_id", "action", "changed_by", "changed_at", "note"));
        tables.put("light_number_audits", List.of("light_number_id", "action", "old_status", "new_status", "changed_by", "changed_at", "detail"));
        tables.put("merit_category_audits", List.of("category_id", "action", "code", "name", "changed_by", "changed_at"));
        tables.put("system_settings_audits", List.of("setting_group", "setting_key", "old_value", "new_value", "changed_by", "changed_at"));
        return Map.copyOf(tables);
    }

    @Override
    public long pushLoginRecord(LoginRecordSyncRow row) {
        if (row == null) throw new IllegalArgumentException("登入紀錄不可為空");
        String sql = row.cloudId() == null ? """
                INSERT INTO login_records (
                    user_id, username, display_name, role_code, computer_name,
                    login_date, login_time, logout_date, logout_time, status
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """ : """
                INSERT INTO login_records (
                    id, user_id, username, display_name, role_code, computer_name,
                    login_date, login_time, logout_date, logout_time, status
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET
                    user_id = EXCLUDED.user_id, username = EXCLUDED.username,
                    display_name = EXCLUDED.display_name, role_code = EXCLUDED.role_code,
                    computer_name = EXCLUDED.computer_name, login_date = EXCLUDED.login_date,
                    login_time = EXCLUDED.login_time, logout_date = EXCLUDED.logout_date,
                    logout_time = EXCLUDED.logout_time, status = EXCLUDED.status
                RETURNING id
                """;
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            int i = 1;
            if (row.cloudId() != null) statement.setLong(i++, row.cloudId());
            statement.setObject(i++, row.userId());
            statement.setString(i++, row.username());
            statement.setString(i++, row.displayName());
            statement.setString(i++, row.roleCode());
            statement.setString(i++, row.computerName());
            statement.setString(i++, row.loginDate());
            statement.setString(i++, row.loginTime());
            statement.setString(i++, row.logoutDate());
            statement.setString(i++, row.logoutTime());
            statement.setString(i, row.status());
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new SQLException("雲端未回傳登入紀錄 ID");
                return result.getLong(1);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("上傳登入紀錄失敗。", ex);
        }
    }

    @Override
    public List<LoginRecordSyncRow> fetchLoginRecords() {
        String sql = """
                SELECT id, user_id, username, display_name, role_code, computer_name,
                       login_date, login_time, logout_date, logout_time, status
                FROM login_records ORDER BY id
                """;
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            List<LoginRecordSyncRow> rows = new ArrayList<>();
            while (result.next()) {
                rows.add(new LoginRecordSyncRow(result.getLong("id"),
                        result.getObject("user_id") == null ? null : ((Number) result.getObject("user_id")).intValue(), result.getString("username"),
                        result.getString("display_name"), result.getString("role_code"),
                        result.getString("computer_name"), result.getString("login_date"),
                        result.getString("login_time"), result.getString("logout_date"),
                        result.getString("logout_time"), result.getString("status")));
            }
            return rows;
        } catch (SQLException ex) {
            throw new IllegalStateException("下載登入紀錄失敗。", ex);
        }
    }

    private <T> void executeBatch(String sql, List<T> rows, StatementBinder<T> binder, String errorMessage) {
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            connection.setAutoCommit(false);
            try {
                int pending = 0;
                for (T row : rows) {
                    binder.bind(statement, row);
                    statement.addBatch();
                    pending++;
                    if (pending == BATCH_SIZE) {
                        statement.executeBatch();
                        statement.clearBatch();
                        pending = 0;
                    }
                }
                if (pending > 0) {
                    statement.executeBatch();
                }
                connection.commit();
            } catch (SQLException ex) {
                connection.rollback();
                throw ex;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException(errorMessage, ex);
        }
    }

    @FunctionalInterface
    private interface StatementBinder<T> {
        void bind(PreparedStatement statement, T row) throws SQLException;
    }

    @Override
    public void replaceAppUsers(List<AuthUserSyncRow> users) {
        try (Connection connection = openConnection()) {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("DELETE FROM app_users");
            }
            if (users == null || users.isEmpty()) {
                return;
            }
            String sql = """
                    INSERT INTO app_users (
                        id, username, display_name, password_hash, role_code, enabled,
                        created_by, created_at, updated_by, updated_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (username) DO UPDATE SET
                        display_name = EXCLUDED.display_name,
                        password_hash = EXCLUDED.password_hash,
                        role_code = EXCLUDED.role_code,
                        enabled = EXCLUDED.enabled,
                        created_by = EXCLUDED.created_by,
                        created_at = EXCLUDED.created_at,
                        updated_by = EXCLUDED.updated_by,
                        updated_at = EXCLUDED.updated_at
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                for (AuthUserSyncRow row : users) {
                    bindAuthUser(statement, row);
                    statement.executeUpdate();
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to replace app users.", ex);
        }
    }

    @Override
    public void updateUserPassword(String username, String passwordHash, String changedBy) {
        String sql = """
                UPDATE app_users
                SET password_hash = ?, updated_by = ?, updated_at = CURRENT_TIMESTAMP
                WHERE username = ? AND enabled = 1
                """;
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, passwordHash);
            statement.setString(2, changedBy);
            statement.setString(3, username);
            if (statement.executeUpdate() != 1) {
                throw new IllegalStateException("Neon 找不到啟用中的使用者：" + username);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("更新 Neon 密碼失敗。", ex);
        }
    }

    @Override
    public void replaceAppRoles(List<AppRole> roles) {
        try (Connection connection = openConnection()) {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("DELETE FROM app_users");
                statement.executeUpdate("DELETE FROM role_functions");
                statement.executeUpdate("DELETE FROM app_roles");
            }
            if (roles == null || roles.isEmpty()) {
                return;
            }
            String sql = """
                    INSERT INTO app_roles (role_code, role_name)
                    VALUES (?, ?)
                    ON CONFLICT (role_code) DO UPDATE SET
                        role_name = EXCLUDED.role_name
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                for (AppRole role : roles) {
                    statement.setString(1, role.getRoleCode());
                    statement.setString(2, role.getRoleName());
                    statement.executeUpdate();
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to replace app roles.", ex);
        }
    }

    @Override
    public void replaceAppFunctions(List<AppFunction> functions) {
        try (Connection connection = openConnection()) {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("DELETE FROM app_functions");
            }
            if (functions == null || functions.isEmpty()) {
                return;
            }
            String sql = """
                    INSERT INTO app_functions (function_code, function_name, enabled)
                    VALUES (?, ?, ?)
                    ON CONFLICT (function_code) DO UPDATE SET
                        function_name = EXCLUDED.function_name,
                        enabled = EXCLUDED.enabled
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                for (AppFunction function : functions) {
                    statement.setString(1, function.getFunctionCode());
                    statement.setString(2, function.getFunctionName());
                    statement.setInt(3, function.isEnabled() ? 1 : 0);
                    statement.executeUpdate();
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to replace app functions.", ex);
        }
    }

    @Override
    public void replaceRoleFunctions(List<RoleFunctionSyncRow> roleFunctions) {
        try (Connection connection = openConnection()) {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("DELETE FROM role_functions");
            }
            if (roleFunctions == null || roleFunctions.isEmpty()) {
                return;
            }
            String sql = """
                    INSERT INTO role_functions (role_code, function_code)
                    VALUES (?, ?)
                    ON CONFLICT (role_code, function_code) DO NOTHING
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                for (RoleFunctionSyncRow row : roleFunctions) {
                    statement.setString(1, row.getRoleCode());
                    statement.setString(2, row.getFunctionCode());
                    statement.executeUpdate();
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to replace role functions.", ex);
        }
    }

    @Override
    public List<AuthUserSyncRow> fetchAppUsers() {
        try (Connection connection = openConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("""
                     SELECT id, username, display_name, password_hash, role_code, enabled,
                            created_by, created_at, updated_by, updated_at
                     FROM app_users
                     ORDER BY id
                     """)) {
            List<AuthUserSyncRow> rows = new ArrayList<>();
            while (resultSet.next()) {
                rows.add(new AuthUserSyncRow(
                        resultSet.getInt("id"),
                        resultSet.getString("username"),
                        resultSet.getString("display_name"),
                        resultSet.getString("password_hash"),
                        resultSet.getString("role_code"),
                        resultSet.getInt("enabled") == 1,
                        resultSet.getString("created_by"),
                        timestampToString(resultSet.getTimestamp("created_at")),
                        resultSet.getString("updated_by"),
                        timestampToString(resultSet.getTimestamp("updated_at"))
                ));
            }
            return rows;
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to fetch app users.", ex);
        }
    }

    @Override
    public List<AppRole> fetchAppRoles() {
        try (Connection connection = openConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT role_code, role_name FROM app_roles ORDER BY role_code")) {
            List<AppRole> roles = new ArrayList<>();
            while (resultSet.next()) {
                roles.add(new AppRole(resultSet.getString("role_code"), resultSet.getString("role_name")));
            }
            return roles;
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to fetch app roles.", ex);
        }
    }

    @Override
    public List<AppFunction> fetchAppFunctions() {
        try (Connection connection = openConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT function_code, function_name, enabled FROM app_functions ORDER BY function_code")) {
            List<AppFunction> functions = new ArrayList<>();
            while (resultSet.next()) {
                functions.add(new AppFunction(
                        resultSet.getString("function_code"),
                        resultSet.getString("function_name"),
                        resultSet.getInt("enabled") == 1
                ));
            }
            return functions;
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to fetch app functions.", ex);
        }
    }

    @Override
    public List<RoleFunctionSyncRow> fetchRoleFunctions() {
        try (Connection connection = openConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT role_code, function_code FROM role_functions ORDER BY role_code, function_code")) {
            List<RoleFunctionSyncRow> rows = new ArrayList<>();
            while (resultSet.next()) {
                rows.add(new RoleFunctionSyncRow(resultSet.getString("role_code"), resultSet.getString("function_code")));
            }
            return rows;
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to fetch role functions.", ex);
        }
    }

    @Override
    public List<MeritCategory> fetchMeritCategories() {
        try (Connection connection = openConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT id, code, name, is_delete FROM merit_categories ORDER BY id")) {
            List<MeritCategory> categories = new ArrayList<>();
            while (resultSet.next()) {
                categories.add(new MeritCategory(
                        resultSet.getLong("id"),
                        resultSet.getString("code"),
                        resultSet.getString("name"),
                        resultSet.getInt("is_delete") == 1
                ));
            }
            return categories;
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to fetch merit categories.", ex);
        }
    }

    @Override
    public List<MeritBoxOpening> fetchMeritBoxOpenings() {
        try (Connection connection = openConnection();
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("""
                     SELECT id, opening_date, serial_no, amount, opener, note, category_code,
                            category_name, created_by, created_at, sync_uuid
                     FROM merit_box_openings
                     ORDER BY opening_date, id
                     """)) {
            List<MeritBoxOpening> openings = new ArrayList<>();
            while (resultSet.next()) {
                openings.add(new MeritBoxOpening(
                        resultSet.getLong("id"),
                        LocalDate.parse(resultSet.getString("opening_date")),
                        resultSet.getString("serial_no"),
                        resultSet.getLong("amount"),
                        resultSet.getString("opener"),
                        resultSet.getString("note"),
                        resultSet.getString("category_code"),
                        resultSet.getString("category_name"),
                        resultSet.getString("created_by"),
                        parseLocalDateTime(resultSet.getString("created_at")),
                        resultSet.getString("sync_uuid")
                ));
            }
            return openings;
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to fetch merit box openings.", ex);
        }
    }

    @Override
    public void replaceMeritCategories(List<MeritCategory> categories) {
        try (Connection connection = openConnection();
             PreparedStatement insert = connection.prepareStatement("""
                     INSERT INTO merit_categories (
                         id, code, name, is_delete, created_by, created_at, updated_by, updated_at
                     )
                     VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                     ON CONFLICT (code) DO UPDATE SET
                         name = excluded.name,
                         is_delete = excluded.is_delete,
                         created_by = excluded.created_by,
                         created_at = excluded.created_at,
                         updated_by = excluded.updated_by,
                         updated_at = excluded.updated_at
                     """)) {
            if (categories == null) {
                return;
            }
            for (MeritCategory category : categories) {
                insert.setObject(1, category.getId());
                insert.setString(2, category.getCode());
                insert.setString(3, category.getName());
                insert.setInt(4, category.isDeleted() ? 1 : 0);
                insert.setString(5, "SYNC");
                insert.setTimestamp(6, Timestamp.valueOf(LocalDateTime.now()));
                insert.setString(7, null);
                insert.setTimestamp(8, null);
                insert.addBatch();
            }
            insert.executeBatch();
        } catch (SQLException ex) {
            System.out.println(">>"+ex);
            throw new IllegalStateException("Failed to replace merit categories.", ex);
        }
    }

    @Override
    public void replaceMeritBoxOpenings(List<MeritBoxOpening> openings) {
        try (Connection connection = openConnection();
             Statement delete = connection.createStatement();
             PreparedStatement insert = connection.prepareStatement("""
                     INSERT INTO merit_box_openings (
                         id, opening_date, serial_no, amount, opener, note,
                         category_code, category_name, created_by, created_at, sync_uuid
                     ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::uuid)
                     """)) {
            if (openings == null) {
                return;
            }
            delete.executeUpdate("DELETE FROM merit_box_openings");
            for (MeritBoxOpening opening : openings) {
                insert.setObject(1, opening.id());
                insert.setString(2, opening.openingDate() == null ? null : opening.openingDate().toString());
                insert.setString(3, opening.serialNo());
                insert.setLong(4, opening.amount());
                insert.setString(5, opening.opener());
                insert.setString(6, opening.note());
                insert.setString(7, opening.categoryCode());
                insert.setString(8, opening.categoryName());
                insert.setString(9, opening.createdBy());
                insert.setTimestamp(10, opening.createdAt() == null ? null : Timestamp.valueOf(opening.createdAt()));
                insert.setString(11, opening.syncUuid());
                insert.addBatch();
            }
            insert.executeBatch();
        } catch (SQLException ex) {
            System.out.println(">>>"+ex);
            throw new IllegalStateException("Failed to replace merit box openings.", ex);
        }
    }

    private Connection openConnection() throws SQLException {
        try {
            Class.forName("org.postgresql.Driver");
        } catch (ClassNotFoundException ex) {
            throw new IllegalStateException("PostgreSQL driver not found.", ex);
        }
        return DriverManager.getConnection(jdbcUrl, username, password);
    }

    private List<LightMember> fetchMembers(Connection connection, String sinceToken) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT * FROM light_members");
        List<Object> params = new ArrayList<>();
        if (sinceToken != null && !sinceToken.isBlank()) {
            sql.append(" WHERE updated_at > ?::timestamptz");
            params.add(sinceToken);
        }
        sql.append(" ORDER BY updated_at ASC NULLS FIRST, id ASC");
        List<LightMember> members = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql.toString())) {
            bindParams(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    members.add(mapMember(resultSet));
                }
            }
        }
        return members;
    }

    private List<Donation> fetchDonations(Connection connection, String sinceToken) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT * FROM donations");
        List<Object> params = new ArrayList<>();
        if (sinceToken != null && !sinceToken.isBlank()) {
            sql.append(" WHERE updated_at > ?::timestamptz");
            params.add(sinceToken);
        }
        sql.append(" ORDER BY updated_at ASC NULLS FIRST, id ASC");
        List<Donation> donations = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql.toString())) {
            bindParams(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    donations.add(mapDonation(resultSet));
                }
            }
        }
        return donations;
    }

    private List<LightNumberSyncRow> fetchLightNumbers(Connection connection, String sinceToken) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT * FROM light_numbers");
        List<Object> params = new ArrayList<>();
        if (sinceToken != null && !sinceToken.isBlank()) {
            sql.append(" WHERE updated_at > ?::timestamptz");
            params.add(sinceToken);
        }
        sql.append(" ORDER BY updated_at ASC NULLS FIRST, id ASC");
        List<LightNumberSyncRow> rows = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql.toString())) {
            bindParams(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    rows.add(mapLightNumber(resultSet));
                }
            }
        }
        return rows;
    }

    private List<HouseholdLightSyncRow> fetchHouseholdLightRecords(Connection connection, String sinceToken) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT * FROM household_light_records");
        List<Object> params = new ArrayList<>();
        if (sinceToken != null && !sinceToken.isBlank()) {
            sql.append(" WHERE updated_at > ?::timestamptz");
            params.add(sinceToken);
        }
        sql.append(" ORDER BY updated_at ASC NULLS FIRST, id ASC");
        List<HouseholdLightSyncRow> rows = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql.toString())) {
            bindParams(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    rows.add(mapHouseholdLight(resultSet));
                }
            }
        }
        return rows;
    }

    private List<DonationSupplementSyncRow> fetchDonationSupplements(Connection connection, String sinceToken) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT * FROM donation_supplements");
        List<Object> params = new ArrayList<>();
        if (sinceToken != null && !sinceToken.isBlank()) {
            sql.append(" WHERE updated_at > ?::timestamptz");
            params.add(sinceToken);
        }
        sql.append(" ORDER BY updated_at ASC NULLS FIRST, id ASC");
        List<DonationSupplementSyncRow> rows = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql.toString())) {
            bindParams(statement, params);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    rows.add(mapDonationSupplement(resultSet));
                }
            }
        }
        return rows;
    }

    private String latestToken(
            List<LightMember> members,
            List<Donation> donations,
            List<LightNumberSyncRow> lightNumbers,
            List<HouseholdLightSyncRow> householdLightRecords,
            List<DonationSupplementSyncRow> donationSupplements,
            String fallback
    ) {
        String latest = fallback;
        for (LightMember member : members) {
            latest = latestToken(latest, member.getUpdatedAt());
        }
        for (Donation donation : donations) {
            latest = latestToken(latest, donation.getUpdatedAt());
        }
        for (LightNumberSyncRow row : lightNumbers) {
            latest = latestToken(latest, row.getUpdatedAt());
        }
        for (HouseholdLightSyncRow row : householdLightRecords) {
            latest = latestToken(latest, row.getUpdatedAt());
        }
        for (DonationSupplementSyncRow row : donationSupplements) {
            latest = latestToken(latest, row.getUpdatedAt());
        }
        return latest;
    }

    private String latestToken(String current, String candidate) {
        if (candidate == null || candidate.isBlank()) {
            return current;
        }
        if (current == null || current.isBlank()) {
            return candidate;
        }
        return candidate.compareTo(current) > 0 ? candidate : current;
    }

    private void bindParams(PreparedStatement statement, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            statement.setObject(i + 1, params.get(i));
        }
    }

    private void bindMember(PreparedStatement statement, LightMember member) throws SQLException {
        statement.setString(1, member.getUuid());
        statement.setString(2, member.getName());
        statement.setString(3, member.getPhone());
        statement.setString(4, member.getCity());
        statement.setString(5, member.getDist());
        statement.setString(6, member.getAddress());
        statement.setString(7, member.getZipCode());
        statement.setString(8, member.getBirthDate());
        statement.setString(9, member.getLunarBirthDate());
        statement.setObject(10, member.getAge());
        statement.setString(11, member.getZodiac());
        statement.setString(12, member.getZodiacYear());
        statement.setString(13, member.getBirthTime());
        statement.setString(14, member.getNote());
        statement.setString(15, member.getContactPerson());
        statement.setString(16, member.getIdNumber());
        statement.setObject(17, member.getSortOrder());
        statement.setObject(18, member.getDing());
        statement.setObject(19, member.getKou());
        statement.setString(20, member.getIsMail());
        statement.setString(21, member.getGender());
        statement.setObject(22, member.getDeletedAt() != null ? 1 : 0);
        statement.setTimestamp(23, toTimestamp(member.getUpdatedAt()));
        statement.setTimestamp(24, toTimestamp(member.getDeletedAt()));
        statement.setObject(25, member.getVersion());
        statement.setString(26, member.getDeviceId());
        statement.setString(27, member.getSyncStatus());
    }

    private void bindDonation(PreparedStatement statement, Donation donation) throws SQLException {
        statement.setString(1, donation.getUuid());
        statement.setObject(2, donation.getMemberId());
        statement.setString(3, donation.getReceiptNo());
        statement.setString(4, donation.getDonateDate());
        statement.setString(5, donation.getExtraNo());
        statement.setObject(6, donation.getAmount());
        statement.setString(7, donation.getSummary());
        statement.setString(8, donation.getDonateNote());
        statement.setString(9, donation.getOtherNote());
        statement.setString(10, donation.getDonorNo());
        statement.setString(11, donation.getLightNo());
        statement.setObject(12, donation.getShouldPay());
        statement.setString(13, donation.getDonateType());
        statement.setString(14, donation.getCreator());
        statement.setObject(15, donation.getDeletedAt() != null ? 1 : 0);
        statement.setTimestamp(16, toTimestamp(donation.getUpdatedAt()));
        statement.setTimestamp(17, toTimestamp(donation.getDeletedAt()));
        statement.setObject(18, donation.getVersion());
        statement.setString(19, donation.getDeviceId());
        statement.setString(20, donation.getSyncStatus());
    }

    private void bindLightNumber(PreparedStatement statement, LightNumberSyncRow row) throws SQLException {
        statement.setObject(1, row.getId());
        statement.setString(2, row.getManagementType());
        statement.setString(3, row.getLightType());
        statement.setObject(4, row.getSerialNumber());
        statement.setObject(5, row.getMemberId());
        statement.setString(6, row.getPrincipalName());
        statement.setString(7, row.getStatus());
        statement.setString(8, row.getCreatedBy());
        statement.setTimestamp(9, toTimestamp(row.getCreatedAt()));
        statement.setString(10, row.getUpdatedBy());
        statement.setTimestamp(11, toTimestamp(row.getUpdatedAt()));
        statement.setTimestamp(12, toTimestamp(row.getRegisteredAt()));
        statement.setString(13, row.getDeletedBy());
        statement.setTimestamp(14, toTimestamp(row.getDeletedAt()));
    }

    private void bindHouseholdLight(PreparedStatement statement, HouseholdLightSyncRow row) throws SQLException {
        statement.setObject(1, row.getId());
        statement.setObject(2, row.getMemberId());
        statement.setObject(3, row.getLightTypeId());
        statement.setObject(4, row.getRocYear());
        statement.setString(5, row.getLightNo());
        statement.setString(6, row.getNote());
        statement.setString(7, row.getCreatedBy());
        statement.setTimestamp(8, toTimestamp(row.getCreatedAt()));
        statement.setString(9, row.getUpdatedBy());
        statement.setTimestamp(10, toTimestamp(row.getUpdatedAt()));
    }

    private void bindDonationSupplement(PreparedStatement statement, DonationSupplementSyncRow row) throws SQLException {
        statement.setObject(1, row.getId());
        statement.setObject(2, row.getDonationId());
        statement.setString(3, row.getSupplementDate());
        statement.setString(4, row.getSupplementNo());
        statement.setString(5, row.getSourceType());
        statement.setString(6, row.getCreatedBy());
        statement.setTimestamp(7, toTimestamp(row.getCreatedAt()));
        statement.setString(8, row.getUpdatedBy());
        statement.setTimestamp(9, toTimestamp(row.getUpdatedAt()));
        statement.setObject(10, row.getDeleted() == null ? 0 : row.getDeleted());
    }

    private void bindAuthUser(PreparedStatement statement, AuthUserSyncRow row) throws SQLException {
        statement.setObject(1, row.getId());
        statement.setString(2, row.getUsername());
        statement.setString(3, row.getDisplayName());
        statement.setString(4, row.getPasswordHash());
        statement.setString(5, row.getRoleCode());
        statement.setInt(6, row.isEnabled() ? 1 : 0);
        statement.setString(7, row.getCreatedBy());
        statement.setTimestamp(8, toTimestamp(row.getCreatedAt()));
        statement.setString(9, row.getUpdatedBy());
        statement.setTimestamp(10, toTimestamp(row.getUpdatedAt()));
    }

    private Timestamp toTimestamp(String value) {
        LocalDateTime parsed = SyncTimestamp.parse(value);
        return parsed == null ? null : Timestamp.valueOf(parsed);
    }

    private Timestamp toTimestamp(Object value) throws SQLException {
        if (value == null) return null;
        if (value instanceof Timestamp timestamp) return timestamp;
        if (value instanceof java.util.Date date) return new Timestamp(date.getTime());
        String raw = value.toString().trim();
        if (raw.isEmpty()) return null;
        try {
            if (raw.matches("-?\\d{13}")) return Timestamp.from(Instant.ofEpochMilli(Long.parseLong(raw)));
            if (raw.matches("-?\\d{10}")) return Timestamp.from(Instant.ofEpochSecond(Long.parseLong(raw)));
            try {
                return Timestamp.from(OffsetDateTime.parse(raw).toInstant());
            } catch (RuntimeException ignored) {
                // SQLite commonly stores timestamps without a zone; interpret those as UTC.
            }
            String normalized = raw.replace('T', ' ');
            try {
                return Timestamp.from(LocalDateTime.parse(normalized, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                        .toInstant(ZoneOffset.UTC));
            } catch (RuntimeException ignored) {
                LocalDateTime parsed = SyncTimestamp.parse(raw);
                if (parsed != null) return Timestamp.from(parsed.toInstant(ZoneOffset.UTC));
            }
        } catch (RuntimeException ex) {
            throw new SQLException("無法解析同步時間欄位：" + raw, ex);
        }
        throw new SQLException("無法解析同步時間欄位：" + raw);
    }

    private LocalDateTime parseLocalDateTime(String value) {
        return SyncTimestamp.parse(value);
    }

    private String timestampToString(Timestamp timestamp) {
        if (timestamp == null) {
            return null;
        }
        return timestamp.toLocalDateTime().format(LOCAL_TIMESTAMP_FORMATTER);
    }

    private LightMember mapMember(ResultSet resultSet) throws SQLException {
        LightMember member = new LightMember();
        member.setId(resultSet.getInt("id"));
        member.setName(resultSet.getString("name"));
        member.setPhone(resultSet.getString("phone"));
        member.setCity(resultSet.getString("city"));
        member.setDist(resultSet.getString("dist"));
        member.setAddress(resultSet.getString("address"));
        member.setZipCode(resultSet.getString("zip_code"));
        member.setBirthDate(resultSet.getString("birth_date"));
        member.setLunarBirthDate(resultSet.getString("lunar_birth_date"));
        member.setAge((Integer) resultSet.getObject("age"));
        member.setZodiac(resultSet.getString("zodiac"));
        member.setZodiacYear(resultSet.getString("zodiac_year"));
        member.setBirthTime(resultSet.getString("birth_time"));
        member.setNote(resultSet.getString("note"));
        member.setContactPerson(resultSet.getString("contact_person"));
        member.setIdNumber(resultSet.getString("id_number"));
        member.setSortOrder((Integer) resultSet.getObject("sort_order"));
        member.setDing((Integer) resultSet.getObject("ding"));
        member.setKou((Integer) resultSet.getObject("kou"));
        member.setIsMail(resultSet.getString("is_mail"));
        member.setGender(resultSet.getString("gender"));
        member.setUuid(resultSet.getString("uuid"));
        member.setUpdatedAt(resultSet.getString("updated_at"));
        member.setDeletedAt(resultSet.getString("deleted_at"));
        member.setVersion((Integer) resultSet.getObject("version"));
        member.setDeviceId(resultSet.getString("device_id"));
        member.setSyncStatus(resultSet.getString("sync_status"));
        return member;
    }

    private Donation mapDonation(ResultSet resultSet) throws SQLException {
        Donation donation = new Donation();
        donation.setId(resultSet.getInt("id"));
        donation.setMemberId(resultSet.getInt("member_id"));
        donation.setReceiptNo(resultSet.getString("receipt_no"));
        donation.setDonateDate(resultSet.getString("donate_date"));
        donation.setExtraNo(resultSet.getString("extra_no"));
        donation.setAmount((Integer) resultSet.getObject("amount"));
        donation.setSummary(resultSet.getString("summary"));
        donation.setDonateNote(resultSet.getString("donate_note"));
        donation.setOtherNote(resultSet.getString("other_note"));
        donation.setDonorNo(resultSet.getString("donor_no"));
        donation.setLightNo(resultSet.getString("light_no"));
        donation.setShouldPay((Integer) resultSet.getObject("should_pay"));
        donation.setDonateType(resultSet.getString("donate_type"));
        donation.setCreator(resultSet.getString("creator"));
        donation.setUuid(resultSet.getString("uuid"));
        donation.setUpdatedAt(resultSet.getString("updated_at"));
        donation.setDeletedAt(resultSet.getString("deleted_at"));
        donation.setVersion((Integer) resultSet.getObject("version"));
        donation.setDeviceId(resultSet.getString("device_id"));
        donation.setSyncStatus(resultSet.getString("sync_status"));
        return donation;
    }

    private LightNumberSyncRow mapLightNumber(ResultSet resultSet) throws SQLException {
        LightNumberSyncRow row = new LightNumberSyncRow();
        row.setId(resultSet.getInt("id"));
        row.setManagementType(resultSet.getString("management_type"));
        row.setLightType(resultSet.getString("light_type"));
        row.setSerialNumber(resultSet.getInt("serial_number"));
        int memberId = resultSet.getInt("member_id");
        row.setMemberId(resultSet.wasNull() ? null : memberId);
        row.setPrincipalName(resultSet.getString("principal_name"));
        row.setStatus(resultSet.getString("status"));
        row.setCreatedBy(resultSet.getString("created_by"));
        row.setCreatedAt(resultSet.getString("created_at"));
        row.setUpdatedBy(resultSet.getString("updated_by"));
        row.setUpdatedAt(resultSet.getString("updated_at"));
        row.setRegisteredAt(resultSet.getString("registered_at"));
        row.setDeletedBy(resultSet.getString("deleted_by"));
        row.setDeletedAt(resultSet.getString("deleted_at"));
        return row;
    }

    private HouseholdLightSyncRow mapHouseholdLight(ResultSet resultSet) throws SQLException {
        HouseholdLightSyncRow row = new HouseholdLightSyncRow();
        row.setId(resultSet.getInt("id"));
        row.setMemberId(resultSet.getInt("member_id"));
        row.setLightTypeId(resultSet.getInt("light_type_id"));
        row.setRocYear(resultSet.getInt("roc_year"));
        row.setLightNo(resultSet.getString("light_no"));
        row.setNote(resultSet.getString("note"));
        row.setCreatedBy(resultSet.getString("created_by"));
        row.setCreatedAt(resultSet.getString("created_at"));
        row.setUpdatedBy(resultSet.getString("updated_by"));
        row.setUpdatedAt(resultSet.getString("updated_at"));
        return row;
    }

    private DonationSupplementSyncRow mapDonationSupplement(ResultSet resultSet) throws SQLException {
        DonationSupplementSyncRow row = new DonationSupplementSyncRow();
        row.setId(resultSet.getInt("id"));
        row.setDonationId(resultSet.getInt("donation_id"));
        row.setSupplementDate(resultSet.getString("supplement_date"));
        row.setSupplementNo(resultSet.getString("supplement_no"));
        row.setSourceType(resultSet.getString("source_type"));
        row.setCreatedBy(resultSet.getString("created_by"));
        row.setCreatedAt(resultSet.getString("created_at"));
        row.setUpdatedBy(resultSet.getString("updated_by"));
        row.setUpdatedAt(resultSet.getString("updated_at"));
        row.setDeleted(resultSet.getInt("is_deleted"));
        return row;
    }
}
