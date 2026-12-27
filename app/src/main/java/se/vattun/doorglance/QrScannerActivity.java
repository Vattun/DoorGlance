package se.vattun.doorglance;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Camera preview and QR decoding stay on-device. No images are saved or uploaded. */
@SuppressWarnings("deprecation") public final class QrScannerActivity extends Activity implements SurfaceHolder.Callback {
    private Camera camera;
    private SurfaceView preview;
    private TextView status;
    private boolean resumed,surfaceReady,complete;
    private int generation;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final AtomicBoolean decoding=new AtomicBoolean();
    static final String RESULT="local_pairing_qr";
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackgroundColor(0xFF13191C);
        status=new TextView(this);status.setTextColor(0xFFFFFFFF);status.setTextSize(17);
        status.setText("Point the camera at the DoorGlance setup QR.");
        status.setPadding(24,36,24,24);layout.addView(status);
        preview=new SurfaceView(this);layout.addView(preview,new LinearLayout.LayoutParams(-1,0,1));
        preview.getHolder().addCallback(this);
        Button cancel=new Button(this);cancel.setText("Cancel");cancel.setOnClickListener(v->finish());layout.addView(cancel);
        layout.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets a=i.getInsets(WindowInsets.Type.systemBars());v.setPadding(a.left,a.top,a.right,a.bottom);return i;});
        setContentView(layout);
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CAMERA},1);
    }
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] r){
        super.onRequestPermissionsResult(code,p,r);
        if(code==1){if(r.length>0&&r[0]==PackageManager.PERMISSION_GRANTED)open();else status.setText("Camera permission is needed to scan a QR. Return and allow it when ready.");}
    }
    @Override protected void onResume(){super.onResume();resumed=true;open();}
    @Override protected void onPause(){resumed=false;close();super.onPause();}
    @Override protected void onDestroy(){close();worker.shutdownNow();super.onDestroy();}
    @Override public void surfaceCreated(SurfaceHolder h){surfaceReady=true;open();}
    @Override public void surfaceChanged(SurfaceHolder h,int f,int w,int hgt){surfaceReady=true;open();}
    @Override public void surfaceDestroyed(SurfaceHolder h){surfaceReady=false;close();}
    private void open(){
        if(!resumed||!surfaceReady||complete||camera!=null||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
        try{
            int id=-1;Camera.CameraInfo info=new Camera.CameraInfo();
            for(int i=0;i<Camera.getNumberOfCameras();i++){Camera.getCameraInfo(i,info);if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){id=i;break;}}
            if(id<0&&Camera.getNumberOfCameras()>0)id=0;
            if(id<0){status.setText("No camera available.");return;}
            Camera.getCameraInfo(id,info);camera=Camera.open(id);
            Camera.Parameters params=camera.getParameters();
            Camera.Size best=params.getPreviewSize();
            for(Camera.Size size:params.getSupportedPreviewSizes())if(size.width<=1920&&size.height<=1080&&
                (best.width>1920||best.height>1080||size.width*size.height>best.width*best.height))best=size;
            params.setPreviewSize(best.width,best.height);params.setPreviewFormat(android.graphics.ImageFormat.NV21);
            java.util.List<String> modes=params.getSupportedFocusModes();
            if(modes!=null&&modes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            camera.setParameters(params);
            int rot=getWindowManager().getDefaultDisplay().getRotation();
            int deg=rot==Surface.ROTATION_90?90:rot==Surface.ROTATION_180?180:rot==Surface.ROTATION_270?270:0;
            int orientation=info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT?(360-(info.orientation+deg)%360)%360:(info.orientation-deg+360)%360;
            camera.setDisplayOrientation(orientation);camera.setPreviewDisplay(preview.getHolder());
            final int width=best.width,height=best.height,gen=++generation;
            camera.setPreviewCallback((data,c)->{
                if(data==null||complete||!decoding.compareAndSet(false,true))return;
                byte[] y=java.util.Arrays.copyOf(data,width*height);
                if(worker.isShutdown()){decoding.set(false);return;}
                try{worker.execute(()->{
                    try{
                        PlanarYUVLuminanceSource source=new PlanarYUVLuminanceSource(y,width,height,0,0,width,height,false);
                        String qr=new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText();
                        if(qr!=null&&qr.startsWith(LocalPairing.PREFIX)&&qr.length()<=LocalPairing.MAX_ENCODED)
                            runOnUiThread(()->{
                                if(!resumed||gen!=generation||complete)return;
                                complete=true;close();setResult(RESULT_OK,new Intent().putExtra(RESULT,qr));finish();
                            });
                    }catch(ReaderException ignored){}finally{java.util.Arrays.fill(y,(byte)0);decoding.set(false);}
                });}catch(RejectedExecutionException e){decoding.set(false);}
            });
            camera.startPreview();
        }catch(Exception e){close();status.setText("Could not open the camera. Close other camera apps and try again.");}
    }
    private void close(){
        generation++;
        Camera c=camera;camera=null;
        if(c!=null){try{c.setPreviewCallback(null);c.stopPreview();}catch(Exception ignored){}try{c.release();}catch(Exception ignored){}}
    }
}
