package se.vattun.doorglance;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class DoorbellDiscovery {
    // Match the hardware model, not the user-assigned camera name or generic speaker capability.
    static boolean isDoorbell(JSONObject camera) {
        JSONObject flags=camera.optJSONObject("featureFlags");
        if(camera.optBoolean("isDoorbell",false)||(flags!=null&&flags.optBoolean("isDoorbell",false)))return true;
        String model=(camera.optString("type","")+" "+camera.optString("modelKey","")).toLowerCase(Locale.ROOT);
        return model.matches(".*\\bdoorbell\\b.*")||model.matches(".*\\bg[0-9]+(?:\\s+pro)?\\s+entry\\b.*");
    }
    static List<JSONObject> cameras(JSONArray arr,boolean onlyDoorbells) {
        List<JSONObject> out=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<arr.length();i++){
            JSONObject j=arr.optJSONObject(i);
            if(j==null||j.optString("id","").trim().isEmpty()||(onlyDoorbells&&!isDoorbell(j)))continue;
            if(seen.add(j.optString("id")))out.add(j);
        }
        return out;
    }
    static String name(JSONObject camera,String key) {
        Object value=camera.opt(key);
        return value instanceof String&&!((String)value).trim().isEmpty()?(String)value:"Doorbell";
    }
}
