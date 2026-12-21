package com.mmwtl.atlaslauncher;

import android.appwidget.AppWidgetHostView;
import android.content.ComponentName;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Simple built-in desktop toggle widget ({@link HomeActivity#SYSTEM_UI_BARS_WIDGET_ID}) for
 * enabling/disabling the custom OneOS SystemUI bars plugin via {@link SystemUiBarsController}.
 */
final class SystemUiBarsWidget {
    private static final String TITLE = "Бары OneOS";

    private SystemUiBarsWidget() {
    }

    static View create(Context context, HomeActivity.WidgetPlacement placement,
                       SystemUiBarsController.Snapshot snapshot, Runnable onClick) {
        LinearLayout card = new LinearLayout(context);
        update(context, card, placement, snapshot, onClick);
        return card;
    }

    static View createPreview(Context context, HomeActivity.WidgetPlacement placement) {
        LinearLayout card = new LinearLayout(context);
        update(context, card, placement,
                new SystemUiBarsController.Snapshot(SystemUiBarsController.State.OFF, "Штатные"),
                null);
        card.setClickable(false);
        card.setLongClickable(false);
        return card;
    }

    static void update(Context context, View hostView, HomeActivity.WidgetPlacement placement,
                       SystemUiBarsController.Snapshot snapshot, Runnable onClick) {
        LinearLayout card = (LinearLayout) hostView;
        card.removeAllViews();

        int width = placement.width;
        int height = placement.height;
        if (context instanceof HomeActivity) {
            Rect hostPadding = AppWidgetHostView.getDefaultPaddingForWidget(context,
                    new ComponentName(context, HomeActivity.class), null);
            float density = context.getResources().getDisplayMetrics().density;
            width -= Math.round((hostPadding.left + hostPadding.right) / density);
            height -= Math.round((hostPadding.top + hostPadding.bottom) / density);
        }

        boolean beside = width * 2 >= height * 3 && width >= 150;
        boolean compactWide = beside && width < 220;
        int tileSize = Math.max(1, Math.min(width, height));
        int iconSize = compactWide ? Math.max(20, Math.min(26, tileSize * 2 / 5))
                : Math.max(20, Math.min(44, beside ? tileSize * 2 / 5 : tileSize / 3));

        SystemUiBarsController.State state = snapshot == null
                ? SystemUiBarsController.State.UNKNOWN : snapshot.state;

        AtlasTheme.Palette palette = AtlasTheme.palette(context);
        boolean night = AtlasTheme.isConfigurationNight(context);
        int opacity = AtlasTheme.effectiveOpacity(context, night);
        int offSurface = Color.argb(Color.alpha(palette.tileOff) * opacity / 100,
                Color.red(palette.tileOff), Color.green(palette.tileOff), Color.blue(palette.tileOff));

        boolean active = state == SystemUiBarsController.State.ON;
        boolean busy = state == SystemUiBarsController.State.BUSY;
        boolean error = state == SystemUiBarsController.State.ERROR;

        int radius = Ui.dp(context, 24);
        Drawable shape;
        int iconColor;
        int titleColor;
        int statusColor;

        if (active) {
            shape = Ui.rounded(palette.accent, radius);
            iconColor = palette.onAccent;
            titleColor = palette.onAccent;
            statusColor = palette.onAccent;
        } else if (busy) {
            GradientDrawable gd = new GradientDrawable();
            gd.setColor(offSurface);
            gd.setCornerRadius(radius);
            gd.setStroke(Ui.dp(context, 2), palette.accent, Ui.dp(context, 8), Ui.dp(context, 6));
            shape = gd;
            iconColor = palette.accent;
            titleColor = palette.text;
            statusColor = palette.textMuted;
        } else if (error) {
            int warn = 0xFFE5534B;
            GradientDrawable gd = new GradientDrawable();
            gd.setColor(offSurface);
            gd.setCornerRadius(radius);
            gd.setStroke(Ui.dp(context, 2), warn);
            shape = gd;
            iconColor = warn;
            titleColor = palette.text;
            statusColor = warn;
        } else {
            shape = AtlasTheme.cardDrawable(context, offSurface, 24, palette);
            iconColor = palette.text;
            titleColor = palette.text;
            statusColor = palette.textMuted;
        }

        card.setOrientation(beside ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        card.setGravity(beside ? Gravity.START | Gravity.CENTER_VERTICAL : Gravity.CENTER);
        int startPad = compactWide ? 12 : beside ? Math.max(12, Math.min(24, (height - iconSize) / 2)) : 12;
        int endPad = compactWide ? 10 : 12;
        card.setPadding(Ui.dp(context, startPad), Ui.dp(context, 8), Ui.dp(context, endPad), Ui.dp(context, 8));
        card.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.ripple),
                shape, Ui.rounded(Color.WHITE, radius)));

        String statusLabel = statusText(state);
        card.setContentDescription(TITLE + ": " + statusLabel);
        if (onClick != null) {
            card.setEnabled(!busy);
            card.setOnClickListener(v -> onClick.run());
        }

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.ic_system_bars);
        icon.setAlpha(busy ? 0.55f : 1f);
        icon.setImageTintList(ColorStateList.valueOf(iconColor));
        card.addView(icon, new LinearLayout.LayoutParams(Ui.dp(context, iconSize), Ui.dp(context, iconSize)));

        if (beside) {
            LinearLayout texts = new LinearLayout(context);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.addView(makeText(context, TITLE, compactWide ? 15 : 17, titleColor, true));
            texts.addView(makeText(context, statusLabel, compactWide ? 12 : 13, statusColor, false));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.leftMargin = Ui.dp(context, compactWide ? 9 : 12);
            card.addView(texts, lp);
        } else {
            TextView title = makeText(context, TITLE, 14, titleColor, true);
            title.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
            tlp.topMargin = Ui.dp(context, 6);
            card.addView(title, tlp);

            TextView status = makeText(context, statusLabel, 12, statusColor, false);
            status.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
            slp.topMargin = Ui.dp(context, 2);
            card.addView(status, slp);
        }
    }

    static String statusText(SystemUiBarsController.State state) {
        if (state == null) return "Выкл";
        switch (state) {
            case ON: return "Вкл";
            case OFF: return "Выкл";
            case BUSY: return "Переключение…";
            case ERROR: return "Ошибка связи";
            case UNKNOWN:
            default: return "Проверка…";
        }
    }

    private static TextView makeText(Context context, String value, float sizeSp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        view.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setIncludeFontPadding(false);
        return view;
    }
}
