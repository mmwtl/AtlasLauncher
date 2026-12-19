package com.mmwtl.bars;

/**
 * Shared appearance policy for top and bottom SystemUI bars:
 * adapts light/dark contrast to the sampled background when content sits under a transparent bar,
 * and falls back to an opaque themed bar when transparency is 0% or only blank black sits behind it.
 */
public final class BarAppearance {
    /** Median luma below this (~1/255) indicates an empty black compositor region behind the bar. */
    public static final float EMPTY_LUMA_THRESHOLD = 0.005f;
    public static final float LIGHT_THRESHOLD = 0.5f;
    public static final float LIGHT_HYSTERESIS = 0.05f;
    /** Debounce before treating black luma as an empty region, avoiding flicker during app switches. */
    public static final long EMPTY_DELAY_MS = 250L;

    public static final int THEME_MODE_AUTO = 0;
    public static final int THEME_MODE_DAY = 1;
    public static final int THEME_MODE_NIGHT = 2;

    public static final class Palette {
        public final int surface;
        public final int primary;
        public final int muted;
        public final int accent;

        public Palette(int surface, int primary, int muted) {
            this(surface, primary, muted, 0);
        }

        public Palette(int surface, int primary, int muted, int accent) {
            this.surface = surface;
            this.primary = primary;
            this.muted = muted;
            this.accent = accent;
        }
    }

    public static final class Resolved {
        public final boolean light;
        public final int transparency;
        public final int surface;
        public final int primary;
        public final int muted;
        public final int accent;

        private Resolved(boolean light, int transparency, Palette palette) {
            this.light = light;
            this.transparency = transparency;
            this.surface = palette.surface;
            this.primary = palette.primary;
            this.muted = palette.muted;
            this.accent = palette.accent;
        }
    }

    private BarAppearance() {
    }

    public static boolean isEmptyLuma(float medianLuma) {
        return medianLuma < EMPTY_LUMA_THRESHOLD;
    }

    public static boolean nextSampleLight(Boolean currentLight, float medianLuma) {
        if (currentLight == null) {
            return medianLuma >= LIGHT_THRESHOLD;
        }
        if (currentLight) {
            return medianLuma > LIGHT_THRESHOLD - LIGHT_HYSTERESIS;
        }
        return medianLuma >= LIGHT_THRESHOLD + LIGHT_HYSTERESIS;
    }

    public static float luminance(int argb) {
        double r = linearize((argb >> 16) & 0xFF);
        double g = linearize((argb >> 8) & 0xFF);
        double b = linearize(argb & 0xFF);
        return (float) (0.2126 * r + 0.7152 * g + 0.0722 * b);
    }

    private static double linearize(int channel) {
        double c = channel / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    public static Resolved resolve(
            boolean atlasColors,
            int configuredTransparency,
            boolean onHome,
            boolean hasSample,
            boolean sampleLight,
            boolean sampleEmpty,
            boolean windowLight,
            boolean systemNight,
            int atlasThemeMode,
            Palette neutralLight,
            Palette neutralDark,
            Palette atlasDay,
            Palette atlasNight) {
        int clampedTrans = Math.max(0, Math.min(100, configuredTransparency));
        boolean solidByTheme = clampedTrans == 0 || (!onHome && hasSample && sampleEmpty);

        if (solidByTheme) {
            if (atlasColors) {
                boolean atlasNightActive = atlasThemeMode == THEME_MODE_NIGHT
                        || (atlasThemeMode != THEME_MODE_DAY && systemNight);
                Palette chosen = atlasNightActive ? atlasNight : atlasDay;
                if (chosen != null && chosen.surface != 0) {
                    boolean light = luminance(chosen.surface) > 0.4f;
                    return new Resolved(light, 0, chosen);
                }
            }
            boolean light = !systemNight;
            Palette chosen = light ? neutralLight : neutralDark;
            return new Resolved(light, 0, chosen);
        }

        boolean light = hasSample ? sampleLight : windowLight;
        if (atlasColors) {
            Palette chosen = light ? atlasDay : atlasNight;
            if (chosen != null && chosen.surface != 0
                    && (luminance(chosen.surface) > 0.4f) == light) {
                return new Resolved(light, clampedTrans, chosen);
            }
        }
        Palette chosen = light ? neutralLight : neutralDark;
        return new Resolved(light, clampedTrans, chosen);
    }
}
