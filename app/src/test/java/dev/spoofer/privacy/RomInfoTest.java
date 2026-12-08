package dev.spoofer.privacy;
import org.junit.Test;
import static org.junit.Assert.*;
public class RomInfoTest {
    @Test public void detectsKnownLabels(){
        assertEquals("crDroid",RomInfo.family("crDroid-12","host"));
        assertEquals("LineageOS",RomInfo.family("","lineage-builder"));
        assertEquals("AOSP",RomInfo.family("AOSP",""));
        assertEquals("PixelOS",RomInfo.family("pixelos",""));
        assertEquals("Evolution X",RomInfo.family("Evolution X",""));
    }
    @Test public void unknownDoesNotClaimRom(){
        assertEquals("Android / ROM not identified",RomInfo.family(null,null));
        assertEquals("Android / ROM not identified",RomInfo.family("generic","host"));
    }
}
