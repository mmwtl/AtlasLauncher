package com.mmwtl.atlaslauncher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class BarsUpdateReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) return;
        PendingResult result = goAsync();
        SystemUiBarsController.get(context).refreshAfterUpdate(result::finish);
    }
}
