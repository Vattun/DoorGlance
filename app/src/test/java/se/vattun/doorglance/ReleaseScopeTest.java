package se.vattun.doorglance;

import org.junit.Test;
import static org.junit.Assert.*;

public class ReleaseScopeTest {
    @Test public void initialSetupIsLocalAndEmpty() {
        Config c = Config.defaults();
        assertFalse(c.remote);
        assertEquals("", c.origin);
        assertEquals("", c.apiKey);
        assertEquals("", c.cameraId);
        assertEquals("", c.stream);
        assertEquals("", c.certPin);
        assertEquals("", c.talkbackHost);
        assertEquals("", c.gatewayOrigin);
        assertEquals("", c.gatewayToken);
        assertEquals("", c.gatewayPin);
    }
    @Test public void externalMonitoringIsUnavailable() throws Exception {
        assertFalse(ReleaseScope.EXTERNAL_ACCESS);
        Config c = new Config("", "", "test", "Front door", "", "", "", true,
                "https://example.net", "A".repeat(43), "b".repeat(64));
        try { c.validateMonitoring(); fail("Gateway monitoring enabled in local release"); }
        catch (IllegalStateException expected) { assertEquals(ReleaseScope.EXTERNAL_NOTICE, expected.getMessage()); }
    }
    @Test public void directLocalMonitoringValidates() throws Exception {
        Config c = new Config("https://protect.example.test", "test-only", "camera-test", "Doorbell",
                "rtsps://protect.example.test:7441/test-only", "b".repeat(64), "camera.example.test");
        c.validateMonitoring();
        assertFalse(c.remote);
    }
}
