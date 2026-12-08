package dev.spoofer.privacy;

/**
 * Isolates preference reads and installation failures on a per-feature basis.
 * REGISTERED means a hook was installed, not that it was exercised on-device.
 */
final class FeatureCoordinator {
    enum Status { DISABLED, CONFIG_ERROR, REGISTERED, PARTIAL, UNAVAILABLE, FAILED }

    interface SwitchReader { boolean enabled(String feature); }
    interface Installer { void install(Counts counts); }
    interface Observer { void onResult(String name, Status state, Counts counts, Throwable failure); }

    static final class Counts {
        int installed;
        int reused;
        int unavailable;
        int failed;
    }

    private FeatureCoordinator() {}

    static Status execute(String feature, SwitchReader reader, Installer installer, Observer observer) {
        Counts counts = new Counts();
        final boolean enabled;
        try {
            enabled = reader.enabled(feature);
        } catch (RuntimeException e) {
            observer.onResult(feature, Status.CONFIG_ERROR, counts, e);
            return Status.CONFIG_ERROR;
        }
        if (!enabled) {
            observer.onResult(feature, Status.DISABLED, counts, null);
            return Status.DISABLED;
        }
        Throwable failure = null;
        try {
            installer.install(counts);
        } catch (RuntimeException | LinkageError e) {
            counts.failed++;
            failure = e;
        }
        Status state;
        if (counts.installed + counts.reused > 0) {
            state = counts.failed + counts.unavailable == 0 ? Status.REGISTERED : Status.PARTIAL;
        } else {
            state = counts.failed > 0 ? Status.FAILED : Status.UNAVAILABLE;
        }
        observer.onResult(feature, state, counts, failure);
        return state;
    }
}
