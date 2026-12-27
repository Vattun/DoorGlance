package se.vattun.doorglance;

import java.net.*;
import java.security.cert.CertificateException;
import java.util.*;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class SetupAutomationTest {
    @Test public void normalizeControllerOrigin()throws Exception{
        assertEquals("https://protect.example.test",SetupAutomation.normalizeOrigin(" protect.example.test "));
        assertEquals("https://protect.example.test",SetupAutomation.normalizeOrigin("https://Protect.Example.Test:443/"));
        assertEquals("https://protect.example.test:8443",SetupAutomation.normalizeOrigin("protect.example.test:8443"));
        for(String invalid:new String[]{"http://protect.example.test","https://u@protect.example.test","https://protect.example.test/api","https://protect.example.test?key=x","https://protect.example.test:0"}){
            try{SetupAutomation.normalizeOrigin(invalid);fail(invalid);}catch(Exception expected){}
        }
    }
    @Test public void discoverOnlyLocalAddresses()throws Exception{
        assertTrue(SetupAutomation.isLanAddress(InetAddress.getByName("10.23.4.5")));
        assertTrue(SetupAutomation.isLanAddress(InetAddress.getByName("172.20.4.5")));
        assertTrue(SetupAutomation.isLanAddress(InetAddress.getByName("fd12:3456::1")));
        assertFalse(SetupAutomation.isLanAddress(InetAddress.getByName("203.0.113.1")));
        assertFalse(SetupAutomation.isLanAddress(InetAddress.getByName("127.0.0.1")));
        assertFalse(SetupAutomation.isLanAddress(InetAddress.getByName("224.0.0.251")));
    }
    @Test public void subnetSearchIsBounded()throws Exception{
        Inet4Address local=(Inet4Address)InetAddress.getByName("10.23.4.5");
        assertEquals(253,SetupAutomation.subnetHosts(local,16).size());
        assertEquals(253,SetupAutomation.subnetHosts(local,24).size());
        assertEquals(5,SetupAutomation.subnetHosts(local,29).size());
        assertFalse(SetupAutomation.subnetHosts(local,24).contains(local));
        assertTrue(SetupAutomation.subnetHosts((Inet4Address)InetAddress.getByName("203.0.113.5"),24).isEmpty());
    }
    @Test public void verifiedPinMustMatchOriginAndCertificate(){
        String pin="ab".repeat(32);
        Config old=new Config("https://protect.example.test/","key","a","Front","rtsps://protect.example.test:7441/test",pin,"10.23.4.10");
        assertTrue(SetupAutomation.previouslyVerified(old,"https://PROTECT.example.test:443",SetupAutomation.displayPin(pin)));
        assertFalse(SetupAutomation.previouslyVerified(old,"https://other.example.test",pin));
        assertFalse(SetupAutomation.previouslyVerified(old,"https://protect.example.test","cd".repeat(32)));
        assertFalse(SetupAutomation.previouslyVerified(old,"https://protect.example.test",""));
    }
    @Test public void streamSelectionPinsHostAndPrefersMedium()throws Exception{
        JSONObject response=new JSONObject().put("high","rtsps://other.example.test:7441/high")
            .put("medium","rtsps://other.example.test:7441/example%2Btoken?enableSrtp")
            .put("low","rtsps://other.example.test:7441/low");
        List<SetupAutomation.StreamOption> streams=SetupAutomation.streams("https://protect.example.test",response);
        assertEquals("medium",streams.get(0).quality);
        assertEquals("rtsps://protect.example.test:7441/example%2Btoken",streams.get(0).url);
        assertEquals(3,streams.size());
    }
    @Test public void invalidStreamsAreIgnored()throws Exception{
        JSONObject response=new JSONObject().put("medium","rtsps://other.example.test:7441/path?unexpected=x")
            .put("low","rtsp://other.example.test:7441/path").put("high","rtsps://user@other.example.test:7441/path");
        assertTrue(SetupAutomation.streams("https://protect.example.test",response).isEmpty());
    }
    @Test public void talkbackHostCanBeDiscoveredWithoutRecording()throws Exception{
        assertEquals("10.23.4.10",SetupAutomation.cameraHost(new JSONObject().put("host",JSONObject.NULL).put("ipAddress","10.23.4.10")));
        assertEquals("10.23.4.11",SetupAutomation.talkbackHost(new JSONObject().put("url","rtp://10.23.4.11:7004/path")));
        assertEquals("",SetupAutomation.cameraHost(new JSONObject().put("host","null")));
        assertEquals("",SetupAutomation.talkbackHost(new JSONObject().put("url","https://other.example.test:443/path")));
        assertEquals("",SetupAutomation.validHost("example.test/path"));
        assertEquals("",SetupAutomation.validHost("user@example.test"));
    }
    @Test public void discoveryNeverTrustsAnUnverifiedHandshake()throws Exception{
        ControllerFinder.CaptureOnlyTrustManager capture=new ControllerFinder.CaptureOnlyTrustManager();
        try{capture.checkServerTrusted(null,"RSA");fail("Discovery accepted a certificate.");}catch(CertificateException expected){}
        try{capture.checkClientTrusted(null,"RSA");fail("Discovery accepted a client certificate.");}catch(CertificateException expected){}
        assertNull(capture.leaf.get());
    }
    @Test public void preserveExistingDoorbellsOnlyOnSameVerifiedController()throws Exception{
        String pin="a".repeat(64);
        Config previous=new Config("https://protect.example.test","old-key","front","Front","rtsps://protect.example.test:7441/front",pin,"10.23.4.10")
            .addDoorbell(new Doorbell("back","Back","rtsps://protect.example.test:7441/back","10.23.4.11"));
        previous=previous.withDoorbells(previous.doorbells,"Kitchen");
        Config updated=new Config("https://protect.example.test","new-key","back","Back","rtsps://protect.example.test:7441/back-new",pin,"10.23.4.11");
        Config result=SetupAutomation.preserveExisting(updated,previous);
        assertEquals(2,result.doorbells.size());assertEquals("back",result.cameraId);assertEquals("Kitchen",result.deviceName);
        assertEquals("new-key",result.apiKey);result.validateMonitoring();
        Config different=new Config("https://other.example.test","key","new","New","rtsps://other.example.test:7441/new",pin,"10.23.4.12");
        assertEquals(1,SetupAutomation.preserveExisting(different,previous).doorbells.size());
    }
}
