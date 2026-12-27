package se.vattun.doorglance;

/** Bounded, per-call decoder recovery. Connection retries do not reset this sequence. */
final class VideoRecovery {
    enum Mode { DEFAULT, SYNCHRONOUS, ALTERNATE }
    private Mode mode=Mode.DEFAULT;
    private String failedDecoder="";
    private int networkFailures;
    private boolean videoOnly;
    Mode mode(){return mode;}
    String failedDecoder(){return failedDecoder;}
    boolean onDecoderFailure(String name){
        if(name!=null&&!name.isEmpty())failedDecoder=name;
        switch(mode){
            case DEFAULT:mode=Mode.SYNCHRONOUS;return true;
            case SYNCHRONOUS:mode=Mode.ALTERNATE;return true;
            default:return false;
        }
    }
    boolean videoOnly(){return videoOnly;}
    boolean onAudioFailure(){if(videoOnly)return false;videoOnly=true;return true;}
    boolean onConnectionFailure(){return ++networkFailures<=3;}
    void onFirstFrame(){networkFailures=0;}
}
