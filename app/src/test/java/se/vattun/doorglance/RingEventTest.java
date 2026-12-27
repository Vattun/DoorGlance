package se.vattun.doorglance;
import org.junit.Test;
import static org.junit.Assert.*;
public class RingEventTest {
  private String message(String type,String kind,String camera,long time){return "{\"type\":\""+type+"\",\"item\":{\"id\":\"abc\",\"type\":\""+kind+"\",\"device\":\""+camera+"\",\"start\":"+time+"}}";}
  @Test public void actualRingOnly(){assertEquals("abc",RingEvent.id(message("add","ring","door",1000000),"door",1000001));assertNull(RingEvent.id(message("update","ring","door",1000000),"door",1000001));assertNull(RingEvent.id(message("add","motion","door",1000000),"door",1000001));assertNull(RingEvent.id(message("add","ring","other",1000000),"door",1000001));assertNull(RingEvent.id(message("add","ring","door",1),"door",1000001));assertNull(RingEvent.id("broken","door",1000001));}
  @Test public void adtsHeader(){byte[] p=AudioPackets.adts(new byte[]{1,2,3},24000);assertEquals(10,p.length);assertEquals(255,p[0]&255);assertEquals(6,(p[2]>>>2)&15);assertEquals(10,((p[3]&3)<<11)|((p[4]&255)<<3)|((p[5]&255)>>>5));assertEquals(1,p[7]);}
  @Test public void rtpHeader(){byte[] p=AudioPackets.opusRtp(new byte[]{8},0x1234,0x01020304,0x05060708,true);assertEquals(13,p.length);assertEquals(0x80,p[0]&255);assertEquals(0xE0,p[1]&255);assertEquals(0x12,p[2]&255);assertEquals(0x34,p[3]&255);assertEquals(8,p[12]);}
}
