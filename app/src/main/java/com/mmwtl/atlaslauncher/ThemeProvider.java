package com.mmwtl.atlaslauncher;

import com.mmwtl.bars.BarOptions;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Exposes the active AtlasLauncher colour theme, resolved palette tokens, day/night mode and
 * widget opacity to Atlas and third-party widgets.
 */
public final class ThemeProvider extends ContentProvider {
    static final String AUTHORITY = "com.geely.atlaslauncher.theme";
    static final String CONTENT_URI_STRING = "content://" + AUTHORITY + "/current";
    static final String ACTION_THEME_CHANGED = "com.geely.atlaslauncher.action.THEME_CHANGED";
    static final String METHOD_GET_THEME = "getTheme";

    static final int PROTOCOL_VERSION = 3;
    static final int DEFAULT_CARD_RADIUS_DP = 24;

    // Protocol v2 columns / extras (preserved for backward compatibility).
    static final String COL_VERSION = "version";
    static final String COL_THEME_ID = "theme_id";
    static final String COL_THEME_ID_DAY = "theme_id_day";
    static final String COL_THEME_ID_NIGHT = "theme_id_night";
    static final String COL_THEME_MODE = "theme_mode";
    static final String COL_WIDGET_OPACITY = "widget_opacity";
    static final String COL_WIDGET_OPACITY_DAY = "widget_opacity_day";
    static final String COL_WIDGET_OPACITY_NIGHT = "widget_opacity_night";

    // Protocol v3 resolved palette tokens (ready for preset themes and future custom colours).
    static final String COL_IS_NIGHT = "is_night";
    static final String COL_EFFECTIVE_OPACITY = "effective_opacity";
    static final String COL_CARD_RADIUS_DP = "card_radius_dp";
    static final String COL_COLOR_SURFACE = "color_surface";
    static final String COL_COLOR_SURFACE_RAISED = "color_surface_raised";
    static final String COL_COLOR_TILE_OFF = "color_tile_off";
    static final String COL_COLOR_STROKE = "color_stroke";
    static final String COL_COLOR_TEXT_PRIMARY = "color_text_primary";
    static final String COL_COLOR_TEXT_SECONDARY = "color_text_secondary";
    static final String COL_COLOR_ACCENT = "color_accent";
    static final String COL_COLOR_MEDIA_ACCENT = "color_media_accent";
    static final String COL_COLOR_SOFT_TILE = "color_soft_tile";
    static final String COL_COLOR_SOFT_CONTENT = "color_soft_content";
    static final String COL_COLOR_ON_ACCENT = "color_on_accent";
    static final String COL_COLOR_RIPPLE = "color_ripple";

    /** Prefix used when writing theme tokens into AppWidgetManager options bundles. */
    static final String OPTION_PREFIX = "atlas_theme_";

    private static final String[] COLUMNS = {
            COL_VERSION,
            COL_THEME_ID,
            COL_THEME_ID_DAY,
            COL_THEME_ID_NIGHT,
            COL_THEME_MODE,
            COL_WIDGET_OPACITY,
            COL_WIDGET_OPACITY_DAY,
            COL_WIDGET_OPACITY_NIGHT,
            COL_IS_NIGHT,
            COL_EFFECTIVE_OPACITY,
            COL_CARD_RADIUS_DP,
            COL_COLOR_SURFACE,
            COL_COLOR_SURFACE_RAISED,
            COL_COLOR_TILE_OFF,
            COL_COLOR_STROKE,
            COL_COLOR_TEXT_PRIMARY,
            COL_COLOR_TEXT_SECONDARY,
            COL_COLOR_ACCENT,
            COL_COLOR_MEDIA_ACCENT,
            COL_COLOR_SOFT_TILE,
            COL_COLOR_SOFT_CONTENT,
            COL_COLOR_ON_ACCENT,
            COL_COLOR_RIPPLE
    };

    private static final String[] TARGET_WIDGET_PACKAGES = {
            "com.mmwtl.atlasclimatewidget",
            "com.mmwtl.atlasmediawidget",
            "com.mmwtl.atlasappwidget"
    };

    /** Immutable theme snapshot shared across Cursor, Bundle, Broadcast and AppWidgetOptions. */
    static final class Snapshot {
        final int version;
        final String themeId;
        final String themeIdDay;
        final String themeIdNight;
        final int themeMode;
        final int widgetOpacity;
        final int widgetOpacityDay;
        final int widgetOpacityNight;
        final boolean isNight;
        final int effectiveOpacity;
        final int cardRadiusDp;
        final int colorSurface;
        final int colorSurfaceRaised;
        final int colorTileOff;
        final int colorStroke;
        final int colorTextPrimary;
        final int colorTextSecondary;
        final int colorAccent;
        final int colorMediaAccent;
        final int colorSoftTile;
        final int colorSoftContent;
        final int colorOnAccent;
        final int colorRipple;

