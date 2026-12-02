package tw.org.il.dongsheng.templeapp.util;

import java.util.prefs.Preferences;

/** Local print-related preferences for this workstation. */
public final class PrintPreferences {
    private static final Preferences PREFERENCES = Preferences.userNodeForPackage(PrintPreferences.class);
    private static final String PREVIEW_KEY = "print.preview.enabled";
    private static final String RECEIPT_KEY = "print.receipt.enabled";

    private PrintPreferences() {
    }

    public static boolean isPreviewEnabled() {
        return PREFERENCES.getBoolean(PREVIEW_KEY, true);
    }

    public static void setPreviewEnabled(boolean enabled) {
        PREFERENCES.putBoolean(PREVIEW_KEY, enabled);
    }

    public static boolean isReceiptEnabled() {
        return PREFERENCES.getBoolean(RECEIPT_KEY, true);
    }

    public static void setReceiptEnabled(boolean enabled) {
        PREFERENCES.putBoolean(RECEIPT_KEY, enabled);
    }
}
