package se.vattun.doorglance;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Local-only onboarding. Private configuration is committed only after the final confirmation. */
public final class AutomaticSetupActivity extends Activity {
    static final String INITIAL_ORIGIN="initial_local_origin";
    private static final int TEXT=0xFFF0F7F6,MUTED=0xFFB7C7CA,ACCENT=0xFF53D3B0;
    private LinearLayout body;
    private Config previous,selected;
    private ControllerFinder.Wifi wifi;
    private ControllerFinder.Candidate controller;
    private List<ControllerFinder.Candidate> candidates=new ArrayList<>();
    private List<SetupAutomation.StreamOption> streamChoices=new ArrayList<>();
    private String streamUrl="",talkHost="",status="",initialOrigin="";
    private boolean busy;
    private int generation;

    @Override public void onCreate(Bundle state){
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        try{Config c=Config.load(this);if(!c.remote)previous=c;}catch(Exception ignored){}
        String userOrigin=getIntent().getStringExtra(INITIAL_ORIGIN);
        initialOrigin=userOrigin==null?"":userOrigin;
        if(initialOrigin.trim().isEmpty()&&previous!=null)initialOrigin=previous.origin;
        discover();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,int sp,int color){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(sp);t.setTextColor(color);t.setPadding(0,dp(5),0,dp(5));return t;
    }
    private void screen(String title,String message){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(0xFF13191C);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(22),dp(26),dp(22),dp(24));
        body.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets a=i.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(dp(22)+a.left,dp(26)+a.top,dp(22)+a.right,dp(24)+a.bottom);return i;});
        scroll.addView(body);setContentView(scroll);
        TextView heading=text(title,28,ACCENT);heading.setTypeface(null,Typeface.BOLD);body.addView(heading);
        if(!message.isEmpty())body.addView(text(message,16,MUTED));
    }
    private Button button(String label,Runnable action,boolean primary){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(15);
        b.setMinHeight(dp(48));b.setOnClickListener(v->action.run());
        if(primary){b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ACCENT));b.setTextColor(0xFF062822);}
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);body.addView(b,lp);return b;
    }
    private EditText field(String label,String value,boolean secret){
        body.addView(text(label,14,TEXT));EditText e=new EditText(this);e.setSingleLine(true);e.setText(value);
        int type=InputType.TYPE_CLASS_TEXT|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setInputType(type);e.setTextColor(Color.WHITE);e.setHintTextColor(MUTED);body.addView(e);return e;
    }
    private void cancel(){button("Cancel setup",this::finish,false);}
    private void tell(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    private void error(String title,String message){if(!isFinishing()&&!isDestroyed())new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK",null).show();}
    private <T> void perform(String title,String details,Callable<T> action,Consumer<T> success,Consumer<Exception> failure){
        if(busy||isFinishing())return;
        busy=true;int gen=++generation;screen(title,details);
        ProgressBar spinner=new ProgressBar(this);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(42),dp(42));
        p.gravity=Gravity.CENTER;p.topMargin=dp(24);p.bottomMargin=dp(24);body.addView(spinner,p);cancel();
        new Thread(()->{
            try{
                T result=action.call();
                runOnUiThread(()->{
                    if(gen!=generation||isFinishing()||isDestroyed())return;busy=false;success.accept(result);
                });
            }catch(Exception e){
                runOnUiThread(()->{
                    if(gen!=generation||isFinishing()||isDestroyed())return;busy=false;failure.accept(e);
                });
            }
        },"DoorGlance-automatic-setup").start();
    }
    private void discover(){
        wifi=ControllerFinder.wifi(this);
        if(wifi==null){
            screen("Connect to Wi-Fi","Automatic setup searches your connected Wi-Fi only. Connect to the network that can reach your Protect console.");
            button("Try again",this::discover,true);cancel();return;
        }
        final ControllerFinder.Wifi network=wifi;
        perform("Finding controllers","Checking your Wi-Fi gateway and advertised local services. No API credentials are sent.",
            ()->ControllerFinder.discover(getApplicationContext(),network,initialOrigin),
            found->{candidates=found;chooseController("");},
            e->chooseController("Discovery was unavailable. Enter the local controller address below."));
    }
    private void chooseController(String notice){
        screen("Choose your controller",notice.isEmpty()?
            (candidates.isEmpty()?"No HTTPS controller responded automatically. Search your local subnet or enter its address.":"Select the HTTPS device that runs UniFi Protect. Candidates are not yet authenticated.") : notice);
        for(ControllerFinder.Candidate c:candidates){
            String label=c.origin+"\n"+c.description+(c.likelyUniFi()?" · possible UniFi":"");
            button(label,()->inspect(c.origin,c.description),false);
        }
        if(wifi!=null)button("Search local subnet",()->{
            final ControllerFinder.Wifi network=wifi;
            perform("Searching local subnet","Checking HTTPS on the directly connected private IPv4 subnet (at most one /24). No credentials are sent.",
                ()->ControllerFinder.scanSubnet(network),
                found->{Map<String,ControllerFinder.Candidate> combined=new LinkedHashMap<>();
                    for(ControllerFinder.Candidate c:candidates)combined.put(c.origin,c);
                    for(ControllerFinder.Candidate c:found)combined.putIfAbsent(c.origin,c);
                    candidates=new ArrayList<>(combined.values());chooseController(found.isEmpty()?"No additional HTTPS hosts were found. Enter the controller address manually.":"Select the correct HTTPS host; not every result is a UniFi console.");},
                e->chooseController("Subnet discovery could not complete. Enter the controller address manually."));
        },false);
        EditText address=field("Or enter controller IP / hostname",initialOrigin,false);address.setHint("https://protect.example.test");
        button("Retrieve certificate",()->inspect(address.getText().toString(),"Manually entered controller"),true);
        cancel();
    }
    private void inspect(String origin,String description){
        final String normalized;
        try{normalized=SetupAutomation.normalizeOrigin(origin);}catch(Exception e){error("Invalid address","Enter an HTTPS origin or a local IP/hostname, without an API path.");return;}
        // Re-select Wi-Fi in case the user changed networks while viewing this screen.
        wifi=ControllerFinder.wifi(this);
        if(wifi==null){discover();return;}
        final ControllerFinder.Wifi network=wifi;
        initialOrigin=normalized;
        perform("Retrieving certificate","Reading the certificate without sending credentials to "+normalized+".",
            ()->ControllerFinder.inspect(network,normalized,description),
            c->{controller=c;if(SetupAutomation.previouslyVerified(previous,c.origin,c.fingerprint))apiKey(previous.apiKey);else verifyCertificate();},
            e->chooseController("Could not retrieve a valid certificate. Check local routing, port and console address."));
    }
    private void verifyCertificate(){
        boolean changed=SetupAutomation.sameOrigin(previous,controller.origin)&&previous!=null&&!previous.certPin.isEmpty();
        screen("Verify controller certificate",controller.origin+"\n"+(changed?
            "Warning: the certificate differs from the previously saved fingerprint. Do not approve it unless you independently confirm the replacement.":
            "Compare this SHA-256 fingerprint with the real console certificate using a trusted administrator or an already trusted connection. Discovery alone does not establish identity."));
        body.addView(text("Certificate subject",14,MUTED));body.addView(text(controller.subject,15,TEXT));
        body.addView(text("SHA-256 fingerprint",14,MUTED));
        TextView hash=text(SetupAutomation.displayPin(controller.fingerprint),16,TEXT);hash.setTypeface(Typeface.MONOSPACE);hash.setTextIsSelectable(true);body.addView(hash);
        if(changed){body.addView(text("Previously saved fingerprint",14,MUTED));body.addView(text(SetupAutomation.displayPin(previous.certPin),14,TEXT));}
        CheckBox verified=new CheckBox(this);verified.setText("I independently verified this fingerprint");verified.setTextColor(TEXT);body.addView(verified);
        Button next=button("Trust verified certificate",()->{
            if(!verified.isChecked())return;apiKey("");
        },true);next.setEnabled(false);verified.setOnCheckedChangeListener((v,on)->next.setEnabled(on));
        button("Choose another controller",()->chooseController(""),false);cancel();
    }
    private void apiKey(String suggested){
        screen("Protect API key","Controller: "+controller.origin+"\nCreate a dedicated integration API key in Protect, copy it once and paste it here. DoorGlance cannot inherit the official app's login.");
        EditText secret=field("Protect API key",suggested,true);secret.setHint("Paste API key");
        secret.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(512)});
        button("Open Protect integration settings",()->{
            try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(controller.origin+"/protect/integrations/")));}
            catch(ActivityNotFoundException e){tell("Open Protect on a trusted device and navigate to Integrations.");}
        },false);
        button("Paste API key",()->{
            ClipboardManager clipboard=getSystemService(ClipboardManager.class);
            ClipData clip=clipboard==null?null:clipboard.getPrimaryClip();
            CharSequence pasted=clip==null||clip.getItemCount()==0?null:clip.getItemAt(0).getText();
            if(pasted==null||pasted.toString().trim().isEmpty()){tell("Copy the Protect API key first.");return;}
            secret.setText(pasted.toString().trim());
        },false);
        button("Find doorbell",()->{
            String key=secret.getText().toString().trim();
            if(key.isEmpty()){secret.setError("Enter the Protect API key");return;}
            findDoorbells(key);
        },true);
        button("Choose another controller",()->chooseController(""),false);
        cancel();
    }
    private void findDoorbells(String key){
        final Config auth=new Config(controller.origin,key,"","","",controller.fingerprint,"");
        perform("Finding doorbells","Authenticating to the verified controller and retrieving camera information.",
            ()->{ProtectClient p=new ProtectClient(auth);try{return p.cameras();}finally{p.close();}},
            arr->chooseDoorbell(auth,arr),
            e->{apiKey(key);error("Protect connection failed","Check the API key, the controller certificate and Protect API permissions. No setup was saved.");});
    }
    private void chooseDoorbell(Config auth,JSONArray arr){
        List<JSONObject> recognized=DoorbellDiscovery.cameras(arr,true),all=DoorbellDiscovery.cameras(arr,false);
        if(recognized.size()==1){loadDoorbell(auth,recognized.get(0));return;}
        List<JSONObject> options=recognized.isEmpty()?all:recognized;
        screen("Choose doorbell",options.isEmpty()?"Protect returned no cameras. Check that your doorbell is adopted.":recognized.isEmpty()?"Protect did not identify a supported doorbell model. Select the correct camera manually.":"More than one doorbell was found. Choose the first doorbell to monitor; you can add others later.");
        for(JSONObject camera:options){
            String name=DoorbellDiscovery.name(camera,"name"),model=camera.optString("type","");
            button(name+(model.isEmpty()?"":"\n"+model),()->loadDoorbell(auth,camera),false);
        }
        button("Back to API key",()->apiKey(auth.apiKey),false);cancel();
    }
    private static final class DoorData{
        List<SetupAutomation.StreamOption> streams=new ArrayList<>();String host="";
    }
    private void loadDoorbell(Config auth,JSONObject camera){
        selected=new Config(auth.origin,auth.apiKey,camera.optString("id"),DoorbellDiscovery.name(camera,"name"),"",auth.certPin,"");
        final Config door=selected;
        perform("Configuring "+door.cameraName,"Retrieving available encrypted video streams and camera address.",
            ()->{
                DoorData d=new DoorData();d.host=SetupAutomation.cameraHost(camera);
                ProtectClient p=new ProtectClient(door);try{
                    try{d.streams=SetupAutomation.streams(door.origin,p.streams());}catch(Exception ignored){}
                    if(d.host.isEmpty())try{d.host=SetupAutomation.cameraHost(p.cameraDetails());}catch(Exception ignored){}
                }finally{p.close();}return d;
            },
            d->{streamChoices=d.streams;streamUrl=streamChoices.isEmpty()?"":streamChoices.get(0).url;talkHost=d.host;status="";review();},
            e->{streamChoices=new ArrayList<>();streamUrl="";talkHost=SetupAutomation.cameraHost(camera);status="Automatic video lookup failed. Check Protect connectivity or enter a local stream.";review();});
    }
    private void review(){
        screen("Review "+selected.cameraName,"Doorbell ID and name have been filled from Protect. Confirm any remaining settings before saving.");
        if(previous!=null&&!previous.doorbells.isEmpty()){
            boolean same=SetupAutomation.previouslyVerified(previous,selected.origin,selected.certPin);
            body.addView(text(same?"Other paired doorbells on this verified controller are retained.":"This will replace the previous controller configuration and paired doorbells on this phone.",14,MUTED));
        }
        if(!status.isEmpty())body.addView(text(status,14,0xFFF9C76D));
        if(!streamChoices.isEmpty()){
            String quality="";
            for(SetupAutomation.StreamOption choice:streamChoices)if(choice.url.equals(streamUrl)){quality=choice.quality;break;}
            body.addView(text(quality.isEmpty()?"Encrypted stream available":"Encrypted stream found · "+quality,15,ACCENT));
        }
        EditText video=field("Video stream (RTSPS preferred)",streamUrl,false);
        if(streamChoices.isEmpty()){
            body.addView(text("Protect returned no compatible encrypted URL. You can enable a medium stream or enter an existing URL.",14,MUTED));
            button("Enable medium RTSPS stream",()->{
                streamUrl=video.getText().toString(); // Other fields are captured by their own listeners below.
                new AlertDialog.Builder(this).setTitle("Enable an encrypted stream?")
                    .setMessage("Allow DoorGlance to enable the medium RTSPS stream for "+selected.cameraName+" in Protect. This changes that camera's stream settings.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Enable",(d,w)->enableStream()).show();
            },false);
        }
        if(streamChoices.size()>1){
            button("Choose stream quality",()->{
                String[] labels=new String[streamChoices.size()];
                for(int i=0;i<labels.length;i++)labels[i]=streamChoices.get(i).quality;
                new AlertDialog.Builder(this).setTitle("Stream quality").setItems(labels,(d,i)->{streamUrl=streamChoices.get(i).url;video.setText(streamUrl);}).setNegativeButton("Cancel",null).show();
            },false);
        }
        EditText talk=field("camera IP (Find in UniFi app!)",talkHost,false);
        if(!talkHost.isEmpty())body.addView(text("Address found from Protect. Verify it is the expected camera or console.",14,ACCENT));
        button("Find talkback address",()->{
            streamUrl=video.getText().toString();talkHost=talk.getText().toString();
            if(RingService.activeEvent!=null){error("Call active","End the current doorbell call before looking up the address.");return;}
            new AlertDialog.Builder(this).setTitle("Look up talkback endpoint?")
                .setMessage("Protect will create a temporary talkback session to reveal the destination. DoorGlance will not open the microphone or send audio; the session may be reserved briefly.")
                .setNegativeButton("Cancel",null).setPositiveButton("Lookup",(d,w)->lookupTalkback()).show();
        },false);
        // Keep typed fallback values when returning from another guided lookup.
        talk.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){talkHost=s.toString();}
            public void afterTextChanged(android.text.Editable e){}
        });
        video.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){streamUrl=s.toString();}
            public void afterTextChanged(android.text.Editable e){}
        });
        button("Save setup & start",()->finishSetup(video.getText().toString(),talk.getText().toString()),true);
        button("Choose another controller",()->chooseController(""),false);
        cancel();
    }
    private void enableStream(){
        final Config door=selected;
        perform("Enabling encrypted stream","Requesting the medium RTSPS stream you approved.",
            ()->{ProtectClient p=new ProtectClient(door);try{
                List<SetupAutomation.StreamOption> found=SetupAutomation.streams(door.origin,p.createMediumStream());
                return found.isEmpty()?SetupAutomation.streams(door.origin,p.streams()):found;
            }finally{p.close();}},
            found->{streamChoices=found;if(!found.isEmpty()){streamUrl=found.get(0).url;status="";}else status="No encrypted URL was returned. Enter a stream from Protect.";review();},
            e->{status="Unable to enable the stream. Check the API key permissions and camera settings.";review();});
    }
    private void lookupTalkback(){
        final Config door=selected;
        if(RingService.activeEvent!=null){error("Call active","End the current doorbell call first.");return;}
        perform("Finding talkback address","Reading the authorized destination from Protect. No microphone capture or audio transmission.",
            ()->{ProtectClient p=new ProtectClient(door);try{return SetupAutomation.talkbackHost(p.talkback());}finally{p.close();}},
            found->{if(!found.isEmpty()){talkHost=found;status="";}else status="Protect did not return a supported talkback address. Enter the expected camera IP.";review();},
            e->{status="Talkback lookup failed. The camera may be busy or unavailable. Enter the expected camera IP or retry.";review();});
    }
    private void finishSetup(String video,String host){
        try{
            if(RingService.activeEvent!=null)throw new IllegalStateException("End the current doorbell call before saving.");
            String expected=SetupAutomation.validHost(host);
            if(expected.isEmpty())throw new IllegalArgumentException("Enter a valid expected talkback host or camera IP.");
            Config result=new Config(selected.origin,selected.apiKey,selected.cameraId,selected.cameraName,video,selected.certPin,expected);
            result=SetupAutomation.preserveExisting(result,previous);result.validateMonitoring();
            // The new setup is stored encrypted, not sent in an Intent or written to a log.
            result.save(this);setResult(RESULT_OK);finish();
        }catch(Exception e){error("Cannot save setup",e instanceof IllegalArgumentException||e instanceof IllegalStateException?e.getMessage():"Verify the stream URL and talkback address and try again.");}
    }
    @Override protected void onDestroy(){generation++;super.onDestroy();}
}
