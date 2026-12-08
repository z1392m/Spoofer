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
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class PrivacyModule extends XposedModule {
    private static final String TAG = "Spoofer";
    private static final String MASK_MAC = "02:00:00:00:00:00";
    private final Set<Method> installed = new HashSet<>();

    @Override public void onModuleLoaded(ModuleLoadedParam param) {
        if (!param.isSystemServer()) log(Log.INFO,TAG,"Module loaded in app process; API "+getApiVersion());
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
        if (Policy.compatibilityExcluded(param.getPackageName())) {
            if (param.isFirstPackage()) log(Log.INFO,TAG,"Compatibility exclusion: original APIs retained");
            return false;
        }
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
            log(Log.INFO,TAG,"Model label fields updated: "+p.id);
        } catch(Throwable e) {
            for(int i=written-1;i>=0;i--) {
                try { fields[i].set(null,originals[i]); }
                catch(Throwable rollback) { log(Log.WARN,TAG,"Model label rollback failed: "+names[i],rollback); }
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

            // ── UDID / Android ID randomize ──────────────────────────────────────────
            //
            // When the "udid" toggle is ON, every scoped app gets its own stable fake
            // UDID set.  The UUID is generated once per package on first launch and
            // stored in SharedPreferences under "udid.<packageName>".  On every
            // subsequent launch the same fake values are returned, so the app cannot
            // detect re-launches, but the values differ from every other scoped app.
            //
            // Three call sites are hooked to cover the full UDID surface that NeoX /
            // Netease's client.smali reads:
            //
            //   1. Settings.Secure.getString(resolver, "android_id")
            //      — the primary UDID source in getUDID() at smali line 3665
            //
            //   2. Build.getSerial()
            //      — hardware serial fallback, overridden with a fake 10-char serial
            //
            //   3. MediaDrm.getPropertyByteArray("deviceUniqueId")
            //      — DRM device fingerprint, replaced with the UUID bytes
            //
            // The "serial" and "drm_id" standalone toggles are silenced when "udid"
            // is ON to avoid double-hooking the same methods.
            //
            if (on(p, "udid")) {
                final UdidStore udid = UdidStore.forPackage(p, packageName);
                log(Log.INFO, TAG, "UDID injection armed for " + packageName
                    + " → androidId=" + udid.androidId
                    + " serial=" + udid.serial);

                // 1. Settings.Secure.getString — intercept ANDROID_ID reads.
                //    NeoX smali: invoke-static {v0, v1}, Settings$Secure;->getString(...)
                //    We match on the key argument (args[1] == "android_id").
                install(Settings.Secure.class, "getString", String.class, chain -> {
                    List<Object> args = chain.getArgs();
                    if (args.size() >= 2 && "android_id".equals(args.get(1))) {
                        return udid.androidId;
                    }
                    return chain.proceed();
                });

                // 2. Build.getSerial() — hardware serial fallback.
                install(Build.class, "getSerial", String.class, chain -> udid.serial);

                // 3. MediaDrm.getPropertyByteArray("deviceUniqueId")
                install(MediaDrm.class, "getPropertyByteArray", byte[].class, chain -> {
                    if ("deviceUniqueId".equals(chain.getArg(0))) {
                        return udid.drmBytes.clone();
                    }
                    return chain.proceed();
                });

            } else {
                log(Log.INFO,TAG,"UDID: original Android ID retained (udid toggle off)");
            }

            // ── existing privacy hooks ────────────────────────────────────────────────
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

            // drm_id: skip if udid is ON (already handled above with real fake bytes)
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
            // serial: skip if udid is ON (already handled above with fake serial)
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
