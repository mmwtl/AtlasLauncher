package com.mmwtl.atlaslauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Shared colour themes for the desktop, built-in widgets, HUD and synced Atlas widgets.
 * Settings screens stay in the Atlas graphite palette ({@link Ui}).
 */
enum AtlasTheme {
    ATLAS("atlas", "Atlas (Графит)", "Приглушённый серо-голубой акцент на графите",
            new Palette(0xFFEDEEF0, 0xFFFFFFFF, 0xFFD5D8DC, 0xFFD4D7DC, 0,
                    0xFF202124, 0xFF5F6368, 0xFF5F7C89, 0xFF5F7C89,
                    0xFFD7E1E6, 0xFF38515D, 0xFFFFFFFF, 0x1F000000, 100),
            new Palette(0xFF232528, 0xFF404347, 0xFF232528, 0xFF363B40, 0,
                    0xFFF1F2F4, 0xFFC4C7CA, 0xFF7893A0, 0xFF83AFC2,
                    0xFF34414A, 0xFFB9CCD6, 0xFFFAFCFF, 0x28FFFFFF, 100)),
    COBALT("cobalt", "Обсидиан + Кобальт", "Глубокая база и чистый синий акцент",
            new Palette(0xFFEEF2F7, 0xFFFFFFFF, 0xFFDCE3EE, 0xFFCBD6E6, 140,
                    0xFF141B26, 0xFF526075, 0xFF1D6FE2, 0xFF1D6FE2,
                    0xFFD6E6FC, 0xFF134691, 0xFFFFFFFF, 0x1F000000, 88),
            new Palette(0xFF12161F, 0xFF212938, 0xFF1B2230, 0xFF2D3A50, 110,
                    0xFFF2F5FA, 0xFF98A6BC, 0xFF3B82F6, 0xFF569BFF,
                    0xFF1B3154, 0xFFA6C8FF, 0xFFFFFFFF, 0x28FFFFFF, 84)),
    AMBER("amber", "Антрацит + Янтарь", "Тёплая палитра в духе салона автомобиля",
            new Palette(0xFFF2EEE9, 0xFFFFFFFF, 0xFFE2DBD3, 0xFFD4C9BD, 140,
                    0xFF211C18, 0xFF665B51, 0xFFB8691E, 0xFFB8691E,
                    0xFFF4DFC6, 0xFF733E0E, 0xFFFFFFFF, 0x1F000000, 88),
            new Palette(0xFF1A1715, 0xFF2E2925, 0xFF24201D, 0xFF423932, 110,
                    0xFFF5F0EB, 0xFFB5A99E, 0xFFD98A3C, 0xFFE39A4F,
                    0xFF45301C, 0xFFFFC994, 0xFF160F08, 0x28FFFFFF, 84)),
    TITANIUM("titanium", "Титан (Монохром)", "Строгий нейтрал без цветных акцентов",
            new Palette(0xFFEFEFF2, 0xFFFFFFFF, 0xFFDDDDE3, 0xFFCFCFD6, 140,
                    0xFF18181B, 0xFF5C5C66, 0xFF222226, 0xFF222226,
                    0xFFD9D9E0, 0xFF18181B, 0xFFFFFFFF, 0x1F000000, 88),
            new Palette(0xFF151517, 0xFF2A2A2E, 0xFF202023, 0xFF3A3A40, 110,
                    0xFFF5F5F7, 0xFFA1A1A8, 0xFFEBEBF0, 0xFFEBEBF0,
                    0xFF38383E, 0xFFF5F5F7, 0xFF111113, 0x28FFFFFF, 84)),
    TEAL("teal", "Сланец + Бирюза", "Спокойный холодный оттенок для дня и ночи",
            new Palette(0xFFEBF2F1, 0xFFFFFFFF, 0xFFD7E4E2, 0xFFC4D7D4, 140,
                    0xFF132120, 0xFF4E6664, 0xFF14857A, 0xFF14857A,
                    0xFFCDEBE7, 0xFF0C524B, 0xFFFFFFFF, 0x1F000000, 88),
            new Palette(0xFF121A1A, 0xFF212F2F, 0xFF1A2525, 0xFF2D4242, 110,
                    0xFFEFF6F5, 0xFF9AB3B1, 0xFF26A69A, 0xFF3EC4B7,
                    0xFF183B38, 0xFF7CE3D8, 0xFF061816, 0x28FFFFFF, 84)),
    CHAMPAGNE("champagne", "Карбон + Шампань", "Сдержанный тёплый акцент без спора с обогревом",
            new Palette(0xFFF1EFEA, 0xFFFFFFFF, 0xFFE1DDD4, 0xFFD2CCC0, 140,
                    0xFF1F1D1A, 0xFF625D54, 0xFF96753B, 0xFF96753B,
                    0xFFECE2CE, 0xFF5B451F, 0xFFFFFFFF, 0x1F000000, 88),
            new Palette(0xFF161617, 0xFF282724, 0xFF201F1D, 0xFF3D3A33, 110,
                    0xFFF4F2EE, 0xFFAEA99F, 0xFFC9A96E, 0xFFD8B97F,
                    0xFF3B3325, 0xFFEAD5AA, 0xFF16120B, 0x28FFFFFF, 84)),
    GLASS("glass", "Тонированное стекло", "Полупрозрачные карточки с тонким светлым контуром",
            new Palette(0xFFF4F7FB, 0xFFFFFFFF, 0xFFE3EAF3, 0xFFFFFFFF, 195,
                    0xFF161B22, 0xFF4B5563, 0xFF2563EB, 0xFF2563EB,
                    0xFFD6E4FF, 0xFF163C99, 0xFFFFFFFF, 0x1F000000, 65),
            new Palette(0xFF12161F, 0xFF283244, 0xFF1A202D, 0xFF667C99, 150,
                    0xFFF5F7FA, 0xFFB6C0CE, 0xFF56A8FF, 0xFF6BB5FF,
                    0xFF1D3759, 0xFFB5D7FF, 0xFF09131F, 0x28FFFFFF, 60)),
    CRIMSON("crimson", "Ночной кокпит + Рубин", "Глубокая база и сдержанный карминовый акцент",
            new Palette(0xFFF2EEEE, 0xFFFFFFFF, 0xFFE3DADA, 0xFFD9CACA, 140,
                    0xFF211719, 0xFF634F53, 0xFFB82942, 0xFFB82942,
                    0xFFF7D9DF, 0xFF7D1629, 0xFFFFFFFF, 0x1F000000, 88),
            new Palette(0xFF100E11, 0xFF221C20, 0xFF191518, 0xFF3A2C32, 115,
                    0xFFF3ECEE, 0xFFB3A2A7, 0xFFD9415A, 0xFFE8566E,
                    0xFF3E1C25, 0xFFFFB8C4, 0xFFFFFFFF, 0x28FFFFFF, 84)),
    EMERALD("emerald", "Хвоя + Изумруд", "Спокойный зелёный акцент, контрастный к климату",
            new Palette(0xFFEDF3F0, 0xFFFFFFFF, 0xFFD8E6DF, 0xFFC5D9CF, 140,
                    0xFF14211B, 0xFF4B6358, 0xFF147D52, 0xFF147D52,
                    0xFFCFECE0, 0xFF0B4F33, 0xFFFFFFFF, 0x1F000000, 88),
            new Palette(0xFF101815, 0xFF1E2D27, 0xFF17231E, 0xFF2B4239, 110,
                    0xFFEEF5F2, 0xFF9AB3A8, 0xFF28B478, 0xFF3DC98D,
                    0xFF183B2C, 0xFF8CE8BE, 0xFF071A11, 0x28FFFFFF, 84)),
    INDIGO("indigo", "Индиго + Атмосфера", "Глубокий сиреневый в тон подсветке салона",
            new Palette(0xFFF0EFF7, 0xFFFFFFFF, 0xFFDFDDF0, 0xFFCECCE6, 140,
                    0xFF1A1826, 0xFF575370, 0xFF5A4BC4, 0xFF5A4BC4,
                    0xFFDDD9FA, 0xFF332682, 0xFFFFFFFF, 0x1F000000, 88),
            new Palette(0xFF14131F, 0xFF242236, 0xFF1C1A2B, 0xFF363352, 115,
                    0xFFF1F0FA, 0xFFA4A0BD, 0xFF7666ED, 0xFF8E80F7,
                    0xFF2A2454, 0xFFC8C0FF, 0xFFFFFFFF, 0x28FFFFFF, 84)),
    SAND("sand", "Тёплый лён + Терракота", "Кремовая дневная палитра и эспрессо ночью",
            new Palette(0xFFF4EFE6, 0xFFFFFDF9, 0xFFE6DDD0, 0xFFD8CCB9, 145,
                    0xFF241E18, 0xFF695D50, 0xFFB85437, 0xFFB85437,
                    0xFFF6DDD3, 0xFF752D18, 0xFFFFFFFF, 0x1F000000, 88),
            new Palette(0xFF1B1614, 0xFF2F2723, 0xFF241E1B, 0xFF453933, 115,
                    0xFFF5EFE9, 0xFFB8ABA0, 0xFFDE7859, 0xFFE88A6C,
                    0xFF452920, 0xFFFFC4B0, 0xFF1A0E0A, 0x28FFFFFF, 84)),
    STEALTH("stealth", "Ночной стелс (OLED)", "Почти чёрная база без засветки на трассе",
            new Palette(0xFFEBEDF0, 0xFFFAFBFC, 0xFFD7DBE0, 0xFFC8CED6, 140,
                    0xFF14171C, 0xFF535B66, 0xFF3A4452, 0xFF3A4452,
                    0xFFD8DEE6, 0xFF1D242E, 0xFFFFFFFF, 0x1F000000, 90),
            new Palette(0xFF060709, 0xFF14171C, 0xFF0E1014, 0xFF272D36, 135,
                    0xFFD5DAE0, 0xFF8892A0, 0xFF8F9FB3, 0xFF9EB0C7,
                    0xFF1A2029, 0xFFC2CDD9, 0xFF07090C, 0x28FFFFFF, 96));

