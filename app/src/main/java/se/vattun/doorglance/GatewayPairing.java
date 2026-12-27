package se.vattun.doorglance;

import org.json.JSONObject;

final class GatewayPairing {
    static final int MAX_BYTES=16384;
    static final String FORMAT="unidi-gateway-v1";
    final String origin,token,certificate;
    private GatewayPairing(String origin,String token,String certificate){
        this.origin=origin;this.token=token;this.certificate=certificate;
    }
    private static String field(JSONObject obj,String key) {
        Object value=obj.opt(key);
        if(!(value instanceof String)||((String)value).trim().isEmpty())
            throw new IllegalArgumentException("Missing or invalid setup field: "+key);
        return (String)value;
    }
    static GatewayPairing parse(String json)throws Exception{
        JSONObject obj=new JSONObject(json);
        if(!FORMAT.equals(obj.opt("format")))throw new IllegalArgumentException("Not a compatible gateway setup file.");
        return new GatewayPairing(field(obj,"gateway_origin"),field(obj,"app_token"),field(obj,"certificate_sha256"));
    }
    Config apply(Config current)throws Exception {
        Config c=new Config(current.origin,current.apiKey,current.cameraId,current.cameraName,current.stream,
            current.certPin,current.talkbackHost,true,origin,token,certificate);
        c.validateGatewayTransport();
        return c;
    }
}
