package se.vattun.doorglance;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class SetupTest {
    @Test public void singleDoorbellAmongOtherCameras() throws Exception {
        JSONArray cameras=new JSONArray()
            .put(new JSONObject().put("id","g6").put("name","Dörrkamera").put("type","UVC G6 Pro Entry"))
            .put(new JSONObject().put("id","bullet").put("name","Doorbell area").put("type","UVC G6 Pro Bullet"))
            .put(new JSONObject().put("id","ip").put("name","Front door").put("type","Panasonic WV-S2270L"));
        assertEquals(1,DoorbellDiscovery.cameras(cameras,true).size());
        assertEquals("g6",DoorbellDiscovery.cameras(cameras,true).get(0).getString("id"));
        assertEquals("Dörrkamera",DoorbellDiscovery.name(DoorbellDiscovery.cameras(cameras,true).get(0),"name"));
        assertEquals(3,DoorbellDiscovery.cameras(cameras,false).size());
        cameras.put(new JSONObject().put("id","g6").put("type","UVC G6 Pro Entry"));
        assertEquals(1,DoorbellDiscovery.cameras(cameras,true).size());
    }
    @Test public void multipleDoorbellsAreNotSilentlyReduced() throws Exception {
        JSONArray cameras=new JSONArray()
            .put(new JSONObject().put("id","a").put("type","UVC G4 Doorbell Pro"))
            .put(new JSONObject().put("id","b").put("type","Unknown").put("featureFlags",new JSONObject().put("isDoorbell",true)))
            .put(new JSONObject().put("id","c").put("name","Doorbell").put("type","Bullet"));
        assertEquals(2,DoorbellDiscovery.cameras(cameras,true).size());
    }
    @Test public void pairingUsesOnlyGatewayFields() throws Exception {
        String token="A".repeat(43),pin="b".repeat(64);
        JSONObject json=new JSONObject().put("format","unidi-gateway-v1").put("gateway_origin","https://example.net:8443")
            .put("app_token",token).put("certificate_sha256",pin);
        Config c=GatewayPairing.parse(json.toString()).apply(Config.defaults());
        assertTrue(c.remote);assertEquals("https://example.net:8443",c.gatewayOrigin);
        assertEquals(token,c.gatewayToken);assertEquals(pin,c.gatewayPin);
        assertEquals(Config.defaults().origin,c.origin);
        assertEquals(Config.defaults().apiKey,c.apiKey);
    }
    @Test public void pairingRejectsInsecureOriginAndMissingToken() throws Exception {
        JSONObject json=new JSONObject().put("format","unidi-gateway-v1").put("gateway_origin","http://example.net:8443")
            .put("app_token","A".repeat(43)).put("certificate_sha256","b".repeat(64));
        try{GatewayPairing.parse(json.toString()).apply(Config.defaults());fail("Insecure URL accepted");}
        catch(IllegalArgumentException expected){}
        json.remove("app_token");
        try{GatewayPairing.parse(json.toString());fail("Missing token accepted");}
        catch(IllegalArgumentException expected){}
    }
}
