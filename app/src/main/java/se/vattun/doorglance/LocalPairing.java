package se.vattun.doorglance;

import org.json.JSONObject;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.List;
import java.util.Base64;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Private, local-only transferable setup. Never log or persist the encoded QR itself. */
final class LocalPairing {
    static final String PREFIX="DG1:";
    static final int MAX_ENCODED=2200, MAX_JSON=32768;
    static String encode(Config c,String deviceName)throws Exception {
        c.validateMonitoring();if(c.remote)throw new IllegalArgumentException("Only local setup can be shared.");
        String name=deviceName.trim();if(name.isEmpty()||name.length()>80)throw new IllegalArgumentException("Enter a device name (up to 80 characters).");
        JSONArray arr=new JSONArray();for(Doorbell d:c.doorbells)arr.put(d.json());
        JSONObject j=new JSONObject().put("format","doorglance-local-v1").put("deviceName",name).put("origin",c.origin).put("apiKey",c.apiKey).put("certPin",c.certPin).put("doorbells",arr);
        byte[] raw=j.toString().getBytes(StandardCharsets.UTF_8);if(raw.length>MAX_JSON)throw new IllegalArgumentException("Setup is too large for a QR code.");
        ByteArrayOutputStream output=new ByteArrayOutputStream();try(GZIPOutputStream gzip=new GZIPOutputStream(output)){gzip.write(raw);}
        String encoded=PREFIX+Base64.getUrlEncoder().withoutPadding().encodeToString(output.toByteArray());
        if(encoded.length()>MAX_ENCODED)throw new IllegalArgumentException("Setup is too large for one QR code.");
        return encoded;
    }
    static Config decode(String qr)throws Exception {
        if(qr==null||!qr.startsWith(PREFIX)||qr.length()>MAX_ENCODED)throw new IllegalArgumentException("Not a supported DoorGlance pairing QR.");
        byte[] compressed=Base64.getUrlDecoder().decode(qr.substring(PREFIX.length()));ByteArrayOutputStream raw=new ByteArrayOutputStream();
        try(GZIPInputStream gzip=new GZIPInputStream(new ByteArrayInputStream(compressed))){
            byte[] buf=new byte[1024];int n;while((n=gzip.read(buf))!=-1){if(raw.size()+n>MAX_JSON)throw new IllegalArgumentException("Pairing setup is too large.");raw.write(buf,0,n);}
        }
        JSONObject j=new JSONObject(raw.toString(StandardCharsets.UTF_8.name()));
        if(!"doorglance-local-v1".equals(j.optString("format")))throw new IllegalArgumentException("Unsupported pairing format.");
        String name=j.getString("deviceName").trim();if(name.isEmpty()||name.length()>80)throw new IllegalArgumentException("Invalid device name.");
        JSONArray arr=j.getJSONArray("doorbells");if(arr.length()==0||arr.length()>Config.MAX_DOORBELLS)throw new IllegalArgumentException("QR must contain at least one doorbell.");
        List<Doorbell> doors=new ArrayList<>();for(int i=0;i<arr.length();i++)doors.add(Doorbell.parse(arr.getJSONObject(i)));
        Config c=new Config(j.getString("origin"),j.getString("apiKey"),"","","",j.getString("certPin"),"").withDoorbells(doors,name);
        c.validateMonitoring();return c;
    }
}
