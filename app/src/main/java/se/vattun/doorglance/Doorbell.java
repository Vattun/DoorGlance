package se.vattun.doorglance;

import org.json.JSONObject;

/** A doorbell and its independently verified video/audio endpoints. */
final class Doorbell {
    final String id, name, stream, talkbackHost;
    Doorbell(String id,String name,String stream,String talkbackHost){
        this.id=id.trim();this.name=name.trim().isEmpty()?"Doorbell":name.trim();
        this.stream=stream.trim();this.talkbackHost=talkbackHost.trim();
    }
    JSONObject json()throws Exception {
        return new JSONObject().put("id",id).put("name",name).put("stream",stream).put("talkbackHost",talkbackHost);
    }
    static Doorbell parse(JSONObject j)throws Exception {
        return new Doorbell(j.getString("id"),j.getString("name"),j.getString("stream"),j.getString("talkbackHost"));
    }
}
