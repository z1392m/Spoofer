package dev.spoofer.privacy;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class FeatureCoordinatorTest {
    @Test public void failedFeatureDoesNotBlockFollowingFeature() {
        List<String> observed = new ArrayList<>();
        FeatureCoordinator.Observer observer =
            (name, state, counts, error) -> observed.add(name + ":" + state);
        FeatureCoordinator.Status first = FeatureCoordinator.execute("broken",
            name -> true,
            counts -> { throw new IllegalStateException("Test installation failure"); },
            observer);
        FeatureCoordinator.Status second = FeatureCoordinator.execute("healthy",
            name -> true, counts -> counts.installed++, observer);
        assertEquals(FeatureCoordinator.Status.FAILED, first);
        assertEquals(FeatureCoordinator.Status.REGISTERED, second);
        assertEquals("broken:FAILED", observed.get(0));
        assertEquals("healthy:REGISTERED", observed.get(1));
    }

    @Test public void unreadableToggleIsIsolated() {
        FeatureCoordinator.Status broken = FeatureCoordinator.execute("badPreference",
            name -> { throw new ClassCastException("Corrupt setting"); },
            counts -> fail("must not run"),
            (name, state, counts, error) -> {
                assertEquals(FeatureCoordinator.Status.CONFIG_ERROR, state);
                assertNotNull(error);
            });
        FeatureCoordinator.Status next = FeatureCoordinator.execute("next",
            name -> true, counts -> counts.installed++,
            (name, state, counts, error) -> assertNull(error));
        assertEquals(FeatureCoordinator.Status.CONFIG_ERROR, broken);
        assertEquals(FeatureCoordinator.Status.REGISTERED, next);
    }

    @Test public void disabledFeatureAndAbsentApiAreDistinct() {
        assertEquals(FeatureCoordinator.Status.DISABLED, FeatureCoordinator.execute("off",
            name -> false, counts -> fail("must not run"),
            (name, state, counts, error) -> assertNull(error)));
        assertEquals(FeatureCoordinator.Status.UNAVAILABLE, FeatureCoordinator.execute("absent",
            name -> true, counts -> counts.unavailable++,
            (name, state, counts, error) -> assertEquals(1, counts.unavailable)));
    }

    @Test public void mixedInstallResultsArePartial() {
        assertEquals(FeatureCoordinator.Status.PARTIAL, FeatureCoordinator.execute("mixed",
            name -> true, counts -> { counts.installed++; counts.failed++; },
            (name, state, counts, error) -> assertEquals(1, counts.failed)));
    }
}
