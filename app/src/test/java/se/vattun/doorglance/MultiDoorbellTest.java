package se.vattun.doorglance;

import org.junit.Test;
import org.json.JSONObject;
import java.util.Arrays;
import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.*;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.util.Map;
import static org.junit.Assert.*;

public class MultiDoorbellTest {
    private Config original(){
        return new Config("https://protect.example.test","example-test-key","front","Front entrance",
            "rtsps://protect.example.test:7441/example-front","a".repeat(64),"192.0.2.10");
    }
    private Config paired(){
        return original().addDoorbell(new Doorbell("back","Back entrance","rtsps://protect.example.test:7441/example-back","192.0.2.11"));
    }
    @Test public void singletonMigrationAndEncryptedJsonRoundTrip()throws Exception{
        JSONObject legacy=original().toJson();legacy.remove("doorbells");legacy.remove("deviceName");
        Config upgraded=Config.fromJson(legacy);upgraded.validateMonitoring();
        assertEquals(1,upgraded.doorbells.size());assertEquals("front",upgraded.cameraId);
        Config newer=paired().withDoorbells(paired().doorbells,"Kitchen phone");
        Config copy=Config.fromJson(newer.toJson());
        assertEquals("Kitchen phone",copy.deviceName);assertEquals(2,copy.doorbells.size());
        assertEquals("192.0.2.11",copy.forDoorbell("back").talkbackHost);
        copy.validateMonitoring();
    }
    @Test public void ringSelectsCorrectDoorbell(){
        RingEvent.Match m=RingEvent.match("{\"type\":\"add\",\"item\":{\"type\":\"ring\",\"device\":\"back\",\"id\":\"event1\"}}",100);
        assertNotNull(m);assertEquals("event1",m.id);
        Config selected=paired().forDoorbell(m.cameraId);assertNotNull(selected);
        assertEquals("Back entrance",selected.cameraName);assertTrue(selected.stream.endsWith("example-back"));
        assertNull(paired().forDoorbell("other"));
    }
    @Test public void preserveAndRemoveDoorbells(){
        Config old=paired().withDoorbells(paired().doorbells,"New phone");
        Config updated=original().preserveDoorbellsFrom(old);
        assertEquals(2,updated.doorbells.size());assertEquals("New phone",updated.deviceName);
        Config after=updated.removeDoorbell("front");assertEquals("back",after.cameraId);assertEquals(1,after.doorbells.size());
    }
    @Test public void qrTransfersFullSetupAndName()throws Exception{
        String encoded=LocalPairing.encode(paired(),"Spare phone");
        Config copy=LocalPairing.decode(encoded);
        assertEquals("Spare phone",copy.deviceName);assertEquals(2,copy.doorbells.size());
        assertEquals(paired().origin,copy.origin);assertEquals(paired().apiKey,copy.apiKey);
        assertEquals(paired().certPin,copy.certPin);assertEquals(paired().forDoorbell("back").stream,copy.forDoorbell("back").stream);
        assertFalse(copy.remote);assertEquals("",copy.gatewayToken);
    }
    @Test public void qrPixelsDecodeToFullSetup()throws Exception{
        String qr=LocalPairing.encode(paired(),"Other phone");
        BitMatrix matrix=new QRCodeWriter().encode(qr,BarcodeFormat.QR_CODE,600,600,Map.of(EncodeHintType.ERROR_CORRECTION,ErrorCorrectionLevel.M));
        int[] pixels=new int[matrix.getWidth()*matrix.getHeight()];int w=matrix.getWidth();
        for(int y=0;y<matrix.getHeight();y++)for(int x=0;x<w;x++)pixels[y*w+x]=matrix.get(x,y)?0xff000000:0xffffffff;
        String decoded=new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(w,matrix.getHeight(),pixels)))).getText();
        assertEquals(qr,decoded);assertEquals(2,LocalPairing.decode(decoded).doorbells.size());
    }
    @Test public void invalidQrAndDuplicateDoorbellRejected()throws Exception{
        try{LocalPairing.decode("DG1:not-valid");fail();}catch(Exception expected){}
        try{LocalPairing.decode("DG1:"+"x".repeat(LocalPairing.MAX_ENCODED));fail();}catch(Exception expected){}
        try{paired().addDoorbell(new Doorbell("back","Duplicate","",""));fail();}catch(IllegalArgumentException expected){}
        try{original().withDoorbells(Arrays.asList(original().doorbells.get(0),original().doorbells.get(0)),"test").validateMonitoring();fail();}catch(IllegalArgumentException expected){}
    }
}
