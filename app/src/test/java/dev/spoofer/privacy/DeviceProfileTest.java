package dev.spoofer.privacy;

import org.junit.Test;
import java.util.HashSet;
import java.util.Random;
import static org.junit.Assert.*;

public class DeviceProfileTest {
    @Test public void catalogHasUniqueIds() {
        HashSet<String> ids=new HashSet<>();
        for(DeviceProfile p:DeviceProfile.CATALOG) {
            assertTrue(ids.add(p.id));
            assertSame(p,DeviceProfile.find(p.id));
            assertFalse(p.model.isEmpty());
        }
        assertEquals(15,ids.size());
        assertNull(DeviceProfile.find(DeviceProfile.ORIGINAL));
        assertNull(DeviceProfile.find("invalid"));
    }
    @Test public void randomNeverRepeatsCurrent() {
        Random rng=new Random(101);
        for(DeviceProfile p:DeviceProfile.CATALOG)
            for(int i=0;i<100;i++) assertNotEquals(p.id,DeviceProfile.randomOther(p.id,rng).id);
        assertNotNull(DeviceProfile.randomOther(DeviceProfile.ORIGINAL,rng));
    }
}
