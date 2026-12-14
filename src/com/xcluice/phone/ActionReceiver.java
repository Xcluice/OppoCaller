package com.xcluice.phone;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.telecom.Call;

public class ActionReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        Call c = CallService.current();
        if (c == null) return;
        if (c.getState() == Call.STATE_RINGING) {
            c.reject(false, null);
        } else {
            c.disconnect();
        }
    }
}
