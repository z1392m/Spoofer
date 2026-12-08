package dev.spoofer.privacy;

import android.content.ContentResolver;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.media.MediaDrm;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.bluetooth.BluetoothAdapter;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.Log;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Method;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class PrivacyModule extends XposedModule {
    private static final String TAG = "Spoofer";
    private static final String MASK_MAC = "02:00:00:00:00:00";
    // Fake MAC bytes for NetworkInterface.getHardwareAddress() — used by NeoX
    // getUDID() MAC-address fallback path (smali lines 3684-3755).
    private static final byte[] FAKE_HW_ADDR = {0x02, 0x00, 0x00, 0x00, 0x00, 0x00};
    private final Set<Method> installed = new HashSet<>();

    @Override public void onModuleLoaded(ModuleLoadedParam param) {
        if (!param.isSystemServer()) log(Log.INFO,TAG,"Module loaded; API "+getApiVersion());
    }

    @Override public void onPackageLoaded(PackageLoadedParam param) {
        if (!eligible(param)) return;
        try {
            if ((getFrameworkProperties() & PROP_CAP_REMOTE)==0) {
                log(Log.WARN,TAG,"Remote preferences capability unavailable");
                return;
            }
            SharedPreferences p=getRemotePreferences(Policy.GROUP);
            if(!p.getBoolean(Policy.ENABLED,false)) {
                log(Log.INFO,TAG,"Profile skipped: master switch disabled");
                return;
            }
            DeviceProfile selected=DeviceProfile.find(p.getString(DeviceProfile.KEY,DeviceProfile.ORIGINAL));
            if(selected==null) return;
            applyModelLabels(selected);
        } catch(Throwable e) {
            log(Log.WARN,TAG,"Profile configuration unavailable",e);
        }
    }

    private boolean eligible(PackageLoadedParam param) {
        // compatibilityExcluded() always returns false now — net.roslegacy.prod
        // is the target, not an exclusion.
        ApplicationInfo ai=param.getApplicationInfo();
        boolean system=(ai.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
        return param.isFirstPackage() && Policy.eligible(param.getPackageName(),Process.myUid(),system);
    }

    private void applyModelLabels(DeviceProfile p) {
        String[] names={"MODEL","BRAND","MANUFACTURER"};
        String[] values={p.model,p.brand,p.manufacturer};
        Field[] fields=new Field[names.length];
        Object[] originals=new Object[names.length];
        int written=0;
        try {
            for(int i=0;i<names.length;i++) {
                fields[i]=Build.class.getDeclaredField(names[i]);
                fields[i].setAccessible(true);
                originals[i]=fields[i].get(null);
            }
            for(int i=0;i<names.length;i++) {
                fields[i].set(null,values[i]);
                written=i+1;
                if(!values[i].equals(fields[i].get(null))) throw new IllegalStateException("Readback mismatch");
            }
            log(Log.INFO,TAG,"Model labels updated: "+p.id);
        } catch(Throwable e) {
            for(int i=written-1;i>=0;i--) {
                try { fields[i].set(null,originals[i]); }
                catch(Throwable rb) { log(Log.WARN,TAG,"Rollback failed: "+names[i],rb); }
            }
            log(Log.WARN,TAG,"Model label update unavailable",e);
        }
    }

    @Override public void onPackageReady(PackageReadyParam param) {
        if (!eligible(param)) return;
        try {
            if ((getFrameworkProperties() & PROP_CAP_REMOTE)==0) {
                log(Log.WARN,TAG,"Remote preferences capability unavailable");
                return;
            }
            SharedPreferences p = getRemotePreferences(Policy.GROUP);
            if (!p.getBoolean(Policy.ENABLED, false)) {
                log(Log.INFO,TAG,"Privacy hooks skipped: master switch disabled");
                return;
            }
            ClassLoader loader = param.getClassLoader();
            final String packageName = param.getPackageName();
            final boolean isRoS = Policy.TARGET_PACKAGE.equals(packageName);

            // ── UDID / Android ID + Device Ban bypass ────────────────────────────────
            //
            // NeoX engine (Rules of Survival Legacy) collects device identity through:
            //
            //   getUDID() — smali Client.java line 1075
            //     1. Settings.Secure.getString(resolver, "android_id")   ← primary
            //     2. NetworkInterface.getHardwareAddress()                ← MAC fallback
            //
            //   Dctool SDK — collects additional hardware identifiers sent to Netease
            //     servers as part of the ban fingerprint.
            //
            //   TelephonyManager — IMSI, operator, SIM info.
            //
            // The device ban check is server-side: Netease stores a hash of the UDID
            // (and secondary identifiers) against the banned account.  Replacing every
            // hardware-linked value before it is read means the game ships a different
            // fingerprint — one that has never been seen by the ban server.
            //
            // When the "udid" toggle is ON:
            //   • Settings.Secure.getString("android_id") → stable random per-package UUID hex
            //   • NetworkInterface.getHardwareAddress()   → 02:00:00:00:00:00 (broadcast-safe)
            //   • Build.getSerial()                        → stable random 10-char serial
            //   • MediaDrm.getPropertyByteArray("deviceUniqueId") → stable random 16 bytes
            //
            // For RoS specifically the NetworkInterface MAC-fallback hook is critical:
            // if android_id returns null (some ROMs) the game falls through to the MAC
            // path and would expose the real hardware address.
            //
            if (on(p, "udid")) {
                final UdidStore udid = UdidStore.forPackage(p, packageName);
                log(Log.INFO, TAG, "UDID/ban bypass armed for " + packageName
                    + " → androidId=" + udid.androidId + " serial=" + udid.serial
                    + (isRoS ? " [RoS device-ban bypass active]" : ""));

                // 1. Settings.Secure.getString — primary UDID read.
                //    NeoX smali: invoke-static {v0, v1}, Settings$Secure;->getString(...)
                install(Settings.Secure.class, "getString", String.class, chain -> {
                    List<Object> args = chain.getArgs();
                    if (args.size() >= 2 && "android_id".equals(args.get(1))) {
                        return udid.androidId;
                    }
                    return chain.proceed();
                });

                // 2. NetworkInterface.getHardwareAddress() — MAC fallback in getUDID().
                //    NeoX smali lines 3686-3689: getHardwareAddress()[B
                //    Returns broadcast-safe 02:00:00:00:00:00 so the MAC-derived UDID
                //    is always the same fake value regardless of real hardware.
                install(NetworkInterface.class, "getHardwareAddress", byte[].class,
                    chain -> FAKE_HW_ADDR.clone());

                // 3. Build.getSerial() — hardware serial fallback.
                install(Build.class, "getSerial", String.class, chain -> udid.serial);

                // 4. MediaDrm.getPropertyByteArray("deviceUniqueId") — DRM fingerprint.
                install(MediaDrm.class, "getPropertyByteArray", byte[].class, chain -> {
                    if ("deviceUniqueId".equals(chain.getArg(0))) {
                        return udid.drmBytes.clone();
                    }
                    return chain.proceed();
                });
            } else {
                log(Log.INFO,TAG,"UDID: original Android ID retained (udid toggle off)");
            }

            // ── existing privacy hooks ─────────────────────────────────────────────
            if (on(p, "gsf_id")) install(ContentResolver.class, "query", Cursor.class, chain -> {
                Object original = chain.proceed();
                if (!(original instanceof Cursor) || !isGsfIdQuery(chain.getArgs())) return original;
                Cursor cursor = (Cursor) original;
                try {
                    MatrixCursor empty = new MatrixCursor(cursor.getColumnNames());
                    cursor.close();
                    return empty;
                } catch (RuntimeException ignored) { return original; }
            });
            if (on(p, "advertising_id")) {
                optional(loader, "com.google.android.gms.ads.identifier.AdvertisingIdClient$Info",
                    "getId", String.class, "00000000-0000-0000-0000-000000000000");
            }
            if (on(p, "app_set_id")) optional(loader, "com.google.android.gms.appset.AppSetIdInfo", "getId", String.class, "");
            if (on(p, "drm_id") && !on(p, "udid")) {
                install(MediaDrm.class, "getPropertyByteArray", byte[].class, chain -> {
                    Object original = chain.proceed();
                    return original != null && "deviceUniqueId".equals(chain.getArg(0)) ? new byte[0] : original;
                });
            }
            if (on(p, "manufacturer_code")) mask(TelephonyManager.class, "getManufacturerCode", String.class, "");
            if (on(p, "type_allocation")) mask(TelephonyManager.class, "getTypeAllocationCode", String.class, "");
            if (on(p, "phone_number")) {
                for (String m : new String[]{"getLine1Number", "getMsisdn"}) mask(TelephonyManager.class, m, String.class, "");
                mask(SubscriptionInfo.class, "getNumber", String.class, "");
                mask(SubscriptionManager.class, "getPhoneNumber", String.class, "");
            }
            if (on(p, "serial") && !on(p, "udid")) {
                mask(Build.class, "getSerial", String.class, Build.UNKNOWN);
            }
            if (on(p, "carrier")) {
                for (String m : new String[]{"getNetworkOperatorName", "getSimOperatorName", "getNetworkOperator", "getSimOperator"})
                    mask(TelephonyManager.class, m, String.class, "");
            }
            if (on(p, "wifi_identity")) {
                mask(WifiInfo.class, "getSSID", String.class, "<unknown ssid>");
                mask(WifiInfo.class, "getBSSID", String.class, MASK_MAC);
                mask(WifiInfo.class, "getMacAddress", String.class, MASK_MAC);
            }
            if (on(p, "bluetooth_identity")) {
                mask(BluetoothAdapter.class, "getName", String.class, "");
                mask(BluetoothAdapter.class, "getAddress", String.class, MASK_MAC);
            }
            if (on(p, "wifi_scan")) mask(WifiManager.class, "getScanResults", List.class, Collections.emptyList());
            log(Log.INFO, TAG, "Privacy controls initialized: " + installed.size() + " hooks");
        } catch (Throwable e) {
            log(Log.WARN, TAG, "Initialization incomplete", e);
        }
    }

    private static boolean on(SharedPreferences p, String key) { return p.getBoolean(key, false); }

    private static boolean isGsfIdQuery(List<Object> args) {
        if (args.isEmpty() || !(args.get(0) instanceof Uri)) return false;
        Uri uri = (Uri) args.get(0);
        if (!"content".equals(uri.getScheme()) || !"com.google.android.gsf.gservices".equals(uri.getAuthority())) return false;
        for (Object a : args) {
            if (a instanceof String[] && hasOnlyAndroidId((String[]) a)) return true;
            if (a instanceof Bundle && hasOnlyAndroidId(((Bundle) a).getStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS))) return true;
        }
        return false;
    }
    private static boolean hasOnlyAndroidId(String[] values) {
        return values != null && values.length == 1 && "android_id".equalsIgnoreCase(values[0]);
    }
    private void optional(ClassLoader loader, String name, String method, Class<?> result, Object replacement) {
        try { mask(Class.forName(name, false, loader), method, result, replacement); }
        catch (ClassNotFoundException ignored) { log(Log.INFO,TAG,"Optional SDK absent: "+name); }
        catch (LinkageError e) { log(Log.WARN, TAG, "Optional SDK unavailable: " + name); }
    }
    private void mask(Class<?> type, String method, Class<?> result, Object replacement) {
        install(type, method, result, chain -> {
            Object value = chain.proceed();
            return value == null ? null : replacement;
        });
    }
    private void install(Class<?> type, String method, Class<?> result, Hooker interceptor) {
        try {
            for (Method m : type.getDeclaredMethods()) {
                if (!m.getName().equals(method) || m.getReturnType() != result
                        || !Modifier.isPublic(m.getModifiers()) || Modifier.isAbstract(m.getModifiers())) continue;
                synchronized (installed) {
                    if (installed.contains(m)) continue;
                    try {
                        hook(m).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(interceptor);
                        installed.add(m);
                    } catch (Throwable e) {
                        log(Log.WARN, TAG, "Hook unavailable: " + type.getSimpleName() + "." + method);
                    }
                }
            }
        } catch (Throwable e) {
            log(Log.WARN, TAG, "API unavailable: " + type.getSimpleName() + "." + method);
        }
    }
}
