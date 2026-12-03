package com.mmwtl.atlaslauncher;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Opens the main screen of the connected OneOS CarPlay session. */
public final class CarPlayLaunchActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sendBroadcast(new Intent("com.autolink.requestUI")
                .setPackage("com.autolink.carplay")
                .putExtra("ui", 0));
        finish();
    }
}
