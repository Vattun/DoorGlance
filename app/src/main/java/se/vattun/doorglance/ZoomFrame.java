package se.vattun.doorglance;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.FrameLayout;

/** Touch coordinates remain in the unscaled parent; only the video child is transformed. */
final class ZoomFrame extends FrameLayout {
    private final VideoZoom zoom=new VideoZoom();
    private final ScaleGestureDetector pinch;
    private final Runnable changed;
    private View video;
    private float aspect=0f,lastX,lastY,focusX,focusY;
    private int pointer=-1;
    ZoomFrame(Context context,Runnable changed){
        super(context);this.changed=changed;setClipChildren(true);setClipToPadding(true);
        pinch=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScaleBegin(ScaleGestureDetector d){
                focusX=d.getFocusX();focusY=d.getFocusY();return true;
            }
            @Override public boolean onScale(ScaleGestureDetector d){
                zoom.pinch(d.getScaleFactor(),focusX,focusY,d.getFocusX(),d.getFocusY());
                focusX=d.getFocusX();focusY=d.getFocusY();apply();return true;
            }
        });
        pinch.setQuickScaleEnabled(false);
        pinch.setStylusScaleEnabled(false);
    }
    void attachVideo(View child){video=child;addView(child,new LayoutParams(-1,-1));}
    void videoAspect(float a){if(!Float.isFinite(a)||a<=0)return;aspect=a;refreshLayout();}
    void resetFitOrFill(){if(zoom.isFit())zoom.fill();else zoom.fit();apply();}
    boolean isFit(){return zoom.isFit();}
    private void refreshLayout(){if(aspect>0f){zoom.layout(getWidth(),getHeight(),aspect);apply();}}
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){super.onSizeChanged(w,h,oldW,oldH);refreshLayout();}
    private void apply(){
        if(video==null)return;
        video.setPivotX(getWidth()/2f);video.setPivotY(getHeight()/2f);
        video.setScaleX(zoom.scale());video.setScaleY(zoom.scale());
        video.setTranslationX(zoom.x());video.setTranslationY(zoom.y());
        if(changed!=null)changed.run();
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent event){return true;}
    @Override public boolean onTouchEvent(MotionEvent event){
        pinch.onTouchEvent(event);
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                pointer=event.getPointerId(0);lastX=event.getX();lastY=event.getY();break;
            case MotionEvent.ACTION_POINTER_DOWN:
                pointer=-1;break;
            case MotionEvent.ACTION_MOVE:
                if(event.getPointerCount()==1&&!pinch.isInProgress()){
                    int i=event.findPointerIndex(pointer);
                    if(i>=0){
                        float x=event.getX(i),y=event.getY(i);
                        zoom.pan(x-lastX,y-lastY);lastX=x;lastY=y;apply();
                    }else{pointer=event.getPointerId(0);lastX=event.getX();lastY=event.getY();}
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if(event.getPointerCount()==2){
                    int i=event.getActionIndex()==0?1:0;
                    pointer=event.getPointerId(i);lastX=event.getX(i);lastY=event.getY(i);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:pointer=-1;break;
        }
        // Never reset zoom or pan on release.
        return true;
    }
}
