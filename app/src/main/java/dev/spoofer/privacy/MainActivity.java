package dev.spoofer.privacy;

import android.app.Activity;
import android.animation.ValueAnimator;
import java.security.SecureRandom;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import io.github.libxposed.service.XposedService;
import java.util.List;
import java.util.Random;

public final class MainActivity extends Activity {
    private static final int BG=0xff101413, PANEL=0xff1b211e, INSET=0xff151b18;
    private static final int ACCENT=0xffb1ddc3, TEXT=0xffedf3ef, MUTED=0xffa6b3ac, EDGE=0xff34433b;
    private final Switch[] controls=new Switch[Policy.KEYS.length];
    private final Random random=new Random();
    private String selectedProfile=DeviceProfile.ORIGINAL;
    private Switch master;
    private TextView status, summary, profileName, profileFields, pending, controlCount, diagnostic;
    private Button choose, randomize, save, reset, inspect, copy;
    private String testReference;
    private TextView testReferenceView;
    private final SecureRandom referenceRandom=new SecureRandom();
    private SharedPreferences prefs;
    private XposedService bound;
    private boolean loading, dirty;
    private final SpooferApp.Listener listener=service->runOnUiThread(()->connect(service));

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        SharedPreferences local=getSharedPreferences("local_diagnostics",MODE_PRIVATE);
        testReference=local.getString("test_reference",null);
        if(!TestReference.valid(testReference)){testReference=TestReference.next(referenceRandom,testReference);local.edit().putString("test_reference",testReference).apply();}
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        LinearLayout root=column();
        root.setPadding(dp(20),dp(18),dp(20),dp(28));
        scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30) {
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            } else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(scroll);

        LinearLayout header=row();
        TextView mark=text("S /",22,ACCENT,true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(surface(INSET,EDGE,14));
        header.addView(mark,new LinearLayout.LayoutParams(dp(54),dp(54)));
        LinearLayout heading=column();
        heading.setPadding(dp(13),0,0,0);
        add(heading,text("Spoofer",29,TEXT,true),0);
        add(heading,kicker("PRIVACY LAB  /  FLUID"),2);
        header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        Button details=button("Info",false);
        details.setContentDescription("Open module information and diagnostics");
        details.setOnClickListener(v->showDetails());
        header.addView(details,new LinearLayout.LayoutParams(dp(68),dp(48)));
        add(root,header,0);

        LinearLayout framework=panel();
        status=kicker("FRAMEWORK OFFLINE");
        summary=text("Enable the module and select your test apps in LSPosed.",13,MUTED,false);
        add(framework,status,0);
        add(framework,summary,8);
        master=toggle("Privacy controls");
        add(framework,master,10);
        add(root,framework,20);

        add(root,kicker("DEVICE PROFILE"),23);
        LinearLayout hero=panel();
        GradientDrawable heroSurface=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff283b31,0xff1b211e,0xff1a201d});
        heroSurface.setCornerRadius(dp(28));heroSurface.setStroke(dp(1),EDGE);hero.setBackground(heroSurface);
        add(hero,kicker("REQUESTED MODEL"),0);
        profileName=text("",30,TEXT,true);
        add(hero,profileName,10);
        profileFields=text("",14,MUTED,false);
        profileFields.setTypeface(Typeface.MONOSPACE);
        profileFields.setPadding(dp(14),dp(12),dp(14),dp(12));
        profileFields.setBackground(surface(INSET,EDGE,18));
        add(hero,profileFields,12);
        add(hero,kicker("LOCAL TEST REFERENCE"),16);
        testReferenceView=text(testReference,18,TEXT,true);
        testReferenceView.setTypeface(Typeface.MONOSPACE);
        testReferenceView.setTextIsSelectable(true);
        testReferenceView.setContentDescription("Local test reference, not a device identifier");
        add(hero,testReferenceView,6);
        add(hero,text("For local testing only. Never sent to scoped apps.",12,MUTED,false),4);
        Button randomReference=button("Randomize test reference",false);
        randomReference.setOnClickListener(v->rotateTestReference());
        add(hero,randomReference,10);
        add(hero,text("Model labels only • restart scoped apps to apply",12,MUTED,false),12);
        choose=button("Choose device",false);
        choose.setOnClickListener(v->showProfilePicker());
        randomize=button("Randomize all",true);
        randomize.setOnClickListener(v->new AlertDialog.Builder(this)
            .setTitle("Randomize configuration")
            .setMessage("Select a different model, regenerate the local test reference, and enable existing redaction controls. The reference remains private to Spoofer; real device identifiers are not randomized.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Apply",(d,w)->{
                selectedProfile=DeviceProfile.randomOther(selectedProfile,random).id;
                master.setChecked(true);
                for(Switch s:controls) s.setChecked(true);
                updatePreview();
                markDirty();
                persist(false);
                rotateTestReference();
            }).show());
        add(hero,randomize,18);
        add(hero,choose,8);
        add(root,hero,10);
        pending=text("No configuration loaded",12,MUTED,false);
        add(root,pending,10);
        updatePreview();

        LinearLayout actions=row();
        save=button("Save changes",true);
        reset=button("Restore defaults",false);
        save.setOnClickListener(v->persist(false));
        reset.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Restore defaults?")
            .setMessage("Disable all privacy controls and restore the original model after restarting scoped apps.")
            .setNegativeButton("Cancel",null).setPositiveButton("Restore",(d,w)->persist(true)).show());
        actions.addView(save,new LinearLayout.LayoutParams(0,dp(52),1));
        LinearLayout.LayoutParams second=new LinearLayout.LayoutParams(0,dp(52),1);
        second.leftMargin=dp(8);
        actions.addView(reset,second);
        add(root,actions,12);

        // Diagnostics are available from the Info action, not a dashboard section.
        diagnostic=text("Framework: disconnected",13,MUTED,false);
        inspect=button("View scoped packages",false);
        copy=button("Copy diagnostic report",false);

        add(root,kicker("PRIVACY CONTROLS"),25);
        add(root,text("Android ID • original value retained for compatibility",12,MUTED,false),8);
        controlCount=text("0 / "+controls.length+" selected",13,MUTED,false);
        add(root,controlCount,7);
        LinearLayout settings=panel();
        for(int i=0;i<controls.length;i++) {
            if(i>0) { View line=new View(this); line.setBackgroundColor(EDGE);
                LinearLayout.LayoutParams sep=new LinearLayout.LayoutParams(-1,dp(1)); sep.topMargin=dp(12);sep.bottomMargin=dp(12);settings.addView(line,sep); }
            controls[i]=toggle(Policy.LABELS[i]);
            add(settings,controls[i],0);
            add(settings,text(Policy.DETAILS[i],12,MUTED,false),2);
            controls[i].setOnCheckedChangeListener((v,checked)->markDirty());
        }
        master.setOnCheckedChangeListener((v,checked)->markDirty());
        add(root,settings,10);
        add(root,text("Changes take effect on the next scoped app launch. Actual runtime support varies by ROM and framework. No system-wide modifications.",13,MUTED,false),18);
        add(root,kicker("V0.3.4   /   ANDROID 10+"),18);
        if(state==null && ValueAnimator.areAnimatorsEnabled()){
            root.setAlpha(0f);root.setTranslationY(dp(8));
            root.animate().alpha(1f).translationY(0f).setDuration(180).start();
        }
        setInteractive(false);
    }
    @Override protected void onStart(){super.onStart();SpooferApp.subscribe(listener);}
    @Override protected void onStop(){SpooferApp.unsubscribe(listener);super.onStop();}
    private void connect(XposedService service){
        if(service==bound && prefs!=null){refreshDiagnostics();return;}
        bound=service;
        prefs=null;
        setInteractive(false);
        if(service==null){
            status.setText("FRAMEWORK OFFLINE");
            status.setTextColor(MUTED);
            summary.setText("Enable Spoofer in LSPosed and select your test apps.");
            pending.setText("Configuration unavailable");
            refreshDiagnostics();
            return;
        }
        try{
            refreshDiagnostics();
            if(service.getApiVersion()<101){status.setText("FRAMEWORK API TOO OLD");return;}
            if((service.getFrameworkProperties()&XposedService.PROP_CAP_REMOTE)==0){
                status.setText("REMOTE PREFERENCES UNSUPPORTED");
                summary.setText("This framework does not advertise the required remote preferences capability.");
                return;
            }
            prefs=service.getRemotePreferences(Policy.GROUP);
            load();
            setInteractive(true);
            status.setText("FRAMEWORK CONNECTED");
            status.setTextColor(ACCENT);
        }catch(RuntimeException e){
            prefs=null;
            status.setText("CONFIGURATION UNAVAILABLE");
            status.setTextColor(MUTED);
            pending.setText("Remote preferences could not be read");
            setInteractive(false);
        }
    }
    private void refreshDiagnostics(){
        if(bound==null){diagnostic.setText("Framework: disconnected");return;}
        try{
            long flags=bound.getFrameworkProperties();
            int count=bound.getScope().size();
            String remote=(flags&XposedService.PROP_CAP_REMOTE)!=0?"available":"not advertised";
            String protection=(flags&XposedService.PROP_RT_API_PROTECTION)!=0?"enabled":"not advertised";
            summary.setText(bound.getFrameworkName()+"  •  API "+bound.getApiVersion()+"  •  "+count+" scoped packages");
            diagnostic.setText("Framework: "+bound.getFrameworkName()+" "+bound.getFrameworkVersion()
                +"\nAPI: "+bound.getApiVersion()+"\nRemote preferences: "+remote
                +"\nAPI protection: "+protection+"\nScoped packages: "+count);
            inspect.setEnabled(true);
        }catch(RuntimeException e){diagnostic.setText("Framework diagnostics unavailable");inspect.setEnabled(false);}
    }
    private void rotateTestReference(){
        String next=TestReference.next(referenceRandom,testReference);
        if(!getSharedPreferences("local_diagnostics",MODE_PRIVATE).edit().putString("test_reference",next).commit()){
            Toast.makeText(this,"Could not save local test reference",Toast.LENGTH_SHORT).show();
            return;
        }
        testReference=next;
        testReferenceView.setText(next);
    }
    private void showDetails(){
        refreshDiagnostics();
        String info=RomInfo.family(Build.DISPLAY,Build.HOST)+" • Android "+Build.VERSION.RELEASE
            +"\n\n"+diagnostic.getText()
            +"\n\nLocal test reference (Spoofer only):\n"+testReference
            +"\n\nAndroid ID: original platform value retained.\nRoS Legacy: compatibility exclusion remains active.";
        new AlertDialog.Builder(this).setTitle("Module information").setMessage(info)
            .setNeutralButton("Copy report",(d,w)->copyReport())
            .setNegativeButton("Scope",(d,w)->showScope())
            .setPositiveButton("Close",null).show();
    }
    private void showScope(){
        if(bound==null)return;
        try{
            List<String> packages=bound.getScope();
            java.util.ArrayList<String> labels=new java.util.ArrayList<>();
            for(String name:packages) labels.add(name+(Policy.compatibilityExcluded(name)?" (compatibility excluded)":""));
            new AlertDialog.Builder(this).setTitle("LSPosed scope")
                .setMessage(labels.isEmpty()?"No apps selected. Manage scope in LSPosed.":android.text.TextUtils.join("\n",labels))
                .setPositiveButton("Close",null).show();
        }catch(RuntimeException e){Toast.makeText(this,"Scope unavailable",Toast.LENGTH_SHORT).show();}
    }
    private void copyReport(){
        String report="Spoofer 0.3.4\nROM hint: "+RomInfo.family(Build.DISPLAY,Build.HOST)
            +"\nAndroid: "+Build.VERSION.RELEASE+" (API "+Build.VERSION.SDK_INT+")\n"
            +diagnostic.getText()+"\n"+pending.getText()+"\nLocal test reference (not a device UDID): "+testReference;
        ClipboardManager clipboard=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if(clipboard!=null){clipboard.setPrimaryClip(ClipData.newPlainText("Spoofer diagnostics",report));
            Toast.makeText(this,"Diagnostic report copied",Toast.LENGTH_SHORT).show();}
    }
    private void load(){
        loading=true;
        try{
            String value=prefs.getString(DeviceProfile.KEY,DeviceProfile.ORIGINAL);
            selectedProfile=DeviceProfile.find(value)==null?DeviceProfile.ORIGINAL:value;
            master.setChecked(prefs.getBoolean(Policy.ENABLED,false));
            for(int i=0;i<controls.length;i++)controls[i].setChecked(prefs.getBoolean(Policy.KEYS[i],false));
            updatePreview();
        }finally{loading=false;}
        dirty=false;
        pending.setText("Saved configuration • restart apps to apply");
        updateCount();
    }
    private void markDirty(){
        if(loading)return;
        dirty=true;
        pending.setText("Unsaved changes");
        pending.setTextColor(ACCENT);
        updateCount();
    }
    private void updateCount(){
        int n=0;
        for(Switch s:controls)if(s!=null&&s.isChecked())n++;
        controlCount.setText(n+" / "+controls.length+" selected"+(master.isChecked()?"":" • master off"));
    }
    private void persist(boolean clear){
        if(prefs==null||loading)return;
        try{
            SharedPreferences.Editor e=prefs.edit();
            if(clear)e.clear();
            else{
                e.remove("android_id"); // Retire legacy null-producing preference.
                e.putString(DeviceProfile.KEY,selectedProfile);
                e.putBoolean(Policy.ENABLED,master.isChecked());
                for(int i=0;i<controls.length;i++)e.putBoolean(Policy.KEYS[i],controls[i].isChecked());
            }
            if(!e.commit())throw new IllegalStateException("Commit rejected");
            load();
            pending.setTextColor(MUTED);
            Toast.makeText(this,"Saved. Force-stop and reopen scoped apps.",Toast.LENGTH_LONG).show();
        }catch(RuntimeException e){
            dirty=true;
            pending.setText("Save failed • changes not confirmed");
            Toast.makeText(this,"Configuration could not be saved",Toast.LENGTH_LONG).show();
        }
    }
    private void setInteractive(boolean enabled){
        master.setEnabled(enabled);
        for(Switch s:controls)s.setEnabled(enabled);
        for(Button b:new Button[]{choose,randomize,save,reset}){b.setEnabled(enabled);b.setAlpha(enabled?1f:.45f);}
        inspect.setEnabled(bound!=null);
    }
    private void showProfilePicker(){
        String[] labels=new String[DeviceProfile.CATALOG.length+1];
        labels[0]="Original device";int current=0;
        for(int i=0;i<DeviceProfile.CATALOG.length;i++){
            DeviceProfile p=DeviceProfile.CATALOG[i];labels[i+1]=p.label;
            if(p.id.equals(selectedProfile))current=i+1;
        }
        new AlertDialog.Builder(this).setTitle("Select a device profile")
            .setSingleChoiceItems(labels,current,(dialog,index)->{
                selectedProfile=index==0?DeviceProfile.ORIGINAL:DeviceProfile.CATALOG[index-1].id;
                updatePreview();markDirty();dialog.dismiss();
            }).setNegativeButton("Cancel",null).show();
    }
    private void updatePreview(){
        DeviceProfile p=DeviceProfile.find(selectedProfile);
        String title=p==null?"Original device":p.label;
        boolean changed=!title.contentEquals(profileName.getText());
        profileName.setText(title);
        if(changed && profileName.isLaidOut() && ValueAnimator.areAnimatorsEnabled()){
            profileName.animate().cancel();profileName.setAlpha(.55f);profileName.animate().alpha(1f).setDuration(160).start();
        }
        profileFields.setText("MODEL   "+(p==null?Build.MODEL:p.model)
            +"\nBRAND   "+(p==null?Build.BRAND:p.brand)
            +"\nMAKER   "+(p==null?Build.MANUFACTURER:p.manufacturer));
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        t.setLineSpacing(dp(2),1f);return t;
    }
    private TextView kicker(String s){TextView t=text(s,11,ACCENT,true);t.setLetterSpacing(.09f);return t;}
    private GradientDrawable surface(int color,int stroke,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));d.setStroke(dp(1),stroke);return d;
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private LinearLayout panel(){LinearLayout l=column();l.setPadding(dp(17),dp(17),dp(17),dp(17));l.setBackground(surface(PANEL,EDGE,24));return l;}
    private void add(LinearLayout p,View child,int margin){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(margin);p.addView(child,lp);
    }
    private Switch toggle(String title){
        Switch s=new Switch(this);s.setText(title);s.setTextColor(TEXT);s.setTextSize(15);s.setMinHeight(dp(48));
        s.setSwitchPadding(dp(12));s.setShowText(false);
        int[][] states={{android.R.attr.state_checked},{}};
        s.setThumbTintList(new ColorStateList(states,new int[]{ACCENT,MUTED}));
        s.setTrackTintList(new ColorStateList(states,new int[]{0xff456650,0xff3b4540}));return s;
    }
    private Button button(String title,boolean primary){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(14);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setMinHeight(dp(52));
        b.setTextColor(primary?BG:TEXT);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(primary?0x22000000:0x22ffffff),
            surface(primary?ACCENT:INSET,primary?ACCENT:EDGE,24),null));
        b.setStateListAnimator(null);return b;
    }
}
