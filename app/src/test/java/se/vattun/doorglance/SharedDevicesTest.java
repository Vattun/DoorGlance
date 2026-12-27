package se.vattun.doorglance;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class SharedDevicesTest {
    @Test public void initialHistoryIsEmpty()throws Exception{
        assertTrue(SharedDevices.decode("[]").isEmpty());
    }
    @Test public void namesSurviveSerializationAndPreserveOrder()throws Exception{
        List<String> devices=SharedDevices.remember(Collections.emptyList()," Kitchen phone ");
        devices=SharedDevices.remember(devices,"Hall tablet");
        assertEquals(Arrays.asList("Kitchen phone","Hall tablet"),SharedDevices.decode(SharedDevices.encode(devices)));
    }
    @Test public void repeatedNameUpdatesWithoutDuplicateOrMutation()throws Exception{
        List<String> original=Arrays.asList("Kitchen phone","Hall tablet");
        List<String> result=SharedDevices.remember(original,"KITCHEN PHONE");
        assertEquals(Arrays.asList("KITCHEN PHONE","Hall tablet"),result);
        assertEquals(Arrays.asList("Kitchen phone","Hall tablet"),original);
    }
    @Test(expected=IllegalArgumentException.class) public void emptyNameCannotBeRecorded(){
        SharedDevices.remember(Collections.emptyList()," ");
    }
}
