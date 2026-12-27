package se.vattun.doorglance;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.PowerManager;

/** Non-secret, immediately applied incoming-call preferences. */
final class CallPresentation {
    static final String EXTRA_MANUAL_OPEN="manual_notification_open";
    private static final String LEGACY="auto_show_video";
    private static final String LOCKED="auto_show_video_locked", UNLOCKED="auto_show_video_unlocked";
    private static SharedPreferences prefs(Context c){
        return c.getSharedPreferences("unidi_preferences",Context.MODE_PRIVATE);
    }
    static boolean automatic(Context c,boolean locked){
        SharedPreferences p=prefs(c);
        // Existing installations keep their single preference as the default for both states.
        return p.getBoolean(locked?LOCKED:UNLOCKED,p.getBoolean(LEGACY,true));
    }
    static boolean setAutomatic(Context c,boolean locked,boolean enabled){
        return prefs(c).edit().putBoolean(locked?LOCKED:UNLOCKED,enabled).commit();
    }
    static boolean anyAutomatic(Context c){
        return anyAutomatic(automatic(c,true),automatic(c,false));
    }
    static boolean anyAutomatic(boolean lockedAutomatic,boolean unlockedAutomatic){
        return lockedAutomatic||unlockedAutomatic;
    }
    static boolean select(boolean locked,boolean lockedAutomatic,boolean unlockedAutomatic){
        return locked?lockedAutomatic:unlockedAutomatic;
    }
    static boolean locked(Context c){
        KeyguardManager keyguard=c.getSystemService(KeyguardManager.class);
        PowerManager power=c.getSystemService(PowerManager.class);
        return (keyguard!=null&&keyguard.isKeyguardLocked())||(power!=null&&!power.isInteractive());
    }
    // A real notification tap is distinct from an automatic full-screen launch.
    static boolean shouldPlayRingtone(boolean manualOpen){return !manualOpen;}
    static boolean fullScreenRequired(boolean automatic){return automatic;}
}
