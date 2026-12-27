package se.vattun.doorglance;

import android.content.*;
public final class DismissReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){String id=i.getStringExtra("event");if(id!=null)RingService.dismiss(id);}
}
