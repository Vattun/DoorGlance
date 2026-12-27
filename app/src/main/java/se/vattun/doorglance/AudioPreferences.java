package se.vattun.doorglance;

import android.content.Context;

final class AudioPreferences {
    static final String SPEAKER="auto_speaker", MIC="auto_microphone";
    static boolean enabled(Context c,String key){
        return c.getSharedPreferences("unidi_preferences",Context.MODE_PRIVATE).getBoolean(key,false);
    }
    static boolean set(Context c,String key,boolean on){
        return c.getSharedPreferences("unidi_preferences",Context.MODE_PRIVATE).edit().putBoolean(key,on).commit();
    }
}
