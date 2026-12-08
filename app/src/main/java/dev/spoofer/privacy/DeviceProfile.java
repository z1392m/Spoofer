package dev.spoofer.privacy;

import java.util.Random;

/** Public model labels for compatibility testing, never hardware or account identifiers. */
final class DeviceProfile {
    static final String KEY = "device_profile";
    static final String ORIGINAL = "original";
    final String id, label, brand, manufacturer, model;
    private DeviceProfile(String id, String label, String brand, String manufacturer, String model) {
        this.id=id; this.label=label; this.brand=brand; this.manufacturer=manufacturer; this.model=model;
    }
    static final DeviceProfile[] CATALOG = {
        new DeviceProfile("pixel6","Google Pixel 6","google","Google","Pixel 6"),
        new DeviceProfile("pixel6pro","Google Pixel 6 Pro","google","Google","Pixel 6 Pro"),
        new DeviceProfile("pixel7","Google Pixel 7","google","Google","Pixel 7"),
        new DeviceProfile("pixel7pro","Google Pixel 7 Pro","google","Google","Pixel 7 Pro"),
        new DeviceProfile("pixel7a","Google Pixel 7a","google","Google","Pixel 7a"),
        new DeviceProfile("pixel8","Google Pixel 8","google","Google","Pixel 8"),
        new DeviceProfile("pixel8pro","Google Pixel 8 Pro","google","Google","Pixel 8 Pro"),
        new DeviceProfile("pixel8a","Google Pixel 8a","google","Google","Pixel 8a"),
        new DeviceProfile("pixel9","Google Pixel 9","google","Google","Pixel 9"),
        new DeviceProfile("pixel9pro","Google Pixel 9 Pro","google","Google","Pixel 9 Pro"),
        new DeviceProfile("s23","Samsung Galaxy S23","samsung","samsung","SM-S911B"),
        new DeviceProfile("s23ultra","Samsung Galaxy S23 Ultra","samsung","samsung","SM-S918B"),
        new DeviceProfile("s24","Samsung Galaxy S24","samsung","samsung","SM-S921B"),
        new DeviceProfile("s24ultra","Samsung Galaxy S24 Ultra","samsung","samsung","SM-S928B"),
        new DeviceProfile("a54","Samsung Galaxy A54","samsung","samsung","SM-A546B")
    };
    static DeviceProfile find(String id) {
        for (DeviceProfile p:CATALOG) if (p.id.equals(id)) return p;
        return null;
    }
    static DeviceProfile randomOther(String previous, Random rng) {
        int old=-1;
        for(int i=0;i<CATALOG.length;i++) if(CATALOG[i].id.equals(previous)) old=i;
        int index=rng.nextInt(CATALOG.length-(old<0?0:1));
        if(old>=0 && index>=old) index++;
        return CATALOG[index];
    }
}
