package androidx.media3.exoplayer.rtsp.reader;

import java.util.Arrays;

/** Minimal Opus identification data for Android's decoder, derived from RTP/SDP, not Ogg. */
final class OpusRtpHeaders {
    private static final byte[] HEAD={'O','p','u','s','H','e','a','d'};
    private static final byte[] TAGS={'O','p','u','s','T','a','g','s'};
    enum Kind { SAMPLE, EMPTY, ID, COMMENT, INVALID_ID }
    static int channels(int sdpChannels){return sdpChannels==1?1:2;}
    static byte[] synthesize(int sdpChannels){
        byte[] head=new byte[19];
        System.arraycopy(HEAD,0,head,0,HEAD.length);
        head[8]=1;
        head[9]=(byte)channels(sdpChannels);
        // No Ogg pre-skip for an already-in-progress RTP session.
        // Original input sample rate is 48000, little endian.
        head[12]=(byte)0x80;head[13]=(byte)0xbb;
        // Channel mapping family 0: mono/stereo; output gain 0.
        return head;
    }
    private static boolean prefix(byte[] b,int offset,int size,byte[] magic){
        if(size<magic.length)return false;
        for(int i=0;i<magic.length;i++)if(b[offset+i]!=magic[i])return false;
        return true;
    }
    static Kind classify(byte[] b,int offset,int size,boolean audioStarted){
        if(size<=0)return Kind.EMPTY;
        // Treat identification and comment markers as optional preamble only.
        if(!audioStarted&&prefix(b,offset,size,HEAD)){
            if(size!=19||b[offset+8]!=1||(b[offset+9]!=1&&b[offset+9]!=2)||b[offset+18]!=0)return Kind.INVALID_ID;
            return Kind.ID;
        }
        if(!audioStarted&&prefix(b,offset,size,TAGS))return Kind.COMMENT;
        return Kind.SAMPLE;
    }
    static byte[] copyHead(byte[] b,int offset){return Arrays.copyOfRange(b,offset,offset+19);}
}
