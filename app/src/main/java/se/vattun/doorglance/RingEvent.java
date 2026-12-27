package se.vattun.doorglance;

import org.json.JSONObject;

final class RingEvent {
    static final class Match {
        final String id,cameraId;
        Match(String id,String cameraId){this.id=id;this.cameraId=cameraId;}
    }
    static String id(String payload,String cameraId,long now) {
        Match m=match(payload,now);return m!=null&&cameraId.equals(m.cameraId)?m.id:null;
    }
    static Match match(String payload,long now) {
        try {
            JSONObject event=new JSONObject(payload); if(!"add".equals(event.optString("type")))return null;
            JSONObject item=event.optJSONObject("item");if(item==null || !"ring".equalsIgnoreCase(item.optString("type")))return null;
            String id=item.optString("id",""); long start=item.optLong("start",0L);
            // Ignore replayed events, but tolerate missing timestamps and clock skew.
            if(start>0 && (now-start>120_000L || start-now>120_000L)) return null;
            String cameraId=item.optString("device","");
            return id.isEmpty()||cameraId.isEmpty()?null:new Match(id,cameraId);
        }catch(Exception e){return null;}
    }
}
