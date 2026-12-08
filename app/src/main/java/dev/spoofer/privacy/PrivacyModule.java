package dev.spoofer.privacy;

import android.bluetooth.BluetoothAdapter;
import android.content.ContentResolver;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.media.MediaDrm;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.Log;
import io.github.libxposed.api.XposedModule;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Read-only consumer of LSPosed configuration. No remote preference writes occur
 * in a hooked process. Identifier overrides are limited to our controlled fixture.
 */
public final class PrivacyModule extends XposedModule {
    private static final String TAG = "Spoofer";
    private static final String MASK_MAC = "02:00:00:00:00:00";
    private static final byte[] FIXTURE_MAC = {0x02, 0, 0, 0, 0, 0};
    private final Set<Method> installed = new HashSet<>();

    @Override public void onModuleLoaded(ModuleLoadedParam param) {
        if (!param.isSystemServer()) {
            log(Log.INFO, TAG, "Module loaded; runtime API " + getApiVersion());
        }
    }

    @Override public void onPackageLoaded(PackageLoadedParam param) {
        if (!eligible(param)) return;
        if (Policy.isDiagnosticOnly(param.getPackageName())) {
            log(Log.INFO, TAG,
                "Game package load reached; scoped diagnostics enabled; model labels unchanged");
            return;
        }
        SharedPreferences prefs = readPreferences();
        if (prefs == null) return;
        try {
            if (!prefs.getBoolean(Policy.ENABLED, false)) {
                log(Log.INFO, TAG, "Model profile: disabled");
                return;
            }
            String selection = prefs.getString(DeviceProfile.KEY, DeviceProfile.ORIGINAL);
            DeviceProfile profile = DeviceProfile.find(selection);
            if (profile == null) {
                log(Log.INFO, TAG, "Model profile: original or invalid configuration; unchanged");
                return;
            }
            applyModelLabels(profile);
        } catch (RuntimeException e) {
            log(Log.WARN, TAG, "Model profile: configuration unavailable", e);
        }
    }

