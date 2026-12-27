package se.vattun.doorglance;

import javax.net.SocketFactory;
import javax.net.ssl.*;
import java.io.IOException;
import java.net.*;
import java.security.*;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;

/** RTSP control and interleaved RTP on a single authenticated TLS socket. */
final class PinnedTlsSocketFactory extends SocketFactory {
    private final String expectedHost;
    private final int expectedPort;
    private final SSLSocketFactory tls;
    PinnedTlsSocketFactory(String host,int port,String fingerprint) throws GeneralSecurityException {
        expectedHost=host;expectedPort=port;
        if(!fingerprint.matches("(?i)[0-9a-f]{64}"))throw new GeneralSecurityException("Invalid certificate fingerprint");
        final byte[] expected=new byte[32];
        for(int i=0;i<32;i++)expected[i]=(byte)Integer.parseInt(fingerprint.substring(i*2,i*2+2),16);
        X509TrustManager trust=new X509TrustManager(){
            @Override public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
            @Override public void checkClientTrusted(X509Certificate[] c,String a)throws CertificateException{throw new CertificateException("Client authentication not supported");}
            @Override public void checkServerTrusted(X509Certificate[] c,String a)throws CertificateException{
                if(c==null||c.length==0)throw new CertificateException("Missing server certificate");
                c[0].checkValidity();
                try {
                    byte[] received=MessageDigest.getInstance("SHA-256").digest(c[0].getEncoded());
                    if(!MessageDigest.isEqual(expected,received))throw new CertificateException("Stream certificate fingerprint mismatch");
                }catch(CertificateException e){throw e;}catch(GeneralSecurityException e){throw new CertificateException(e);}
            }
        };
        SSLContext context=SSLContext.getInstance("TLS");
        context.init(null,new TrustManager[]{trust},null);
        tls=context.getSocketFactory();
    }
    @Override public Socket createSocket(String host,int port)throws IOException{
        if(!expectedHost.equalsIgnoreCase(host)||expectedPort!=port)throw new IOException("Unexpected stream host or port");
        Socket tcp=new Socket();
        try{
            tcp.setTcpNoDelay(true);
            tcp.connect(new InetSocketAddress(host,port),8000);
            SSLSocket secure=(SSLSocket)tls.createSocket(tcp,host,port,true);
            secure.setSoTimeout(8000);
            secure.startHandshake();
            secure.setSoTimeout(0);
            return secure;
        }catch(IOException|RuntimeException e){try{tcp.close();}catch(IOException ignored){}throw e;}
    }
    @Override public Socket createSocket()throws IOException{throw new IOException("Expected explicit stream host");}
    @Override public Socket createSocket(InetAddress host,int port)throws IOException{throw new IOException("Expected explicit stream host");}
    @Override public Socket createSocket(String host,int port,InetAddress local,int localPort)throws IOException{throw new IOException("Unsupported socket binding");}
    @Override public Socket createSocket(InetAddress host,int port,InetAddress local,int localPort)throws IOException{throw new IOException("Unsupported socket binding");}
}
