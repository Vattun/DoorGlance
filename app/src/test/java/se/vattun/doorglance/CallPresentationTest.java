package se.vattun.doorglance;

import org.junit.Test;
import static org.junit.Assert.*;

public class CallPresentationTest {
    @Test public void lockedAndUnlockedModesAreIndependent(){
        assertTrue(CallPresentation.select(true,true,false));
        assertFalse(CallPresentation.select(false,true,false));
        assertFalse(CallPresentation.select(true,false,true));
        assertTrue(CallPresentation.select(false,false,true));
        assertTrue(CallPresentation.select(true,true,true));
        assertTrue(CallPresentation.select(false,true,true));
        assertFalse(CallPresentation.select(true,false,false));
        assertFalse(CallPresentation.select(false,false,false));
    }
    @Test public void permissionNeededWhenEitherModeUsesVideo(){
        assertTrue(CallPresentation.anyAutomatic(true,false));
        assertTrue(CallPresentation.anyAutomatic(false,true));
        assertTrue(CallPresentation.anyAutomatic(true,true));
        assertFalse(CallPresentation.anyAutomatic(false,false));
    }
}
