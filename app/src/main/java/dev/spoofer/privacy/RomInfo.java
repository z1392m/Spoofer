package dev.spoofer.privacy;

import java.util.Locale;

/** Best-effort, read-only ROM hint. No hidden properties or integrity changes. */
final class RomInfo {
    private RomInfo() {}
    static String family(String display, String host) {
        String value = ((display == null ? "" : display) + " " + (host == null ? "" : host)).toLowerCase(Locale.ROOT);
        if (value.contains("crdroid")) return "crDroid";
        if (value.contains("lineage")) return "LineageOS";
        if (value.contains("evolution x") || value.contains("evolutionx")) return "Evolution X";
        if (value.contains("pixelos")) return "PixelOS";
        if (value.contains("aosp")) return "AOSP";
        return "Android / ROM not identified";
    }
}
