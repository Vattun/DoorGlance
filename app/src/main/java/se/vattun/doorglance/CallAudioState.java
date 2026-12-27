package se.vattun.doorglance;

/** Independent, opt-in audio controls for a single call. */
final class CallAudioState {
    private boolean accepted,speaker,micRequested,micLive;
    boolean accepted(){return accepted;}
    boolean speaker(){return speaker;}
    boolean micRequested(){return micRequested;}
    boolean micLive(){return micLive;}
    boolean needsRoute(){return speaker||micRequested;}
    void accept(){accepted=true;}
    void toggleSpeaker(){accept();speaker=!speaker;}
    boolean requestMic(boolean testCall,boolean permitted){
        if(testCall||!permitted)return false;
        accept();micRequested=true;micLive=false;return true;
    }
    void micStarted(){if(micRequested)micLive=true;}
    void muteSpeaker(){speaker=false;}
    void muteMic(){micRequested=false;micLive=false;}
    void close(){muteMic();speaker=false;}
}
