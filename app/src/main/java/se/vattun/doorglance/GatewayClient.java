package se.vattun.doorglance;

import okhttp3.*;
import org.json.JSONObject;
import javax.net.ssl.*;
import java.util.concurrent.TimeUnit;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.security.cert.CertificateException;

final class GatewayClient {
    final Config config;
    final OkHttpClient http;
    final HttpUrl base;
    GatewayClient(Config config)throws Exception{
        ReleaseScope.requireExternalAccess();config.validateGatewayTransport();this.config=config;
        base=HttpUrl.get(config.gatewayOrigin).newBuilder().encodedPath("/v1/").build();
        final byte[] expected=new byte[32];for(int i=0;i<32;i++)expected[i]=(byte)Integer.parseInt(config.gatewayPin.substring(i*2,i*2+2),16);
        X509TrustManager trust=new X509TrustManager(){
            public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
            public void checkClientTrusted(X509Certificate[] chain,String a)throws CertificateException{throw new CertificateException("Client certificate not supported");}
            public void checkServerTrusted(X509Certificate[] chain,String a)throws CertificateException{
                if(chain==null||chain.length==0)throw new CertificateException("Missing gateway certificate");
                chain[0].checkValidity();
                try{if(!MessageDigest.isEqual(expected,MessageDigest.getInstance("SHA-256").digest(chain[0].getEncoded())))throw new CertificateException("Gateway certificate fingerprint mismatch");}
                catch(CertificateException e){throw e;}catch(Exception e){throw new CertificateException(e);}
            }
        };
        SSLContext ssl=SSLContext.getInstance("TLS");ssl.init(null,new TrustManager[]{trust},null);
        http=new OkHttpClient.Builder().connectTimeout(10,TimeUnit.SECONDS).readTimeout(20,TimeUnit.SECONDS).pingInterval(20,TimeUnit.SECONDS)
            .sslSocketFactory(ssl.getSocketFactory(),trust).hostnameVerifier((host,session)->host.equalsIgnoreCase(base.host()))
            .followRedirects(false).followSslRedirects(false).build();
    }
    String bearer(){return "Bearer "+config.gatewayToken;}
    HttpUrl url(String name){return base.newBuilder().addPathSegment(name).build();}
    Request request(String name){return new Request.Builder().url(url(name)).header("Authorization",bearer()).build();}
    WebSocket subscribe(WebSocketListener listener){return http.newWebSocket(request("events"),listener);}
    WebSocket talkback(WebSocketListener listener){return http.newWebSocket(request("talkback"),listener);}
    // The pinned, authenticated single-doorbell gateway is authoritative during setup.
    JSONObject pairedCamera()throws Exception{
        try(Response r=http.newCall(request("status")).execute()){
            if(!r.isSuccessful())throw new IllegalStateException("Gateway HTTP "+r.code());
            if(r.body()==null)throw new IllegalStateException("Empty gateway response");
            JSONObject j=new JSONObject(r.body().string());
            if(!j.optString("camera_id").matches("[a-fA-F0-9]{24}"))throw new IllegalStateException("Gateway returned an invalid doorbell camera ID.");
            return j;
        }
    }
    void close(){http.dispatcher().cancelAll();http.connectionPool().evictAll();}
}
