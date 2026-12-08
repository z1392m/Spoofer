package dev.spoofer.privacy;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Build;
import java.util.Random;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import io.github.libxposed.service.XposedService;

public final class MainActivity extends Activity {
    private static final int BG = Color.rgb(9,17,15), PANEL = Color.rgb(17,31,25);
    private static final int ACCENT = Color.rgb(102,242,164), TEXT = Color.rgb(233,248,239);
    private static final int MUTED = Color.rgb(145,174,159), EDGE = Color.rgb(39,66,51);
    private final Switch[] controls = new Switch[Policy.KEYS.length];
    private Switch master;
    private TextView status, summary, profilePreview;
    private String selectedProfile = DeviceProfile.ORIGINAL;
    private final Random random = new Random();
    private Button save, reset, chooseProfile, randomizeAll;
    private SharedPreferences prefs;
    private XposedService bound;
    private boolean loading;
    private final SpooferApp.Listener listener = service -> runOnUiThread(() -> connect(service));

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(18), dp(20), dp(28));
        scroll.addView(root, new ScrollView.LayoutParams(-1,-2));
        scroll.setOnApplyWindowInsetsListener((v,insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            } else {
                v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        setContentView(scroll);
        add(root, text("S / PRIVACY LAB", 12, ACCENT, true), 0);
        add(root, text("Spoofer", 38, TEXT, true), 4);
        add(root, text("App-scoped identifier controls", 15, MUTED, false), 2);
        LinearLayout card = panel();
        status = text("FRAMEWORK  /  DISCONNECTED", 13, MUTED, true);
        add(card, status, 0);
        summary = text("Enable the module in LSPosed and select user-installed apps there.", 14, MUTED, false);
        add(card, summary, 10);
        master = toggle("Privacy controls", "Off by default. Only applies to selected apps.");
        add(card, master, 14);
        add(root, card, 20);
        add(root, text("DEVICE PROFILE / COMPATIBILITY LAB", 12, ACCENT, true), 24);
        LinearLayout deviceCard = panel();
        profilePreview = text("", 17, TEXT, true);
        add(deviceCard, profilePreview, 0);
        add(deviceCard, text("Public model labels only. Applied at the next scoped app launch when enabled. Preview is not runtime verification.", 13, MUTED, false), 10);
        chooseProfile = button("CHOOSE DEVICE", false);
        chooseProfile.setOnClickListener(v -> showProfilePicker());
        add(deviceCard, chooseProfile, 12);
        randomizeAll = button("RANDOMIZE ALL", true);
        randomizeAll.setOnClickListener(v -> {
            new AlertDialog.Builder(this)
                .setTitle("Randomize profile and enable privacy controls?")
                .setMessage("Chooses a different device model, enables all existing redaction controls and saves. Restart your scoped test apps. Real unique identifiers are not randomized.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Randomize", (d,w) -> {
                    selectedProfile = DeviceProfile.randomOther(selectedProfile,random).id;
                    master.setChecked(true);
                    for(Switch s:controls) s.setChecked(true);
                    updateProfilePreview();
                    persist(false);
                }).show();
        });
        add(deviceCard, randomizeAll, 8);
        add(root, deviceCard, 8);
        updateProfilePreview();
        add(root, text("IDENTIFIERS & NETWORK", 12, ACCENT, true), 26);
        for (int i=0; i<controls.length; i++) {
            LinearLayout row = panel();
            controls[i] = toggle(Policy.LABELS[i], Policy.DETAILS[i]);
            add(row, controls[i], 0);
            add(root, row, 8);
        }
        save = button("SAVE CONFIGURATION", true);
        save.setOnClickListener(v -> persist(false));
        add(root, save, 22);
        reset = button("RESTORE DEFAULTS", false);
        reset.setOnClickListener(v -> persist(true));
        add(root, reset, 8);
        add(root, text("Changes apply when scoped apps restart. No system-wide changes. No network permission. Experimental: SDK and ROM coverage varies.", 13, MUTED, false), 18);
        add(root, text("0.2.0  /  Android 10+  /  libxposed API 101", 12, MUTED, false), 16);
        setInteractive(false);
    }
    @Override protected void onStart() { super.onStart(); SpooferApp.subscribe(listener); }
    @Override protected void onStop() { SpooferApp.unsubscribe(listener); super.onStop(); }
    private void connect(XposedService service) {
        if (service == bound && prefs != null) {
            try { summary.setText(service.getFrameworkName() + "  •  " + service.getScope().size() + " scoped packages. Manage scope in LSPosed."); }
            catch (RuntimeException ignored) { }
            return;
        }
        bound = service;
        prefs = null;
        setInteractive(false);
        if (service == null) {
            status.setText("FRAMEWORK  /  DISCONNECTED");
            status.setTextColor(MUTED);
            summary.setText("Enable the module in LSPosed and select user-installed apps there.");
            return;
        }
        try {
            prefs = service.getRemotePreferences(Policy.GROUP);
            status.setText("FRAMEWORK  /  CONNECTED  •  API " + service.getApiVersion());
            status.setTextColor(ACCENT);
            summary.setText(service.getFrameworkName() + "  •  " + service.getScope().size() + " scoped packages. Manage scope in LSPosed.");
            load();
            setInteractive(true);
        } catch (RuntimeException e) {
            prefs = null;
            status.setText("FRAMEWORK  /  PREFERENCES UNAVAILABLE");
            status.setTextColor(MUTED);
            summary.setText("Check framework compatibility and reopen Spoofer.");
        }
    }
    private void load() {
        loading = true;
        try {
            String stored = prefs.getString(DeviceProfile.KEY,DeviceProfile.ORIGINAL);
            selectedProfile = DeviceProfile.find(stored) != null ? stored : DeviceProfile.ORIGINAL;
            updateProfilePreview();
            master.setChecked(prefs.getBoolean(Policy.ENABLED, false));
            for (int i=0;i<controls.length;i++) controls[i].setChecked(prefs.getBoolean(Policy.KEYS[i], false));
        } finally { loading = false; }
    }
    private void persist(boolean clear) {
        if (prefs == null || loading) return;
        try {
            SharedPreferences.Editor e = prefs.edit();
            if (clear) e.clear();
            else {
                e.putString(DeviceProfile.KEY, selectedProfile);
                e.putBoolean(Policy.ENABLED,master.isChecked());
                for (int i=0;i<controls.length;i++) e.putBoolean(Policy.KEYS[i],controls[i].isChecked());
            }
            if (!e.commit()) throw new IllegalStateException("Commit failed");
            if (clear) load();
            Toast.makeText(this,"Saved. Force-stop and reopen scoped apps.",Toast.LENGTH_LONG).show();
        } catch (RuntimeException e) {
            Toast.makeText(this,"Could not save. Check LSPosed connection.",Toast.LENGTH_LONG).show();
        }
    }
    private void setInteractive(boolean enabled) {
        chooseProfile.setEnabled(enabled);
        randomizeAll.setEnabled(enabled);
        master.setEnabled(enabled);
        for (Switch s:controls) s.setEnabled(enabled);
        save.setEnabled(enabled);
        reset.setEnabled(enabled);
        save.setAlpha(enabled?1f:0.45f);
        reset.setAlpha(enabled?1f:0.45f);
    }
    private void showProfilePicker() {
        String[] labels = new String[DeviceProfile.CATALOG.length+1];
        labels[0] = "Original device";
        int current = 0;
        for(int i=0;i<DeviceProfile.CATALOG.length;i++) {
            DeviceProfile p = DeviceProfile.CATALOG[i];
            labels[i+1] = p.label;
            if(p.id.equals(selectedProfile)) current=i+1;
        }
        new AlertDialog.Builder(this).setTitle("Select test device")
            .setSingleChoiceItems(labels,current,(dialog,index)->{
                selectedProfile=index==0?DeviceProfile.ORIGINAL:DeviceProfile.CATALOG[index-1].id;
                updateProfilePreview();
                dialog.dismiss();
            }).setNegativeButton("Cancel",null).show();
    }
    private void updateProfilePreview() {
        DeviceProfile p=DeviceProfile.find(selectedProfile);
        if(p==null) profilePreview.setText("ORIGINAL DEVICE\n"+Build.MANUFACTURER+" "+Build.MODEL+"\nBrand: "+Build.BRAND);
        else profilePreview.setText(p.label+"\nModel: "+p.model+"\nBrand: "+p.brand+"\nManufacturer: "+p.manufacturer);
    }
    private int dp(float n){ return Math.round(n*getResources().getDisplayMetrics().density); }
    private TextView text(String value,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if(bold) t.setTypeface(Typeface.DEFAULT,Typeface.BOLD); return t;
    }
    private GradientDrawable surface(int color,int stroke,int radius) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius));
        d.setStroke(dp(1),stroke); return d;
    }
    private LinearLayout panel(){
        LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16),dp(14),dp(16),dp(14)); l.setBackground(surface(PANEL,EDGE,16)); return l;
    }
    private void add(LinearLayout p,View child,int margin) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(margin); p.addView(child,lp);
    }
    private Switch toggle(String title,String detail) {
        Switch s=new Switch(this);
        s.setText(title+"\n"+detail); s.setTextColor(TEXT); s.setTextSize(14); s.setMinHeight(dp(56));
        s.setSwitchPadding(dp(16)); s.setShowText(false);
        int[][] states={{android.R.attr.state_checked},{}};
        s.setThumbTintList(new ColorStateList(states,new int[]{ACCENT,MUTED}));
        s.setTrackTintList(new ColorStateList(states,new int[]{EDGE,Color.rgb(44,56,49)}));
        return s;
    }
    private Button button(String label,boolean primary){
        Button b=new Button(this); b.setText(label); b.setTextSize(13); b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setTextColor(primary?BG:ACCENT); b.setMinHeight(dp(52)); b.setBackground(surface(primary?ACCENT:PANEL,primary?ACCENT:EDGE,14)); return b;
    }
}
