package se.vattun.doorglance;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlaybackException;
import androidx.media3.exoplayer.mediacodec.MediaCodecDecoderException;
import androidx.media3.exoplayer.mediacodec.MediaCodecRenderer;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.video.MediaCodecVideoDecoderException;
import java.util.ArrayList;
import java.util.List;
import androidx.media3.exoplayer.rtsp.RtspMediaSource;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.AspectRatioFrameLayout;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@UnstableApi public final class CallActivity extends Activity {
    private static final int GREEN=0xFF53D3B0, INACTIVE=0xE6313C3E, AMBER=0xFFF9C76D, INK=0xFF062822;
    // AudioManager routing and ringtone.stop() may block on Android system services.
    // Serialize them off the UI thread, including route restoration between calls.
    private static final ExecutorService AUDIO_WORKER=Executors.newSingleThreadExecutor(r->new Thread(r,"UniDi-audio-effects"));
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final CallAudioState audioState=new CallAudioState();
    private final VideoRecovery videoRecovery=new VideoRecovery();
    private PlayerView video;
    private ZoomFrame zoomFrame;
    private ExoPlayer player;
    private GatewayClient remoteVideo;
    private TextView state,title,videoState,micLabel,speakerLabel;
    private Button answer,close,fit;
    private ImageButton micButton,speakerButton;
    private String event;
    private Config config;
    private Talkback talk;
    private int talkGeneration;
    private boolean talkStopping,ended,firstFrame,audioDefaultsApplied,visible;
    private Ringtone ringtone;
    private volatile boolean routeRequested;
    // Access these routing fields only on AUDIO_WORKER.
    private AudioManager audio;
    private int oldMode;
    private boolean changedRoute;
    private final Runnable timeout=()->{if(!audioState.accepted())endCall();};
    private final Runnable remoteDismiss=()->endCall();

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        event=getIntent().getStringExtra("event");
        if(event==null||!event.equals(RingService.activeEvent)){ended=true;finish();return;}
        Notifications.manager(this).cancel(Notifications.RING_ID);
        setShowWhenLocked(true);setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().getDecorView().post(()->{
            WindowInsetsController c=getWindow().getInsetsController();
            if(c!=null){c.hide(WindowInsets.Type.systemBars());c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);}
        });
        config=RingService.configForEvent(event);
        if(config==null){ended=true;finish();return;}
        if(config.remote&&!ReleaseScope.EXTERNAL_ACCESS){RingService.dismiss(event);ended=true;finish();return;}
        RingService.dismissListener=remoteDismiss;
        build();
        if(CallPresentation.shouldPlayRingtone(getIntent().getBooleanExtra(CallPresentation.EXTRA_MANUAL_OPEN,false)))startRingtone();
        startVideo();
        handler.postDelayed(timeout,60_000);
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::endCall);
    }

    @Override protected void onResume(){
        super.onResume();visible=true;
        // Auto audio is explicitly opted in. Never capture audio from the monitoring service.
        if(ended||audioDefaultsApplied)return;
        audioDefaultsApplied=true;
        if(AudioPreferences.enabled(this,AudioPreferences.SPEAKER)&&!audioState.speaker())toggleSpeaker();
        if(AudioPreferences.enabled(this,AudioPreferences.MIC)&&!audioState.micRequested()&&!event.startsWith("test-"))toggleMic();
    }

    @Override protected void onNewIntent(android.content.Intent intent){
        super.onNewIntent(intent);
        if(ended||!event.equals(intent.getStringExtra("event")))return;
        setIntent(intent);
        if(intent.getBooleanExtra(CallPresentation.EXTRA_MANUAL_OPEN,false)){
            Notifications.manager(this).cancel(Notifications.RING_ID);stopRingtone();
        }
    }

    private void build(){
        FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);
        zoomFrame=new ZoomFrame(this,()->{if(fit!=null)fit.setText(zoomFrame.isFit()?"Fill screen":"Fit video");});
        frame.addView(zoomFrame,new FrameLayout.LayoutParams(-1,-1));
        video=(PlayerView)getLayoutInflater().inflate(R.layout.call_video,zoomFrame,false);
        video.setUseController(false);video.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
        zoomFrame.attachVideo(video);

        LinearLayout top=new LinearLayout(this);top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(dp(22),dp(30),dp(22),dp(22));
        top.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xDC000000,0x00000000}));
        frame.addView(top,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        title=label(config.cameraName,28,Color.WHITE);title.setTypeface(null,Typeface.BOLD);top.addView(title);
        state=label("Incoming doorbell call",15,0xFF82E0C4);top.addView(state);
        videoState=label("Connecting live video…",14,Color.WHITE);top.addView(videoState);
        fit=button("Fit video",0x88313C3E,Color.WHITE);
        fit.setOnClickListener(v->zoomFrame.resetFitOrFill());top.addView(fit,new LinearLayout.LayoutParams(-2,-2));

        LinearLayout bottom=new LinearLayout(this);bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(dp(20),dp(32),dp(20),dp(28));
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xEE000000,0x00000000}));
        frame.addView(bottom,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        LinearLayout audioRow=new LinearLayout(this);audioRow.setGravity(Gravity.CENTER);
        bottom.addView(audioRow,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout micGroup=audioGroup(audioRow);
        micButton=iconButton();micGroup.addView(micButton,new LinearLayout.LayoutParams(dp(64),dp(64)));
        micLabel=controlLabel();micGroup.addView(micLabel);
        micButton.setOnClickListener(v->toggleMic());
        LinearLayout speakerGroup=audioGroup(audioRow);
        speakerButton=iconButton();speakerGroup.addView(speakerButton,new LinearLayout.LayoutParams(dp(64),dp(64)));
        speakerLabel=controlLabel();speakerGroup.addView(speakerLabel);
        speakerButton.setOnClickListener(v->toggleSpeaker());

        LinearLayout actions=new LinearLayout(this);actions.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams actionParams=new LinearLayout.LayoutParams(-1,-2);
        actionParams.topMargin=dp(12);bottom.addView(actions,actionParams);
        close=button("Dismiss",0xFFD64A4D,Color.WHITE);answer=button("Answer",GREEN,INK);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,dp(62),1);cp.setMargins(dp(6),0,dp(6),0);
        LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(0,dp(62),1);ap.setMargins(dp(6),0,dp(6),0);
        actions.addView(close,cp);actions.addView(answer,ap);
        close.setOnClickListener(v->endCall());
        // Answer acknowledges the call; audio follows the configured defaults or manual controls.
        answer.setOnClickListener(v->{acceptCall();state.setText("Call active");});
        refreshAudioControls();
        frame.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets i=insets.getInsets(WindowInsets.Type.displayCutout());
            top.setPadding(dp(22)+i.left,dp(28)+i.top,dp(22)+i.right,dp(22));
            bottom.setPadding(dp(20)+i.left,dp(32),dp(20)+i.right,dp(28)+i.bottom);
            return insets;
        });
        setContentView(frame);
    }
    private LinearLayout audioGroup(LinearLayout row){
        LinearLayout group=new LinearLayout(this);group.setOrientation(LinearLayout.VERTICAL);group.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(116),-2);p.setMargins(dp(6),0,dp(6),0);
        row.addView(group,p);return group;
    }
    private TextView controlLabel(){
        TextView t=label("",13,Color.WHITE);t.setGravity(Gravity.CENTER);t.setTypeface(null,Typeface.BOLD);return t;
    }
    private ImageButton iconButton(){
        ImageButton b=new ImageButton(this);b.setScaleType(ImageView.ScaleType.CENTER);b.setPadding(dp(14),dp(14),dp(14),dp(14));return b;
    }
    private void iconState(ImageButton b,int res,int bg,int color,String description,boolean active){
        GradientDrawable g=new GradientDrawable();g.setShape(GradientDrawable.OVAL);g.setColor(bg);
        b.setBackground(g);b.setImageResource(res);b.setColorFilter(color);b.setContentDescription(description);b.setSelected(active);
    }
    private void refreshAudioControls(){
        if(micButton==null||speakerButton==null)return;
        boolean requested=audioState.micRequested(),live=audioState.micLive(),speaker=audioState.speaker();
        iconState(micButton,requested?R.drawable.ic_mic:R.drawable.ic_mic_off,live?GREEN:requested?AMBER:INACTIVE,requested?INK:Color.WHITE,
                requested?"Mute microphone":"Unmute microphone",live);
        micLabel.setText(live?"Mic on":requested?"Connecting…":"Mic off");
        iconState(speakerButton,speaker?R.drawable.ic_speaker:R.drawable.ic_speaker_off,speaker?GREEN:INACTIVE,speaker?INK:Color.WHITE,
                speaker?"Mute speaker":"Unmute speaker",speaker);
        speakerButton.setEnabled(!videoRecovery.videoOnly());
        if(videoRecovery.videoOnly())speakerButton.setContentDescription("Speaker unavailable for this call");
        speakerLabel.setText(videoRecovery.videoOnly()?"Speaker unavailable":speaker?"Speaker on":"Speaker off");
        // Render the icon/label immediately. ExoPlayer stays on its application
        // thread; slow platform routing is handled separately by the worker.
        float volume=speaker?1f:0f;
        if(player!=null&&player.getVolume()!=volume)player.setVolume(volume);
        refreshCommunicationRoute();
    }
    private void acceptCall(){
        if(ended||audioState.accepted()){if(!ended)showAccepted();return;}
        audioState.accept();showAccepted();
    }
    private void showAccepted(){
        stopRingtone();handler.removeCallbacks(timeout);answer.setVisibility(View.GONE);close.setText("End call");
    }
    private void toggleSpeaker(){
        if(ended||videoRecovery.videoOnly())return;
        audioState.toggleSpeaker();showAccepted();state.setText("Call active");refreshAudioControls();
    }
    private void toggleMic(){
        if(ended)return;
        if(audioState.micRequested()){
            audioState.muteMic();
            if(talk!=null){talkStopping=true;talk.stop();}
            state.setText("Call active");refreshAudioControls();return;
        }
        boolean test=event.startsWith("test-");
        boolean permitted=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
        if(!audioState.requestMic(test,permitted)){
            state.setText(test?"Test call · mic disabled; ring the real doorbell":"Microphone permission needed — unlock and grant in "+getString(R.string.app_name));
            return;
        }
        showAccepted();state.setText("Connecting microphone…");refreshAudioControls();
        queueTalkback();
    }
    private void queueTalkback(){
        // Preserve the original ordering: start mic after pending route setup.
        // startTalkback rechecks the current UI state, so a late callback cannot
        // start recording after mute or dismissal.
        AUDIO_WORKER.execute(()->handler.post(this::startTalkback));
    }
    private void startTalkback(){
        if(ended||!visible||!audioState.micRequested()||talk!=null)return;
        final int generation=++talkGeneration;
        talkStopping=false;
        talk=new Talkback(config,new Talkback.Listener(){
            @Override public void started(){handler.post(()->{
                if(ended||generation!=talkGeneration||talkStopping||!audioState.micRequested())return;
                audioState.micStarted();state.setText("Call active");refreshAudioControls();
            });}
            @Override public void failed(String reason){handler.post(()->{
                if(ended||generation!=talkGeneration||talkStopping)return;
                audioState.muteMic();state.setText(reason);refreshAudioControls();
            });}
            @Override public void finished(){handler.post(()->{
                if(ended||generation!=talkGeneration)return;
                talk=null;
                boolean stoppedByUser=talkStopping;talkStopping=false;
                if(audioState.micRequested()){
                    if(stoppedByUser){
                        // Rapid off/on: let the previous remote session close before opening another.
                        handler.postDelayed(CallActivity.this::queueTalkback,350);
                    }else{
                        audioState.muteMic();state.setText("Microphone session ended · tap to reconnect");refreshAudioControls();
                    }
                }
            });}
        });
        talk.start();
    }
    private void refreshCommunicationRoute(){
        boolean needed=audioState.needsRoute();
        if(routeRequested==needed)return;
        routeRequested=needed;
        // Read the latest requested state at execution instead of applying stale
        // on/off commands from quick successive taps.
        AUDIO_WORKER.execute(()->applyCommunicationRoute(routeRequested));
    }
    private void applyCommunicationRoute(boolean needed){
        if(needed&&audio==null){
            audio=getSystemService(AudioManager.class);
            if(audio==null)return;
            oldMode=audio.getMode();
            try{
                audio.setMode(AudioManager.MODE_IN_COMMUNICATION);
                for(AudioDeviceInfo d:audio.getAvailableCommunicationDevices())
                    if(d.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER){changedRoute=audio.setCommunicationDevice(d);break;}
            }catch(Exception ignored){}
        }else if(!needed&&audio!=null){
            try{if(changedRoute)audio.clearCommunicationDevice();audio.setMode(oldMode);}catch(Exception ignored){}
            audio=null;changedRoute=false;
        }
    }

    private DefaultRenderersFactory renderers(){
        DefaultRenderersFactory factory=new DefaultRenderersFactory(this).setEnableDecoderFallback(true);
        if(videoRecovery.mode()!=VideoRecovery.Mode.DEFAULT)factory.forceDisableMediaCodecAsynchronousQueueing();
        if(videoRecovery.mode()==VideoRecovery.Mode.ALTERNATE){
            final String failed=videoRecovery.failedDecoder();
            factory.setMediaCodecSelector((mime,secure,tunneling)->{
                List<MediaCodecInfo> available=MediaCodecSelector.DEFAULT.getDecoderInfos(mime,secure,tunneling);
                if(!MimeTypes.isVideo(mime))return available;
                ArrayList<MediaCodecInfo> alternatives=new ArrayList<>(available);
                // Keep Android's security/tunneling capabilities intact and avoid the known crashing decoder.
                alternatives.removeIf(info->!failed.isEmpty()&&failed.equals(info.name));
                // Prefer a platform software decoder on this final attempt when one is available.
                alternatives.sort((a,b)->Boolean.compare(b.softwareOnly,a.softwareOnly));
                return alternatives;
            });
        }
        return factory;
    }
    private static boolean isVideoDecoderError(PlaybackException error){
        Throwable cause=error;
        while(cause!=null){
            if(cause instanceof MediaCodecVideoDecoderException)return true;
            cause=cause.getCause();
        }
        if(error instanceof ExoPlaybackException){
            ExoPlaybackException exo=(ExoPlaybackException)error;
            if(exo.type==ExoPlaybackException.TYPE_RENDERER){
                boolean video=exo.rendererFormat!=null&&MimeTypes.isVideo(exo.rendererFormat.sampleMimeType);
                if(!video&&exo.rendererName!=null)video=exo.rendererName.contains("Video");
                return video&&(error.errorCode==PlaybackException.ERROR_CODE_DECODER_INIT_FAILED||
                    error.errorCode==PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED||
                    error.errorCode==PlaybackException.ERROR_CODE_DECODING_FAILED||
                    error.errorCode==PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES||
                    error.errorCode==PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED);
            }
        }
        return false;
    }
    private static boolean isIncomingAudioError(PlaybackException error){
        if(error instanceof ExoPlaybackException){
            ExoPlaybackException exo=(ExoPlaybackException)error;
            if(exo.type==ExoPlaybackException.TYPE_RENDERER&&
                ((exo.rendererFormat!=null&&MimeTypes.isAudio(exo.rendererFormat.sampleMimeType))||
                 (exo.rendererName!=null&&exo.rendererName.contains("Audio"))))return true;
        }
        // An audio RTP parser can crash the shared media source before a decoder is involved.
        for(Throwable cause=error;cause!=null;cause=cause.getCause()){
            for(StackTraceElement frame:cause.getStackTrace()){
                String name=frame.getClassName();
                if(name.startsWith("androidx.media3.exoplayer.rtsp.reader.")&&
                    (name.endsWith("RtpOpusReader")||name.contains("AacReader")||name.contains("AmrReader")||
                     name.contains("Ac3Reader")||name.contains("PcmReader")||name.contains("AudioReader")))return true;
            }
        }
        return false;
    }
    private static String failedDecoder(PlaybackException error){
        Throwable cause=error;
        while(cause!=null){
            if(cause instanceof MediaCodecDecoderException){
                MediaCodecDecoderException codec=(MediaCodecDecoderException)cause;
                if(codec.codecInfo!=null)return codec.codecInfo.name;
            }else if(cause instanceof MediaCodecRenderer.DecoderInitializationException){
                MediaCodecRenderer.DecoderInitializationException codec=(MediaCodecRenderer.DecoderInitializationException)cause;
                if(codec.codecInfo!=null)return codec.codecInfo.name;
            }
            cause=cause.getCause();
        }
        return "";
    }
    private void releaseVideo(){
        ExoPlayer old=player;player=null;firstFrame=false;
        if(old!=null){
            try{video.setPlayer(null);}catch(RuntimeException ignored){}
            try{old.setVolume(0f);}catch(RuntimeException ignored){}
            try{old.release();}catch(RuntimeException ignored){}
        }
        if(remoteVideo!=null){remoteVideo.close();remoteVideo=null;}
    }
    private void startVideo(){
        if(ended)return;
        releaseVideo();
        try{
            if(!config.remote&&config.stream.isEmpty()){videoState.setText("No live stream configured");return;}
            java.net.URI streamUri=config.remote?null:config.validateStream();
            DefaultLoadControl load=new DefaultLoadControl.Builder().setBufferDurationsMs(500,2000,250,500).build();
            final ExoPlayer current=new ExoPlayer.Builder(this,renderers()).setLoadControl(load).build();
            player=current;
            video.setPlayer(current);
            if(videoRecovery.videoOnly())current.setTrackSelectionParameters(current.getTrackSelectionParameters()
                .buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO,true).build());
            current.setVolume(audioState.speaker()&&!videoRecovery.videoOnly()?1f:0f);
            current.setAudioAttributes(new androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_VOICE_COMMUNICATION).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),false);
            current.addListener(new Player.Listener(){
                @Override public void onVideoSizeChanged(VideoSize size){
                    if(player!=current||ended)return;
                    if(size.width>0&&size.height>0)zoomFrame.videoAspect(size.width*size.pixelWidthHeightRatio/size.height);
                }
                @Override public void onRenderedFirstFrame(){
                    if(player!=current||ended)return;
                    firstFrame=true;videoRecovery.onFirstFrame();videoState.setText(videoRecovery.videoOnly()?"● LIVE · speaker unavailable":"● LIVE");
                }
                @Override public void onPlaybackStateChanged(int s){
                    if(player!=current||ended)return;
                    if(s==Player.STATE_BUFFERING)videoState.setText(firstFrame?"Reconnecting live video…":
                        videoRecovery.mode()==VideoRecovery.Mode.DEFAULT?"Connecting live video…":"Connecting with compatible decoder…");
                    if(s==Player.STATE_READY&&firstFrame)videoState.setText(videoRecovery.videoOnly()?"● LIVE · speaker unavailable":"● LIVE");
                }
                @Override public void onPlayerError(PlaybackException e){
                    if(player!=current||ended)return;
                    if(isVideoDecoderError(e)){
                        String failed=failedDecoder(e);
                        android.util.Log.w("DoorGlanceVideo","Video decoder error: "+e.getErrorCodeName()+"; decoder="+failed+"; mode="+videoRecovery.mode());
                        if(videoRecovery.onDecoderFailure(failed)){
                            videoState.setText(videoRecovery.mode()==VideoRecovery.Mode.SYNCHRONOUS?
                                "Video decoder failed · trying synchronous decoding…":"Trying an alternative video decoder…");
                            // Recreate rather than flush/reprepare a codec that has entered Released state.
                            handler.postDelayed(()->{if(!ended&&player==current)startVideo();},150);
                        }else{
                            videoState.setText("Video decoder failed · try H.264 (Standard encoding) in Protect");
                            handler.post(()->{if(!ended&&player==current)releaseVideo();});
                        }
                        return;
                    }
                    if(isIncomingAudioError(e)&&videoRecovery.onAudioFailure()){
                        android.util.Log.w("DoorGlanceVideo","Incoming audio failed; retrying video only: "+e.getErrorCodeName());
                        audioState.muteSpeaker();
                        // Recreate with audio track deselected; mute alone would still load its RTP packets.
                        videoState.setText("Incoming audio unavailable · recovering video…");
                        handler.postDelayed(()->{if(!ended&&player==current){startVideo();refreshAudioControls();}},150);
                        return;
                    }
                    android.util.Log.w("DoorGlanceVideo","Playback error: "+e.getErrorCodeName());
                    videoState.setText("Video unavailable · "+e.getErrorCodeName());
                    if(videoRecovery.onConnectionFailure())
                        handler.postDelayed(()->{if(!ended&&player==current)startVideo();},2500);
                    else handler.post(()->{if(!ended&&player==current)releaseVideo();});
                }
            });
            if(config.remote){
                remoteVideo=new GatewayClient(config);
                androidx.media3.datasource.okhttp.OkHttpDataSource.Factory factory=new androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(remoteVideo.http).setDefaultRequestProperties(java.util.Collections.singletonMap("Authorization",remoteVideo.bearer()));
                current.setMediaSource(new androidx.media3.exoplayer.source.ProgressiveMediaSource.Factory(factory).createMediaSource(MediaItem.fromUri(remoteVideo.url("video").toString())));
            }else{
                RtspMediaSource.Factory factory=new RtspMediaSource.Factory().setForceUseRtpTcp(true).setTimeoutMs(8000);
                if("rtsps".equalsIgnoreCase(streamUri.getScheme()))factory.setSocketFactory(new PinnedTlsSocketFactory(streamUri.getHost(),streamUri.getPort(),config.certPin));
                current.setMediaSource(factory.createMediaSource(MediaItem.fromUri(config.stream)));
            }
            current.prepare();current.play();
        }catch(Exception e){
            android.util.Log.w("DoorGlanceVideo","Video setup failed: "+e.getClass().getSimpleName());
            videoState.setText("Unable to start live video · "+e.getClass().getSimpleName());
            releaseVideo();
        }
    }
    private void startRingtone(){
        try{
            ringtone=RingtoneManager.getRingtone(this,RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE));
            if(ringtone!=null){ringtone.setLooping(true);ringtone.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build());ringtone.play();}
        }catch(Exception ignored){}
    }
    private void stopRingtone(){
        Ringtone old=ringtone;ringtone=null;
        if(old!=null)AUDIO_WORKER.execute(()->{try{old.stop();}catch(Exception ignored){}});
    }
    private void endCall(){
        if(ended)return;
        ended=true;handler.removeCallbacksAndMessages(null);stopRingtone();
        audioState.close();if(talk!=null){talkStopping=true;talk.stop();talk=null;}
        refreshCommunicationRoute();
        releaseVideo();
        RingService.dismissListener=null;RingService.dismiss(event);
        Notifications.manager(this).cancel(Notifications.RING_ID);finish();
    }
    @Override protected void onPause(){
        visible=false;
        if(!ended&&audioState.micRequested()){
            audioState.muteMic();if(talk!=null){talkStopping=true;talk.stop();}
            refreshAudioControls();
        }
        super.onPause();
    }
    @Override protected void onStop(){super.onStop();if(!ended)endCall();}
    @Override protected void onDestroy(){if(!ended)endCall();super.onDestroy();}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView label(String t,int size,int color){
        TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(3),0,dp(3));return v;
    }
    private Button button(String text,int bg,int color){
        Button b=new Button(this);b.setText(text);b.setTextColor(color);b.setAllCaps(false);b.setTextSize(17);b.setTypeface(null,Typeface.BOLD);
        GradientDrawable g=new GradientDrawable();g.setColor(bg);g.setCornerRadius(dp(28));b.setBackground(g);b.setPadding(dp(12),0,dp(12),0);return b;
    }
}
