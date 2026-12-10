package tw.org.il.dongsheng.templeapp.sync;

import tw.org.il.dongsheng.templeapp.model.CustomChar;
import tw.org.il.dongsheng.templeapp.model.DictionaryItem;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteDatabaseManager;
import tw.org.il.dongsheng.templeapp.repository.sqlite.SQLiteDictionaryRepository;

import java.sql.SQLException;
import java.util.Properties;

public final class ReferenceDataSyncService {
    private ReferenceDataSyncService() {
    }

    public static void publish(DictionaryItem item, String changedBy,
                               SQLiteDictionaryRepository localRepository, boolean newItem) throws SQLException {
        int localId = item.getId();
        int cloudId = gateway().pushDictionaryItem(item, changedBy, newItem);
        if (localId != cloudId) {
            localRepository.reassignItemId(localId, cloudId);
            item.setId(cloudId);
        }
    }

    public static void refreshDictionary(SQLiteDatabaseManager databaseManager) throws SQLException {
        gateway().pullDictionaryItems(databaseManager);
    }

    public static void syncCustomChars(SQLiteDatabaseManager databaseManager) throws SQLException {
        gateway().syncCustomChars(databaseManager);
    }

    public static void publishCustomChar(CustomChar customChar) throws SQLException {
        gateway().pushCustomChar(customChar);
    }

    private static PostgresRemoteSyncGateway gateway() throws SQLException {
        Properties properties = SyncConfig.load();
        if (!SyncConfig.hasRequiredSettings(properties)) {
            throw new SQLException("尚未設定雲端同步連線");
        }
        return new PostgresRemoteSyncGateway(
                properties.getProperty("sync.remote.jdbcUrl"),
                properties.getProperty("sync.remote.username"),
                properties.getProperty("sync.remote.password")
        );
    }
}
