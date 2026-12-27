package se.vattun.doorglance;

import org.junit.Test;
import static org.junit.Assert.*;

public class VideoZoomTest {
    @Test public void initialFillAndFitForPortraitCamera(){
        VideoZoom z=new VideoZoom();z.layout(1080,2400,.75f);
        assertEquals(2400f/1440f,z.scale(),.001f);assertEquals(0,z.x(),.001f);
        z.fit();assertTrue(z.isFit());assertEquals(1f,z.scale(),.001f);
    }
    @Test public void pinchKeepsFocalPointAndPersistsAcrossLayout(){
        VideoZoom z=new VideoZoom();z.layout(100,100,1);
        z.pinch(2,70,50,70,50);
        assertEquals(2,z.scale(),.0001f);assertEquals(-20,z.x(),.0001f);
        z.layout(100,100,1); // No gesture-end reset, no relayout reset.
        assertEquals(2,z.scale(),.0001f);assertEquals(-20,z.x(),.0001f);
        z.pan(10,-10);
        assertEquals(-10,z.x(),.0001f);assertEquals(-10,z.y(),.0001f);
    }
    @Test public void boundsPreventPanningVideoOffScreen(){
        VideoZoom z=new VideoZoom();z.layout(100,200,.5f);
        z.pinch(100,50,100,50,100);assertEquals(8,z.scale(),.0001f);
        z.pan(10000,-10000);assertEquals(350,z.x(),.0001f);assertEquals(-700,z.y(),.0001f);
        z.pinch(.0001f,50,100,50,100);assertTrue(z.isFit());
    }
    @Test public void twoFingerMovementAlsoPans(){
        VideoZoom z=new VideoZoom();z.layout(100,100,1);
        z.pinch(2,50,50,50,50);z.pinch(1,50,50,65,35);
        assertEquals(15,z.x(),.001f);assertEquals(-15,z.y(),.001f);
    }
}
