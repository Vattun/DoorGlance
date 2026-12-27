package se.vattun.doorglance;

import org.junit.Test;
import static org.junit.Assert.*;

public class SetupStepsTest {
    @Test public void initialSetupRequestsRuntimePermissions() {
        assertEquals(SetupSteps.Step.RUNTIME_PERMISSIONS,SetupSteps.next(false,false,false,false,false));
        assertEquals(SetupSteps.Step.RUNTIME_PERMISSIONS,SetupSteps.next(false,true,false,true,true));
    }
    @Test public void continuesThroughFullScreenAndRingChannelInOrder() {
        assertEquals(SetupSteps.Step.FULL_SCREEN,SetupSteps.next(true,true,false,false,false));
        assertEquals(SetupSteps.Step.RING_CHANNEL,SetupSteps.next(true,true,false,true,false));
        assertEquals(SetupSteps.Step.READY,SetupSteps.next(true,true,false,true,true));
    }
    @Test public void videoOnlyRequiresExplicitMicrophoneSkip() {
        assertEquals(SetupSteps.Step.RUNTIME_PERMISSIONS,SetupSteps.next(true,false,false,true,true));
        assertEquals(SetupSteps.Step.READY,SetupSteps.next(true,false,true,true,true));
        assertEquals(SetupSteps.Step.RUNTIME_PERMISSIONS,SetupSteps.next(false,false,true,true,true));
    }
    @Test public void notificationFirstDoesNotRequireFullScreenAccess() {
        assertEquals(SetupSteps.Step.READY,SetupSteps.next(true,true,false,false,true,false));
        assertEquals(SetupSteps.Step.RING_CHANNEL,SetupSteps.next(true,true,false,false,false,false));
        assertEquals(SetupSteps.Step.RUNTIME_PERMISSIONS,SetupSteps.next(false,true,false,false,true,false));
    }
    @Test public void automaticVideoRequiresFullScreenAccess() {
        assertEquals(SetupSteps.Step.FULL_SCREEN,SetupSteps.next(true,true,false,false,true,true));
    }
    @Test public void manualOpenSilencesRingingButAutomaticLaunchCanRing() {
        assertFalse(CallPresentation.shouldPlayRingtone(true));
        assertTrue(CallPresentation.shouldPlayRingtone(false));
    }
    @Test public void releaseDefaultsContainNoHouseholdConfiguration() {
        Config c=Config.defaults();
        assertFalse(c.remote);assertEquals("",c.gatewayOrigin);
        assertEquals("",c.gatewayToken);assertEquals("",c.gatewayPin);assertEquals("",c.origin);
        assertEquals("",c.cameraId);assertEquals("",c.apiKey);assertEquals("",c.certPin);
        assertEquals("",c.talkbackHost);assertEquals("",c.stream);
        try{c.validateMonitoring();fail("Unpaired installation accepted");}catch(Exception expected){}
    }
}
