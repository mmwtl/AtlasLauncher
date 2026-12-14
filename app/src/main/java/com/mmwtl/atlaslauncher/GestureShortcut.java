package com.mmwtl.atlaslauncher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONException;

import java.net.URISyntaxException;

/** A shortcut created by an app, including the arguments for the screen it opens. */
final class GestureShortcut {
    final String label;
    final Intent intent;

    GestureShortcut(String label, Intent intent) {
        this.label = label;
        this.intent = intent;
    }

    static boolean isShortcut(String value) {
        return value != null && value.startsWith(GestureMap.SHORTCUT_PREFIX);
    }

    static List<ResolveInfo> providers(Context context) {
        PackageManager pm = context.getPackageManager();
        Intent pick = new Intent(Intent.ACTION_CREATE_SHORTCUT);
        List<ResolveInfo> shortcuts = new ArrayList<>(pm.queryIntentActivities(pick, PackageManager.MATCH_DEFAULT_ONLY));
        shortcuts.removeIf(info -> info.activityInfo == null || !info.activityInfo.exported
                || (info.activityInfo.permission != null
                && context.checkSelfPermission(info.activityInfo.permission) != PackageManager.PERMISSION_GRANTED));
        shortcuts.sort(new ResolveInfo.DisplayNameComparator(pm));
        return shortcuts;
    }

    String toAction() {
        // The gesture map stores one action per line; JSON escapes line breaks in the label.
        JSONArray shortcut = new JSONArray()
                .put(label)
                .put(intent.toUri(Intent.URI_INTENT_SCHEME));
        return GestureMap.SHORTCUT_PREFIX + shortcut;
    }

    static GestureShortcut fromAction(String action) {
        try {
            JSONArray shortcut = new JSONArray(action.substring(GestureMap.SHORTCUT_PREFIX.length()));
            String uri = shortcut.getString(1);
            if (!uri.startsWith("intent:")) return null;
            return new GestureShortcut(shortcut.getString(0), Intent.parseUri(uri, Intent.URI_INTENT_SCHEME));
        } catch (JSONException | URISyntaxException error) {
            return null;
        }
    }
}
