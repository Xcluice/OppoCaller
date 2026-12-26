package com.xcluice.phone;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.telecom.Call;

public class ActionReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if ("decline".equals(intent.getAction())) {
            Call ringing = CallService.ringingCall();
            if (ringing != null) ringing.reject(false, null);
        } else if ("hangup".equals(intent.getAction())) {
            Call c = CallService.ongoingPrimary();
            if (c != null) c.disconnect();
        }
    }
}
