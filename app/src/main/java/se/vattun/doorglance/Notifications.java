package se.vattun.doorglance;

import android.app.*;
import android.content.*;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;

final class Notifications {
    static final String MONITOR="unidi_monitor", RING="unidi_ring";
    static final int MONITOR_ID=100, RING_ID=101;
    static NotificationManager manager(Context c){return c.getSystemService(NotificationManager.class);}
    static void channels(Context c){
        NotificationChannel m=new NotificationChannel(MONITOR,"Doorbell monitoring",NotificationManager.IMPORTANCE_LOW);m.setShowBadge(false);
        NotificationChannel r=new NotificationChannel(RING,"Incoming doorbell call",NotificationManager.IMPORTANCE_HIGH);r.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);r.enableVibration(true);
        r.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build());
        manager(c).createNotificationChannel(m);manager(c).createNotificationChannel(r);
    }
    static PendingIntent settings(Context c){return PendingIntent.getActivity(c,1,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
    static Notification monitoring(Context c,String status) {return new Notification.Builder(c,MONITOR).setSmallIcon(R.drawable.ic_unidi).setContentTitle(c.getString(R.string.app_name)+" monitoring").setContentText(status).setContentIntent(settings(c)).setOngoing(true).setOnlyAlertOnce(true).build();}
    private static Intent incomingIntent(Context c,String event,boolean manual){
        return new Intent(c,CallActivity.class)
            .setData(Uri.parse("doorglance://incoming/"+(manual?"tap/":"auto/")+Uri.encode(event)))
            .putExtra("event",event).putExtra(CallPresentation.EXTRA_MANUAL_OPEN,manual)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_NO_USER_ACTION|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }
    private static PendingIntent incoming(Context c,String event,boolean manual){
        return PendingIntent.getActivity(c,manual?2:4,incomingIntent(c,event,manual),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static void announce(Context c,String event,String name){
        PendingIntent open=incoming(c,event,true);
        Intent d=new Intent(c,DismissReceiver.class).putExtra("event",event).setData(Uri.parse("doorglance://dismiss/"+Uri.encode(event)));
        PendingIntent dismiss=PendingIntent.getBroadcast(c,3,d,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder builder=new Notification.Builder(c,RING).setSmallIcon(R.drawable.ic_unidi)
            .setContentTitle(name+" is ringing").setContentText("Open live doorbell video")
            .setCategory(Notification.CATEGORY_CALL).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true).setContentIntent(open).setTimeoutAfter(60_000)
            .addAction(new Notification.Action.Builder(null,"Open video",open).build())
            .addAction(new Notification.Action.Builder(null,"Dismiss",dismiss).build());
        // Snapshot the state at the moment of the ring, not when the app was opened.
        boolean locked=CallPresentation.locked(c);
        boolean automatic=CallPresentation.select(locked,CallPresentation.automatic(c,true),CallPresentation.automatic(c,false));
        boolean openVisible=automatic&&!locked&&MainActivity.canOpenIncoming();
        if(automatic&&!openVisible)builder.setFullScreenIntent(incoming(c,event,false),true);
        manager(c).notify(RING_ID,builder.build());
        // When our own Activity is focused, it can open video directly. Otherwise use Android's
        // full-screen notification mechanism (which can fall back to a heads-up alert).
        if(openVisible&&!MainActivity.openIncoming(incomingIntent(c,event,false))){
            builder.setFullScreenIntent(incoming(c,event,false),true).setOnlyAlertOnce(true);
            manager(c).notify(RING_ID,builder.build());
        }
    }
}