        Snapshot(String themeId, String themeIdDay, String themeIdNight, int themeMode,
                int widgetOpacity, int widgetOpacityDay, int widgetOpacityNight,
                boolean isNight, int effectiveOpacity, int cardRadiusDp, AtlasTheme.Palette palette) {
            this.version = PROTOCOL_VERSION;
            this.themeId = themeId;
            this.themeIdDay = themeIdDay;
            this.themeIdNight = themeIdNight;
            this.themeMode = themeMode;
            this.widgetOpacity = widgetOpacity;
            this.widgetOpacityDay = widgetOpacityDay;
            this.widgetOpacityNight = widgetOpacityNight;
            this.isNight = isNight;
            this.effectiveOpacity = effectiveOpacity;
            this.cardRadiusDp = cardRadiusDp;
            this.colorSurface = palette.surface;
            this.colorSurfaceRaised = palette.raised;
            this.colorTileOff = palette.tileOff;
            this.colorStroke = palette.strokeAlpha > 0
                    ? AtlasTheme.withAlpha(palette.stroke, palette.strokeAlpha) : 0;
            this.colorTextPrimary = palette.text;
            this.colorTextSecondary = palette.textMuted;
            this.colorAccent = palette.accent;
            this.colorMediaAccent = palette.mediaAccent;
            this.colorSoftTile = palette.softTile;
            this.colorSoftContent = palette.softContent;
            this.colorOnAccent = palette.onAccent;
            this.colorRipple = palette.ripple;
        }

        Object[] cursorRow() {
            return new Object[]{
                    version,
                    themeId,
                    themeIdDay,
                    themeIdNight,
                    themeMode,
                    widgetOpacity,
                    widgetOpacityDay,
                    widgetOpacityNight,
                    isNight ? 1 : 0,
                    effectiveOpacity,
                    cardRadiusDp,
                    colorSurface,
                    colorSurfaceRaised,
                    colorTileOff,
                    colorStroke,
                    colorTextPrimary,
                    colorTextSecondary,
                    colorAccent,
                    colorMediaAccent,
                    colorSoftTile,
                    colorSoftContent,
                    colorOnAccent,
                    colorRipple
            };
        }

        Bundle toBundle(String prefix) {
            Bundle out = new Bundle(24);
            String p = prefix == null ? "" : prefix;
            out.putInt(p + COL_VERSION, version);
            out.putString(p + COL_THEME_ID, themeId);
            out.putString(p + COL_THEME_ID_DAY, themeIdDay);
            out.putString(p + COL_THEME_ID_NIGHT, themeIdNight);
            out.putInt(p + COL_THEME_MODE, themeMode);
            out.putInt(p + COL_WIDGET_OPACITY, widgetOpacity);
            out.putInt(p + COL_WIDGET_OPACITY_DAY, widgetOpacityDay);
            out.putInt(p + COL_WIDGET_OPACITY_NIGHT, widgetOpacityNight);
            out.putBoolean(p + COL_IS_NIGHT, isNight);
            out.putInt(p + COL_EFFECTIVE_OPACITY, effectiveOpacity);
            out.putInt(p + COL_CARD_RADIUS_DP, cardRadiusDp);
            out.putInt(p + COL_COLOR_SURFACE, colorSurface);
            out.putInt(p + COL_COLOR_SURFACE_RAISED, colorSurfaceRaised);
            out.putInt(p + COL_COLOR_TILE_OFF, colorTileOff);
            out.putInt(p + COL_COLOR_STROKE, colorStroke);
            out.putInt(p + COL_COLOR_TEXT_PRIMARY, colorTextPrimary);
            out.putInt(p + COL_COLOR_TEXT_SECONDARY, colorTextSecondary);
            out.putInt(p + COL_COLOR_ACCENT, colorAccent);
            out.putInt(p + COL_COLOR_MEDIA_ACCENT, colorMediaAccent);
            out.putInt(p + COL_COLOR_SOFT_TILE, colorSoftTile);
            out.putInt(p + COL_COLOR_SOFT_CONTENT, colorSoftContent);
            out.putInt(p + COL_COLOR_ON_ACCENT, colorOnAccent);
            out.putInt(p + COL_COLOR_RIPPLE, colorRipple);
            return out;
        }
    }

    static Snapshot buildSnapshot(AtlasTheme dayTheme, AtlasTheme nightTheme, int themeMode,
            int opacityDay, int opacityNight, boolean targetNight) {
        return buildSnapshot(dayTheme.toSpec(), nightTheme.toSpec(), themeMode,
                opacityDay, opacityNight, targetNight);
    }

    static Snapshot buildSnapshot(AtlasTheme.Spec dayTheme, AtlasTheme.Spec nightTheme, int themeMode,
            int opacityDay, int opacityNight, boolean targetNight) {
        AtlasTheme.Spec target = targetNight ? nightTheme : dayTheme;
        AtlasTheme.Palette palette = target.palette(targetNight);
        int configured = targetNight ? opacityNight : opacityDay;
        int effective = configured >= 0 ? Math.min(100, configured) : palette.defaultOpacity;
        return new Snapshot(
                target.id,
                dayTheme.id,
                nightTheme.id,
                themeMode,
                configured,
                opacityDay,
                opacityNight,
                targetNight,
                effective,
                DEFAULT_CARD_RADIUS_DP,
                palette
        );
    }

