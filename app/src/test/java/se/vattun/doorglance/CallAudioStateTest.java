package se.vattun.doorglance;
import org.junit.Test;
import static org.junit.Assert.*;
public class CallAudioStateTest{
    @Test public void initialAndSilentAnswerRemainMuted(){
        CallAudioState a=new CallAudioState();
        assertFalse(a.micRequested());assertFalse(a.speaker());assertFalse(a.accepted());
        a.accept();assertTrue(a.accepted());assertFalse(a.micRequested());assertFalse(a.speaker());
    }
    @Test public void controlsIndependentAndMicCanStartBeforeAnswer(){
        CallAudioState a=new CallAudioState();
        assertTrue(a.requestMic(false,true));assertTrue(a.accepted());assertFalse(a.speaker());
        a.micStarted();assertTrue(a.micLive());
        a.toggleSpeaker();assertTrue(a.speaker());assertTrue(a.micLive());
        a.muteMic();assertTrue(a.speaker());assertFalse(a.micRequested());assertFalse(a.micLive());
        a.micStarted();assertFalse(a.micLive()); // late callback cannot unmute.
        a.toggleSpeaker();assertFalse(a.speaker());assertFalse(a.needsRoute());
    }
    @Test public void testAndMissingPermissionDoNotCapture(){
        CallAudioState a=new CallAudioState();
        assertFalse(a.requestMic(true,true));assertFalse(a.requestMic(false,false));
        assertFalse(a.micRequested());assertFalse(a.accepted());
    }
}
