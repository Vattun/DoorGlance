package se.vattun.doorglance;

import org.junit.Test;
import static org.junit.Assert.*;

public class VideoRecoveryTest {
    @Test public void decoderFailureRetriesSynchronouslyThenAlternatesThenStops(){
        VideoRecovery r=new VideoRecovery();
        assertEquals(VideoRecovery.Mode.DEFAULT,r.mode());
        assertTrue(r.onDecoderFailure("hardware"));
        assertEquals(VideoRecovery.Mode.SYNCHRONOUS,r.mode());
        assertTrue(r.onDecoderFailure("hardware"));
        assertEquals(VideoRecovery.Mode.ALTERNATE,r.mode());
        assertEquals("hardware",r.failedDecoder());
        assertFalse(r.onDecoderFailure("software"));
    }
    @Test public void missingDecoderNamePreservesLastKnownName(){
        VideoRecovery r=new VideoRecovery();
        assertTrue(r.onDecoderFailure("hardware"));
        assertTrue(r.onDecoderFailure(""));
        assertEquals("hardware",r.failedDecoder());
    }
    @Test public void connectionRetriesDoNotResetDecoderMode(){
        VideoRecovery r=new VideoRecovery();
        r.onDecoderFailure("hardware");
        assertTrue(r.onConnectionFailure());
        assertTrue(r.onConnectionFailure());
        assertTrue(r.onConnectionFailure());
        assertFalse(r.onConnectionFailure());
        r.onFirstFrame();
        assertTrue(r.onConnectionFailure());
        assertEquals(VideoRecovery.Mode.SYNCHRONOUS,r.mode());
    }
    @Test public void audioFailureFallsBackOnceWithoutResettingVideoDecoder(){
        VideoRecovery r=new VideoRecovery();
        r.onDecoderFailure("hardware");
        assertFalse(r.videoOnly());
        assertTrue(r.onAudioFailure());
        assertTrue(r.videoOnly());
        assertFalse(r.onAudioFailure());
        assertEquals(VideoRecovery.Mode.SYNCHRONOUS,r.mode());
        r.onFirstFrame();
        assertTrue(r.videoOnly());
    }
}
