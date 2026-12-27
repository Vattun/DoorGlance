package se.vattun.doorglance;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONObject;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.HashSet;
import java.security.KeyStore;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import java.net.URI;

final class Config {
    static Config defaults() {
        // Fresh installations contain no household-specific origin, camera, certificate or token.
        return new Config("","","","Front door","","","",ReleaseScope.EXTERNAL_ACCESS,DEFAULT_GATEWAY,"","");
    }
    final String origin, apiKey, cameraId, cameraName, stream, certPin, talkbackHost;
    final boolean remote;
    final String gatewayOrigin,gatewayToken,gatewayPin;
    final List<Doorbell> doorbells;
    final String deviceName;
    static final int MAX_DOORBELLS=16;
    static final String DEFAULT_GATEWAY="";
    Config(String origin, String apiKey, String cameraId, String cameraName, String stream, String certPin, String talkbackHost) {
        this(origin,apiKey,cameraId,cameraName,stream,certPin,talkbackHost,false,DEFAULT_GATEWAY,"","");
    }
    Config(String origin,String apiKey,String cameraId,String cameraName,String stream,String certPin,String talkbackHost,boolean remote,String gatewayOrigin,String gatewayToken,String gatewayPin) {
        this(origin,apiKey,cameraId,cameraName,stream,certPin,talkbackHost,remote,gatewayOrigin,gatewayToken,gatewayPin,null,"");
    }
    private Config(String origin,String apiKey,String cameraId,String cameraName,String stream,String certPin,String talkbackHost,boolean remote,String gatewayOrigin,String gatewayToken,String gatewayPin,List<Doorbell> list,String deviceName) {
        this.remote=remote;this.gatewayOrigin=gatewayOrigin.trim();this.gatewayToken=gatewayToken.trim();this.gatewayPin=gatewayPin.replace(":","").replace(" ","").trim();
        this.origin=origin.trim(); this.apiKey=apiKey.trim(); this.cameraId=cameraId.trim();
        this.cameraName=cameraName.trim().isEmpty()?"Front door":cameraName.trim();
        this.stream=stream.trim(); this.certPin=certPin.replace(":", "").replace(" ", "").trim(); this.talkbackHost=talkbackHost.trim();
        List<Doorbell> all=new ArrayList<>();
        if(list!=null)all.addAll(list);
        else if(!this.cameraId.isEmpty())all.add(new Doorbell(this.cameraId,this.cameraName,this.stream,this.talkbackHost));
        this.doorbells=Collections.unmodifiableList(all);
        this.deviceName=deviceName.trim();
    }
    Config withDoorbells(List<Doorbell> list,String name){
        if(list.isEmpty())throw new IllegalArgumentException("Pair at least one doorbell.");
        Doorbell d=list.get(0);
        return new Config(origin,apiKey,d.id,d.name,d.stream,certPin,d.talkbackHost,remote,gatewayOrigin,gatewayToken,gatewayPin,list,name);
    }
    Config forDoorbell(String id){
        for(Doorbell d:doorbells)if(d.id.equals(id))return withDoorbells(Collections.singletonList(d),deviceName);
        return null;
    }
    boolean hasDoorbell(String id){return forDoorbell(id)!=null;}
    Config addDoorbell(Doorbell d){
        if(hasDoorbell(d.id))throw new IllegalArgumentException("Doorbell is already paired.");
        if(doorbells.size()>=MAX_DOORBELLS)throw new IllegalArgumentException("Too many paired doorbells.");
        List<Doorbell> list=new ArrayList<>(doorbells);list.add(d);return withDoorbells(list,deviceName);
    }
    Config removeDoorbell(String id){
        List<Doorbell> list=new ArrayList<>(doorbells);list.removeIf(d->d.id.equals(id));return withDoorbells(list,deviceName);
    }
    Config preserveDoorbellsFrom(Config old){
        if(old==null||old.remote||remote||!origin.equals(old.origin))return this;
        List<Doorbell> list=new ArrayList<>(doorbells);
        // Preserve other paired doors when editing primary settings on the same Protect console.
        for(Doorbell d:old.doorbells)if(!d.id.equals(old.cameraId)&&!d.id.equals(cameraId))list.add(d);
        return list.isEmpty()?this:withDoorbells(list,old.deviceName);
    }

