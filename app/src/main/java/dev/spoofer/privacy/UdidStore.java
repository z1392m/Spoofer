package dev.spoofer.privacy;

import android.content.SharedPreferences;
import java.nio.ByteBuffer;
import java.util.UUID;

/**
 * A validated, read-only configuration snapshot. Hooked apps must never create
 * identifiers or write to libxposed remote preferences.
 */
final class UdidStore {
    final String androidId;
    final String serial;
    final byte[] drmBytes;

    private static final String PREFIX = "udid.";
    private static final String UUID_PATTERN =
        "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";
    private static final char[] HEX = "0123456789abcdef".toCharArray();
    private static final char[] ALPHANUM =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".toCharArray();

    private UdidStore(String androidId, String serial, byte[] drmBytes) {
        this.androidId = androidId;
        this.serial = serial;
        this.drmBytes = drmBytes;
    }

    static String keyForPackage(String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            throw new IllegalArgumentException("Package name required");
        }
        return PREFIX + packageName;
    }

    /**
     * Returns null on missing, malformed or wrongly typed configuration.
     * Does not ever call SharedPreferences.edit().
     */
    static UdidStore forPackage(SharedPreferences prefs, String packageName) {
        if (prefs == null || packageName == null || packageName.isEmpty()) return null;
        final String stored;
        try {
            stored = prefs.getString(keyForPackage(packageName), null);
        } catch (ClassCastException e) {
            return null;
        }
        if (stored == null || !stored.matches(UUID_PATTERN)) return null;
        try {
            UUID uuid = UUID.fromString(stored);
            return uuid.toString().equalsIgnoreCase(stored) ? fromUuid(uuid) : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static UdidStore fromUuid(UUID uuid) {
        long hi = uuid.getMostSignificantBits();
        char[] id = new char[16];
        for (int i = 15; i >= 0; i--) {
            id[i] = HEX[(int) (hi & 0xf)];
            hi >>>= 4;
        }

        long lo = uuid.getLeastSignificantBits();
        char[] serial = new char[10];
        for (int i = 9; i >= 0; i--) {
            serial[i] = ALPHANUM[(int) Math.abs(lo % ALPHANUM.length)];
            lo /= ALPHANUM.length;
        }

        ByteBuffer buffer = ByteBuffer.allocate(16);
        buffer.putLong(uuid.getMostSignificantBits());
        buffer.putLong(uuid.getLeastSignificantBits());
        return new UdidStore(new String(id), new String(serial), buffer.array());
    }
}
