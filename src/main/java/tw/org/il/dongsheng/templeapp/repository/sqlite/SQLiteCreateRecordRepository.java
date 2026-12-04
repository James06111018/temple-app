package tw.org.il.dongsheng.templeapp.repository.sqlite;

import tw.org.il.dongsheng.templeapp.model.CreateRecord;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Builds the create-record view directly from light_members. */
public class SQLiteCreateRecordRepository {
    private static final ZoneId TAIPEI = ZoneId.of("Asia/Taipei");
    private static final DateTimeFormatter DATABASE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
    private final SQLiteDatabaseManager databaseManager;

    public SQLiteCreateRecordRepository() {
        this(SQLiteDatabaseManager.getInstance());
    }

    SQLiteCreateRecordRepository(SQLiteDatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public List<CreateRecord> findByMemberId(int memberId) {
        return query("WHERE id = ?", statement -> statement.setInt(1, memberId), null, null, null);
    }

    public List<CreateRecord> findByDateRange(LocalDate start, LocalDate end) {
        return query("", statement -> { }, start, end, null);
    }

    public List<CreateRecord> findByName(String keyword) {
        String normalized = keyword == null ? "" : keyword.trim();
        return query("WHERE name LIKE ?", statement -> statement.setString(1, "%" + normalized + "%"), null, null, normalized);
    }

    private List<CreateRecord> query(String where, StatementBinder binder, LocalDate start, LocalDate end, String nameFilter) {
        String sql = "SELECT id, name, phone, city, dist, address, zip_code, birth_date, lunar_birth_date, "
                + "zodiac, zodiac_year, birth_time, note, id_number, sort_order, is_mail, gender, "
                + "is_deleted, created_at, updated_at, deleted_at FROM light_members " + where;
        List<CreateRecord> records = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    if (nameFilter != null && !value(rows, "name").contains(nameFilter)) continue;
                    CreateRecord record = toRecord(rows);
                    LocalDate recordDate = parseDisplayDate(record.date());
                    if (start != null && (recordDate.isBefore(start) || recordDate.isAfter(end))) continue;
                    records.add(record);
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("查詢建檔記錄失敗", ex);
        }
        records.sort(Comparator.comparing((CreateRecord row) -> parseDisplayDate(row.date()))
                .thenComparing(CreateRecord::time).thenComparing(CreateRecord::memberNumber));
        return records;
    }

    private CreateRecord toRecord(ResultSet row) throws SQLException {
        int deleted = row.getInt("is_deleted");
        String createdAt = row.getString("created_at");
        String updatedAt = row.getString("updated_at");
        String deletedAt = row.getString("deleted_at");

        String status;
        String eventAt;
        if (deleted == 1 || deleted == 2) {
            status = deleted == 2 ? "歿" : "刪除";
            eventAt = firstNonBlank(deletedAt, updatedAt, createdAt);
        } else if (sameTimestamp(createdAt, updatedAt)) {
            status = "新增";
            eventAt = firstNonBlank(createdAt, updatedAt);
        } else {
            status = "存檔";
            eventAt = firstNonBlank(updatedAt, createdAt);
        }

        LocalDateTime changedAt = parseDateTime(eventAt);
        String address = value(row, "city") + value(row, "dist") + value(row, "address");
        return new CreateRecord(
                row.getLong("id"),
                formatRocDate(changedAt.toLocalDate()),
                changedAt.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")),
                status,
                "",
                String.format(Locale.ROOT, "%07d", row.getLong("id")),
                value(row, "name"),
                value(row, "birth_date"),
                value(row, "lunar_birth_date"),
                value(row, "zodiac"),
                value(row, "zodiac_year"),
                value(row, "birth_time"),
                value(row, "gender"),
                address,
                value(row, "phone"),
                value(row, "zip_code"),
                value(row, "is_mail"),
                value(row, "note"),
                "",
                value(row, "id_number"),
                formatSortOrder(row.getString("sort_order"))
        );
    }

    private static boolean sameTimestamp(String first, String second) {
        return first != null && !first.isBlank() && second != null && !second.isBlank()
                && parseDateTime(first).equals(parseDateTime(second));
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) if (value != null && !value.isBlank()) return value;
        return null;
    }

    private static LocalDateTime parseDateTime(String text) {
        if (text == null || text.isBlank()) return LocalDateTime.now(TAIPEI);
        try {
            if (text.matches("-?\\d{13}")) return LocalDateTime.ofInstant(Instant.ofEpochMilli(Long.parseLong(text)), TAIPEI);
            if (text.matches("-?\\d{10}")) return LocalDateTime.ofInstant(Instant.ofEpochSecond(Long.parseLong(text)), TAIPEI);
            try {
                return OffsetDateTime.parse(text).atZoneSameInstant(TAIPEI).toLocalDateTime();
            } catch (DateTimeParseException ignored) { }
            String normalized = text.replace(' ', 'T');
            try {
                return LocalDateTime.parse(normalized, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                        .atOffset(ZoneOffset.UTC).atZoneSameInstant(TAIPEI).toLocalDateTime();
            } catch (DateTimeParseException ignored) { }
            return LocalDateTime.parse(text, DATABASE_TIME).atOffset(ZoneOffset.UTC)
                    .atZoneSameInstant(TAIPEI).toLocalDateTime();
        } catch (RuntimeException ex) {
            return LocalDateTime.now(TAIPEI);
        }
    }

    private static LocalDate parseDisplayDate(String text) {
        String[] parts = text.split("\\.");
        return LocalDate.of(Integer.parseInt(parts[0]) + 1911, Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }

    private static String formatRocDate(LocalDate date) {
        return String.format(Locale.ROOT, "%03d.%02d.%02d", date.getYear() - 1911, date.getMonthValue(), date.getDayOfMonth());
    }

    private static String formatSortOrder(String sortOrder) {
        if (sortOrder == null || sortOrder.isBlank()) return "";
        try {
            return String.format(Locale.ROOT, "%03d", Integer.parseInt(sortOrder));
        } catch (NumberFormatException ex) {
            return sortOrder;
        }
    }

    private static String value(ResultSet row, String column) throws SQLException {
        String value = row.getString(column);
        return value == null ? "" : value;
    }

    private interface StatementBinder {
        void bind(PreparedStatement statement) throws SQLException;
    }
}
