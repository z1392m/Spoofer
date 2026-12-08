package dev.spoofer.privacy;

import java.util.Random;

/** Local diagnostic reference only; never consumed by PrivacyModule. */
final class TestReference {
    private static final char[] HEX="0123456789abcdef".toCharArray();
    private TestReference() {}
    static boolean valid(String value) {
        return value!=null && value.matches("[0-9a-f]{16}");
    }
    static String next(Random random,String previous) {
        char[] out=new char[16];
        for(int i=0;i<out.length;i++)out[i]=HEX[random.nextInt(16)];
        String value=new String(out);
        if(value.equals(previous)){
            out[15]=HEX[(Character.digit(out[15],16)+1)%16];
            value=new String(out);
        }
        return value;
    }
}
