package se.vattun.doorglance;

import android.content.Context;
import android.net.*;
import android.net.nsd.*;
import java.net.*;
import java.security.*;
import java.security.cert.*;
import javax.net.ssl.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Find possible HTTPS consoles on the connected Wi-Fi. No credentials or HTTP requests are sent during discovery. */
final class ControllerFinder {
    private static final int MAX_SERVICES=32;
    static final class Wifi {
        final Network network;final LinkProperties links;
        Wifi(Network network,LinkProperties links){this.network=network;this.links=links;}
    }
    static final class Candidate{
        final String origin,description,fingerprint,subject;
        Candidate(String o,String d,String f,String s){origin=o;description=d;fingerprint=f;subject=s;}
        boolean likelyUniFi(){
            String s=(description+" "+subject).toLowerCase(Locale.ROOT);
            return s.contains("unifi")||s.contains("ubiquiti")||s.contains("dream machine")||s.contains("unvr");
        }
    }
    static Wifi wifi(Context c){
        ConnectivityManager manager=c.getSystemService(ConnectivityManager.class);
        if(manager==null)return null;
        Network active=manager.getActiveNetwork();
        if(active!=null){
            NetworkCapabilities n=manager.getNetworkCapabilities(active);
            LinkProperties l=manager.getLinkProperties(active);
            if(n!=null&&l!=null&&n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))return new Wifi(active,l);
        }
        for(Network network:manager.getAllNetworks()){
            NetworkCapabilities n=manager.getNetworkCapabilities(network);LinkProperties l=manager.getLinkProperties(network);
            if(n!=null&&l!=null&&n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))return new Wifi(network,l);
        }
        return null;
    }
    static List<Candidate> discover(Context context,Wifi wifi,String previous)throws Exception{
        Map<String,String> endpoints=new ConcurrentHashMap<>();
        if(previous!=null&&!previous.trim().isEmpty())try{
            endpoints.put(SetupAutomation.normalizeOrigin(previous),"Previously entered controller");
        }catch(Exception ignored){}
        for(RouteInfo route:wifi.links.getRoutes()){
            if(route.isDefaultRoute()&&route.hasGateway())try{
                endpoints.putIfAbsent(SetupAutomation.originFor(route.getGateway(),443),"Wi-Fi gateway");
            }catch(Exception ignored){}
        }
        browse(context,wifi,endpoints);
        return inspectAll(wifi,endpoints,false);
    }
    /** mDNS discovery is bounded and scoped to the current Wi-Fi network. */
    private static void browse(Context context,Wifi wifi,Map<String,String> endpoints)throws InterruptedException{
        NsdManager nsd=context.getSystemService(NsdManager.class);if(nsd==null)return;
        ExecutorService callbacks=Executors.newSingleThreadExecutor();
        Executor dispatch=command->{try{callbacks.execute(command);}catch(RejectedExecutionException ignored){}};
        List<NsdManager.DiscoveryListener> discovery=new CopyOnWriteArrayList<>();
        List<NsdManager.ServiceInfoCallback> registrations=new CopyOnWriteArrayList<>();
        Set<String> seen=ConcurrentHashMap.newKeySet();AtomicBoolean open=new AtomicBoolean(true);
        // HTTPS advertisements plus common UniFi service types; not all consoles advertise mDNS.
        for(String type:new String[]{"_https._tcp","_unifi._tcp","_unifi-os._tcp","_ubnt._tcp"}){
            NsdManager.DiscoveryListener listener=new NsdManager.DiscoveryListener(){
                public void onDiscoveryStarted(String s){}
                public void onDiscoveryStopped(String s){}
                public void onStartDiscoveryFailed(String s,int error){}
                public void onStopDiscoveryFailed(String s,int error){}
                public void onServiceLost(NsdServiceInfo i){}
                public void onServiceFound(NsdServiceInfo service){
                    if(!open.get()||seen.size()>=MAX_SERVICES||!seen.add(type+"|"+service.getServiceName()))return;
                    NsdManager.ServiceInfoCallback cb=new NsdManager.ServiceInfoCallback(){
                        public void onServiceInfoCallbackRegistrationFailed(int error){}
                        public void onServiceUpdated(NsdServiceInfo info){
                            if(!open.get())return;
                            int port=type.equals("_https._tcp")?info.getPort():443;
                            if(port<1||port>65535)return;
                            for(InetAddress addr:info.getHostAddresses())try{
                                if(endpoints.size()<MAX_SERVICES)endpoints.putIfAbsent(SetupAutomation.originFor(addr,port),"Discovered · "+info.getServiceName());
                            }catch(Exception ignored){}
                        }
                        public void onServiceLost(){}
                        public void onServiceInfoCallbackUnregistered(){}
                    };
                    synchronized(registrations){
                        if(!open.get())return;
                        try{registrations.add(cb);nsd.registerServiceInfoCallback(service,dispatch,cb);}
                        catch(RuntimeException ignored){registrations.remove(cb);}
                    }
                }
            };
            try{discovery.add(listener);nsd.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,wifi.network,dispatch,listener);}
            catch(RuntimeException ignored){discovery.remove(listener);}
        }
        try{Thread.sleep(3500);}
        finally{
            open.set(false);
            for(NsdManager.DiscoveryListener l:discovery)try{nsd.stopServiceDiscovery(l);}catch(RuntimeException ignored){}
            synchronized(registrations){for(NsdManager.ServiceInfoCallback cb:registrations)try{nsd.unregisterServiceInfoCallback(cb);}catch(RuntimeException ignored){}}
            callbacks.shutdown();
        }
    }
    static List<Candidate> scanSubnet(Wifi wifi)throws Exception{
        Map<String,String> endpoints=new LinkedHashMap<>();
        for(LinkAddress link:wifi.links.getLinkAddresses()){
            if(!(link.getAddress() instanceof Inet4Address))continue;
            for(InetAddress addr:SetupAutomation.subnetHosts((Inet4Address)link.getAddress(),link.getPrefixLength())){
                if(endpoints.size()>=253)break;
                endpoints.put(SetupAutomation.originFor(addr,443),"Local HTTPS host");
            }
            if(!endpoints.isEmpty())break;
        }
        return inspectAll(wifi,endpoints,true);
    }
    private static List<Candidate> inspectAll(Wifi wifi,Map<String,String> endpoints,boolean scan)throws Exception{
        ExecutorService pool=Executors.newFixedThreadPool(scan?16:6);
        List<Callable<Candidate>> work=new ArrayList<>();
        for(Map.Entry<String,String> e:endpoints.entrySet()){
            final String origin=e.getKey(),description=e.getValue();
            work.add(()->{try{return inspect(wifi,origin,description,scan?330:1500,scan?1400:3500);}
                catch(Exception ignored){return null;}});
        }
        List<Candidate> result=new ArrayList<>();
        try{
            for(Future<Candidate> f:pool.invokeAll(work,scan?20:14,TimeUnit.SECONDS)){
                if(f.isCancelled())continue;
                try{Candidate c=f.get();if(c!=null)result.add(c);}catch(ExecutionException ignored){}
            }
        }finally{pool.shutdownNow();}
        result.sort(Comparator.comparingInt((Candidate c)->c.description.equals("Previously entered controller")?0:c.likelyUniFi()?1:c.description.equals("Wi-Fi gateway")?2:3).thenComparing(c->c.origin));
        return result.size()>32?new ArrayList<>(result.subList(0,32)):result;
    }
    static Candidate inspect(Wifi wifi,String input,String description)throws Exception{
        return inspect(wifi,input,description,2500,4500);
    }
    private static Candidate inspect(Wifi wifi,String input,String description,int connectMs,int tlsMs)throws Exception{
        String origin=SetupAutomation.normalizeOrigin(input);URI uri=new URI(origin);
        String host=SetupAutomation.bareHost(uri.getHost());int port=uri.getPort()>0?uri.getPort():443;
        // The network-bound resolver/socket prevents automatic probes going out over mobile data.
        for(InetAddress address:wifi.network.getAllByName(host)){
            if(!SetupAutomation.isLanAddress(address))continue;
            try{
                X509Certificate cert=fetchCertificate(wifi.network,address,host,port,connectMs,tlsMs);
                cert.checkValidity();
                byte[] digest=MessageDigest.getInstance("SHA-256").digest(cert.getEncoded());
                StringBuilder hex=new StringBuilder();for(byte b:digest)hex.append(String.format(Locale.ROOT,"%02x",b&255));
                return new Candidate(origin,description,hex.toString(),cert.getSubjectX500Principal().getName());
            }catch(Exception ignored){}
        }
        throw new IllegalStateException("Could not retrieve a valid certificate from this local HTTPS address.");
    }
    /** Deliberately abort the unauthenticated handshake after capturing the leaf; never send application data. */
    private static X509Certificate fetchCertificate(Network wifi,InetAddress address,String host,int port,int connectMs,int tlsMs)throws Exception{
        CaptureOnlyTrustManager capture=new CaptureOnlyTrustManager();
        SSLContext ssl=SSLContext.getInstance("TLS");ssl.init(null,new TrustManager[]{capture},null);
        try(Socket tcp=wifi.getSocketFactory().createSocket()){
            tcp.connect(new InetSocketAddress(address,port),connectMs);tcp.setSoTimeout(tlsMs);
            try(SSLSocket socket=(SSLSocket)ssl.getSocketFactory().createSocket(tcp,host,port,true)){
                socket.setSoTimeout(tlsMs);
                try{socket.startHandshake();}catch(SSLException expected){}
            }
        }
        X509Certificate cert=capture.leaf.get();
        if(cert==null)throw new CertificateException("No certificate returned.");
        return cert;
    }
    static final class CaptureOnlyTrustManager implements X509TrustManager{
        final AtomicReference<X509Certificate> leaf=new AtomicReference<>();
        public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
        public void checkClientTrusted(X509Certificate[] chain,String auth)throws CertificateException{throw new CertificateException("Discovery never authenticates.");}
        public void checkServerTrusted(X509Certificate[] chain,String auth)throws CertificateException{
            if(chain!=null&&chain.length>0)leaf.set(chain[0]);
            throw new CertificateException("Discovery certificate has not been verified.");
        }
    }
}
