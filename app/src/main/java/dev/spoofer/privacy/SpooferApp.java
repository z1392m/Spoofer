package dev.spoofer.privacy;

import android.app.Application;
import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;
import java.util.concurrent.CopyOnWriteArraySet;

public final class SpooferApp extends Application implements XposedServiceHelper.OnServiceListener {
    interface Listener { void changed(XposedService service); }
    private static final CopyOnWriteArraySet<Listener> listeners = new CopyOnWriteArraySet<>();
    private static volatile XposedService service;
    @Override public void onCreate() {
        super.onCreate();
        XposedServiceHelper.registerListener(this);
    }
    static void subscribe(Listener listener) {
        listeners.add(listener);
        listener.changed(service);
    }
    static void unsubscribe(Listener listener) { listeners.remove(listener); }
    @Override public void onServiceBind(XposedService value) {
        service = value;
        for (Listener l : listeners) l.changed(value);
    }
    @Override public void onServiceDied(XposedService value) {
        if (service != value) return;
        service = null;
        for (Listener l : listeners) l.changed(null);
    }
}
