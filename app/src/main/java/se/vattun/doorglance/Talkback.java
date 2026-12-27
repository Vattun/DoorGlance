package se.vattun.doorglance;

import android.annotation.SuppressLint;
import android.media.*;
import android.media.audiofx.AcousticEchoCanceler;
import org.json.JSONObject;
import java.net.*;
import java.nio.ByteBuffer;
import java.security.SecureRandom;

final class Talkback {
    interface Listener {void started();void failed(String reason);default void finished(){}}
    private final Config config;private final Listener listener;private final Object captureLock=new Object();private volatile boolean running;private volatile AudioRecord recorder;private volatile ProtectClient api;private volatile GatewayClient gateway;private volatile okhttp3.WebSocket remoteSocket;private Thread thread;
    Talkback(Config cfg,Listener listener){this.config=cfg;this.listener=listener;}
    void start(){running=true;thread=new Thread(this::run,"UniDi-talkback");thread.start();}
    void stop(){
        stopCapture();
        ProtectClient p=api;if(p!=null)p.close();
        okhttp3.WebSocket ws=remoteSocket;if(ws!=null)ws.cancel();
        GatewayClient g=gateway;if(g!=null)g.close();
        if(thread!=null)thread.interrupt();
    }
    private void stopCapture(){synchronized(captureLock){
        running=false;
        AudioRecord r=recorder;if(r!=null)try{if(r.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING)r.stop();}catch(Exception ignored){}
    }}
    @SuppressLint("MissingPermission") private void run(){MediaCodec encoder=null;DatagramSocket socket=null;AcousticEchoCanceler echo=null;AudioRecord audio=null;boolean started=false;try{
        JSONObject j;
        if(config.remote){
            gateway=new GatewayClient(config);
            java.util.concurrent.CountDownLatch ready=new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.atomic.AtomicReference<JSONObject> params=new java.util.concurrent.atomic.AtomicReference<>();
            java.util.concurrent.atomic.AtomicBoolean failed=new java.util.concurrent.atomic.AtomicBoolean();
            remoteSocket=gateway.talkback(new okhttp3.WebSocketListener(){
                @Override public void onMessage(okhttp3.WebSocket ws,String text){try{if(!params.compareAndSet(null,new JSONObject(text)))failed.set(true);}catch(Exception e){failed.set(true);}ready.countDown();}
                @Override public void onFailure(okhttp3.WebSocket ws,Throwable t,okhttp3.Response r){failed.set(true);ready.countDown();if(running&&params.get()!=null){stopCapture();listener.failed("Gateway talkback connection lost.");}}
                @Override public void onClosed(okhttp3.WebSocket ws,int code,String reason){onFailure(ws,new java.io.IOException("Closed"),null);}
                @Override public void onClosing(okhttp3.WebSocket ws,int code,String reason){ws.close(code,null);onFailure(ws,new java.io.IOException("Closing"),null);}
            });
            if(!ready.await(12,java.util.concurrent.TimeUnit.SECONDS)||failed.get()||params.get()==null)throw new IllegalStateException("Gateway talkback unavailable. Check gateway and camera firewall.");
            j=params.get();
        }else{api=new ProtectClient(config);j=api.talkback();}
        if(!running)return;
        String codec=j.getString("codec").toLowerCase(java.util.Locale.ROOT);int rate=j.getInt("samplingRate");int bits=j.optInt("bitsPerSample",16);
        URI url=config.remote?null:URI.create(j.getString("url"));String peer=config.remote?null:url.getHost();String scheme=config.remote?"rtp":url.getScheme();
        if(!config.remote){
            if(peer==null||!("rtp".equalsIgnoreCase(scheme)||"udp".equalsIgnoreCase(scheme)))throw new IllegalStateException("Unsupported talkback transport.");
            if(!peer.equalsIgnoreCase(config.talkbackHost)&&!peer.equalsIgnoreCase(URI.create(config.origin).getHost()))throw new IllegalStateException("Talkback host differs from your configured camera/console. Verify the camera IP in setup.");
        }
        if(bits!=16||rate<8000||rate>48000)throw new IllegalStateException("Unsupported talkback audio parameters.");
        boolean opus="opus".equals(codec);if(!opus&&!"aac".equals(codec))throw new IllegalStateException("Unsupported talkback codec: "+codec);
        if(opus&&!"rtp".equalsIgnoreCase(scheme))throw new IllegalStateException("Opus requires an RTP talkback endpoint.");
        String mime=opus?MediaFormat.MIMETYPE_AUDIO_OPUS:MediaFormat.MIMETYPE_AUDIO_AAC;
        int min=AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);if(min<=0)throw new IllegalStateException("Unsupported microphone sample rate: "+rate);
        int chunk=Math.max(2,rate*2/50);audio=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min*2,chunk*4));recorder=audio;
        if(audio.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException("Microphone could not initialize.");
        if(AcousticEchoCanceler.isAvailable()){echo=AcousticEchoCanceler.create(audio.getAudioSessionId());if(echo!=null)echo.setEnabled(true);}
        encoder=MediaCodec.createEncoderByType(mime);MediaFormat format=MediaFormat.createAudioFormat(mime,rate,1);format.setInteger(MediaFormat.KEY_BIT_RATE,32000);if(!opus){AudioPackets.sampleIndex(rate);format.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);}encoder.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);encoder.start();
        InetAddress dest=config.remote?null:InetAddress.getByName(peer);if(!config.remote){socket=new DatagramSocket();socket.connect(dest,url.getPort()>0?url.getPort():7004);}
        synchronized(captureLock){if(!running)return;audio.startRecording();if(audio.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Microphone not recording.");}
        byte[] pcm=new byte[chunk];MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();long samples=0;SecureRandom rand=new SecureRandom();int seq=rand.nextInt(65536),baseTimestamp=rand.nextInt(),ssrc=rand.nextInt();boolean first=true;
        while(running){int input=encoder.dequeueInputBuffer(10000);if(input>=0){ByteBuffer b=encoder.getInputBuffer(input);if(b==null)throw new IllegalStateException("Encoder input unavailable");b.clear();int read=audio.read(pcm,0,Math.min(pcm.length,b.remaining()),AudioRecord.READ_BLOCKING);if(read<0){if(!running)break;throw new IllegalStateException("Microphone read failed: "+read);}b.put(pcm,0,read);encoder.queueInputBuffer(input,0,read,samples*1_000_000L/rate,0);samples+=read/2;}
            while(running){int out=encoder.dequeueOutputBuffer(info,0);if(out<0)break;try{if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){ByteBuffer b=encoder.getOutputBuffer(out);if(b!=null){b.position(info.offset);b.limit(info.offset+info.size);byte[] raw=new byte[info.size];b.get(raw);byte[] packet=opus?AudioPackets.opusRtp(raw,seq++,baseTimestamp+(int)(info.presentationTimeUs*48/1000),ssrc,first):AudioPackets.adts(raw,rate);synchronized(captureLock){
                            if(running){
                                if(config.remote){okhttp3.WebSocket ws=remoteSocket;if(ws==null||ws.queueSize()>65536||!ws.send(okio.ByteString.of(packet)))throw new IllegalStateException("Gateway talkback connection stalled.");}
                                else socket.send(new DatagramPacket(packet,packet.length,dest,url.getPort()>0?url.getPort():7004));
                                first=false;if(!started){started=true;listener.started();}
                            }
                        }}}}finally{encoder.releaseOutputBuffer(out,false);}}
        }
    }catch(Exception e){if(running)listener.failed(e instanceof IllegalStateException?e.getMessage():"Talkback could not start ("+e.getClass().getSimpleName()+"). Verify codec, permissions and camera firewall.");}
    finally{
        try{
            stopCapture();
            synchronized(captureLock){recorder=null;}
            if(audio!=null)try{audio.release();}catch(Exception ignored){}
            if(echo!=null)try{echo.release();}catch(Exception ignored){}
            if(encoder!=null){try{encoder.stop();}catch(Exception ignored){}try{encoder.release();}catch(Exception ignored){}}
            if(socket!=null)socket.close();
            if(api!=null)api.close();api=null;
            if(remoteSocket!=null){remoteSocket.cancel();remoteSocket=null;}
            if(gateway!=null){gateway.close();gateway=null;}
        }finally{listener.finished();}
    }}
}
