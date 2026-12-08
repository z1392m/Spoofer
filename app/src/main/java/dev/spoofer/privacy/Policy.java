package dev.spoofer.privacy;

final class Policy {
    static final String GROUP = "privacy";
    static final String ENABLED = "enabled";
    static final String OWN_PACKAGE = "dev.spoofer.privacy";

    // Rules of Survival Legacy — the target we are bypassing.
    // No compatibility exclusion. All hooks apply normally.
    static final String TARGET_PACKAGE = "net.roslegacy.prod";

    static final String[] KEYS = {
        "gsf_id", "advertising_id", "app_set_id", "drm_id",
        "manufacturer_code", "type_allocation", "phone_number", "serial",
        "carrier", "wifi_identity", "bluetooth_identity", "wifi_scan",
        "udid"
    };
    static final String[] LABELS = {
        "Google Services Framework ID", "Advertising ID", "App Set ID",
        "Media DRM ID", "Manufacturer code", "Type allocation code", "Phone number",
        "Hardware serial", "Carrier details", "Wi-Fi identity", "Bluetooth adapter identity",
        "Wi-Fi scan results",
        "UDID / Android ID randomize"
    };
    static final String[] DETAILS = {
        "Redact explicit android_id queries",
        "Use the standard zeroed advertising ID", "Suppress the public App Set identifier",
        "Redact the deviceUniqueId byte array", "Suppress exposed manufacturer code",
        "Suppress exposed TAC values", "Hide readable line and subscription numbers",
        "Redact Build.getSerial()", "Suppress carrier names and operator codes",
        "Mask SSID, BSSID and Wi-Fi MAC", "Mask local adapter name and MAC",
        "Return an empty scan list, not invented networks",
        "Inject a stable random Android ID, Build serial, and MediaDrm device ID per scoped app. " +
        "Each app sees its own unique but consistent fake UDID across launches. " +
        "Overrides the 'serial' and 'drm_id' toggles when both are on."
    };

    private Policy() {}

    // Compatibility exclusion removed — net.roslegacy.prod is the target.
    // All hooks and profiles apply to it like any other scoped package.
    static boolean compatibilityExcluded(String name) {
        return false;
    }

    static boolean eligible(String name, int uid, boolean system) {
        return name != null && !name.isEmpty() && !OWN_PACKAGE.equals(name)
            && !"android".equals(name) && !"system".equals(name)
            && uid >= 10000 && !system;
    }
}
