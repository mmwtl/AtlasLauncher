package com.mmwtl.atlaslauncher;

import android.appwidget.AppWidgetHostView;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.widget.Toast;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Rect;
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
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.function.IntUnaryOperator;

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
    static final int MAX_ICON_DP = 288;
    static final int DEFAULT_ICON_DP = 68;
    static final int LABEL_SIZE_AUTO = 0;
    static final int MIN_LABEL_SP = 11;
    static final int MAX_LABEL_SP = 40;
    static final int DEFAULT_LABEL_SP = 14;
    private static final int CUSTOM_ICON_MAX_PX = 512;

    // Global default keys.
    private static final String PADDING = "shortcut_padding";
    private static final int MAX_PADDING_DP = 16;
    static final String ICON_SIZE = "shortcut_icon_size";
    static final String ICON_SHAPE = "shortcut_icon_shape";
    static final String SHOW_LABEL = "shortcut_show_label";
    static final String LABEL_SIZE = "shortcut_label_size";
    static final String LABEL_SHADOW = "shortcut_label_shadow";
    static final String CARD_ENABLED = "shortcut_card_enabled";
    static final String CARD_OPACITY = "shortcut_card_opacity";
    static final String DEFAULT_WIDTH = "shortcut_default_width";
    static final String DEFAULT_HEIGHT = "shortcut_default_height";
    static final int DEFAULT_SIZE_DP = 144;
    static final int[] DEFAULT_SIZE_OPTIONS_DP = {96, 144, 192, 240, 288};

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
        return key != null && key.startsWith("shortcut_")
                && !DEFAULT_WIDTH.equals(key) && !DEFAULT_HEIGHT.equals(key);
    }

    static int defaultWidthDp(SharedPreferences prefs) {
        return clampDefaultSizeDp(prefs.getInt(DEFAULT_WIDTH, DEFAULT_SIZE_DP));
    }

    static int defaultHeightDp(SharedPreferences prefs) {
        return clampDefaultSizeDp(prefs.getInt(DEFAULT_HEIGHT, DEFAULT_SIZE_DP));
    }

    static int clampDefaultSizeDp(int dp) {
        int min = DEFAULT_SIZE_OPTIONS_DP[0];
        int max = DEFAULT_SIZE_OPTIONS_DP[DEFAULT_SIZE_OPTIONS_DP.length - 1];
        int clamped = Math.max(min, Math.min(max, dp));
        int step = HomeActivity.WIDGET_GRID_STEP_DP;
        return Math.round((float) clamped / step) * step;
    }

    static int defaultSizeOptionIndex(int dp) {
        int normalized = clampDefaultSizeDp(dp);
        for (int i = 0; i < DEFAULT_SIZE_OPTIONS_DP.length; i++) {
            if (DEFAULT_SIZE_OPTIONS_DP[i] == normalized) return i;
        }
        return 0;
    }

    static Style resolveStyle(SharedPreferences prefs, int widgetId) {
        boolean own = widgetId != 0 && prefs.getBoolean(perKey(OWN_STYLE, widgetId), false);
        if (!own) {
            int shape = Math.max(SHAPE_ORIGINAL, Math.min(SHAPE_SQUARE,
                    prefs.getInt(ICON_SHAPE, SHAPE_ROUNDED)));
            boolean showLabel = prefs.getBoolean(SHOW_LABEL, true);
            return new Style(ICON_SIZE_AUTO, shape, showLabel, LABEL_SIZE_AUTO, true, false, 100);
        }
        int iconSize = prefs.getInt(perKey(ICON_SIZE, widgetId), ICON_SIZE_AUTO);
        if (iconSize != ICON_SIZE_AUTO) {
            iconSize = Math.max(MIN_ICON_DP, Math.min(MAX_ICON_DP, iconSize));
        }
        int shape = Math.max(SHAPE_ORIGINAL, Math.min(SHAPE_SQUARE,
                prefs.getInt(perKey(ICON_SHAPE, widgetId), SHAPE_ROUNDED)));
        boolean showLabel = prefs.getBoolean(perKey(SHOW_LABEL, widgetId), true);
        int labelSize = prefs.getInt(perKey(LABEL_SIZE, widgetId), LABEL_SIZE_AUTO);
        if (labelSize != LABEL_SIZE_AUTO) {
            labelSize = Math.max(MIN_LABEL_SP, Math.min(MAX_LABEL_SP, labelSize));
        }
        boolean labelShadow = prefs.getBoolean(perKey(LABEL_SHADOW, widgetId), true);
        boolean cardEnabled = prefs.getBoolean(perKey(CARD_ENABLED, widgetId), false);
        int cardOpacity = Math.max(0, Math.min(100,
                prefs.getInt(perKey(CARD_OPACITY, widgetId), 100)));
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

    private static File providerIcon(Context context, int id) {
        return new File(iconDir(context), "provider_" + id + ".png");
    }

    static void saveProviderIcon(Context context, int id, Intent result) {
        File file = providerIcon(context, id);
        // IDs may be reused after deleting a shortcut or importing a desktop.
        file.delete();
        try {
            Bitmap bitmap = result.getParcelableExtra(Intent.EXTRA_SHORTCUT_ICON);
            if (bitmap == null) {
                Intent.ShortcutIconResource icon = result.getParcelableExtra(Intent.EXTRA_SHORTCUT_ICON_RESOURCE);
                if (icon == null) return;
                Resources res = context.getPackageManager().getResourcesForApplication(icon.packageName);
                // ShortcutIconResource supplies a name from another APK, never a local R ID.
                @android.annotation.SuppressLint("DiscouragedApi")
                int resource = res.getIdentifier(icon.resourceName, null, icon.packageName);
                Drawable drawable = res.getDrawable(resource, null);
                bitmap = Bitmap.createBitmap(CUSTOM_ICON_MAX_PX, CUSTOM_ICON_MAX_PX, Bitmap.Config.ARGB_8888);
                drawable.setBounds(0, 0, bitmap.getWidth(), bitmap.getHeight());
                drawable.draw(new Canvas(bitmap));
            }
            File dir = iconDir(context);
            if (!dir.isDirectory() && !dir.mkdirs()) return;
            try (FileOutputStream out = new FileOutputStream(file)) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
        } catch (PackageManager.NameNotFoundException | IOException | RuntimeException ignored) {
            // The target activity supplies the default icon if the provider icon is unusable.
            file.delete();
        }
    }

    static String readAction(Context context, Intent result) {
        if (result == null) return null;
        try {
            Intent intent = result.getParcelableExtra(Intent.EXTRA_SHORTCUT_INTENT);
            if (intent == null || (intent.getComponent() == null && intent.getAction() == null)) return null;
            intent.setClipData(null);
            intent.setSelector(null);
            intent.setFlags(0);
            if (Intent.ACTION_CALL.equals(intent.getAction())) intent.setAction(Intent.ACTION_DIAL);
            ActivityInfo info = intent.resolveActivityInfo(context.getPackageManager(), 0);
            if (info == null || !info.exported) return null;
            String name = result.getStringExtra(Intent.EXTRA_SHORTCUT_NAME);
            if (name == null || name.trim().isEmpty()) name = info.loadLabel(context.getPackageManager()).toString();
            return new GestureShortcut(name, intent).toAction();
        } catch (RuntimeException invalidResult) {
            return null;
        }
    }

    static void launch(Context context, String action) {
        try {
            GestureShortcut shortcut = GestureShortcut.fromAction(action);
            if (shortcut != null) {
                Intent intent = shortcut.intent;
                intent.setSelector(null);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ActivityInfo info = intent.resolveActivityInfo(context.getPackageManager(), 0);
                if (info != null && info.exported) {
                    context.startActivity(intent);
                    return;
                }
            }
        } catch (RuntimeException ignored) {
            // The target may have disappeared or no longer allow the launch.
        }
        Toast.makeText(context, "Ярлык недоступен", Toast.LENGTH_SHORT).show();
    }

    static void deleteShortcutData(Context context, int widgetId) {
        providerIcon(context, widgetId).delete();
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        String iconName = prefs.getString(perKey(CUSTOM_ICON, widgetId), null);
        if (iconName != null) {
            //noinspection ResultOfMethodCallIgnored
            new File(iconDir(context), iconName).delete();
        }
        prefs.edit()
                .remove(perKey(PADDING, widgetId))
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
        int tileMin = Math.max(1, Math.min(placement.width, placement.height));
        int manual = paddingDp(prefs.getInt(PADDING, -1),
                prefs.getBoolean(perKey(OWN_STYLE, placement.id), false)
                        ? prefs.getInt(perKey(PADDING, placement.id), -1) : -1);
        int vertical = Ui.dp(context, verticalPaddingDp(tileMin, manual, style));
        int left, right;
        if (manual >= 0) {
            left = right = Ui.dp(context, manual);
        } else {
            Rect padding = AppWidgetHostView.getDefaultPaddingForWidget(context,
                    new ComponentName(context, HomeActivity.class), null);
            left = padding.left;
            right = padding.right;
        }

        int radius = Ui.dp(context, Math.max(20, Math.min(36, tileMin / 6)));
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
        tile.setPadding(left, vertical, right, vertical);
        tile.setContentDescription(title);
        tile.setFocusable(onClick != null);
        if (onClick != null) {
            tile.setOnClickListener(v -> onClick.run());
        } else {
            tile.setClickable(false);
        }

        Drawable customDrawable = loadCustomIcon(context, prefs, placement.id);
        Drawable icon = target.icon;
        if (customDrawable == null && GestureShortcut.isShortcut(placement.component)) {
            File file = providerIcon(context, placement.id);
            Bitmap bitmap = file.isFile() ? BitmapFactory.decodeFile(file.getPath()) : null;
            if (bitmap != null) icon = new BitmapDrawable(context.getResources(), bitmap);
        }
        Drawable iconDrawable = cloneDrawable(customDrawable != null ? customDrawable : icon);
        ImageView iconView = new ImageView(context);
        iconView.setImageDrawable(iconDrawable);
        iconView.setScaleType(resolveScaleType(iconDrawable, customDrawable != null || style.shape != SHAPE_ORIGINAL));
        if (!target.available) iconView.setAlpha(0.45f);
        applyIconShape(iconView, style.shape);
        int width = Ui.dp(context, placement.width) - left - right;
        int height = Ui.dp(context, placement.height) - 2 * vertical;
        int labelHeight = 0;
        if (style.showLabel) {
            TextView label = new TextView(context);
            label.setText(title);
            int labelSp = style.labelSizeSp == LABEL_SIZE_AUTO
                    ? autoLabelSp(placement.width, placement.height) : style.labelSizeSp;
            label.setIncludeFontPadding(false);
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(labelMaxLines(placement.width, placement.height));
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
            lp.topMargin = Ui.dp(context, labelGapDp(tileMin));
            int widthSpec = View.MeasureSpec.makeMeasureSpec(Math.max(0, width), View.MeasureSpec.EXACTLY);
            IntUnaryOperator measure = sp -> {
                label.setTextSize(sp);
                label.measure(widthSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                return label.getMeasuredHeight();
            };
            if (placement.width == placement.height && !style.cardEnabled
                    && style.iconSizeDp == ICON_SIZE_AUTO && style.labelSizeSp == LABEL_SIZE_AUTO) {
                // Reserve the full icon width first. Only the caption and its gap share the rest.
                int available = height - width;
                int minGap = Ui.dp(context, 2);
                labelSp = fitLabelSp(labelSp, available - minGap, measure);
                lp.topMargin = Math.min(lp.topMargin, Math.max(minGap, available - measure.applyAsInt(labelSp)));
            } else {
                measure.applyAsInt(labelSp);
            }
            labelHeight = label.getMeasuredHeight() + lp.topMargin;
            tile.addView(label, lp);
        }
        int iconPx = computeIconPx(width, height, labelHeight, Ui.dp(context, style.iconSizeDp), Ui.dp(context, 24));
        tile.addView(iconView, 0, new LinearLayout.LayoutParams(iconPx, iconPx));
    }

    static void addPaddingControl(LinearLayout parent, int widgetId, Runnable changed) {
        Context context = parent.getContext();
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        String key = widgetId == 0 ? PADDING : perKey(PADDING, widgetId);
        TextView value = Ui.text(context, "", 14, Ui.TEXT);
        SeekBar slider = new SeekBar(context);
        slider.setContentDescription("Отступ ярлыка");
        // The first stop restores automatic sizing or inheritance. Zero dp is explicit.
        slider.setMax(MAX_PADDING_DP + 1);
        slider.setProgress(prefs.getInt(key, -1) + 1);
        Runnable showValue = () -> {
            int dp = slider.getProgress() - 1;
            String mode = widgetId == 0 ? "по бокам как у виджетов" : "общий";
            String caption = "Отступ ярлыка · " + (dp < 0 ? mode : dp + " dp");
            value.setText(caption);
        };
        showValue.run();
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                if (progress == 0) prefs.edit().remove(key).apply();
                else prefs.edit().putInt(key, progress - 1).apply();
                showValue.run();
                changed.run();
            }

            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        parent.addView(value);
        parent.addView(slider, new LinearLayout.LayoutParams(-1, Ui.dp(context, 48)));
    }

    static int paddingDp(int global, int individual) {
        int manual = individual >= 0 ? individual : global;
        return Math.min(MAX_PADDING_DP, manual);
    }

    static int verticalPaddingDp(int tileMinDp, int manual, Style style) {
        // A caption can use the vertical margins even when the side inset is set manually.
        if (style.showLabel && !style.cardEnabled && style.iconSizeDp == ICON_SIZE_AUTO) return 0;
        if (manual >= 0) return manual;
        return style.cardEnabled
                ? Math.max(8, Math.min(18, tileMinDp / 14))
                : Math.max(4, Math.min(12, tileMinDp / 24));
    }

    static int labelGapDp(int tileMinDp) {
        return Math.max(4, Math.min(12, tileMinDp / 28));
    }

    static int labelMaxLines(int widthDp, int heightDp) {
        return heightDp > widthDp ? 2 : 1;
    }

    static int autoLabelSp(int widthDp, int heightDp) {
        int basis = Math.min(widthDp, heightDp);
        return Math.max(12, Math.round(basis * 0.07f + 6f));
    }

    static int fitLabelSp(int preferred, int availablePx, IntUnaryOperator measure) {
        if (measure.applyAsInt(preferred) <= availablePx) return preferred;
        int low = MIN_LABEL_SP;
        int high = preferred - 1;
        while (low < high) {
            int mid = (low + high + 1) / 2;
            if (measure.applyAsInt(mid) <= availablePx) low = mid;
            else high = mid - 1;
        }
        return low;
    }

    static int computeIconPx(int width, int height, int labelHeight, int iconSize, int minimum) {
        int fit = Math.max(minimum, Math.min(width, height - labelHeight));
        return iconSize == ICON_SIZE_AUTO ? fit : Math.min(iconSize, fit);
    }

    /**
     * Square icons use FIT_XY so AdaptiveIconDrawable and VectorDrawable receive exact view bounds
     * and rasterize natively at any enlarged tile size instead of upscaling a small intrinsic bitmap.
     */
    private static ImageView.ScaleType resolveScaleType(Drawable drawable, boolean cropNonSquare) {
        if (drawable != null) {
            int w = drawable.getIntrinsicWidth();
            int h = drawable.getIntrinsicHeight();
            if (w <= 0 || h <= 0 || w == h) return ImageView.ScaleType.FIT_XY;
        }
        return cropNonSquare ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER;
    }

    static Drawable cloneDrawable(Drawable source) {
        if (source == null) return null;
        Drawable.ConstantState state = source.getConstantState();
        Drawable copy = state != null ? state.newDrawable() : source;
        copy = copy.mutate();
        copy.setFilterBitmap(true);
        return copy;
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
        if (GestureShortcut.isShortcut(flattened)) {
            GestureShortcut shortcut = GestureShortcut.fromAction(flattened);
            PackageManager pm = context.getPackageManager();
            ActivityInfo info = shortcut == null ? null : shortcut.intent.resolveActivityInfo(pm, 0);
            boolean available = info != null && info.exported;
            return new ResolvedTarget(shortcut == null ? "Ярлык" : shortcut.label,
                    available ? info.loadIcon(pm) : context.getDrawable(R.drawable.ic_apps), available);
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
                return new ResolvedTarget(String.valueOf(info.loadLabel(pm)),
                        HomeActivity.loadHighResIcon(context, pm, info), true);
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
