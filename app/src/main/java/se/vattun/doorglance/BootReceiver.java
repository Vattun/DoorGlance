package se.vattun.doorglance;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** Start the existing event-only foreground monitor after the first post-reboot unlock. */
public final class BootReceiver extends BroadcastReceiver {
    static boolean enabled(Context c) {
        return c.getSharedPreferences("unidi",Context.MODE_PRIVATE).getBoolean("start_on_boot",false);
    }
    static boolean setEnabled(Context c,boolean enabled) {
        return c.getSharedPreferences("unidi",Context.MODE_PRIVATE).edit().putBoolean("start_on_boot",enabled).commit();
    }
    @Override public void onReceive(Context c,Intent intent) {
        if(!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())||!enabled(c))return;
        if(!c.getSharedPreferences("unidi",Context.MODE_PRIVATE).contains("config"))return;
        try {
            Notifications.channels(c);
            NotificationManager n=Notifications.manager(c);
            if(!n.areNotificationsEnabled()||(CallPresentation.anyAutomatic(c)&&!n.canUseFullScreenIntent())
                    ||n.getNotificationChannel(Notifications.RING).getImportance()<NotificationManager.IMPORTANCE_HIGH)return;
            // Do not open the mic, camera, Activity or network in the receiver.
            // RingService validates the saved, Keystore-encrypted configuration.
            if(!RingService.monitoring)c.startForegroundService(new Intent(c,RingService.class).setAction(RingService.START));
        }catch(RuntimeException e){
            Log.w("UniDi","Boot monitor start unavailable: "+e.getClass().getSimpleName());
        }
    }
}
