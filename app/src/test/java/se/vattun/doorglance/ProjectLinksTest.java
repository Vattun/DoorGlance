package se.vattun.doorglance;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class ProjectLinksTest {
    @Test public void publicFooterLinks(){
        assertEquals("https://github.com/Vattun/DoorGlance/blob/main/README.md",ProjectLinks.SHARE);
        assertEquals("https://ko-fi.com/V5Q42D4F56",ProjectLinks.DONATE);
    }
}
