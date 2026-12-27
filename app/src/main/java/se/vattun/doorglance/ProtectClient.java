package se.vattun.doorglance;

import okhttp3.*;
import org.json.*;
import javax.net.ssl.*;
import java.util.concurrent.TimeUnit;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.security.cert.CertificateException;
import java.net.URI;

final class ProtectClient {
    final Config config; final OkHttpClient http; final HttpUrl base;
    ProtectClient(Config config) throws Exception {
        config.validateApi(); this.config=config;
        base=HttpUrl.get(config.origin).newBuilder().encodedPath("/proxy/protect/integration/v1/").build();
        OkHttpClient.Builder b=new OkHttpClient.Builder().connectTimeout(10,TimeUnit.SECONDS).readTimeout(12,TimeUnit.SECONDS).pingInterval(25,TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false);
        if(!config.certPin.isEmpty()) {
            // Exactly one explicitly verified controller certificate. No trust-all mode.
            final byte[] expected=hex(config.certPin);
            X509TrustManager tm=new X509TrustManager(){
                public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
                public void checkClientTrusted(X509Certificate[] c,String a)throws CertificateException{throw new CertificateException("Client certificate not supported");}
                public void checkServerTrusted(X509Certificate[] c,String a)throws CertificateException{
                    if(c==null || c.length==0) throw new CertificateException("Missing certificate");
                    c[0].checkValidity();
                    try {if(!MessageDigest.isEqual(expected,MessageDigest.getInstance("SHA-256").digest(c[0].getEncoded())))throw new CertificateException("Controller certificate fingerprint mismatch");}
                    catch(CertificateException e){throw e;}catch(Exception e){throw new CertificateException(e);}
                }
            };
            SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(null,new TrustManager[]{tm},null);
            b.sslSocketFactory(ctx.getSocketFactory(),tm).hostnameVerifier((host,session)->host.equalsIgnoreCase(base.host()));
        }
        http=b.build();
    }
    private static byte[] hex(String s){byte[] b=new byte[s.length()/2];for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16);return b;}
    private Request.Builder request(String... path){HttpUrl.Builder u=base.newBuilder(); for(String p:path)u.addPathSegment(p);return new Request.Builder().url(u.build()).header("X-API-Key",config.apiKey).header("Accept","application/json");}
    WebSocket subscribe(WebSocketListener l){return http.newWebSocket(request("subscribe","events").build(),l);}
    JSONArray cameras()throws Exception {return new JSONArray(execute(request("cameras").get().build()));}
    JSONObject cameraDetails()throws Exception{return new JSONObject(execute(request("cameras",config.cameraId).get().build()));}
    JSONObject createMediumStream()throws Exception{
        JSONObject body=new JSONObject().put("qualities",new JSONArray().put("medium"));
        return new JSONObject(execute(request("cameras",config.cameraId,"rtsps-stream").post(RequestBody.create(body.toString(),MediaType.get("application/json"))).build()));
    }
    JSONObject streams()throws Exception {return new JSONObject(execute(request("cameras",config.cameraId,"rtsps-stream").get().build()));}
    JSONObject talkback()throws Exception{return new JSONObject(execute(request("cameras",config.cameraId,"talkback-session").post(RequestBody.create(new byte[0],null)).build()));}
    private String execute(Request r)throws Exception {try(Response response=http.newCall(r).execute()) {if(!response.isSuccessful())throw new IllegalStateException("Protect HTTP "+response.code());ResponseBody body=response.body();if(body==null)throw new IllegalStateException("Empty Protect response");return body.string();}}
    void close(){http.dispatcher().cancelAll();http.connectionPool().evictAll();}
}
