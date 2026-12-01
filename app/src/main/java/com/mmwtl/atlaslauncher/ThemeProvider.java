package com.mmwtl.atlaslauncher;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

/**
 * Exposes the active AtlasLauncher colour theme, day/night mode and widget opacity to Atlas widgets.
 */
public final class ThemeProvider extends ContentProvider {
    static final String AUTHORITY = "com.geely.atlaslauncher.theme";
    static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY + "/current");
    static final String ACTION_THEME_CHANGED = "com.geely.atlaslauncher.action.THEME_CHANGED";

    static final int PROTOCOL_VERSION = 2;
    static final String COL_VERSION = "version";
    static final String COL_THEME_ID = "theme_id";
    static final String COL_THEME_ID_DAY = "theme_id_day";
    static final String COL_THEME_ID_NIGHT = "theme_id_night";
    static final String COL_THEME_MODE = "theme_mode";
    static final String COL_WIDGET_OPACITY = "widget_opacity";
    static final String COL_WIDGET_OPACITY_DAY = "widget_opacity_day";
    static final String COL_WIDGET_OPACITY_NIGHT = "widget_opacity_night";

    private static final String[] COLUMNS = {
            COL_VERSION,
            COL_THEME_ID,
            COL_THEME_ID_DAY,
            COL_THEME_ID_NIGHT,
            COL_THEME_MODE,
            COL_WIDGET_OPACITY,
            COL_WIDGET_OPACITY_DAY,
            COL_WIDGET_OPACITY_NIGHT
    };

    private static final String[] TARGET_WIDGET_PACKAGES = {
            "com.mmwtl.atlasclimatewidget",
            "com.mmwtl.atlasmediawidget",
            "com.mmwtl.atlasappwidget"
    };

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
            String[] selectionArgs, String sortOrder) {
        Context context = getContext();
        if (context == null) {
            return null;
        }
        boolean nightNow = ThemeMode.isNight(context);
        MatrixCursor cursor = new MatrixCursor(COLUMNS, 1);
        cursor.addRow(new Object[]{
                PROTOCOL_VERSION,
                AtlasTheme.get(context, nightNow).id,
                AtlasTheme.get(context, false).id,
                AtlasTheme.get(context, true).id,
                ThemeMode.get(context),
                AtlasTheme.widgetOpacity(context, nightNow),
                AtlasTheme.widgetOpacity(context, false),
                AtlasTheme.widgetOpacity(context, true)
        });
        cursor.setNotificationUri(context.getContentResolver(), CONTENT_URI);
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return "vnd.android.cursor.item/vnd.com.geely.atlaslauncher.theme";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Read-only provider");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only provider");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only provider");
    }

    static void notifyChanged(Context context) {
        Context app = context.getApplicationContext();
        app.getContentResolver().notifyChange(CONTENT_URI, null);
        boolean nightNow = ThemeMode.isNight(app);
        String themeId = AtlasTheme.get(app, nightNow).id;
        String themeIdDay = AtlasTheme.get(app, false).id;
        String themeIdNight = AtlasTheme.get(app, true).id;
        int themeMode = ThemeMode.get(app);
        int widgetOpacity = AtlasTheme.widgetOpacity(app, nightNow);
        int widgetOpacityDay = AtlasTheme.widgetOpacity(app, false);
        int widgetOpacityNight = AtlasTheme.widgetOpacity(app, true);
        for (String pkg : TARGET_WIDGET_PACKAGES) {
            Intent intent = new Intent(ACTION_THEME_CHANGED)
                    .setPackage(pkg)
                    .putExtra(COL_VERSION, PROTOCOL_VERSION)
                    .putExtra(COL_THEME_ID, themeId)
                    .putExtra(COL_THEME_ID_DAY, themeIdDay)
                    .putExtra(COL_THEME_ID_NIGHT, themeIdNight)
                    .putExtra(COL_THEME_MODE, themeMode)
                    .putExtra(COL_WIDGET_OPACITY, widgetOpacity)
                    .putExtra(COL_WIDGET_OPACITY_DAY, widgetOpacityDay)
                    .putExtra(COL_WIDGET_OPACITY_NIGHT, widgetOpacityNight);
            app.sendBroadcast(intent);
        }
    }
}
