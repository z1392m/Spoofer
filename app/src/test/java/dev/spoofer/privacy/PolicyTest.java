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
    @Test public void gameIsEligibleForDiagnosticsButNotIdentifierOverrides() {
        assertTrue(Policy.eligible("net.roslegacy.prod",10536,false));
        assertTrue(Policy.isDiagnosticOnly("net.roslegacy.prod"));
        assertFalse(Policy.isControlledTestPackage("net.roslegacy.prod"));
        assertFalse(Policy.isDiagnosticOnly(null));
        assertFalse(Policy.isDiagnosticOnly("com.example.test"));
        assertTrue(Policy.eligible("com.example.test",10536,false));
        assertFalse(Policy.eligible("net.roslegacy.prod",9999,false));
        assertFalse(Policy.eligible("net.roslegacy.prod",10536,true));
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
