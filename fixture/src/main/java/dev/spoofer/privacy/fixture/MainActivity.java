package dev.spoofer.privacy.fixture;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Standalone, locally controlled app for verifying that original API exceptions
 * and null values remain intact. Values appear only on-screen, never in logs.
 */
public final class MainActivity extends Activity {
    private TextView output;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        TextView intro = new TextView(this);
        intro.setText("Local Spoofer test fixture. Enable only this app in LSPosed scope. " +
            "The API values below are visible here only and are never logged.");
        root.addView(intro);
        Button refresh = new Button(this);
        refresh.setText("Read Android APIs");
        root.addView(refresh);
        output = new TextView(this);
        output.setTextIsSelectable(true);
        root.addView(output);
        refresh.setOnClickListener(v -> inspect());
        scroll.addView(root);
        setContentView(scroll);
        inspect();
    }

    private void inspect() {
        StringBuilder out = new StringBuilder();
        out.append("SDK: ").append(Build.VERSION.SDK_INT);
        out.append("\nModel: ").append(Build.MODEL);
        out.append("\nBrand: ").append(Build.BRAND);
        out.append("\nManufacturer: ").append(Build.MANUFACTURER);
        try {
            String id = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);
            out.append("\nAndroid ID: ").append(id == null ? "(null)" : id);
        } catch (RuntimeException e) {
            out.append("\nAndroid ID exception: ").append(e.getClass().getSimpleName());
        }
        try {
            String serial = Build.getSerial();
            out.append("\nSerial: ").append(serial == null ? "(null)" : serial);
        } catch (RuntimeException e) {
            out.append("\nSerial exception: ").append(e.getClass().getSimpleName());
        }
        out.append("\n\nForce-stop and relaunch after module configuration changes.");
        output.setText(out.toString());
    }
}