    private boolean eligible(PackageLoadedParam param) {
        ApplicationInfo info = param.getApplicationInfo();
        if (info == null || !param.isFirstPackage()) return false;
        boolean system = (info.flags &
            (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
        return Policy.eligible(param.getPackageName(), Process.myUid(), system);
    }

    private SharedPreferences readPreferences() {
        try {
            if ((getFrameworkProperties() & PROP_CAP_REMOTE) == 0) {
                log(Log.WARN, TAG, "Remote preferences capability not advertised");
                return null;
            }
            return getRemotePreferences(Policy.GROUP);
        } catch (RuntimeException e) {
            log(Log.WARN, TAG, "Remote preferences unavailable; no modifications applied", e);
            return null;
        }
    }

    private void applyModelLabels(DeviceProfile profile) {
        String[] names = {"MODEL", "BRAND", "MANUFACTURER"};
        String[] values = {profile.model, profile.brand, profile.manufacturer};
        Field[] fields = new Field[names.length];
        Object[] originals = new Object[names.length];
        int written = 0;
        try {
            for (int i = 0; i < names.length; i++) {
                fields[i] = Build.class.getDeclaredField(names[i]);
                fields[i].setAccessible(true);
                originals[i] = fields[i].get(null);
            }
            for (int i = 0; i < names.length; i++) {
                fields[i].set(null, values[i]);
                written = i + 1;
                if (!values[i].equals(fields[i].get(null))) {
                    throw new IllegalStateException("Model field readback mismatch");
                }
            }
            log(Log.INFO, TAG, "Model profile: fields updated and read back");
        } catch (ReflectiveOperationException | RuntimeException e) {
            for (int i = written - 1; i >= 0; i--) {
                try {
                    fields[i].set(null, originals[i]);
                } catch (ReflectiveOperationException | RuntimeException rollback) {
                    log(Log.WARN, TAG, "Model profile rollback failed: " + names[i], rollback);
                }
            }
            log(Log.WARN, TAG, "Model profile: unavailable; rollback attempted", e);
        }
    }

    @Override public void onPackageReady(PackageReadyParam param) {
        if (!eligible(param)) return;
        if (Policy.isDiagnosticOnly(param.getPackageName())) {
            // The scope guard is removed. Verify the actual lifecycle stage
            // and safe remote preference readability without modifying
            // third-party security/identification APIs.
            SharedPreferences view = readPreferences();
            if (view == null) {
                log(Log.WARN, TAG, "Game ready; remote preferences unavailable; no hooks installed");
            } else {
                try {
                    boolean enabled = view.getBoolean(Policy.ENABLED, false);
                    log(Log.INFO, TAG,
                        "Game ready; remote preferences readable; master enabled=" + enabled
                        + "; diagnostics only; no value hooks installed");
                } catch (RuntimeException e) {
                    log(Log.WARN, TAG,
                        "Game ready; remote configuration unreadable; no hooks installed", e);
                }
            }
            return;
        }
        SharedPreferences prefs = readPreferences();
        if (prefs == null) return;

        try {
            if (!prefs.getBoolean(Policy.ENABLED, false)) {
                log(Log.INFO, TAG, "Privacy controls: master switch disabled");
                return;
            }
        } catch (RuntimeException e) {
            log(Log.WARN, TAG, "Privacy controls: master setting unreadable", e);
            return;
        }

        ClassLoader loader = param.getClassLoader();
        String packageName = param.getPackageName();

        feature(prefs, "udid", stats -> {
            if (!Policy.isControlledTestPackage(packageName)) {
                stats.unavailable++;
                log(Log.INFO, TAG, "UDID override restricted to the controlled test fixture");
                return;
            }
            UdidStore udid = UdidStore.forPackage(prefs, packageName);
            if (udid == null) {
                stats.unavailable++;
                log(Log.INFO, TAG, "UDID configuration missing or invalid; original APIs retained");
                return;
            }
            install(Settings.Secure.class, "getString", String.class, stats, chain -> {
                Object original = chain.proceed();
                List<Object> args = chain.getArgs();
                return original != null && args.size() >= 2
                    && "android_id".equals(args.get(1)) ? udid.androidId : original;
            });
            install(NetworkInterface.class, "getHardwareAddress", byte[].class, stats, chain -> {
                Object original = chain.proceed();
                return original instanceof byte[] ? FIXTURE_MAC.clone() : original;
            });
            install(Build.class, "getSerial", String.class, stats, chain -> {
                Object original = chain.proceed();
                return original instanceof String ? udid.serial : original;
            });
            install(MediaDrm.class, "getPropertyByteArray", byte[].class, stats, chain -> {
                Object original = chain.proceed();
                return original instanceof byte[] &&
                    "deviceUniqueId".equals(chain.getArg(0)) ? udid.drmBytes.clone() : original;
            });
        });

        feature(prefs, "gsf_id", stats ->
            install(ContentResolver.class, "query", Cursor.class, stats, chain -> {
                Object original = chain.proceed();
                if (!(original instanceof Cursor) || !isGsfIdQuery(chain.getArgs())) return original;
                Cursor cursor = (Cursor) original;
                MatrixCursor empty = new MatrixCursor(cursor.getColumnNames());
                try {
                    cursor.close();
                } catch (RuntimeException e) {
                    log(Log.WARN, TAG, "GSF cursor close failed", e);
                }
                return empty;
            })
        );
        feature(prefs, "advertising_id", stats ->
            optional(loader, "com.google.android.gms.ads.identifier.AdvertisingIdClient$Info",
                "getId", String.class, "00000000-0000-0000-0000-000000000000", stats));
        feature(prefs, "app_set_id", stats ->
            optional(loader, "com.google.android.gms.appset.AppSetIdInfo",
                "getId", String.class, "", stats));
        feature(prefs, "drm_id", stats ->
            install(MediaDrm.class, "getPropertyByteArray", byte[].class, stats, chain -> {
                Object original = chain.proceed();
                return original instanceof byte[] && "deviceUniqueId".equals(chain.getArg(0))
                    ? new byte[0] : original;
            }));
        feature(prefs, "manufacturer_code", stats ->
            mask(TelephonyManager.class, "getManufacturerCode", String.class, "", stats));
        feature(prefs, "type_allocation", stats ->
            mask(TelephonyManager.class, "getTypeAllocationCode", String.class, "", stats));
        feature(prefs, "phone_number", stats -> {
            for (String name : new String[]{"getLine1Number", "getMsisdn"}) {
                mask(TelephonyManager.class, name, String.class, "", stats);
            }
            mask(SubscriptionInfo.class, "getNumber", String.class, "", stats);
            mask(SubscriptionManager.class, "getPhoneNumber", String.class, "", stats);
        });
        feature(prefs, "serial", stats ->
            mask(Build.class, "getSerial", String.class, Build.UNKNOWN, stats));
        feature(prefs, "carrier", stats -> {
            for (String name : new String[]{"getNetworkOperatorName", "getSimOperatorName",
                    "getNetworkOperator", "getSimOperator"}) {
                mask(TelephonyManager.class, name, String.class, "", stats);
            }
        });
        feature(prefs, "wifi_identity", stats -> {
            mask(WifiInfo.class, "getSSID", String.class, "<unknown ssid>", stats);
            mask(WifiInfo.class, "getBSSID", String.class, MASK_MAC, stats);
            mask(WifiInfo.class, "getMacAddress", String.class, MASK_MAC, stats);
        });
        feature(prefs, "bluetooth_identity", stats -> {
            mask(BluetoothAdapter.class, "getName", String.class, "", stats);
            mask(BluetoothAdapter.class, "getAddress", String.class, MASK_MAC, stats);
        });
        feature(prefs, "wifi_scan", stats ->
            mask(WifiManager.class, "getScanResults", List.class, Collections.emptyList(), stats));
        log(Log.INFO, TAG, "Privacy hook registration pass completed");
    }

    private void feature(SharedPreferences prefs, String key, FeatureCoordinator.Installer installer) {
        FeatureCoordinator.execute(key,
            name -> prefs.getBoolean(name, false),
            installer,
            (name, state, counts, failure) -> {
                String message = "Feature " + name + ": " + state
                    + " (registered=" + counts.installed
                    + ", reused=" + counts.reused
                    + ", unavailable=" + counts.unavailable
                    + ", errors=" + counts.failed + ")";
                if (failure != null) log(Log.WARN, TAG, message, failure);
                else log(state == FeatureCoordinator.Status.CONFIG_ERROR
                    || state == FeatureCoordinator.Status.FAILED ? Log.WARN : Log.INFO,
                    TAG, message);
            });
    }

    private static boolean isGsfIdQuery(List<Object> args) {
        if (args == null || args.isEmpty() || !(args.get(0) instanceof Uri)) return false;
        Uri uri = (Uri) args.get(0);
        if (!"content".equals(uri.getScheme())
                || !"com.google.android.gsf.gservices".equals(uri.getAuthority())) return false;
        for (Object item : args) {
            if (item instanceof String[] && hasOnlyAndroidId((String[]) item)) return true;
            if (item instanceof Bundle && hasOnlyAndroidId(
                ((Bundle) item).getStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS))) return true;
        }
        return false;
    }

    private static boolean hasOnlyAndroidId(String[] values) {
        return values != null && values.length == 1
            && "android_id".equalsIgnoreCase(values[0]);
    }

    private void optional(ClassLoader loader, String name, String method,
            Class<?> returnType, Object replacement, FeatureCoordinator.Counts stats) {
        if (loader == null) {
            stats.unavailable++;
            return;
        }
        try {
            mask(Class.forName(name, false, loader), method, returnType, replacement, stats);
        } catch (ClassNotFoundException e) {
            stats.unavailable++;
            log(Log.INFO, TAG, "Optional SDK not present: " + name);
        } catch (LinkageError e) {
            stats.failed++;
            log(Log.WARN, TAG, "Optional SDK linkage failed: " + name, e);
        }
    }

    private void mask(Class<?> type, String method, Class<?> returnType,
            Object replacement, FeatureCoordinator.Counts stats) {
        install(type, method, returnType, stats, chain -> {
            Object original = chain.proceed(); // Preserve original Android permission/API exceptions.
            return original == null ? null : replacement;
        });
    }

    private void install(Class<?> type, String name, Class<?> returnType,
            FeatureCoordinator.Counts stats, Hooker interceptor) {
        try {
            boolean found = false;
            for (Method method : type.getDeclaredMethods()) {
                if (!method.getName().equals(name) || method.getReturnType() != returnType
                        || !Modifier.isPublic(method.getModifiers())
                        || Modifier.isAbstract(method.getModifiers())) continue;
                found = true;
                synchronized (installed) {
                    if (installed.contains(method)) {
                        stats.reused++;
                        continue;
                    }
                    try {
                        hook(method).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(interceptor);
                        installed.add(method);
                        stats.installed++;
                    } catch (RuntimeException | LinkageError e) {
                        stats.failed++;
                        log(Log.WARN, TAG,
                            "Hook registration failed: " + type.getSimpleName() + "." + name, e);
                    }
                }
            }
            if (!found) {
                stats.unavailable++;
                log(Log.INFO, TAG, "Hook API unavailable: " + type.getSimpleName() + "." + name);
            }
        } catch (RuntimeException | LinkageError e) {
            stats.failed++;
            log(Log.WARN, TAG,
                "Hook inspection failed: " + type.getSimpleName() + "." + name, e);
        }
    }
}
