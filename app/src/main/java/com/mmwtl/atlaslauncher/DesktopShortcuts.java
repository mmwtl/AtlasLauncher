package com.mmwtl.atlaslauncher;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Direct desktop app shortcuts placed on the HOME grid without third-party AppWidgets.
 * Supports global default icon styling plus per-shortcut overrides (custom icon image,
 * custom label, icon size, shape/corner clipping, themed card background and label style).
 */
final class DesktopShortcuts {
    static final int SHAPE_ORIGINAL = 0;
    static final int SHAPE_ROUNDED = 1;
    static final int SHAPE_CIRCLE = 2;
    static final int SHAPE_SQUARE = 3;

    static final int ICON_SIZE_AUTO = 0;
    static final int MIN_ICON_DP = 40;
    static final int MAX_ICON_DP = 144;
    static final int DEFAULT_ICON_DP = 68;
    static final int MIN_LABEL_SP = 11;
    static final int MAX_LABEL_SP = 22;
    static final int DEFAULT_LABEL_SP = 14;
    private static final int CUSTOM_ICON_MAX_PX = 256;

    // Global default keys.
    static final String ICON_SIZE = "shortcut_icon_size";
    static final String ICON_SHAPE = "shortcut_icon_shape";
    static final String SHOW_LABEL = "shortcut_show_label";
    static final String LABEL_SIZE = "shortcut_label_size";
    static final String LABEL_SHADOW = "shortcut_label_shadow";
    static final String CARD_ENABLED = "shortcut_card_enabled";
    static final String CARD_OPACITY = "shortcut_card_opacity";

    // Per-shortcut keys (suffixed with widgetId via perKey).
    static final String OWN_STYLE = "shortcut_own_style";
    static final String CUSTOM_LABEL = "shortcut_custom_label";
    static final String CUSTOM_ICON = "shortcut_custom_icon";

    private static final String ICON_DIR = "shortcut_icons";

    private DesktopShortcuts() {
    }

    static String perKey(String base, int widgetId) {
        return base + "_" + widgetId;
    }

    static boolean isShortcutPrefKey(String key) {
        return key != null && key.startsWith("shortcut_");
    }

    static Style resolveStyle(SharedPreferences prefs, int widgetId) {
        boolean own = widgetId != 0 && prefs.getBoolean(perKey(OWN_STYLE, widgetId), false);
        int iconSize = prefs.getInt(own ? perKey(ICON_SIZE, widgetId) : ICON_SIZE, DEFAULT_ICON_DP);
        if (iconSize != ICON_SIZE_AUTO) {
            iconSize = Math.max(MIN_ICON_DP, Math.min(MAX_ICON_DP, iconSize));
        }
        int shape = Math.max(SHAPE_ORIGINAL, Math.min(SHAPE_SQUARE,
                prefs.getInt(own ? perKey(ICON_SHAPE, widgetId) : ICON_SHAPE, SHAPE_ROUNDED)));
        boolean showLabel = prefs.getBoolean(own ? perKey(SHOW_LABEL, widgetId) : SHOW_LABEL, true);
        int labelSize = Math.max(MIN_LABEL_SP, Math.min(MAX_LABEL_SP,
                prefs.getInt(own ? perKey(LABEL_SIZE, widgetId) : LABEL_SIZE, DEFAULT_LABEL_SP)));
        boolean labelShadow = prefs.getBoolean(own ? perKey(LABEL_SHADOW, widgetId) : LABEL_SHADOW, true);
        boolean cardEnabled = prefs.getBoolean(own ? perKey(CARD_ENABLED, widgetId) : CARD_ENABLED, false);
        int cardOpacity = Math.max(0, Math.min(100,
                prefs.getInt(own ? perKey(CARD_OPACITY, widgetId) : CARD_OPACITY, 100)));
        return new Style(iconSize, shape, showLabel, labelSize, labelShadow, cardEnabled, cardOpacity);
    }

