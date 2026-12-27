package se.vattun.doorglance;

import java.net.*;
import java.util.*;
import org.json.JSONObject;

/** Pure parsing and selection rules used by the local setup wizard. */
final class SetupAutomation {
    static String normalizeOrigin(String value) throws Exception {
        String s=value.trim();
        if(s.isEmpty())throw new IllegalArgumentException("Enter your local Protect console address.");
        if(!s.contains("://")){
            if(s.indexOf(':')!=s.lastIndexOf(':')&&!s.startsWith("["))s="["+s+"]";
            s="https://"+s;
        }
        URI u=new URI(s);
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getRawUserInfo()!=null||
            u.getRawQuery()!=null||u.getRawFragment()!=null||u.getPort()==0||u.getPort()>65535||
            !(u.getRawPath().isEmpty()||"/".equals(u.getRawPath())))
            throw new IllegalArgumentException("Enter a local HTTPS host and optional port, without a path.");
        return "https://"+u.getHost().toLowerCase(Locale.ROOT)+(u.getPort()>0&&u.getPort()!=443?":"+u.getPort():"");
    }
    static String bareHost(String host){
        return host.startsWith("[")&&host.endsWith("]")?host.substring(1,host.length()-1):host;
    }
    static boolean isLanAddress(InetAddress addr){
        if(addr.isAnyLocalAddress()||addr.isLoopbackAddress()||addr.isMulticastAddress())return false;
        if(addr instanceof Inet4Address)return addr.isSiteLocalAddress()||addr.isLinkLocalAddress();
        byte[] b=addr.getAddress();
        return b.length==16&&(b[0]&0xfe)==0xfc; // IPv6 unique-local; scoped link-local addresses omitted.
    }
    static String originFor(InetAddress addr,int port) throws Exception{
        if(!isLanAddress(addr))throw new IllegalArgumentException("Not a private local address.");
        String h=addr.getHostAddress();if(addr instanceof Inet6Address)h="["+bareHost(h)+"]";
        return normalizeOrigin(h+(port>0&&port!=443?":"+port:""));
    }
    static String pin(String raw){return raw.replace(":","").replace(" ","").trim().toLowerCase(Locale.ROOT);}
    static boolean sameOrigin(Config old,String origin){
        if(old==null||old.remote)return false;
        try{return normalizeOrigin(old.origin).equals(normalizeOrigin(origin));}catch(Exception e){return false;}
    }
    static boolean previouslyVerified(Config old,String origin,String fingerprint){
        String p=pin(fingerprint);
        return sameOrigin(old,origin)&&p.matches("[0-9a-f]{64}")&&p.equals(pin(old.certPin));
    }
    static String displayPin(String p){
        String normalized=pin(p);
        if(!normalized.matches("[0-9a-f]{64}"))return "";
        StringBuilder s=new StringBuilder();for(int i=0;i<64;i+=2){if(i>0)s.append(':');s.append(normalized.substring(i,i+2).toUpperCase(Locale.ROOT));}
        return s.toString();
    }
    static final class StreamOption{
        final String quality,url;
        StreamOption(String quality,String url){this.quality=quality;this.url=url;}
    }
    /** Preserve the Protect stream token, but use the verified console as the TLS destination. */
    static List<StreamOption> streams(String origin,JSONObject data) throws Exception{
        String console=new URI(normalizeOrigin(origin)).getHost();
        List<StreamOption> out=new ArrayList<>();
        for(String quality:new String[]{"medium","low","high"}){
            String s=data.optString(quality,"");if(s.isEmpty()||"null".equals(s))continue;
            try{
                URI u=new URI(s);
                if(!"rtsps".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getPort()!=7441||
                    u.getRawPath()==null||u.getRawPath().isEmpty()||"/".equals(u.getRawPath())||
                    u.getRawUserInfo()!=null||u.getRawFragment()!=null)continue;
                if(u.getRawQuery()!=null&&!"enableSrtp".equals(u.getRawQuery()))continue;
                out.add(new StreamOption(quality,"rtsps://"+console+":7441"+u.getRawPath()));
            }catch(URISyntaxException ignored){}
        }
        return out;
    }
    static String validHost(String raw){
        String host=raw==null?"":raw.trim();
        if(host.isEmpty()||"null".equalsIgnoreCase(host)||host.contains("%"))return "";
        try{
            if(host.indexOf(':')!=host.lastIndexOf(':')&&!host.startsWith("["))host="["+host+"]";
            URI u=new URI("https://"+host);
            if(u.getHost()==null||u.getPort()!=-1||u.getRawUserInfo()!=null||u.getRawQuery()!=null||
                u.getRawFragment()!=null||!u.getRawPath().isEmpty())return "";
            return u.getHost();
        }catch(Exception e){return "";}
    }
    static String cameraHost(JSONObject camera){
        for(String field:new String[]{"host","ipAddress","ip"}){
            Object v=camera.opt(field);
            if(v instanceof String){String h=validHost((String)v);if(!h.isEmpty())return h;}
        }
        return "";
    }
    static String talkbackHost(JSONObject response){
        try{
            URI u=new URI(response.getString("url"));
            if(!"rtp".equalsIgnoreCase(u.getScheme())&&!"udp".equalsIgnoreCase(u.getScheme()))return "";
            if(u.getHost()==null||u.getRawUserInfo()!=null||u.getPort()==0||u.getPort()>65535||u.getRawFragment()!=null)return "";
            return validHost(u.getHost());
        }catch(Exception e){return "";}
    }
    /** A local /24 at most, or the actual smaller directly-connected subnet. */
    static List<InetAddress> subnetHosts(Inet4Address address,int prefix)throws Exception{
        List<InetAddress> out=new ArrayList<>();
        if(!address.isSiteLocalAddress()||prefix<0||prefix>30)return out;
        int bits=Math.max(prefix,24);
        byte[] b=address.getAddress();int value=((b[0]&255)<<24)|((b[1]&255)<<16)|((b[2]&255)<<8)|(b[3]&255);
        int mask=-1<<(32-bits),network=value&mask,count=1<<(32-bits);
        for(int i=1;i<count-1;i++){
            int ip=network+i;if(ip==value)continue;
            out.add(InetAddress.getByAddress(new byte[]{(byte)(ip>>>24),(byte)(ip>>>16),(byte)(ip>>>8),(byte)ip}));
        }
        return out;
    }
    static Config preserveExisting(Config current,Config previous){
        if(!previouslyVerified(previous,current.origin,current.certPin))return current;
        List<Doorbell> doors=new ArrayList<>(current.doorbells);
        for(Doorbell d:previous.doorbells){
            if(!current.hasDoorbell(d.id)){
                if(doors.size()>=Config.MAX_DOORBELLS)throw new IllegalArgumentException("The controller already has the maximum number of paired doorbells. Remove one before pairing another.");
                doors.add(d);
            }
        }
        return current.withDoorbells(doors,previous.deviceName);
    }
}
