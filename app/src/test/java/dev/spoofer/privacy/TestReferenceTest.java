package dev.spoofer.privacy;

import org.junit.Test;
import java.util.Random;
import static org.junit.Assert.*;

public class TestReferenceTest {
    @Test public void formatAndRotation(){
        Random random=new Random(42);
        String previous=null;
        for(int i=0;i<1000;i++){
            String next=TestReference.next(random,previous);
            assertTrue(TestReference.valid(next));
            assertNotEquals(previous,next);
            previous=next;
        }
    }
    @Test public void invalidLegacyReference(){
        assertFalse(TestReference.valid(null));
        assertFalse(TestReference.valid("invalid"));
        assertFalse(TestReference.valid("0123456789ABCDEF"));
        assertFalse(TestReference.valid("123e4567-e89b-12d3-a456-426614174000"));
        assertTrue(TestReference.valid("0123456789abcdef"));
    }
}
