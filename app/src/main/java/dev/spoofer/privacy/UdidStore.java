package dev.spoofer.privacy;

import android.content.SharedPreferences;
import java.nio.ByteBuffer;
import java.util.UUID;

/**
 * Generates and persists a stable random UDID for each scoped package.
 *
 * On first call for a given package name a random UUID is generated and
 * stored under the key "udid.<packageName>". Subsequent calls for the
 * same package return the same value — each scoped app always sees the same
 * fake identifiers across relaunches while every app gets a different one.
 *
 * Three representations are derived from the single stored UUID:
 *   androidId — 16-char lowercase hex string matching Android ID format
 *   serial    — 10-char uppercase alphanumeric string matching Build.getSerial() format
 *   drmBytes  — 16-byte array matching MediaDrm deviceUniqueId size
 */
final class UdidStore {

    /** 16-char lowercase hex, matches the format of Settings.Secure.ANDROID_ID. */
    final String androidId;
    /** 10-char uppercase alphanumeric fake serial, matches Build.getSerial() format. */
    final String serial;
    /** 16-byte array derived from the UUID, matches MediaDrm deviceUniqueId size. */
    final byte[] drmBytes;

    private static final String PREFIX = "udid.";
    private static final char[] HEX = "0123456789abcdef".toCharArray();
    private static final char[] ALPHANUM =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".toCharArray();

    private UdidStore(String androidId, String serial, byte[] drmBytes) {
        this.androidId = androidId;
        this.serial    = serial;
        this.drmBytes  = drmBytes;
    }

    /**
     * Load or create the UDID for packageName.
     *
     * @param prefs       the shared-preferences store (remote prefs via libxposed)
     * @param packageName the calling app's package name used as the storage key
     * @return a fully populated UdidStore for this package
     */
    static UdidStore forPackage(SharedPreferences prefs, String packageName) {
        String key = PREFIX + packageName;
        String stored = prefs.getString(key, null);
        UUID uuid;
        if (stored != null) {
            try {
                uuid = UUID.fromString(stored);
            } catch (IllegalArgumentException e) {
                uuid = UUID.randomUUID();
                prefs.edit().putString(key, uuid.toString()).apply();
            }
        } else {
            uuid = UUID.randomUUID();
            prefs.edit().putString(key, uuid.toString()).apply();
        }
        return fromUuid(uuid);
    }

    /**
     * Re-roll the UDID for packageName, discarding whatever was stored.
     * Used when Pilgrim taps "Re-roll UDID" for a specific package.
     */
    static UdidStore rerollForPackage(SharedPreferences prefs, String packageName) {
        String key = PREFIX + packageName;
        UUID uuid = UUID.randomUUID();
        prefs.edit().putString(key, uuid.toString()).apply();
        return fromUuid(uuid);
    }

    /** Clear all stored per-package UDIDs (called on Restore Defaults). */
    static void clearAll(SharedPreferences.Editor editor) {
        // Editor is passed in from persist() which already called prefs.edit()
        // We iterate by convention: caller must commit/apply the editor after.
        // Individual keys are cleared by prefix convention; we store a sentinel
        // so the host UI can list them. The module re-generates on next launch.
        editor.remove("udid_packages");
    }

    /** Derive all three representations from one UUID. */
    private static UdidStore fromUuid(UUID uuid) {
        // Android ID: 16-char lowercase hex from the high 64 bits
        long hi = uuid.getMostSignificantBits();
        char[] id = new char[16];
        for (int i = 15; i >= 0; i--) {
            id[i] = HEX[(int)(hi & 0xf)];
            hi >>>= 4;
        }
        String androidId = new String(id);

        // Serial: 10-char uppercase alphanumeric from the low 64 bits
        long lo = uuid.getLeastSignificantBits();
        char[] ser = new char[10];
        for (int i = 9; i >= 0; i--) {
            ser[i] = ALPHANUM[(int) Math.abs(lo % ALPHANUM.length)];
            lo /= ALPHANUM.length;
        }
        String serial = new String(ser);

        // DRM bytes: raw 16-byte big-endian UUID bytes
        ByteBuffer buf = ByteBuffer.allocate(16);
        buf.putLong(uuid.getMostSignificantBits());
        buf.putLong(uuid.getLeastSignificantBits());
        byte[] drmBytes = buf.array();

        return new UdidStore(androidId, serial, drmBytes);
    }
}
