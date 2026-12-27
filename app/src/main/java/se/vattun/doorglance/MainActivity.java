package se.vattun.doorglance;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Bitmap;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.util.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.net.URI;

public final class MainActivity extends Activity {
    private EditText origin,key,camId,camName,stream,pin,host,gatewayOrigin,gatewayToken,gatewayPin;
    private boolean useGateway;
    private String gatewayCameraId="",gatewayCameraName="";
    private TextView gatewayCameraSummary;
    private static final int IMPORT_GATEWAY=50, GUIDED_PERMISSIONS=51, IMPORT_LOCAL=52, AUTOMATIC_LOCAL=53;
    private int setupGeneration;
    private TextView monitor,permissions,setupSummary,setupProgress;
    private LinearLayout content;
    private SetupGroup wifiGroup,mobileGroup,settingsGroup;
    private Spinner lockedPresentation,unlockedPresentation,speakerChoice,micChoice;
    private Button addDeviceButton,addDoorbellButton,scanButton,automaticSetupButton,manualWifiButton;
    private LinearLayout manualWifiBody;
    private LinearLayout pairedDoors,sharedDeviceRows;
    private static java.lang.ref.WeakReference<MainActivity> resumed=new java.lang.ref.WeakReference<>(null);
    private Button notificationsButton,microphoneButton,fullScreenButton,batteryButton,importButton,startButton,stopButton,testButton,saveWifiButton,saveMobileButton;
    private Config savedConfig,verifiedGateway;
    private boolean setupBusy,guiding,skipMic,runtimePending;
    private SetupSteps.Step returningFromSettings;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Runnable refresh=new Runnable(){public void run(){
        monitor.setText(RingService.status);
        if(RingService.monitoring&&setupProgress.getText().toString().startsWith("Monitoring requested.")&&RingService.status.toLowerCase(java.util.Locale.ROOT).contains("listening")){
            setupProgress.setText("");setupProgress.setVisibility(View.GONE);
        }
        NotificationManager n=Notifications.manager(MainActivity.this);
        boolean notification=n.areNotificationsEnabled();
        boolean microphone=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
        boolean fullScreen=n.canUseFullScreenIntent();
        PowerManager power=getSystemService(PowerManager.class);
        boolean batteryExempt=power!=null && power.isIgnoringBatteryOptimizations(getPackageName());
        boolean automatic=CallPresentation.anyAutomatic(MainActivity.this);
        permissions.setText("Notifications: "+(notification?"allowed":"not allowed")+"\nFull-screen calls: "+(!automatic?"not required":fullScreen?"allowed":"not allowed")+"\nMicrophone: "+(microphone?"allowed":"not allowed")+"\nBattery optimization: "+(batteryExempt?"exempt":"not exempt"));
        fullScreenButton.setVisibility(automatic?View.VISIBLE:View.GONE);
        permissionState(notificationsButton,notification,"Notifications allowed · manage","Grant notifications");
        permissionState(microphoneButton,microphone,"Microphone allowed · manage","Grant microphone");
        permissionState(fullScreenButton,fullScreen,"Full-screen calls allowed · manage","Allow full-screen incoming calls");
        permissionState(batteryButton,batteryExempt,"Battery optimization exempt · manage","Battery optimization settings");
        updateDashboard();
        ui.postDelayed(this,1500);
    }};
    @Override public void onCreate(Bundle b){
        super.onCreate(b);Notifications.channels(this);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(22),dp(32),dp(22),dp(42));
        content.setBackgroundColor(Color.rgb(19,25,28));scroll.addView(content);setContentView(scroll);
        content.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(dp(22)+bars.left,dp(22)+bars.top,dp(22)+bars.right,dp(28)+bars.bottom);return insets;
        });
        Config c;
        try{
            c=Config.load(this);
            if(getSharedPreferences("unidi",MODE_PRIVATE).contains("config")){
                if(c.remote&&!ReleaseScope.EXTERNAL_ACCESS){
                    toast("Previous gateway setup is not available in this release. Configure Wi-Fi setup.");
                }else{c.validateMonitoring();savedConfig=c;if(c.remote)verifiedGateway=c;}
            }
        }catch(Exception e){c=Config.defaults();toast("Please enter your local Protect settings.");}
        TextView title=text(getString(R.string.app_name),34,0xFF53D3B0);
        title.setTypeface(null,Typeface.BOLD);content.addView(title);
        setupSummary=text("",17,0xFFF0F7F6);setupSummary.setTypeface(null,Typeface.BOLD);content.addView(setupSummary);
        monitor=text("Monitor stopped",15,0xFFB7C7CA);content.addView(monitor);
        setupProgress=text("",14,0xFFB7C7CA);setupProgress.setVisibility(View.GONE);content.addView(setupProgress);

        LinearLayout management=new LinearLayout(this);management.setOrientation(LinearLayout.HORIZONTAL);content.addView(management);
        addDeviceButton=managementButton(management,"Add device",R.drawable.ic_qr,this::addDevice,true);
        addDoorbellButton=managementButton(management,"Add doorbell",R.drawable.ic_doorbell,this::addDoorbell,false);
        pairedDoors=new LinearLayout(this);pairedDoors.setOrientation(LinearLayout.VERTICAL);content.addView(pairedDoors);
        SetupGroup devicesGroup=new SetupGroup(content,"Devices","Setup QR codes created on this phone");
        sharedDeviceRows=devicesGroup.body;
        devicesGroup.expand(true);showSharedDevices();

        useGateway=ReleaseScope.EXTERNAL_ACCESS&&c.remote;
        gatewayCameraId=c.remote?c.cameraId:"";gatewayCameraName=c.remote?c.cameraName:"";
        LinearLayout root=content;
        wifiGroup=new SetupGroup(root,"Wi-Fi setup","Direct connection to Protect on your local network");
        content=wifiGroup.body;
        automaticSetupButton=button("Automatic setup",()->{
            if(setupBusy||guiding)return;
            Intent i=new Intent(this,AutomaticSetupActivity.class).putExtra(AutomaticSetupActivity.INITIAL_ORIGIN,value(origin));
            startActivityForResult(i,AUTOMATIC_LOCAL);
        });primary(automaticSetupButton);
        scanButton=button("Scan setup QR",()->startActivityForResult(new Intent(this,QrScannerActivity.class),IMPORT_LOCAL));
        manualWifiButton=button("Manual setup ▾",()->showManualWifi(manualWifiBody.getVisibility()!=View.VISIBLE));
        manualWifiBody=new LinearLayout(this);manualWifiBody.setOrientation(LinearLayout.VERTICAL);
        content.addView(manualWifiBody,new LinearLayout.LayoutParams(-1,-2));content=manualWifiBody;
        origin=field("Controller HTTPS origin",c.origin,false);key=field("Protect API key",c.apiKey,true);
        pin=field("Controller certificate SHA-256",c.certPin,false);
        button("Find doorbell",this::discover);
        camId=field("Doorbell camera ID",c.remote&&c.origin.isEmpty()?"":c.cameraId,false);
        camName=field("Doorbell display name",c.remote&&c.origin.isEmpty()?"":c.cameraName,false);
        button("Find encrypted Protect stream",()->streams(false));
        stream=field("Video stream (RTSPS preferred)",c.stream,savedConfig!=null);
        host=field("camera IP (Find in UniFi app!)",c.talkbackHost,false);
        content.addView(text("RTSPS uses verified TLS over TCP. Plain RTSP and UDP talkback are LAN-only.",13,0xFFB7C7CA));
        saveWifiButton=button("Save Wi-Fi setup & start",()->{useGateway=false;startMonitor();});
        primary(saveWifiButton);showManualWifi(false);

        mobileGroup=new SetupGroup(root,"External access",ReleaseScope.EXTERNAL_ACCESS?"Requires a compatible gateway server; also works on Wi-Fi":ReleaseScope.EXTERNAL_NOTICE);
        if(ReleaseScope.EXTERNAL_ACCESS){
            content=mobileGroup.body;
            importButton=button("Import setup & start",this::choosePairing);
            primary(importButton);
            content.addView(text("Import the private pairing file from your gateway, or enter the connection manually.",13,0xFFB7C7CA));
            gatewayOrigin=field("Gateway HTTPS origin",c.gatewayOrigin,false);
            gatewayToken=field("Gateway app token",c.gatewayToken,true);
            gatewayPin=field("Gateway certificate SHA-256",c.gatewayPin,false);
            gatewayCameraSummary=text("",14,0xFFD8E7E4);content.addView(gatewayCameraSummary);
            button("Test gateway connection",this::testGateway);
            saveMobileButton=button("Save mobile data setup & start",()->{useGateway=true;startMonitor();});
        }else{
            mobileGroup.unavailable();
        }

        settingsGroup=new SetupGroup(root,"Settings","Incoming calls, startup and Android permissions");
        content=settingsGroup.body;
        section("Alert behaviour");
        lockedPresentation=choice("Device locked",new String[]{"Notification","Live video"},CallPresentation.automatic(this,true)?1:0,index->saveAlertMode(true,index));
        unlockedPresentation=choice("Device unlocked",new String[]{"Notification","Live video"},CallPresentation.automatic(this,false)?1:0,index->saveAlertMode(false,index));
        content.addView(text("Android may show a heads-up notification instead of opening video when another app is in use.",13,0xFFB7C7CA));
        speakerChoice=choice("Speaker",new String[]{"On","Off"},AudioPreferences.enabled(this,AudioPreferences.SPEAKER)?0:1,index->{
            if(!AudioPreferences.set(this,AudioPreferences.SPEAKER,index==0))toast("Could not save setting");
        });
        micChoice=choice("Microphone",new String[]{"On","Off"},AudioPreferences.enabled(this,AudioPreferences.MIC)?0:1,index->{
            boolean on=index==0;
            if(on==AudioPreferences.enabled(this,AudioPreferences.MIC))return;
            if(!on){AudioPreferences.set(this,AudioPreferences.MIC,false);return;}
            new AlertDialog.Builder(this).setTitle("Turn on microphone automatically?")
                .setMessage("When the incoming call screen opens (including over the lock screen), your microphone will transmit to the visitor as soon as possible. Android microphone permission is required. Test calls never transmit microphone audio.")
                .setPositiveButton("Enable",(d,w)->{
                    if(!AudioPreferences.set(this,AudioPreferences.MIC,true)){micChoice.setSelection(1);toast("Could not save setting");return;}
                    if(!micAllowed())requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},11);
                }).setNegativeButton("Cancel",(d,w)->micChoice.setSelection(1))
                .setOnCancelListener(d->micChoice.setSelection(1)).show();
        });
        content.addView(text("On activates audio when the call screen opens. Off leaves it muted until you tap the audio control.",13,0xFFB7C7CA));
        Switch boot=new Switch(this);boot.setText("Start monitoring after phone reboot");boot.setTextColor(Color.WHITE);
        boot.setChecked(BootReceiver.enabled(this));boot.setPadding(0,dp(12),0,dp(12));content.addView(boot);
        boot.setOnCheckedChangeListener((v,checked)->{
            if(!BootReceiver.setEnabled(this,checked)){alert("Could not save setting","Try again.");return;}
            if(checked)toast("Automatic monitoring enabled. Starts after the first unlock using saved settings.");
        });
        startButton=button("Start monitoring",this::startSavedMonitor);
        stopButton=button("Stop monitoring",()->{cancelGuidance();stopService(new Intent(this,RingService.class));updateDashboard();});
        testButton=button("Test ring in 5 seconds",this::testRing);
        section("Permissions");permissions=text("",14,0xFFEDF5F4);content.addView(permissions);
        notificationsButton=button("Grant notifications",()->{
            if(Notifications.manager(this).areNotificationsEnabled()||checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
                startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
            else requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},10);
        });
        microphoneButton=button("Grant microphone",()->{
            if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
            else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},11);
        });
        fullScreenButton=button("Allow full-screen incoming calls",()->startActivity(fullScreenIntent()));
        batteryButton=button("Battery optimization settings",()->startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        content=root;

        // Version and equally sized portrait footer buttons.
        TextView version=text(getString(R.string.app_name)+" "+versionName(),13,0xFFB7C7CA);version.setGravity(Gravity.CENTER);
        version.setPadding(0,dp(18),0,dp(2));root.addView(version);
        LinearLayout footer=new LinearLayout(this);footer.setOrientation(LinearLayout.HORIZONTAL);root.addView(footer,new LinearLayout.LayoutParams(-1,-2));
        footerButton(footer,"Share",this::shareApp,true);
        Button donate=footerButton(footer,"Donate",this::openDonation,false);
        donate.setBackgroundTintList(ColorStateList.valueOf(0xFF72A4F2));donate.setTextColor(0xFF172235);
        wifiGroup.expand(savedConfig==null&&!useGateway);
        if(ReleaseScope.EXTERNAL_ACCESS)mobileGroup.expand(savedConfig==null&&useGateway);
        settingsGroup.expand(savedConfig!=null);
        updateDashboard();
        if(b!=null&&savedConfig!=null){
            guiding=b.getBoolean("guided",false);skipMic=b.getBoolean("skip_mic",false);runtimePending=b.getBoolean("runtime_pending",false);
            String step=b.getString("returning_step");
            if(step!=null)try{returningFromSettings=SetupSteps.Step.valueOf(step);}catch(IllegalArgumentException ignored){}
            if(guiding&&!runtimePending&&returningFromSettings==null){settingsGroup.expand(true);ui.post(this::advanceSetup);}
        }
    }
    private final class SetupGroup {
        final Button header;
        final TextView subtitle;
        final LinearLayout body;
        final String title;
        SetupGroup(LinearLayout root,String title,String description){
            this.title=title;
            LinearLayout card=new LinearLayout(MainActivity.this);card.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable bg=new GradientDrawable();bg.setColor(0xFF1E2A2D);bg.setCornerRadius(dp(16));bg.setStroke(dp(1),0xFF334246);
            card.setBackground(bg);card.setPadding(dp(14),dp(8),dp(14),dp(10));
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.topMargin=dp(12);root.addView(card,cp);
            header=new Button(MainActivity.this);header.setBackgroundColor(Color.TRANSPARENT);header.setTextColor(0xFFF0F7F6);
            header.setAllCaps(false);header.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);header.setTextSize(20);
            header.setTypeface(null,Typeface.BOLD);header.setPadding(0,dp(2),0,dp(2));header.setMinHeight(dp(44));
            card.addView(header,new LinearLayout.LayoutParams(-1,-2));
            subtitle=text(description,13,0xFFB7C7CA);subtitle.setPadding(0,0,0,dp(8));card.addView(subtitle);
            body=new LinearLayout(MainActivity.this);body.setOrientation(LinearLayout.VERTICAL);card.addView(body,new LinearLayout.LayoutParams(-1,-2));
            header.setOnClickListener(v->expand(body.getVisibility()!=View.VISIBLE));expand(false);
        }
        void unavailable(){
            body.setVisibility(View.GONE);header.setText(title);header.setOnClickListener(null);header.setClickable(false);header.setEnabled(false);
            header.setTextColor(0xFF899498);subtitle.setTextColor(0xFF899498);header.setContentDescription(title+", coming later");
        }
        void expand(boolean open){
            body.setVisibility(open?View.VISIBLE:View.GONE);
            header.setText(title+(open?"  ▴":"  ▾"));
            header.setContentDescription(title+(open?", expanded":", collapsed"));
        }
    }
    private void primary(Button b){
        b.setBackgroundTintList(ColorStateList.valueOf(0xFF53D3B0));b.setTextColor(0xFF062822);
    }
    private String versionName(){
        try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
        catch(Exception e){return "";}
    }
    private Button footerButton(LinearLayout row,String label,Runnable action,boolean left){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(52),1);
        p.setMargins(left?0:dp(5),0,left?dp(5):0,0);row.addView(b,p);return b;
    }
    private void shareApp(){
        Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,ProjectLinks.SHARE);
        try{startActivity(Intent.createChooser(send,"Share "+getString(R.string.app_name)));}
        catch(ActivityNotFoundException e){alert("Share","No app available for sharing.");}
    }
    private void openDonation(){
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(ProjectLinks.DONATE)));}
        catch(ActivityNotFoundException e){alert("Donate","No app available to open the donation page.");}
    }
    private void showManualWifi(boolean visible){
        manualWifiBody.setVisibility(visible?View.VISIBLE:View.GONE);
        manualWifiButton.setText(visible?"Manual setup ▴":"Manual setup ▾");
    }
    private void showAdvanced(boolean show){
        if(wifiGroup==null||mobileGroup==null||settingsGroup==null)return;
        if(show){(ReleaseScope.EXTERNAL_ACCESS&&useGateway?mobileGroup:wifiGroup).expand(true);if(!useGateway)showManualWifi(true);settingsGroup.expand(true);}
        else{wifiGroup.expand(false);if(ReleaseScope.EXTERNAL_ACCESS)mobileGroup.expand(false);settingsGroup.expand(true);}
        updateDashboard();
    }
    private void updateDashboard(){
        if(setupSummary==null||settingsGroup==null||startButton==null)return;
        setupSummary.setText(savedConfig==null?"Doorbell not paired":
            (savedConfig.deviceName.isEmpty()?"":savedConfig.deviceName+" · ")+
            (savedConfig.doorbells.size()==1?savedConfig.cameraName:savedConfig.doorbells.size()+" doorbells")+" · "+(savedConfig.remote?"Gateway":"Local Protect"));
        boolean blocked=setupBusy||guiding;
        if(ReleaseScope.EXTERNAL_ACCESS){
            gatewayCameraSummary.setText(gatewayCameraId.isEmpty()?"Doorbell: not verified":"Doorbell: "+gatewayCameraName);
            importButton.setText(savedConfig!=null&&savedConfig.remote?"Import another setup file":"Import setup & start");
            importButton.setEnabled(!blocked);saveMobileButton.setEnabled(!blocked);
        }
        saveWifiButton.setEnabled(!blocked);
        boolean local=savedConfig!=null&&!savedConfig.remote;
        addDeviceButton.setEnabled(local&&!blocked);
        addDoorbellButton.setEnabled(local&&!blocked);
        scanButton.setEnabled(!blocked);automaticSetupButton.setEnabled(!blocked);manualWifiButton.setEnabled(!blocked);
        if(lastDisplayed!=savedConfig){lastDisplayed=savedConfig;showPairedDoors();}

        startButton.setVisibility(savedConfig!=null?View.VISIBLE:View.GONE);
        startButton.setText(RingService.monitoring?"Reconnect monitoring":"Start monitoring");
        startButton.setEnabled(!blocked);
        stopButton.setVisibility(RingService.monitoring?View.VISIBLE:View.GONE);stopButton.setEnabled(!blocked);
        testButton.setVisibility(savedConfig!=null?View.VISIBLE:View.GONE);testButton.setEnabled(!blocked);
        lockedPresentation.setEnabled(!blocked);unlockedPresentation.setEnabled(!blocked);
        speakerChoice.setEnabled(!blocked);micChoice.setEnabled(!blocked);
    }
    private void saveAlertMode(boolean locked,int index){
        if(!CallPresentation.setAutomatic(this,locked,index==1)){
            toast("Could not save setting");
            (locked?lockedPresentation:unlockedPresentation).setSelection(CallPresentation.automatic(this,locked)?1:0);
            return;
        }
        if(index==1&&!Notifications.manager(this).canUseFullScreenIntent())toast("Allow full-screen incoming calls below for automatic video.");
        ui.removeCallbacks(refresh);ui.post(refresh);
    }
    private void showSharedDevices(){
        sharedDeviceRows.removeAllViews();
        try{
            List<String> names=SharedDevices.names(this);
            if(names.isEmpty())sharedDeviceRows.addView(text("No devices added from this phone yet.",14,0xFFB7C7CA));
            for(String name:names)sharedDeviceRows.addView(text(name,16,0xFFF0F7F6));
            if(!names.isEmpty())sharedDeviceRows.addView(text("QR created; scanning and connection status are not verified.",13,0xFFB7C7CA));
        }catch(Exception e){
            sharedDeviceRows.addView(text("Could not read device setup history.",14,0xFFB7C7CA));
        }
    }
    private void startSavedMonitor(){
        if(setupBusy||guiding||savedConfig==null)return;
        useGateway=savedConfig.remote;
        try{saveAndGuide(savedConfig);}catch(Exception e){showAdvanced(true);alert("Setup needed",safe(e));}
    }
    private void progress(String message){
        setupProgress.setText(message);setupProgress.setVisibility(message.isEmpty()?View.GONE:View.VISIBLE);
        updateDashboard();
    }
    private void choosePairing(){
        if(!ReleaseScope.EXTERNAL_ACCESS||setupBusy||guiding)return;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");
        try{startActivityForResult(i,IMPORT_GATEWAY);}catch(ActivityNotFoundException e){showAdvanced(true);alert("No file picker","Enter the gateway settings manually instead.");}
    }
    private boolean sameGateway(Config a,Config b){
        return a!=null&&b!=null&&a.remote&&b.remote&&a.gatewayOrigin.equals(b.gatewayOrigin)&&a.gatewayToken.equals(b.gatewayToken)&&a.gatewayPin.equals(b.gatewayPin);
    }
    private void startMonitor(){
        if(setupBusy||guiding)return;
        try{
            Config c=config().preserveDoorbellsFrom(savedConfig);
            if(c.remote){
                c.validateGatewayTransport();
                if(!sameGateway(c,verifiedGateway)||!c.cameraId.equals(verifiedGateway.cameraId)){
                    verifyAndStart(c);return;
                }
            }
            c.validateMonitoring();
            if(savedConfig!=null&&savedConfig.doorbells.size()>1&&!c.origin.equals(savedConfig.origin)){
                final Config replacement=c;
                new AlertDialog.Builder(this).setTitle("Replace local controller?")
                    .setMessage("Switching controllers removes the existing paired doorbells from this phone.")
                    .setPositiveButton("Replace",(d,w)->{try{saveAndGuide(replacement);}catch(Exception e){alert("Setup needed",safe(e));}})
                    .setNegativeButton("Cancel",null).show();return;
            }
            saveAndGuide(c);
        }catch(Exception e){showAdvanced(true);alert("Setup needed",safe(e));}
    }
    private void verifyAndStart(Config c){
        int gen=++setupGeneration;setupBusy=true;progress("Verifying gateway and finding doorbell…");
        new Thread(()->{
            try{
                JSONObject j=pairedCamera(c);
                runOnUiThread(()->{
                    if(!setupCurrent(gen))return;
                    setupBusy=false;
                    if(!sameGateway(c,config())){progress("");alert("Settings changed","Tap Start monitoring again to verify the new settings.");return;}
                    applyGatewayCamera(j);verifiedGateway=config();
                    try{saveAndGuide(verifiedGateway);}
                    catch(Exception e){progress("");showAdvanced(true);alert("Setup needed",safe(e));}
                });
            }catch(Exception e){runOnUiThread(()->{if(setupCurrent(gen)){setupBusy=false;progress("");showAdvanced(true);alert("Gateway connection failed",safe(e));}});}
        },"UniDi-verify-start").start();
    }
    private void maskSavedVideoStream(){
        if(stream!=null)stream.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
    }
    private void saveAndGuide(Config c)throws Exception {
        c.validateMonitoring();c.save(this);savedConfig=c;maskSavedVideoStream();
        guiding=true;skipMic=false;runtimePending=false;returningFromSettings=null;settingsGroup.expand(true);
        progress("Configuration saved. Checking Android permissions…");
        advanceSetup();
    }
    private Intent fullScreenIntent(){
        return new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,Uri.parse("package:"+getPackageName()));
    }
    private boolean notificationAllowed(){return Notifications.manager(this).areNotificationsEnabled();}
    private boolean micAllowed(){return checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;}
    private boolean channelHigh(){
        NotificationChannel c=Notifications.manager(this).getNotificationChannel(Notifications.RING);
        return c!=null&&c.getImportance()>=NotificationManager.IMPORTANCE_HIGH;
    }
    private void openGuidedSettings(SetupSteps.Step step,Intent intent,String message){
        returningFromSettings=step;progress(message);
        try{startActivity(intent);}catch(RuntimeException e){cancelGuidance();showAdvanced(true);alert("Permission setup","Open Android settings and grant the required permission manually.");}
    }
    private void advanceSetup(){
        if(!guiding||runtimePending||returningFromSettings!=null||isFinishing()||isDestroyed())return;
        SetupSteps.Step next=SetupSteps.next(notificationAllowed(),micAllowed(),skipMic,Notifications.manager(this).canUseFullScreenIntent(),channelHigh(),CallPresentation.anyAutomatic(this));
        switch(next){
            case RUNTIME_PERMISSIONS:
                if(!notificationAllowed()&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED){
                    openGuidedSettings(next,new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()),"Enable "+getString(R.string.app_name)+" notifications, then return.");return;
                }
                java.util.ArrayList<String> missing=new java.util.ArrayList<>();
                if(!notificationAllowed())missing.add(Manifest.permission.POST_NOTIFICATIONS);
                if(!micAllowed()&&!skipMic)missing.add(Manifest.permission.RECORD_AUDIO);
                runtimePending=true;progress("Allow notifications and microphone access when prompted.");
                requestPermissions(missing.toArray(new String[0]),GUIDED_PERMISSIONS);break;
            case FULL_SCREEN:
                openGuidedSettings(next,fullScreenIntent(),"Allow full-screen incoming calls, then return.");break;
            case RING_CHANNEL:
                openGuidedSettings(next,new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,Notifications.RING),
                    "Set Incoming doorbell call notifications to High, then return.");break;
            case READY:
                try{
                    savedConfig.validateMonitoring();
                    cancelGuidance();
                    startForegroundService(new Intent(this,RingService.class).setAction(RingService.START));
                    PowerManager power=getSystemService(PowerManager.class);
                    progress(power!=null&&!power.isIgnoringBatteryOptimizations(getPackageName())?
                        "Monitoring requested. For best reliability, choose unrestricted battery use in Android settings.":"Monitoring requested.");
                    toast("Starting monitoring");showAdvanced(false);
                }catch(Exception e){cancelGuidance();showAdvanced(true);alert("Could not start monitoring",safe(e));}
                break;
        }
    }
    private void cancelGuidance(){
        guiding=false;runtimePending=false;returningFromSettings=null;progress("");
    }
    private void handleGuidedPermissions(){
        runtimePending=false;
        if(!guiding)return;
        if(!notificationAllowed()){
            cancelGuidance();showAdvanced(true);
            new AlertDialog.Builder(this).setTitle("Notifications required")
                .setMessage("Allow "+getString(R.string.app_name)+" notifications in Android settings to receive incoming doorbell calls. Then tap Start monitoring.")
                .setPositiveButton("Open settings",(d,w)->startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())))
                .setNegativeButton("Later",null).show();return;
        }
        if(!micAllowed()&&!skipMic){
            cancelGuidance();
            new AlertDialog.Builder(this).setTitle("Microphone not allowed")
                .setMessage("You can still see and hear visitors, but they will not hear you until microphone permission is granted.")
                .setPositiveButton("Continue without mic",(d,w)->{guiding=true;skipMic=true;advanceSetup();})
                .setNeutralButton("Open settings",(d,w)->{showAdvanced(true);startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));})
                .setNegativeButton("Later",null).show();return;
        }
        advanceSetup();
    }
    private void testRing(){
        if(setupBusy||guiding)return;
        try{
            if(savedConfig==null)throw new IllegalStateException("Pair the doorbell and save settings first.");
            savedConfig.validateMonitoring();
            if(!notificationAllowed()||(CallPresentation.anyAutomatic(this)&&!Notifications.manager(this).canUseFullScreenIntent())||!channelHigh())
                throw new IllegalStateException("Complete the required incoming-call permissions first.");
            Config base=savedConfig;
            if(base.doorbells.size()>1){
                String[] names=new String[base.doorbells.size()];
                for(int i=0;i<names.length;i++)names[i]=base.doorbells.get(i).name;
                new AlertDialog.Builder(this).setTitle("Test which doorbell?").setItems(names,(d,i)->scheduleTest(base.doorbells.get(i).id)).setNegativeButton("Cancel",null).show();
            }else scheduleTest(base.cameraId);
        }catch(Exception e){alert("Cannot test",safe(e));}
    }
    private boolean setupCurrent(int gen){return !isFinishing()&&!isDestroyed()&&gen==setupGeneration;}
    private void selectLocalCamera(JSONObject j,boolean automatic){
        String id=j.optString("id","");
        boolean changed=!id.equals(value(camId));
        camId.setText(id);camName.setText(DoorbellDiscovery.name(j,"name"));
        if(changed){stream.setText("");host.setText(SetupAutomation.cameraHost(j));}
        if(automatic){
            toast("Doorbell found: "+DoorbellDiscovery.name(j,"name"));
            if(value(stream).trim().isEmpty()&&value(pin).replace(":","").replace(" ","").matches("(?i)[0-9a-f]{64}"))
                streams(true);
        }
    }
    private void discover(){
        if(setupBusy||guiding)return;
        Config c=config(false);int gen=++setupGeneration;
        new Thread(()->{
            try{
                ProtectClient p=new ProtectClient(c);JSONArray arr;try{arr=p.cameras();}finally{p.close();}
                java.util.List<JSONObject> doorbells=DoorbellDiscovery.cameras(arr,true);
                java.util.List<JSONObject> all=DoorbellDiscovery.cameras(arr,false);
                runOnUiThread(()->{
                    if(!setupCurrent(gen))return;
                    if(doorbells.size()==1){selectLocalCamera(doorbells.get(0),true);return;}
                    java.util.List<JSONObject> options=doorbells.isEmpty()?all:doorbells;
                    if(options.isEmpty()){alert("No cameras","Protect returned no cameras.");return;}
                    String[] names=new String[options.size()];
                    for(int i=0;i<names.length;i++){JSONObject j=options.get(i);names[i]=DoorbellDiscovery.name(j,"name")+" · "+j.optString("type","");}
                    new AlertDialog.Builder(this).setTitle(doorbells.isEmpty()?"No recognised doorbell — choose manually":"Choose your doorbell")
                        .setItems(names,(d,i)->selectLocalCamera(options.get(i),false)).setNegativeButton("Cancel",null).show();
                });
            }catch(Exception e){runOnUiThread(()->{if(setupCurrent(gen))alert("Connection failed",safe(e));});}
        },"UniDi-cameras").start();
    }
    private void streams(boolean automatic){if(setupBusy||guiding)return;Config c=config(false);int gen=++setupGeneration;new Thread(()->{try{
        if(c.cameraId.isEmpty())throw new IllegalArgumentException("Choose a camera first.");
        if(!c.certPin.matches("(?i)[0-9a-f]{64}"))throw new IllegalArgumentException("Enter the verified controller certificate fingerprint first.");
        ProtectClient p=new ProtectClient(c);JSONObject j;try{j=p.streams();}finally{p.close();}
        java.util.ArrayList<String> labels=new java.util.ArrayList<>(), urls=new java.util.ArrayList<>();
        for(SetupAutomation.StreamOption option:SetupAutomation.streams(c.origin,j)){
            labels.add(option.quality+" · encrypted TCP");urls.add(option.url);
        }
        runOnUiThread(()->{if(!setupCurrent(gen)||!c.cameraId.equals(value(camId)))return;
            if(labels.isEmpty()){alert("No encrypted stream","Enable a stream in Protect camera settings or supply the RTSPS URL manually.");return;}
            if(automatic){stream.setText(urls.get(0));toast("Encrypted stream selected: "+labels.get(0));return;}
            new AlertDialog.Builder(this).setTitle("Choose encrypted quality").setItems(labels.toArray(new String[0]),(d,i)->stream.setText(urls.get(i))).setNegativeButton("Cancel",null).show();
        });
    }catch(Exception e){runOnUiThread(()->{if(setupCurrent(gen))alert("Stream lookup failed",safe(e));});}},"UniDi-streams").start();}
    private JSONObject pairedCamera(Config c)throws Exception {
        GatewayClient g=new GatewayClient(c);
        try{return g.pairedCamera();}finally{g.close();}
    }
    private void applyGatewayCamera(JSONObject j){
        gatewayCameraId=j.optString("camera_id");
        gatewayCameraName=DoorbellDiscovery.name(j,"camera_name");
        updateDashboard();
    }
    private void testGateway(){
        if(!ReleaseScope.EXTERNAL_ACCESS||setupBusy||guiding)return;
        Config c=config(true);int gen=++setupGeneration;
        new Thread(()->{
            try{
                JSONObject j=pairedCamera(c);
                runOnUiThread(()->{
                    if(!setupCurrent(gen))return;
                    Config now=config(true);
                    if(!sameGateway(c,now))return;
                    applyGatewayCamera(j);verifiedGateway=config(true);
                    alert("Gateway connected",(j.optBoolean("events_connected")?"Authentication and TLS verified. Protect events connected.":"Authentication and TLS verified. Protect events are not connected yet.")
                        +"\nDoorbell: "+gatewayCameraName+"\nCamera settings filled automatically.");
                });
            }catch(Exception e){runOnUiThread(()->{if(setupCurrent(gen))alert("Gateway connection failed",safe(e));});}
        },"UniDi-gateway-test").start();
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==AUTOMATIC_LOCAL){
            if(resultCode==RESULT_OK){
                try{
                    Config updated=Config.load(this);updated.validateMonitoring();
                    fillLocal(updated);saveAndGuide(updated);
                }catch(Exception e){showAdvanced(true);alert("Automatic setup","Could not load the saved local configuration. Check your Wi-Fi settings.");}
            }
            return;
        }
        if(requestCode==IMPORT_LOCAL){
            if(resultCode==RESULT_OK&&data!=null)importLocal(data.getStringExtra(QrScannerActivity.RESULT));
            return;
        }
        if(!ReleaseScope.EXTERNAL_ACCESS||requestCode!=IMPORT_GATEWAY||resultCode!=RESULT_OK||data==null||data.getData()==null)return;
        Uri selected=data.getData();Config current=config();int gen=++setupGeneration;
        setupBusy=true;progress("Checking the setup file and contacting gateway…");
        new Thread(()->{
            try{
                byte[] bytes;
                try(java.io.InputStream in=getContentResolver().openInputStream(selected)){
                    if(in==null)throw new IllegalArgumentException("Unable to read the selected setup file.");
                    bytes=in.readNBytes(GatewayPairing.MAX_BYTES+1);
                }
                if(bytes.length>GatewayPairing.MAX_BYTES)throw new IllegalArgumentException("Setup file is too large.");
                Config imported;
                try{imported=GatewayPairing.parse(new String(bytes,java.nio.charset.StandardCharsets.UTF_8)).apply(current);}
                finally{java.util.Arrays.fill(bytes,(byte)0);}
                JSONObject j=pairedCamera(imported);
                runOnUiThread(()->{
                    if(!setupCurrent(gen))return;
                    setupBusy=false;
                    gatewayOrigin.setText(imported.gatewayOrigin);gatewayToken.setText(imported.gatewayToken);gatewayPin.setText(imported.gatewayPin);
                    useGateway=true;applyGatewayCamera(j);verifiedGateway=config(true);
                    try{
                        toast("Doorbell verified: "+verifiedGateway.cameraName+". Delete the private setup file after setup.");
                        saveAndGuide(verifiedGateway);
                    }catch(Exception e){progress("");showAdvanced(true);alert("Could not save setup",safe(e));}
                });
            }catch(Exception e){runOnUiThread(()->{if(setupCurrent(gen)){setupBusy=false;progress("");alert("Setup import failed",safe(e));}});}
        },"UniDi-gateway-import").start();
    }
    private Config lastDisplayed;
    private void scheduleTest(String id){
        try{
            startForegroundService(new Intent(this,RingService.class).setAction(RingService.TEST).putExtra(RingService.CAMERA_ID,id));
            toast("Test ring in 5 seconds — lock or leave the phone unlocked to test either alert setting.");
        }catch(Exception e){alert("Cannot test",safe(e));}
    }
    private Spinner choice(String title,String[] items,int selected,java.util.function.IntConsumer listener){
        content.addView(text(title,15,0xFFF0F7F6));
        Spinner spinner=new Spinner(this,Spinner.MODE_DROPDOWN);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);spinner.setSelection(selected,false);
        spinner.setMinimumHeight(dp(48));content.addView(spinner,new LinearLayout.LayoutParams(-1,-2));
        final int[] previous={selected};
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,View view,int position,long id){
                if(previous[0]==position)return;
                previous[0]=position;listener.accept(position);
            }
            @Override public void onNothingSelected(AdapterView<?> p){}
        });
        return spinner;
    }
    private Button managementButton(LinearLayout row,String text,int icon,Runnable action,boolean left){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);
        b.setCompoundDrawablesWithIntrinsicBounds(icon,0,0,0);b.setCompoundDrawablePadding(dp(6));
        b.setPadding(dp(10),0,dp(10),0);b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(52),1);
        p.setMargins(left?0:dp(4),0,left?dp(4):0,0);row.addView(b,p);return b;
    }
    private void showPairedDoors(){
        pairedDoors.removeAllViews();
        if(savedConfig==null||savedConfig.remote)return;
        for(Doorbell door:savedConfig.doorbells){
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label=text(door.name,15,0xFFD8E7E4);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            if(savedConfig.doorbells.size()>1){
                Button remove=new Button(this);remove.setText("Remove");remove.setAllCaps(false);
                remove.setOnClickListener(v->{
                    if(setupBusy||guiding||RingService.activeEvent!=null){toast("Finish the current call or setup first.");return;}
                    new AlertDialog.Builder(this).setTitle("Remove "+door.name+"?")
                        .setMessage("This phone will no longer monitor that doorbell.")
                        .setPositiveButton("Remove",(d,w)->{try{persistLocalChange(savedConfig.removeDoorbell(door.id));}catch(Exception e){alert("Could not remove doorbell",safe(e));}})
                        .setNegativeButton("Cancel",null).show();
                });
                row.addView(remove);
            }
            pairedDoors.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
    }
    private void fillLocal(Config c){
        origin.setText(c.origin);key.setText(c.apiKey);pin.setText(c.certPin);camId.setText(c.cameraId);
        camName.setText(c.cameraName);stream.setText(c.stream);host.setText(c.talkbackHost);useGateway=false;
    }
    private void persistLocalChange(Config c)throws Exception {
        if(RingService.activeEvent!=null)throw new IllegalStateException("End the current call first.");
        c.validateMonitoring();c.save(this);savedConfig=c;maskSavedVideoStream();fillLocal(c);updateDashboard();
        if(RingService.monitoring)startForegroundService(new Intent(this,RingService.class).setAction(RingService.START));
    }
    private void addDevice(){
        if(savedConfig==null||savedConfig.remote||setupBusy||guiding)return;
        final Config base=savedConfig;
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("New device name");
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(22),dp(10),dp(22),dp(8));
        panel.addView(text("Share the saved local Protect setup, including all doorbells and private credentials. Show this QR only to someone you trust.",14,0xFFD8E7E4));
        panel.addView(name);
        AlertDialog prompt=new AlertDialog.Builder(this).setTitle("Add device").setView(panel).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
        prompt.show();prompt.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(value(name).trim().isEmpty()){name.setError("Enter a device name");return;}
            try{
                String n=value(name).trim(),qr=LocalPairing.encode(base,n);
                prompt.dismiss();showQr(n,qr);
                try{
                    if(!SharedDevices.record(this,n))toast("QR created, but the device name could not be saved.");
                }catch(Exception e){toast("QR created, but the device name could not be saved.");}
                showSharedDevices();
            }catch(Exception e){alert("Cannot create QR","The saved setup is invalid or too large for one QR code. Check local setup and try again.");}
        });
    }
    private void showQr(String name,String payload)throws Exception {
        Map<EncodeHintType,Object> hints=new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M);hints.put(EncodeHintType.MARGIN,4);
        com.google.zxing.common.BitMatrix matrix=new QRCodeWriter().encode(payload,BarcodeFormat.QR_CODE,1024,1024,hints);
        int[] pixels=new int[matrix.getWidth()*matrix.getHeight()];int width=matrix.getWidth();
        for(int y=0;y<matrix.getHeight();y++)for(int x=0;x<width;x++)pixels[y*width+x]=matrix.get(x,y)?Color.BLACK:Color.WHITE;
        Bitmap bitmap=Bitmap.createBitmap(pixels,width,matrix.getHeight(),Bitmap.Config.ARGB_8888);
        LinearLayout panel=new LinearLayout(this);panel.setGravity(Gravity.CENTER);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(16),dp(16),dp(16),dp(16));
        TextView title=text(name,20,0xFFF0F7F6);title.setGravity(Gravity.CENTER);panel.addView(title);
        ImageView pic=new ImageView(this);pic.setImageBitmap(bitmap);pic.setContentDescription("Private setup QR code");
        int size=Math.min(dp(300),getResources().getDisplayMetrics().widthPixels-dp(96));
        panel.addView(pic,new LinearLayout.LayoutParams(size,size));
        TextView instruction=text("On the new phone, open Wi-Fi setup → Scan setup QR.\nTap anywhere to close.",14,0xFFD8E7E4);
        instruction.setGravity(Gravity.CENTER);panel.addView(instruction);
        Dialog dialog=new Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);dialog.setContentView(panel);dialog.setCanceledOnTouchOutside(true);
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        View.OnClickListener dismiss=v->dialog.dismiss();
        panel.setOnClickListener(dismiss);pic.setOnClickListener(dismiss);title.setOnClickListener(dismiss);instruction.setOnClickListener(dismiss);
        dialog.setOnDismissListener(d->{pic.setImageDrawable(null);bitmap.recycle();});
        dialog.show();dialog.getWindow().setLayout(-1,-2);
    }
    private void importLocal(String qr){
        if(setupBusy||guiding)return;
        final Config imported;
        try{imported=LocalPairing.decode(qr);}catch(Exception e){alert("Invalid setup QR","Scan a valid DoorGlance local setup QR.");return;}
        new AlertDialog.Builder(this).setTitle("Import setup for "+imported.deviceName+"?")
            .setMessage("Connect to "+imported.origin+" and monitor "+imported.doorbells.size()+" paired doorbell(s). Import only from a device you trust. This replaces any local setup already saved on this phone. Audio and Android permissions remain specific to this phone.")
            .setNegativeButton("Cancel",null).setPositiveButton("Verify & import",(d,w)->verifyLocalImport(imported)).show();
    }
    private void verifyLocalImport(Config imported){
        int gen=++setupGeneration;setupBusy=true;progress("Verifying local controller and paired doorbells…");
        new Thread(()->{
            try{
                ProtectClient client=new ProtectClient(imported);JSONArray arr;try{arr=client.cameras();}finally{client.close();}
                Set<String> ids=new HashSet<>();for(JSONObject camera:DoorbellDiscovery.cameras(arr,false))ids.add(camera.optString("id"));
                for(Doorbell door:imported.doorbells)if(!ids.contains(door.id))throw new IllegalArgumentException("A paired doorbell was not found on the controller.");
                runOnUiThread(()->{
                    if(!setupCurrent(gen))return;
                    setupBusy=false;progress("");
                    try{
                        if(RingService.activeEvent!=null)throw new IllegalStateException("End the current call first.");
                        fillLocal(imported);saveAndGuide(imported);
                    }catch(Exception e){alert("Import could not be saved",safe(e));}
                });
            }catch(Exception e){runOnUiThread(()->{if(setupCurrent(gen)){setupBusy=false;progress("");alert("Could not verify setup","Check that the phone is on the local network, the QR is current, and Protect is reachable.");}});}
        },"DoorGlance-local-import").start();
    }
    private void addDoorbell(){
        if(savedConfig==null||savedConfig.remote||setupBusy||guiding)return;
        Config base=savedConfig;
        if(base.doorbells.size()>=Config.MAX_DOORBELLS){alert("Doorbell limit","Remove a doorbell before adding another.");return;}
        int gen=++setupGeneration;setupBusy=true;progress("Looking for additional doorbells…");
        new Thread(()->{
            try{
                ProtectClient client=new ProtectClient(base);JSONArray arr;try{arr=client.cameras();}finally{client.close();}
                java.util.List<JSONObject> available=DoorbellDiscovery.cameras(arr,true);
                available.removeIf(camera->base.hasDoorbell(camera.optString("id")));
                runOnUiThread(()->{
                    if(!setupCurrent(gen))return;
                    setupBusy=false;progress("");
                    if(available.isEmpty()){alert("No additional doorbells","All recognized doorbells on this Protect controller are already paired, or none were found.");return;}
                    String[] names=new String[available.size()];
                    for(int i=0;i<names.length;i++)names[i]=DoorbellDiscovery.name(available.get(i),"name");
                    new AlertDialog.Builder(this).setTitle("Add doorbell").setItems(names,(d,i)->lookupAdditionalDoorbell(base,available.get(i))).setNegativeButton("Cancel",null).show();
                });
            }catch(Exception e){runOnUiThread(()->{if(setupCurrent(gen)){setupBusy=false;progress("");alert("Doorbell lookup failed","Check Protect connectivity and API permissions.");}});}
        },"DoorGlance-discover-doors").start();
    }
    private void lookupAdditionalDoorbell(Config base,JSONObject camera){
        String id=camera.optString("id"),name=DoorbellDiscovery.name(camera,"name");
        int gen=++setupGeneration;setupBusy=true;progress("Looking up encrypted video stream…");
        new Thread(()->{
            String found="",address=SetupAutomation.cameraHost(camera);
            try{
                Config selected=new Config(base.origin,base.apiKey,id,name,"",base.certPin,"");
                ProtectClient client=new ProtectClient(selected);
                try{
                    try{java.util.List<SetupAutomation.StreamOption> streams=SetupAutomation.streams(base.origin,client.streams());if(!streams.isEmpty())found=streams.get(0).url;}catch(Exception ignored){}
                    if(address.isEmpty())try{address=SetupAutomation.cameraHost(client.cameraDetails());}catch(Exception ignored){}
                }finally{client.close();}
            }catch(Exception ignored){}
            final String result=found,expectedHost=address;
            runOnUiThread(()->{
                if(!setupCurrent(gen))return;
                setupBusy=false;progress("");
                if(savedConfig!=base)return;
                confirmDoorbell(base,id,name,result,expectedHost);
            });
        },"DoorGlance-lookup-door").start();
    }
    private void confirmDoorbell(Config base,String id,String name,String url,String expectedHost){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(20),dp(12),dp(20),dp(4));
        panel.addView(text("Video stream (RTSPS preferred)",14,0xFFD8E7E4));
        EditText videoUrl=new EditText(this);videoUrl.setSingleLine(true);videoUrl.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);videoUrl.setText(url);panel.addView(videoUrl);
        panel.addView(text("camera IP (Find in UniFi app!)",14,0xFFD8E7E4));
        EditText talkHost=new EditText(this);talkHost.setSingleLine(true);
        talkHost.setText(expectedHost);panel.addView(talkHost);
        Button lookupAddress=new Button(this);lookupAddress.setText("Find talkback address");lookupAddress.setAllCaps(false);panel.addView(lookupAddress);
        Button createStream=new Button(this);createStream.setText("Enable medium RTSPS stream");createStream.setAllCaps(false);
        if(url.isEmpty())panel.addView(createStream);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(name).setView(panel).setPositiveButton("Add",null).setNegativeButton("Cancel",null).create();
        dialog.show();
        Config selected=new Config(base.origin,base.apiKey,id,name,"",base.certPin,"");
        lookupAddress.setOnClickListener(v->{
            if(RingService.activeEvent!=null){toast("End the current call first.");return;}
            new AlertDialog.Builder(this).setTitle("Look up talkback endpoint?")
                .setMessage("Allow a temporary Protect talkback session. No microphone capture or audio will be transmitted.")
                .setNegativeButton("Cancel",null).setPositiveButton("Lookup",(d,w)->{
                    if(RingService.activeEvent!=null){toast("End the current call first.");return;}
                    lookupAddress.setEnabled(false);createStream.setEnabled(false);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                    new Thread(()->{
                        String found="";
                        try{ProtectClient c=new ProtectClient(selected);try{found=SetupAutomation.talkbackHost(c.talkback());}finally{c.close();}}catch(Exception ignored){}
                        final String result=found;
                        runOnUiThread(()->{
                            if(isFinishing()||isDestroyed()||!dialog.isShowing()||savedConfig!=base)return;
                            lookupAddress.setEnabled(true);createStream.setEnabled(true);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                            if(result.isEmpty())toast("Talkback address not available. Enter the camera IP or retry.");else talkHost.setText(result);
                        });
                    },"DoorGlance-add-talkback").start();
                }).show();
        });
        createStream.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Enable an encrypted stream?")
            .setMessage("Enable the medium RTSPS stream for "+name+" in Protect?")
            .setNegativeButton("Cancel",null).setPositiveButton("Enable",(d,w)->{
                createStream.setEnabled(false);lookupAddress.setEnabled(false);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                new Thread(()->{
                    String found="";
                    try{
                        ProtectClient c=new ProtectClient(selected);
                        try{
                            java.util.List<SetupAutomation.StreamOption> streams=SetupAutomation.streams(base.origin,c.createMediumStream());
                            if(streams.isEmpty())streams=SetupAutomation.streams(base.origin,c.streams());
                            if(!streams.isEmpty())found=streams.get(0).url;
                        }finally{c.close();}
                    }catch(Exception ignored){}
                    final String result=found;
                    runOnUiThread(()->{
                        if(isFinishing()||isDestroyed()||!dialog.isShowing()||savedConfig!=base)return;
                        createStream.setEnabled(true);lookupAddress.setEnabled(true);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                        if(result.isEmpty())toast("No encrypted stream returned. Enter the URL manually or retry.");else videoUrl.setText(result);
                    });
                },"DoorGlance-add-stream").start();
            }).show());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                if(savedConfig!=base)throw new IllegalStateException("Setup changed. Try again.");
                String verifiedHost=SetupAutomation.validHost(value(talkHost));
                if(verifiedHost.isEmpty())throw new IllegalArgumentException("Enter a valid expected talkback host or camera IP.");
                persistLocalChange(base.addDoorbell(new Doorbell(id,name,value(videoUrl),verifiedHost)));
                dialog.dismiss();toast("Doorbell added: "+name);
            }catch(Exception e){alert("Could not add doorbell",safe(e));}
        });
    }
    private Config config(){return config(useGateway);}
    private Config config(boolean gateway){gateway=ReleaseScope.EXTERNAL_ACCESS&&gateway;return new Config(value(origin),value(key),gateway?gatewayCameraId:value(camId),gateway?gatewayCameraName:value(camName),value(stream),value(pin),value(host),gateway,value(gatewayOrigin),value(gatewayToken),value(gatewayPin));}
    private String value(EditText v){return v==null?"":v.getText().toString();}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int sp,int color){TextView v=new TextView(this);v.setText(value);v.setTextSize(sp);v.setTextColor(color);v.setPadding(0,dp(5),0,dp(5));return v;}
    private void section(String value){TextView v=text(value,18,0xFFF0F7F6);v.setTypeface(null,Typeface.BOLD);v.setPadding(0,dp(20),0,dp(4));content.addView(v);}
    private EditText field(String label,String initial,boolean secret){content.addView(text(label,14,0xFFD8E7E4));EditText e=new EditText(this);e.setText(initial);e.setSingleLine(true);e.setTextColor(Color.WHITE);e.setTextSize(15);e.setInputType(InputType.TYPE_CLASS_TEXT|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));e.setSelectAllOnFocus(false);content.addView(e,new LinearLayout.LayoutParams(-1,-2));return e;}
    private Button button(String value,Runnable callback){Button b=new Button(this);b.setText(value);b.setAllCaps(false);b.setOnClickListener(v->callback.run());content.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;}
    private void permissionState(Button b,boolean granted,String grantedLabel,String actionLabel){
        b.setBackgroundTintList(ColorStateList.valueOf(granted?0xFF53D3B0:0xFF37474A));
        b.setTextColor(granted?0xFF062822:0xFFF0F7F6);
        b.setText(granted?grantedLabel:actionLabel);
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] requested,int[] results){
        super.onRequestPermissionsResult(requestCode,requested,results);
        ui.removeCallbacks(refresh);ui.post(refresh);
        if(requestCode==GUIDED_PERMISSIONS)handleGuidedPermissions();
    }
    private void alert(String title,String message){if(!isFinishing())new AlertDialog.Builder(this).setTitle(title).setMessage(message==null?"Unknown error":message).setPositiveButton("OK",null).show();}
    private String safe(Exception e){if(e instanceof IllegalArgumentException||e instanceof IllegalStateException)return e.getMessage();return e.getClass().getSimpleName()+": check controller address, certificate, network and API permissions.";}
    private void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    @Override protected void onResume(){
        super.onResume();resumed=new java.lang.ref.WeakReference<>(this);ui.removeCallbacks(refresh);ui.post(refresh);
        if(guiding&&returningFromSettings!=null){
            SetupSteps.Step step=returningFromSettings;returningFromSettings=null;
            ui.post(()->{
                if(!guiding||isFinishing()||isDestroyed())return;
                boolean granted=step==SetupSteps.Step.FULL_SCREEN?(!CallPresentation.anyAutomatic(this)||Notifications.manager(this).canUseFullScreenIntent()):
                    step==SetupSteps.Step.RING_CHANNEL?channelHigh():notificationAllowed();
                if(granted)advanceSetup();
                else{cancelGuidance();showAdvanced(true);alert("Setup paused","The required permission was not enabled. Tap Start monitoring when you are ready to continue.");}
            });
        }
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        out.putBoolean("guided",guiding);out.putBoolean("skip_mic",skipMic);out.putBoolean("runtime_pending",runtimePending);
        if(returningFromSettings!=null)out.putString("returning_step",returningFromSettings.name());
    }
    static boolean canOpenIncoming(){
        MainActivity activity=resumed.get();
        return activity!=null&&!activity.isFinishing()&&!activity.isDestroyed()&&activity.hasWindowFocus()
            &&!CallPresentation.locked(activity);
    }
    static boolean openIncoming(Intent intent){
        MainActivity activity=resumed.get();
        if(activity==null||!canOpenIncoming())return false;
        try{activity.startActivity(intent);return true;}catch(RuntimeException e){return false;}
    }
    @Override protected void onPause(){if(resumed.get()==this)resumed.clear();ui.removeCallbacks(refresh);super.onPause();}
}
