package se.vattun.doorglance;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;

/** Local history of issued QR names, not a registry of confirmed or online recipients. */
final class SharedDevices {
    private static final String KEY="shared_device_names";
    private static SharedPreferences prefs(Context c){
        return c.getSharedPreferences("unidi_preferences",Context.MODE_PRIVATE);
    }
    static List<String> names(Context c)throws JSONException {
        return decode(prefs(c).getString(KEY,"[]"));
    }
    static boolean record(Context c,String name)throws JSONException {
        return prefs(c).edit().putString(KEY,encode(remember(names(c),name))).commit();
    }
    static List<String> remember(List<String> existing,String supplied){
        String name=validName(supplied);
        List<String> result=new ArrayList<>(existing);
        for(int i=0;i<result.size();i++){
            if(result.get(i).equalsIgnoreCase(name)){
                result.set(i,name); // Reissuing a QR for a named device need not duplicate its row.
                return result;
            }
        }
        result.add(name);
        return result;
    }
    static String encode(List<String> names){
        JSONArray array=new JSONArray();
        for(String name:names)array.put(validName(name));
        return array.toString();
    }
    static List<String> decode(String raw)throws JSONException{
        JSONArray array=new JSONArray(raw);
        List<String> result=new ArrayList<>();
        for(int i=0;i<array.length();i++)result=remember(result,array.getString(i));
        return result;
    }
    private static String validName(String value){
        String name=value.trim();
        if(name.isEmpty()||name.length()>80)throw new IllegalArgumentException("Enter a device name (up to 80 characters).");
        return name;
    }
}
