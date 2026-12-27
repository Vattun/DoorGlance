package se.vattun.doorglance;

final class AudioPackets {
    static int sampleIndex(int rate){int[] table={96000,88200,64000,48000,44100,32000,24000,22050,16000,12000,11025,8000,7350};for(int i=0;i<table.length;i++)if(table[i]==rate)return i;throw new IllegalArgumentException("Unsupported AAC sample rate: "+rate);}
    static byte[] adts(byte[] raw,int rate){int f=sampleIndex(rate), n=raw.length+7;if(n>8191)throw new IllegalArgumentException("AAC frame too large");byte[] b=new byte[n];b[0]=(byte)0xff;b[1]=(byte)0xf1;b[2]=(byte)((1<<6)|(f<<2));b[3]=(byte)((1<<6)|(n>>11));b[4]=(byte)(n>>3);b[5]=(byte)(((n&7)<<5)|0x1f);b[6]=(byte)0xfc;System.arraycopy(raw,0,b,7,raw.length);return b;}
    static byte[] opusRtp(byte[] raw,int sequence,int timestamp,int ssrc,boolean marker){byte[] b=new byte[12+raw.length];b[0]=(byte)0x80;b[1]=(byte)(96|(marker?0x80:0));b[2]=(byte)(sequence>>>8);b[3]=(byte)sequence;for(int i=0;i<4;i++){b[4+i]=(byte)(timestamp>>>(24-i*8));b[8+i]=(byte)(ssrc>>>(24-i*8));}System.arraycopy(raw,0,b,12,raw.length);return b;}
}
