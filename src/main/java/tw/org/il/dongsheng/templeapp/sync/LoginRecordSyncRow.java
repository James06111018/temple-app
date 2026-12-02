package tw.org.il.dongsheng.templeapp.sync;

public record LoginRecordSyncRow(
        Long cloudId,
        Integer userId,
        String username,
        String displayName,
        String roleCode,
        String computerName,
        String loginDate,
        String loginTime,
        String logoutDate,
        String logoutTime,
        String status
) { }
