package dev.spoofer.privacy;

import android.content.SharedPreferences;
import org.junit.Test;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class UdidStoreTest {
    private final AtomicInteger writes = new AtomicInteger();
    private final Map<String, Object> values = new HashMap<>();

    private SharedPreferences readOnlyPreferences() {
        return (SharedPreferences) Proxy.newProxyInstance(
            SharedPreferences.class.getClassLoader(),
            new Class<?>[]{SharedPreferences.class},
            (proxy, method, args) -> {
                if ("getString".equals(method.getName())) {
                    Object value = values.get(args[0]);
                    if (value == null) return args[1];
                    if (!(value instanceof String)) throw new ClassCastException("Wrong preference type");
                    return value;
                }
                if ("edit".equals(method.getName())) {
                    writes.incrementAndGet();
                    throw new UnsupportedOperationException("Read only implementation");
                }
                throw new UnsupportedOperationException("Not used: " + method.getName());
            });
    }

    @Test public void missingConfigurationNeverWrites() {
        assertNull(UdidStore.forPackage(readOnlyPreferences(), "dev.spoofer.privacy.fixture"));
        assertEquals(0, writes.get());
    }

    @Test public void malformedConfigurationNeverWrites() {
        values.put(UdidStore.keyForPackage("fixture"), "not-a-uuid");
        assertNull(UdidStore.forPackage(readOnlyPreferences(), "fixture"));
        values.put(UdidStore.keyForPackage("fixture"), "1-2-3-4-5");
        assertNull(UdidStore.forPackage(readOnlyPreferences(), "fixture"));
        assertEquals(0, writes.get());
    }

    @Test public void wrongTypeAndNullAreSafe() {
        values.put(UdidStore.keyForPackage("fixture"), Boolean.TRUE);
        assertNull(UdidStore.forPackage(readOnlyPreferences(), "fixture"));
        assertNull(UdidStore.forPackage(null, "fixture"));
        assertNull(UdidStore.forPackage(readOnlyPreferences(), null));
        assertNull(UdidStore.forPackage(readOnlyPreferences(), ""));
        assertEquals(0, writes.get());
    }

    @Test public void validConfigurationIsReadWithoutMutation() {
        values.put(UdidStore.keyForPackage("fixture"),
            "12233445-6789-4abc-8def-102030405060");
        UdidStore result = UdidStore.forPackage(readOnlyPreferences(), "fixture");
        assertNotNull(result);
        assertEquals(16, result.androidId.length());
        assertEquals(10, result.serial.length());
        assertEquals(16, result.drmBytes.length);
        assertEquals(0, writes.get());
    }
}