    static Snapshot snapshot(Context context, Boolean forceNight) {
        boolean targetNight = forceNight != null ? forceNight : ThemeMode.isNight(context);
        return buildSnapshot(
                AtlasTheme.resolve(context, false),
                AtlasTheme.resolve(context, true),
                ThemeMode.get(context),
                AtlasTheme.widgetOpacity(context, false),
                AtlasTheme.widgetOpacity(context, true),
                targetNight
        );
    }

    static Boolean parseModeTarget(String segment) {
        if ("day".equals(segment)) {
            return Boolean.FALSE;
        }
        if ("night".equals(segment)) {
            return Boolean.TRUE;
        }
        return null;
    }

    /** Theme tokens formatted for AppWidgetHostView.updateAppWidgetOptions. */
    static Bundle widgetOptions(Context context) {
        return snapshot(context, null).toBundle(OPTION_PREFIX);
    }

    /** Returns true when {@code existing} already contains identical theme tokens to {@code updated}. */
    static boolean hasSameOptions(Bundle existing, Bundle updated) {
        if (existing == null || updated == null) {
            return false;
        }
        for (String key : updated.keySet()) {
            if (!existing.containsKey(key)) {
                return false;
            }
            Object current = existing.get(key);
            Object next = updated.get(key);
            if (current == null ? next != null : !current.equals(next)) {
                return false;
            }
        }
        return true;
    }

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
        if (uri != null && SystemUiBarsConfig.BARS_PATH.equals(uri.getLastPathSegment())) {
            MatrixCursor barsCursor = SystemUiBarsConfig.toCursor(context);
            barsCursor.setNotificationUri(context.getContentResolver(), Uri.parse(SystemUiBarsConfig.BARS_URI_STRING));
            return barsCursor;
        }
        Boolean forceNight = uri != null ? parseModeTarget(uri.getLastPathSegment()) : null;
        Snapshot snap = snapshot(context, forceNight);
        MatrixCursor cursor = new MatrixCursor(COLUMNS, 1);
        cursor.addRow(snap.cursorRow());
        cursor.setNotificationUri(context.getContentResolver(), Uri.parse(CONTENT_URI_STRING));
        return cursor;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Context context = getContext();
        if (context == null) {
            return null;
        }
        if (SystemUiBarsConfig.METHOD_GET_BARS_CONFIG.equals(method)) {
            return SystemUiBarsConfig.toBundle(context);
        }
        if (!METHOD_GET_THEME.equals(method)) {
            return super.call(method, arg, extras);
        }
        return snapshot(context, parseModeTarget(arg)).toBundle("");
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new SecurityException("Read-only provider");
        Context context = getContext();
        if (context == null || uri == null) throw new FileNotFoundException("Missing icon");
        List<String> segments = uri.getPathSegments();
        if (segments == null || segments.size() != 2 || !BarOptions.CUSTOM_ICON_PATH.equals(segments.get(0))) {
            throw new FileNotFoundException("Unknown path: " + uri);
        }
        File file = BarCustomIcons.file(context, segments.get(1));
        if (file == null) throw new FileNotFoundException("Icon not found: " + uri);
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        if (uri != null) {
            List<String> segments = uri.getPathSegments();
            if (segments != null && segments.size() == 2 && BarOptions.CUSTOM_ICON_PATH.equals(segments.get(0))) {
                return "image/png";
            }
        }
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
        app.getContentResolver().notifyChange(Uri.parse(CONTENT_URI_STRING), null);
        SharedPreferences bars = app.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        if (SystemUiBarsConfig.getInt(bars, SystemUiBarsConfig.TOP_THEME) == SystemUiBarsConfig.THEME_ATLAS
                || SystemUiBarsConfig.getInt(bars, SystemUiBarsConfig.BOTTOM_THEME) == SystemUiBarsConfig.THEME_ATLAS) {
            SystemUiBarsConfig.notifyChanged(app);
        }
        Snapshot snap = snapshot(app, null);
        Bundle extras = snap.toBundle("");
        Set<String> packages = new LinkedHashSet<>();
        for (String pkg : TARGET_WIDGET_PACKAGES) {
            packages.add(pkg);
        }
        PackageManager pm = app.getPackageManager();
        List<ResolveInfo> receivers = pm.queryBroadcastReceivers(new Intent(ACTION_THEME_CHANGED), 0);
        if (receivers != null) {
            String self = app.getPackageName();
            for (ResolveInfo info : receivers) {
                if (info.activityInfo != null && info.activityInfo.packageName != null
                        && !self.equals(info.activityInfo.packageName)) {
                    packages.add(info.activityInfo.packageName);
                }
            }
        }
        for (String pkg : packages) {
            Intent intent = new Intent(ACTION_THEME_CHANGED)
                    .setPackage(pkg)
                    .putExtras(extras);
            app.sendBroadcast(intent);
        }
    }
}
