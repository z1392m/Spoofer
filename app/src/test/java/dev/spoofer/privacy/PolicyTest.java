package dev.spoofer.privacy;
import org.junit.Test;
import static org.junit.Assert.*;
public class PolicyTest {
    @Test public void scopeGuard() {
        assertFalse(Policy.eligible("android",1000,true));
        assertFalse(Policy.eligible("system",1000,true));
        assertFalse(Policy.eligible(Policy.OWN_PACKAGE,10001,false));
        assertFalse(Policy.eligible("com.example.system",10001,true));
        assertFalse(Policy.eligible("com.example.test",9999,false));
        assertTrue(Policy.eligible("com.example.test",10001,false));
        assertTrue(Policy.isControlledTestPackage(Policy.LOCAL_FIXTURE_PACKAGE));
        assertFalse(Policy.isControlledTestPackage("com.example.test"));
    }
    @Test public void compatibilityExcludedGame() {
        assertTrue(Policy.compatibilityExcluded("net.roslegacy.prod"));
        assertFalse(Policy.eligible("net.roslegacy.prod",10536,false));
        assertFalse(Policy.compatibilityExcluded(null));
        assertTrue(Policy.eligible("com.example.test",10536,false));
    }
    @Test public void androidIdRedactionRetired() {
        assertFalse(java.util.Arrays.asList(Policy.KEYS).contains("android_id"));
    }
    @Test public void labelsMatchControls() {
        assertEquals(Policy.KEYS.length, Policy.LABELS.length);
        assertEquals(Policy.KEYS.length, Policy.DETAILS.length);
        assertEquals(Policy.KEYS.length, new java.util.HashSet<>(java.util.Arrays.asList(Policy.KEYS)).size());
    }
}
