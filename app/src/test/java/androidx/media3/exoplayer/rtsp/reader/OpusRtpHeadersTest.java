package androidx.media3.exoplayer.rtsp.reader;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class OpusRtpHeadersTest {
    @Test public void synthesizedMonoAndStereoHeadersAreValid(){
        for(int channels:new int[]{1,2}){
            byte[] h=OpusRtpHeaders.synthesize(channels);
            assertEquals(19,h.length);
            assertArrayEquals(new byte[]{'O','p','u','s','H','e','a','d',1,(byte)channels,0,0,(byte)0x80,(byte)0xbb,0,0,0,0,0},h);
            assertEquals(OpusRtpHeaders.Kind.ID,OpusRtpHeaders.classify(h,0,h.length,false));
        }
    }
    @Test public void firstRawOpusPacketIsAudioNotRequiredHeader(){
        byte[] raw={(byte)0x78,0x33,0x54};
        assertEquals(OpusRtpHeaders.Kind.SAMPLE,OpusRtpHeaders.classify(raw,0,raw.length,false));
        assertEquals(OpusRtpHeaders.Kind.SAMPLE,OpusRtpHeaders.classify(raw,0,raw.length,true));
    }
    @Test public void optionalHeadersRespectPayloadOffsetAndLength(){
        byte[] h=OpusRtpHeaders.synthesize(1),buffer=new byte[40];
        System.arraycopy(h,0,buffer,7,h.length);
        assertEquals(OpusRtpHeaders.Kind.ID,OpusRtpHeaders.classify(buffer,7,19,false));
        assertArrayEquals(h,OpusRtpHeaders.copyHead(buffer,7));
        assertEquals(OpusRtpHeaders.Kind.INVALID_ID,OpusRtpHeaders.classify(buffer,7,18,false));
        assertEquals(OpusRtpHeaders.Kind.SAMPLE,OpusRtpHeaders.classify(buffer,7,19,true));
    }
    @Test public void commentsAndEmptyPacketsDoNotBecomeAudio(){
        byte[] tags={'O','p','u','s','T','a','g','s'};
        assertEquals(OpusRtpHeaders.Kind.COMMENT,OpusRtpHeaders.classify(tags,0,tags.length,false));
        assertEquals(OpusRtpHeaders.Kind.EMPTY,OpusRtpHeaders.classify(tags,3,0,false));
    }
    @Test public void unsupportedMappingAndVersionAreNotPassedToDecoder(){
        byte[] h=OpusRtpHeaders.synthesize(2);
        h[18]=1;
        assertEquals(OpusRtpHeaders.Kind.INVALID_ID,OpusRtpHeaders.classify(h,0,h.length,false));
        h[18]=0;h[8]=2;
        assertEquals(OpusRtpHeaders.Kind.INVALID_ID,OpusRtpHeaders.classify(h,0,h.length,false));
        assertEquals(2,OpusRtpHeaders.channels(-1));
    }
}
