package se.vattun.doorglance;

/** The next guided setup step; the OS or user must approve each permission. */
final class SetupSteps {
    enum Step { RUNTIME_PERMISSIONS, FULL_SCREEN, RING_CHANNEL, READY }
    static Step next(boolean notifications,boolean mic,boolean skipMic,boolean fullScreen,boolean channelHigh) {
        return next(notifications,mic,skipMic,fullScreen,channelHigh,true);
    }
    static Step next(boolean notifications,boolean mic,boolean skipMic,boolean fullScreen,boolean channelHigh,boolean automatic) {
        if(!notifications||(!mic&&!skipMic))return Step.RUNTIME_PERMISSIONS;
        if(CallPresentation.fullScreenRequired(automatic)&&!fullScreen)return Step.FULL_SCREEN;
        if(!channelHigh)return Step.RING_CHANNEL;
        return Step.READY;
    }
}
