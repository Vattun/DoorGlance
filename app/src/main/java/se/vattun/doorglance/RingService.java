package se.vattun.doorglance;

import android.app.Service;
import android.content.Intent;
import android.os.*;
import okhttp3.*;
import java.util.LinkedHashSet;

public final class RingService extends Service {
    static final String START="start",STOP="stop",TEST="test";
    static volatile RingService instance;
    static volatile String status="Monitor stopped", activeEvent;
    static volatile boolean monitoring;
    private static volatile Config activeConfig;
    static Config configForEvent(String event){return event!=null&&event.equals(activeEvent)?activeConfig:null;}
    static final String CAMERA_ID="test_camera_id";
    static volatile Runnable dismissListener;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final LinkedHashSet<String> seen=new LinkedHashSet<>();
    private ProtectClient client; private GatewayClient gateway; private Config config; private WebSocket socket; private int failures,generation;
    private boolean running;
    @Override public void onCreate(){super.onCreate();instance=this;Notifications.channels(this);}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        String action=intent==null?START:intent.getAction();
        if(STOP.equals(action)){stopSelf();return START_NOT_STICKY;}
        if(TEST.equals(action)){
            if(!running){startForeground(Notifications.MONITOR_ID,Notifications.monitoring(this,"Test call scheduled"));}
            String camera=intent.getStringExtra(CAMERA_ID);
            handler.postDelayed(()->{try{Config test=Config.load(this);test.validateMonitoring();Config selected=test.forDoorbell(camera==null?test.cameraId:camera);if(selected!=null)ring("test-"+System.currentTimeMillis(),selected);}catch(Exception e){update("Cannot read saved configuration");}},5_000);
            return running?START_STICKY:START_NOT_STICKY;
        }
        startForeground(Notifications.MONITOR_ID,Notifications.monitoring(this,"Connecting to Protect"));
        closeConnection();running=true;monitoring=true;failures=0;
        try{config=Config.load(this);config.validateMonitoring();if(config.remote)gateway=new GatewayClient(config);else client=new ProtectClient(config);connect();}
        catch(Exception e){update("Configuration or TLS setup error — open "+getString(R.string.app_name));running=false;monitoring=false;stopSelf();return START_NOT_STICKY;}
        return START_STICKY;
    }
    private void connect(){if(!running||(client==null&&gateway==null))return;int gen=++generation;Config current=config;update(config.remote?"Connecting to gateway":"Connecting to Protect");WebSocketListener listener=new WebSocketListener(){
        @Override public void onOpen(WebSocket ws,Response response){handler.post(()->{if(gen==generation){failures=0;update(current.remote?"Gateway connected · listening":"Listening for rings");}});}
        @Override public void onMessage(WebSocket ws,String text){RingEvent.Match match=RingEvent.match(text,System.currentTimeMillis());if(match!=null){Config door=current.forDoorbell(match.cameraId);if(door!=null)handler.post(()->{if(gen==generation)ring(match.id,door);});}}
        @Override public void onFailure(WebSocket ws,Throwable t,Response r){handler.post(()->{if(gen==generation)retry(r==null?"Connection lost":"Protect HTTP "+r.code());});}
        @Override public void onClosed(WebSocket ws,int code,String reason){handler.post(()->{if(gen==generation)retry("Connection closed");});}
        @Override public void onClosing(WebSocket ws,int code,String reason){ws.close(code,null);}
    };socket=gateway!=null?gateway.subscribe(listener):client.subscribe(listener);}
    private void retry(String why){if(!running)return;int g=++generation;int delay=Math.min(60,1<<Math.min(6,failures++));update(why+" · retry in "+delay+"s");handler.postDelayed(()->{if(g==generation)connect();},delay*1000L);}
    private void ring(String id,Config selected){
        if(!seen.add(id))return;while(seen.size()>128)seen.remove(seen.iterator().next());
        if(activeEvent!=null)return;
        activeConfig=selected;activeEvent=id;
        try{Notifications.announce(this,id,selected.cameraName);}catch(SecurityException e){activeEvent=null;activeConfig=null;update("Grant notification permission to receive calls");return;}
        handler.postDelayed(()->{if(id.equals(activeEvent)&&dismissListener==null)dismiss(id);},60_000);
    }
    static void dismiss(String id){RingService s=instance;if(s!=null)s.handler.post(()->{if(id!=null&&!id.equals(activeEvent))return;activeEvent=null;activeConfig=null;Notifications.manager(s).cancel(Notifications.RING_ID);Runnable callback=dismissListener;if(callback!=null)callback.run();if(!s.running)s.stopSelf();});}
    private void update(String s){status=s;try{Notifications.manager(this).notify(Notifications.MONITOR_ID,Notifications.monitoring(this,s));}catch(SecurityException ignored){}}
    private void closeConnection(){generation++;if(socket!=null)socket.cancel();if(client!=null)client.close();client=null;if(gateway!=null)gateway.close();gateway=null;socket=null;}
    @Override public void onDestroy(){running=false;monitoring=false;handler.removeCallbacksAndMessages(null);closeConnection();activeEvent=null;activeConfig=null;Notifications.manager(this).cancel(Notifications.RING_ID);stopForeground(STOP_FOREGROUND_REMOVE);instance=null;status="Monitor stopped";Runnable callback=dismissListener;dismissListener=null;if(callback!=null)callback.run();super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}