    static final String KEY_COLOR_THEME = "color_theme";
    static final String KEY_SEPARATE_DAY_NIGHT = "color_theme_separate_day_night";
    static final String KEY_COLOR_THEME_DAY = "color_theme_day";
    static final String KEY_COLOR_THEME_NIGHT = "color_theme_night";
    static final String KEY_CUSTOM_THEMES = "custom_themes";
    static final String KEY_WIDGET_OPACITY = "theme_widget_opacity";
    static final String KEY_WIDGET_OPACITY_DAY = "theme_widget_opacity_day";
    static final String KEY_WIDGET_OPACITY_NIGHT = "theme_widget_opacity_night";
    static final int OPACITY_BY_THEME = -1;

    /** Unified theme descriptor for built-in presets and user-created custom themes. */
    static final class Spec {
        final String id;
        final String title;
        final String subtitle;
        final Palette day;
        final Palette night;
        final boolean custom;

        Spec(String id, String title, String subtitle, Palette day, Palette night, boolean custom) {
            this.id = id;
            this.title = title;
            this.subtitle = subtitle;
            this.day = day;
            this.night = night;
            this.custom = custom;
        }

        Palette palette(boolean isNight) {
            return isNight ? night : day;
        }
    }

    static final class Palette implements Serializable {
        private static final long serialVersionUID = 1L;

