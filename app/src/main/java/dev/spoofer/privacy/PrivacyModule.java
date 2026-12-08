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
            if (param.isFirstPackage()) log(Log.INFO,TAG,"Compatibility exclusion: original APIs retained; no profile or privacy hooks installed");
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
            log(Log.INFO,TAG,"Model label fields updated and read back: "+p.id);
        } catch(Throwable e) {
            for(int i=written-1;i>=0;i--) {
                try { fields[i].set(null,originals[i]); }
                catch(Throwable rollback) { log(Log.WARN,TAG,"Model label rollback failed: "+names[i],rollback); }
            }
            log(Log.WARN,TAG,"Model label update unavailable; Android may restrict final fields",e);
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
            if (on(p, "android_id")) {
                install(Settings.Secure.class, "getString", String.class, chain -> {
                    Object original = chain.proceed();
                    return chain.getArgs().size() >= 2 && Settings.Secure.ANDROID_ID.equals(chain.getArg(1))
                        ? null : original;
                });
            }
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
            if (on(p, "drm_id")) install(MediaDrm.class, "getPropertyByteArray", byte[].class, chain -> {
                Object original = chain.proceed();
                return original != null && "deviceUniqueId".equals(chain.getArg(0)) ? new byte[0] : original;
            });
            if (on(p, "manufacturer_code")) mask(TelephonyManager.class, "getManufacturerCode", String.class, "");
            if (on(p, "type_allocation")) mask(TelephonyManager.class, "getTypeAllocationCode", String.class, "");
            if (on(p, "phone_number")) {
                for (String m : new String[]{"getLine1Number", "getMsisdn"}) mask(TelephonyManager.class, m, String.class, "");
                mask(SubscriptionInfo.class, "getNumber", String.class, "");
                mask(SubscriptionManager.class, "getPhoneNumber", String.class, "");
            }
            if (on(p, "serial")) mask(Build.class, "getSerial", String.class, Build.UNKNOWN);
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
            log(Log.INFO, TAG, "Privacy controls initialized: " + installed.size() + " public API hooks");
        } catch (Throwable e) {
            log(Log.WARN, TAG, "Initialization incomplete; original APIs remain available for uninstalled hooks", e);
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
        catch (ClassNotFoundException ignored) { log(Log.INFO,TAG,"Optional client SDK absent (normal on many AOSP builds): "+name); }
        catch (LinkageError e) { log(Log.WARN, TAG, "Optional client SDK unavailable: " + name); }
    }
    private void mask(Class<?> type, String method, Class<?> result, Object replacement) {
        install(type, method, result, chain -> {
            Object value = chain.proceed(); // Keep permission checks and original exceptions.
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