    /** Copies the current global defaults into a shortcut's own style keys when enabling per-shortcut style. */
    static void copyGlobalToOwn(SharedPreferences prefs, int widgetId) {
        Style global = resolveStyle(prefs, 0);
        prefs.edit()
                .putBoolean(perKey(OWN_STYLE, widgetId), true)
                .putInt(perKey(ICON_SIZE, widgetId), global.iconSizeDp)
                .putInt(perKey(ICON_SHAPE, widgetId), global.shape)
                .putBoolean(perKey(SHOW_LABEL, widgetId), global.showLabel)
                .putInt(perKey(LABEL_SIZE, widgetId), global.labelSizeSp)
                .putBoolean(perKey(LABEL_SHADOW, widgetId), global.labelShadow)
                .putBoolean(perKey(CARD_ENABLED, widgetId), global.cardEnabled)
                .putInt(perKey(CARD_OPACITY, widgetId), global.cardOpacity)
                .apply();
    }

    static void deleteShortcutData(Context context, int widgetId) {
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        String iconName = prefs.getString(perKey(CUSTOM_ICON, widgetId), null);
        if (iconName != null) {
            //noinspection ResultOfMethodCallIgnored
            new File(iconDir(context), iconName).delete();
        }
        prefs.edit()
                .remove(perKey(OWN_STYLE, widgetId))
                .remove(perKey(CUSTOM_LABEL, widgetId))
                .remove(perKey(CUSTOM_ICON, widgetId))
                .remove(perKey(ICON_SIZE, widgetId))
                .remove(perKey(ICON_SHAPE, widgetId))
                .remove(perKey(SHOW_LABEL, widgetId))
                .remove(perKey(LABEL_SIZE, widgetId))
                .remove(perKey(LABEL_SHADOW, widgetId))
                .remove(perKey(CARD_ENABLED, widgetId))
                .remove(perKey(CARD_OPACITY, widgetId))
                .apply();
    }