        final int surface;
        final int raised;
        final int tileOff;
        final int stroke;
        final int strokeAlpha;
        final int text;
        final int textMuted;
        final int accent;
        final int mediaAccent;
        final int softTile;
        final int softContent;
        final int onAccent;
        final int ripple;
        final int defaultOpacity;

        Palette(int surface, int raised, int tileOff, int stroke, int strokeAlpha,
                int text, int textMuted, int accent, int mediaAccent,
                int softTile, int softContent, int onAccent, int ripple, int defaultOpacity) {
            this.surface = surface;
            this.raised = raised;
            this.tileOff = tileOff;
            this.stroke = stroke;
            this.strokeAlpha = strokeAlpha;
            this.text = text;
            this.textMuted = textMuted;
            this.accent = accent;
            this.mediaAccent = mediaAccent;
            this.softTile = softTile;
            this.softContent = softContent;
            this.onAccent = onAccent;
            this.ripple = ripple;
            this.defaultOpacity = defaultOpacity;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Palette)) return false;
            Palette p = (Palette) o;
            return surface == p.surface && raised == p.raised && tileOff == p.tileOff
                    && stroke == p.stroke && strokeAlpha == p.strokeAlpha
                    && text == p.text && textMuted == p.textMuted
                    && accent == p.accent && mediaAccent == p.mediaAccent
                    && softTile == p.softTile && softContent == p.softContent
                    && onAccent == p.onAccent && ripple == p.ripple
                    && defaultOpacity == p.defaultOpacity;
        }

        @Override
        public int hashCode() {
            return Objects.hash(surface, raised, tileOff, stroke, strokeAlpha, text, textMuted,
                    accent, mediaAccent, softTile, softContent, onAccent, ripple, defaultOpacity);
        }
    }

    final String id;
    final String title;
    final String subtitle;
    final Palette day;
    final Palette night;

    AtlasTheme(String id, String title, String subtitle, Palette day, Palette night) {
        this.id = id;
        this.title = title;
        this.subtitle = subtitle;
        this.day = day;
        this.night = night;
    }

    Palette palette(boolean isNight) {
        return isNight ? night : day;
    }

    Spec toSpec() {
        return new Spec(id, title, subtitle, day, night, false);
    }

    static AtlasTheme findBuiltIn(String id) {
        if (id != null) {
            for (AtlasTheme theme : values()) {
                if (theme.id.equals(id)) {
                    return theme;
                }
            }
        }
        return null;
    }

    static AtlasTheme fromId(String id) {
        AtlasTheme found = findBuiltIn(id);
        return found != null ? found : ATLAS;
    }

    @SuppressWarnings("deprecation")
    static SharedPreferences prefs(Context context) {
        // GestureFilterService runs in :gestures and must read settings written by SettingsActivity.
        return context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_MULTI_PROCESS);
    }

    static boolean isSeparateDayNight(Context context) {
        return prefs(context).getBoolean(KEY_SEPARATE_DAY_NIGHT, false);
    }

    static AtlasTheme get(Context context) {
        return get(context, isConfigurationNight(context));
    }

    static AtlasTheme get(Context context, boolean isNight) {
        return fromId(selectedId(context, isNight));
    }

    static String selectedId(Context context, boolean isNight) {
        SharedPreferences p = prefs(context);
        String fallback = p.getString(KEY_COLOR_THEME, ATLAS.id);
        if (p.getBoolean(KEY_SEPARATE_DAY_NIGHT, false)) {
            return p.getString(isNight ? KEY_COLOR_THEME_NIGHT : KEY_COLOR_THEME_DAY, fallback);
        }
        return fallback;
    }

    static Spec resolve(Context context) {
        return resolve(context, isConfigurationNight(context));
    }

    static Spec resolve(Context context, boolean isNight) {
        return resolveById(context, selectedId(context, isNight));
    }

    static Spec resolveById(Context context, String id) {
        AtlasTheme builtIn = findBuiltIn(id);
        if (builtIn != null) {
            return builtIn.toSpec();
        }
        Spec custom = CustomThemes.findById(context, id);
        return custom != null ? custom : ATLAS.toSpec();
    }

    static List<Spec> all(Context context) {
        List<Spec> custom = CustomThemes.list(context);
        List<Spec> result = new ArrayList<>(custom.size() + values().length);
        result.addAll(custom);
        for (AtlasTheme theme : values()) {
            result.add(theme.toSpec());
        }
        return result;
    }

    static int widgetOpacity(Context context) {
        return widgetOpacity(context, isConfigurationNight(context));
    }

    static int widgetOpacity(Context context, boolean isNight) {
        SharedPreferences p = prefs(context);
        int fallback = p.getInt(KEY_WIDGET_OPACITY, OPACITY_BY_THEME);
        int value = p.getBoolean(KEY_SEPARATE_DAY_NIGHT, false)
                ? p.getInt(isNight ? KEY_WIDGET_OPACITY_NIGHT : KEY_WIDGET_OPACITY_DAY, fallback)
                : fallback;
        if (value < 0) {
            return OPACITY_BY_THEME;
        }
        return Math.min(100, value);
    }

    static int effectiveOpacity(Context context, boolean isNight) {
        int configured = widgetOpacity(context, isNight);
        return configured >= 0 ? configured : resolve(context, isNight).palette(isNight).defaultOpacity;
    }

    static boolean isConfigurationNight(Context context) {
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    static Palette palette(Context context) {
        boolean night = isConfigurationNight(context);
        return resolve(context, night).palette(night);
    }

    static Palette palette(Context context, boolean isNight) {
        return resolve(context, isNight).palette(isNight);
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }

    static GradientDrawable cardDrawable(Context context, int fillColor, int radiusDp, Palette palette) {
        GradientDrawable drawable = Ui.rounded(fillColor, Ui.dp(context, radiusDp));
        if (palette.strokeAlpha > 0) {
            drawable.setStroke(Math.max(1, Ui.dp(context, 1)), withAlpha(palette.stroke, palette.strokeAlpha));
        }
        return drawable;
    }

    /** Translucent themed surface for overlay sheets (All Apps, Add to Desktop), following theme opacity. */
    static GradientDrawable panelDrawable(Context context, int radiusDp, Palette palette) {
        boolean night = isConfigurationNight(context);
        int baseOpacity = effectiveOpacity(context, night);
        int sheetOpacity = baseOpacity >= 96 ? baseOpacity : Math.min(95, Math.max(88, baseOpacity + 28));
        GradientDrawable drawable = Ui.rounded(withAlpha(palette.surface, 255 * sheetOpacity / 100),
                Ui.dp(context, radiusDp));
        int strokeColor = palette.strokeAlpha > 0
                ? withAlpha(palette.stroke, Math.min(220, palette.strokeAlpha + 30))
                : withAlpha(palette.text, night ? 28 : 22);
        drawable.setStroke(Math.max(1, Ui.dp(context, 1)), strokeColor);
        return drawable;
    }

    /** Subtle themed container for inputs, circular action buttons and tracks inside overlay sheets. */
    static GradientDrawable inputDrawable(Context context, int radiusDp, Palette palette) {
        boolean night = isConfigurationNight(context);
        int fill = withAlpha(palette.raised, night ? 205 : 235);
        GradientDrawable drawable = Ui.rounded(fill, Ui.dp(context, radiusDp));
        int strokeColor = palette.strokeAlpha > 0
                ? withAlpha(palette.stroke, Math.max(64, palette.strokeAlpha * 2 / 3))
                : withAlpha(palette.text, night ? 24 : 20);
        drawable.setStroke(Math.max(1, Ui.dp(context, 1)), strokeColor);
        return drawable;
    }
}