    void validateApi() throws Exception {
        URI u = new URI(origin);
        if (!"https".equalsIgnoreCase(u.getScheme()) || u.getHost()==null || u.getUserInfo()!=null || u.getQuery()!=null || u.getFragment()!=null || !(u.getPath().isEmpty() || u.getPath().equals("/"))) throw new IllegalArgumentException("Enter the HTTPS origin supplied by your Protect administrator.");
        if (apiKey.isEmpty()) throw new IllegalArgumentException("Enter a Protect API key.");
        if (!certPin.isEmpty() && !certPin.matches("(?i)[0-9a-f]{64}")) throw new IllegalArgumentException("Certificate SHA-256 must contain exactly 64 hexadecimal digits.");
    }
    void validateGatewayTransport() throws Exception {
        URI u=new URI(gatewayOrigin);
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null||!(u.getPath().isEmpty()||u.getPath().equals("/"))||u.getPort()==0||u.getPort()>65535)throw new IllegalArgumentException("Enter your actual UniDi Gateway HTTPS origin, including the port.");
        if(!gatewayToken.matches("[A-Za-z0-9_-]{43,128}"))throw new IllegalArgumentException("Enter the private app token from the UniDi Gateway.");
        if(!gatewayPin.matches("(?i)[0-9a-f]{64}"))throw new IllegalArgumentException("Enter the verified gateway certificate SHA-256.");
    }
    void validateGateway() throws Exception {
        validateGatewayTransport();
        if(cameraId.isEmpty())throw new IllegalArgumentException("Find or import the paired doorbell first.");
    }
    void validateMonitoring() throws Exception {
        if(remote){ReleaseScope.requireExternalAccess();validateGateway();return;}
        validateApi();
        if(doorbells.isEmpty())throw new IllegalArgumentException("Select your doorbell camera ID.");
        if(doorbells.size()>MAX_DOORBELLS)throw new IllegalArgumentException("Too many paired doorbells.");
        if(deviceName.length()>80)throw new IllegalArgumentException("Device name is too long.");
        HashSet<String> ids=new HashSet<>();
        for(Doorbell d:doorbells){
            if(d.id.isEmpty()||!ids.add(d.id))throw new IllegalArgumentException("Invalid or duplicate doorbell ID.");
            Config selected=forDoorbell(d.id);
            selected.validateStream();
            if(d.talkbackHost.isEmpty())throw new IllegalArgumentException("Enter the expected talkback host (camera or console IP) for "+d.name+".");
        }
    }
    URI validateStream() throws Exception {
        URI u=new URI(stream);
        boolean secure="rtsps".equalsIgnoreCase(u.getScheme());
        if ((!secure && !"rtsp".equalsIgnoreCase(u.getScheme())) || u.getHost()==null || u.getRawFragment()!=null) throw new IllegalArgumentException("Enter a valid rtsps:// or local rtsp:// video URL.");
        if(secure) {
            if(!certPin.matches("(?i)[0-9a-f]{64}")) throw new IllegalArgumentException("Enter the verified controller SHA-256 certificate fingerprint for RTSPS.");
            if(u.getPort()<1||u.getPort()>65535) throw new IllegalArgumentException("Specify the RTSPS port, normally 7441.");
            if(u.getRawQuery()!=null && !u.getRawQuery().isEmpty()) throw new IllegalArgumentException("Remove ?enableSrtp from the RTSPS URL; TLS still encrypts the TCP video.");
        }
        return u;
    }
    private static SecretKey key() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        if(ks.containsAlias("UniDiConfig")) return (SecretKey)ks.getKey("UniDiConfig",null);
        KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder("UniDiConfig",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return kg.generateKey();
    }
    JSONObject toJson() throws Exception {
        JSONArray all=new JSONArray();for(Doorbell d:doorbells)all.put(d.json());
        return new JSONObject().put("origin",origin).put("apiKey",apiKey).put("cameraId",cameraId).put("cameraName",cameraName).put("stream",stream).put("certPin",certPin).put("talkbackHost",talkbackHost).put("remote",remote).put("gatewayOrigin",gatewayOrigin).put("gatewayToken",gatewayToken).put("gatewayPin",gatewayPin).put("doorbells",all).put("deviceName",deviceName);
    }
    static Config fromJson(JSONObject j)throws Exception {
        Config c=new Config(j.getString("origin"),j.getString("apiKey"),j.getString("cameraId"),j.getString("cameraName"),j.getString("stream"),j.getString("certPin"),j.getString("talkbackHost"),j.optBoolean("remote",false),j.optString("gatewayOrigin",DEFAULT_GATEWAY),j.optString("gatewayToken",""),j.optString("gatewayPin",""));
        JSONArray arr=j.optJSONArray("doorbells");
        if(arr==null||arr.length()==0)return c; // upgrade from 1.0.2 singleton settings
        if(arr.length()>MAX_DOORBELLS)throw new IllegalArgumentException("Too many paired doorbells.");
        List<Doorbell> all=new ArrayList<>();for(int i=0;i<arr.length();i++)all.add(Doorbell.parse(arr.getJSONObject(i)));
        return c.withDoorbells(all,j.optString("deviceName",""));
    }
    void save(Context c) throws Exception {
        JSONObject j=toJson();
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE,key());
        String iv=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP);
        String data=Base64.encodeToString(cipher.doFinal(j.toString().getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
        if(!c.getSharedPreferences("unidi",0).edit().putString("config",iv+":"+data).commit()) throw new IllegalStateException("Could not save configuration.");
    }
    static Config load(Context c) throws Exception {
        String value=c.getSharedPreferences("unidi",0).getString("config",null);
        if(value==null) return defaults();
        String[] parts=value.split(":",2); Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
        JSONObject j=new JSONObject(new String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8));
        return fromJson(j);
    }
}