    /** Imports an image URI into app-private storage as a downscaled PNG for a shortcut. */
    static boolean importCustomIcon(Context context, int widgetId, Uri uri) {
        Bitmap bitmap = decodeScaled(context, uri, CUSTOM_ICON_MAX_PX);
        if (bitmap == null) return false;
        File dir = iconDir(context);
        if (!dir.isDirectory() && !dir.mkdirs()) return false;
        String fileName = "icon_" + Math.abs(widgetId) + "_" + System.currentTimeMillis() + ".png";
        File target = new File(dir, fileName);
        try (FileOutputStream out = new FileOutputStream(target)) {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
                return false;
            }
        } catch (IOException error) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            return false;
        }
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        String previous = prefs.getString(perKey(CUSTOM_ICON, widgetId), null);
        if (previous != null && !previous.equals(fileName)) {
            //noinspection ResultOfMethodCallIgnored
            new File(dir, previous).delete();
        }
        prefs.edit().putString(perKey(CUSTOM_ICON, widgetId), fileName).apply();
        return true;
    }

    static void clearCustomIcon(Context context, int widgetId) {
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        String previous = prefs.getString(perKey(CUSTOM_ICON, widgetId), null);
        if (previous != null) {
            //noinspection ResultOfMethodCallIgnored
            new File(iconDir(context), previous).delete();
        }
        prefs.edit().remove(perKey(CUSTOM_ICON, widgetId)).apply();
    }

    static boolean hasCustomIcon(SharedPreferences prefs, int widgetId) {
        String name = prefs.getString(perKey(CUSTOM_ICON, widgetId), null);
        return name != null && !name.isEmpty();
    }

    static View createView(Context context, HomeActivity.WidgetPlacement placement,
                           List<HomeActivity.AppEntry> loadedApps, Runnable onClick) {
        LinearLayout tile = new LinearLayout(context);
        updateView(context, tile, placement, loadedApps, onClick);
        return tile;
    }

    static void updateView(Context context, View hostView, HomeActivity.WidgetPlacement placement,
                           List<HomeActivity.AppEntry> loadedApps, Runnable onClick) {
        LinearLayout tile = (LinearLayout) hostView;
        tile.removeAllViews();
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        Style style = resolveStyle(prefs, placement.id);

        ResolvedTarget target = resolveTarget(context, placement.component, loadedApps);
        String customLabel = prefs.getString(perKey(CUSTOM_LABEL, placement.id), "").trim();
        String title = !customLabel.isEmpty() ? customLabel : target.label;

        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        int padDp = style.cardEnabled ? 10 : 4;
        int pad = Ui.dp(context, padDp);
        tile.setPadding(pad, pad, pad, pad);

        int radius = Ui.dp(context, 22);
        if (style.cardEnabled) {
            int surface = AtlasTheme.withAlpha(AtlasTheme.palette(context).tileOff, 255 * style.cardOpacity / 100);
            int cardInset = Ui.dp(context, 4);
            RippleDrawable ripple = new RippleDrawable(context.getColorStateList(R.color.neutral_ripple),
                    Ui.rounded(surface, radius), Ui.rounded(Color.WHITE, radius));
            tile.setBackground(new InsetDrawable(ripple, cardInset));
        } else {
            tile.setBackground(new RippleDrawable(context.getColorStateList(R.color.neutral_ripple),
                    null, Ui.rounded(Color.WHITE, radius)));
        }
        tile.setContentDescription(title);
        tile.setFocusable(onClick != null);
        if (onClick != null) {
            tile.setOnClickListener(v -> onClick.run());
        } else {
            tile.setClickable(false);
        }

        int maxLines = placement.height >= HomeActivity.WIDGET_SIZE_UNIT_DP * 2 ? 2 : 1;
        float fontScale = Math.max(1f, context.getResources().getConfiguration().fontScale);
        int labelLineDp = (int) Math.ceil(style.labelSizeSp * fontScale * 1.35f) + 2;
        int labelGapDp = 4;
        int labelReserveDp = style.showLabel ? labelLineDp * maxLines + labelGapDp : 0;
        int maxIconW = Math.max(24, placement.width - padDp * 2);
        int maxIconH = Math.max(24, placement.height - padDp * 2 - labelReserveDp);
        int fitDp = Math.max(24, Math.min(maxIconW, maxIconH));
        int iconDp = style.iconSizeDp == ICON_SIZE_AUTO
                ? Math.min(MAX_ICON_DP, fitDp)
                : Math.min(style.iconSizeDp, fitDp);

        Drawable customDrawable = loadCustomIcon(context, prefs, placement.id);
        ImageView iconView = new ImageView(context);
        iconView.setImageDrawable(customDrawable != null ? customDrawable : target.icon);
        iconView.setScaleType(customDrawable != null || style.shape != SHAPE_ORIGINAL
                ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
        if (!target.available) iconView.setAlpha(0.45f);
        applyIconShape(iconView, style.shape);
        tile.addView(iconView, new LinearLayout.LayoutParams(Ui.dp(context, iconDp), Ui.dp(context, iconDp)));

        if (style.showLabel) {
            TextView label = new TextView(context);
            label.setText(title);
            label.setTextSize(style.labelSizeSp);
            label.setIncludeFontPadding(false);
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(maxLines);
            label.setEllipsize(TextUtils.TruncateAt.END);
            if (style.cardEnabled) {
                label.setTextColor(context.getColor(R.color.neutral_text));
            } else {
                // Directly on wallpaper: bright label with optional shadow for contrast on any wallpaper.
                label.setTextColor(Color.rgb(250, 252, 255));
                if (style.labelShadow) {
                    label.setShadowLayer(4f, 0f, 1.5f, Color.argb(210, 0, 0, 0));
                }
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = Ui.dp(context, labelGapDp);
            tile.addView(label, lp);
        }
    }

    static void applyIconShape(ImageView view, int shape) {
        if (shape == SHAPE_ORIGINAL) {
            view.setClipToOutline(false);
            view.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
            return;
        }
        view.setClipToOutline(true);
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline outline) {
                int w = v.getWidth();
                int h = v.getHeight();
                if (w <= 0 || h <= 0) return;
                if (shape == SHAPE_CIRCLE) {
                    outline.setOval(0, 0, w, h);
                } else if (shape == SHAPE_SQUARE) {
                    outline.setRect(0, 0, w, h);
                } else {
                    float r = Math.min(w, h) * 0.23f;
                    outline.setRoundRect(0, 0, w, h, r);
                }
            }
        });
    }

    static String resolveTitle(Context context, HomeActivity.WidgetPlacement placement,
                               List<HomeActivity.AppEntry> loadedApps) {
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        String customLabel = prefs.getString(perKey(CUSTOM_LABEL, placement.id), "").trim();
        if (!customLabel.isEmpty()) return customLabel;
        return resolveTarget(context, placement.component, loadedApps).label;
    }

    static ResolvedTarget resolveTarget(Context context, String flattened, List<HomeActivity.AppEntry> loadedApps) {
        if (flattened == null || flattened.isEmpty()) {
            return new ResolvedTarget("Приложение", context.getDrawable(R.drawable.ic_apps), false);
        }
        if (loadedApps != null) {
            for (HomeActivity.AppEntry entry : loadedApps) {
                if (entry.component.flattenToString().equals(flattened)) {
                    return new ResolvedTarget(entry.label, entry.icon, true);
                }
            }
        }
        ComponentName component = ComponentName.unflattenFromString(flattened);
        if (component != null) {
            PackageManager pm = context.getPackageManager();
            try {
                ActivityInfo info = pm.getActivityInfo(component, 0);
                return new ResolvedTarget(String.valueOf(info.loadLabel(pm)), info.loadIcon(pm), true);
            } catch (PackageManager.NameNotFoundException ignored) {
            }
            return new ResolvedTarget(component.getPackageName(), context.getDrawable(R.drawable.ic_apps), false);
        }
        return new ResolvedTarget(flattened, context.getDrawable(R.drawable.ic_apps), false);
    }

    private static Drawable loadCustomIcon(Context context, SharedPreferences prefs, int widgetId) {
        if (widgetId == 0) return null;
        String fileName = prefs.getString(perKey(CUSTOM_ICON, widgetId), null);
        if (fileName == null || fileName.isEmpty()) return null;
        File file = new File(iconDir(context), fileName);
        if (!file.isFile()) return null;
        Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
        return bitmap == null ? null : new BitmapDrawable(context.getResources(), bitmap);
    }

    private static File iconDir(Context context) {
        return new File(context.getFilesDir(), ICON_DIR);
    }

    private static Bitmap decodeScaled(Context context, Uri uri, int maxSize) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
                if (stream == null) return null;
                BitmapFactory.decodeStream(stream, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            while (Math.max(bounds.outWidth / sample, bounds.outHeight / sample) > maxSize * 2) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap decoded;
            try (InputStream stream = context.getContentResolver().openInputStream(uri)) {
                if (stream == null) return null;
                decoded = BitmapFactory.decodeStream(stream, null, opts);
            }
            if (decoded == null) return null;
            int largest = Math.max(decoded.getWidth(), decoded.getHeight());
            if (largest <= maxSize) return decoded;
            float scale = (float) maxSize / largest;
            Bitmap scaled = Bitmap.createScaledBitmap(decoded,
                    Math.max(1, Math.round(decoded.getWidth() * scale)),
                    Math.max(1, Math.round(decoded.getHeight() * scale)), true);
            if (scaled != decoded) decoded.recycle();
            return scaled;
        } catch (IOException | SecurityException | OutOfMemoryError ignored) {
            return null;
        }
    }

    static final class Style {
        final int iconSizeDp;
        final int shape;
        final boolean showLabel;
        final int labelSizeSp;
        final boolean labelShadow;
        final boolean cardEnabled;
        final int cardOpacity;

        Style(int iconSizeDp, int shape, boolean showLabel, int labelSizeSp,
              boolean labelShadow, boolean cardEnabled, int cardOpacity) {
            this.iconSizeDp = iconSizeDp;
            this.shape = shape;
            this.showLabel = showLabel;
            this.labelSizeSp = labelSizeSp;
            this.labelShadow = labelShadow;
            this.cardEnabled = cardEnabled;
            this.cardOpacity = cardOpacity;
        }
    }

    static final class ResolvedTarget {
        final String label;
        final Drawable icon;
        final boolean available;

        ResolvedTarget(String label, Drawable icon, boolean available) {
            this.label = label;
            this.icon = icon;
            this.available = available;
        }
    }
}
