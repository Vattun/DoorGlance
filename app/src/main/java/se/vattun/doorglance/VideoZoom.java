package se.vattun.doorglance;

/** Viewport-relative zoom/pan model. Gesture release does not change the transform. */
final class VideoZoom {
    static final float MAX_SCALE=8f;
    private float width,height,aspect;
    private float scale=1f,x,y;
    private boolean ready;
    float scale(){return scale;}
    float x(){return x;}
    float y(){return y;}
    float fitWidth(){return Math.min(width,height*aspect);}
    float fitHeight(){return Math.min(height,width/aspect);}
    float fillScale(){return ready?Math.max(width/fitWidth(),height/fitHeight()):1f;}
    void layout(float w,float h,float a){
        if(w<=0||h<=0||a<=0||!Float.isFinite(a))return;
        if(ready&&w==width&&h==height&&a==aspect)return;
        boolean initial=!ready;
        if(ready){x*=w/width;y*=h/height;}
        width=w;height=h;aspect=a;ready=true;
        if(initial)fill();else clamp();
    }
    void fit(){scale=1f;x=y=0f;}
    void fill(){scale=Math.min(MAX_SCALE,fillScale());x=y=0f;clamp();}
    void pan(float dx,float dy){if(!ready||!Float.isFinite(dx)||!Float.isFinite(dy))return;x+=dx;y+=dy;clamp();}
    void pinch(float factor,float oldX,float oldY,float newX,float newY){
        if(!ready||factor<=0||!Float.isFinite(factor)||!Float.isFinite(oldX)||!Float.isFinite(oldY)||!Float.isFinite(newX)||!Float.isFinite(newY))return;
        float next=Math.max(1f,Math.min(MAX_SCALE,scale*factor));
        float actual=next/scale;
        float cx=width/2f,cy=height/2f;
        x=newX-cx-(oldX-cx-x)*actual;
        y=newY-cy-(oldY-cy-y)*actual;
        scale=next;
        clamp();
    }
    boolean isFit(){return Math.abs(scale-1f)<.001f&&Math.abs(x)<.01f&&Math.abs(y)<.01f;}
    private void clamp(){
        if(!ready)return;
        float maxX=Math.max(0f,(fitWidth()*scale-width)/2f);
        float maxY=Math.max(0f,(fitHeight()*scale-height)/2f);
        x=Math.max(-maxX,Math.min(maxX,x));
        y=Math.max(-maxY,Math.min(maxY,y));
    }
}
