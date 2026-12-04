package com.mmwtl.atlaslauncher;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Storage, share-code encoding/decoding and palette helpers for user-created themes.
 * Saved in {@link HomeActivity#PREFS} under {@link AtlasTheme#KEY_CUSTOM_THEMES} so
 * {@link SettingsBackup} and the {@code :gestures} process pick them up automatically.
 */
final class CustomThemes {
    static final String CODE_PREFIX = "ATLAS1:";
    static final String DEFAULT_SUBTITLE = "Пользовательская тема";
    private static final int FORMAT_VERSION = 1;
    private static final int PALETTE_BYTES = 39;
    private static final int MAX_TITLE_BYTES = 48;

    private CustomThemes() { }

    static String newId() {
        return "custom_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    static List<AtlasTheme.Spec> list(Context context) {
        String raw = AtlasTheme.prefs(context).getString(AtlasTheme.KEY_CUSTOM_THEMES, null);
        return parseListJson(raw);
    }

    static AtlasTheme.Spec findById(Context context, String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        for (AtlasTheme.Spec spec : list(context)) {
            if (spec.id.equals(id)) {
                return spec;
            }
        }
        return null;
    }

    static void save(Context context, AtlasTheme.Spec spec) {
        List<AtlasTheme.Spec> items = new ArrayList<>(list(context));
        int existing = -1;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id.equals(spec.id)) {
                existing = i;
                break;
            }
        }
        AtlasTheme.Spec normalized = normalize(spec);
        if (existing >= 0) {
            items.set(existing, normalized);
        } else {
            items.add(0, normalized);
        }
        writeList(context, items);
    }

    static void delete(Context context, String id) {
        if (id == null) {
            return;
        }
        List<AtlasTheme.Spec> items = new ArrayList<>();
        for (AtlasTheme.Spec spec : list(context)) {
            if (!spec.id.equals(id)) {
                items.add(spec);
            }
        }
        SharedPreferences prefs = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor edit = prefs.edit().putString(AtlasTheme.KEY_CUSTOM_THEMES, toListJson(items));
        if (id.equals(prefs.getString(AtlasTheme.KEY_COLOR_THEME, null))) {
            edit.putString(AtlasTheme.KEY_COLOR_THEME, AtlasTheme.ATLAS.id);
        }
        if (id.equals(prefs.getString(AtlasTheme.KEY_COLOR_THEME_DAY, null))) {
            edit.putString(AtlasTheme.KEY_COLOR_THEME_DAY, AtlasTheme.ATLAS.id);
        }
        if (id.equals(prefs.getString(AtlasTheme.KEY_COLOR_THEME_NIGHT, null))) {
            edit.putString(AtlasTheme.KEY_COLOR_THEME_NIGHT, AtlasTheme.ATLAS.id);
        }
        edit.apply();
    }

    static AtlasTheme.Spec duplicate(AtlasTheme.Spec base, String title) {
        String name = title == null || title.trim().isEmpty() ? base.title + " (копия)" : title.trim();
        return new AtlasTheme.Spec(newId(), name, DEFAULT_SUBTITLE, base.day, base.night, true);
    }

    private static void writeList(Context context, List<AtlasTheme.Spec> items) {
        context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(AtlasTheme.KEY_CUSTOM_THEMES, toListJson(items))
                .apply();
    }

    private static AtlasTheme.Spec normalize(AtlasTheme.Spec spec) {
        String id = spec.id == null || spec.id.isEmpty() ? newId() : spec.id;
        String title = spec.title == null || spec.title.trim().isEmpty() ? "Моя тема" : spec.title.trim();
        String subtitle = spec.subtitle == null || spec.subtitle.trim().isEmpty()
                ? DEFAULT_SUBTITLE : spec.subtitle.trim();
        return new AtlasTheme.Spec(id, title, subtitle, spec.day, spec.night, true);
    }

    // ---- Compact share code (ATLAS1:<base64url>) ----

    static String encode(AtlasTheme.Spec spec) {
        byte[] titleBytes = trimUtf8(spec.title == null ? "" : spec.title.trim(), MAX_TITLE_BYTES);
        int payloadLen = 2 + titleBytes.length + PALETTE_BYTES * 2;
        byte[] data = new byte[payloadLen + 2];
        int pos = 0;
        data[pos++] = (byte) FORMAT_VERSION;
        data[pos++] = (byte) titleBytes.length;
        System.arraycopy(titleBytes, 0, data, pos, titleBytes.length);
        pos += titleBytes.length;
        pos = writePalette(data, pos, spec.day);
        pos = writePalette(data, pos, spec.night);
        int crc = crc16(data, 0, pos);
        data[pos++] = (byte) ((crc >> 8) & 0xFF);
        data[pos] = (byte) (crc & 0xFF);
        return CODE_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }

    /** Decodes a share code into a new custom theme spec, or {@code null} if invalid. */
    static AtlasTheme.Spec decode(String rawCode) {
        if (rawCode == null) {
            return null;
        }
        String compact = rawCode.replaceAll("\\s+", "");
        if (compact.length() <= CODE_PREFIX.length()
                || !compact.regionMatches(true, 0, CODE_PREFIX, 0, CODE_PREFIX.length())) {
            return null;
        }
        String body = compact.substring(CODE_PREFIX.length());
        byte[] data;
        try {
            data = Base64.getUrlDecoder().decode(body);
        } catch (IllegalArgumentException error) {
            return null;
        }
        int minLen = 2 + PALETTE_BYTES * 2 + 2;
        if (data.length < minLen) {
            return null;
        }
        int version = data[0] & 0xFF;
        if (version != FORMAT_VERSION) {
            return null;
        }
        int titleLen = data[1] & 0xFF;
        if (titleLen > MAX_TITLE_BYTES || data.length != 2 + titleLen + PALETTE_BYTES * 2 + 2) {
            return null;
        }
        int payloadEnd = data.length - 2;
        int expectedCrc = ((data[payloadEnd] & 0xFF) << 8) | (data[payloadEnd + 1] & 0xFF);
        if (crc16(data, 0, payloadEnd) != expectedCrc) {
            return null;
        }
        String title = new String(data, 2, titleLen, StandardCharsets.UTF_8).trim();
        if (title.isEmpty()) {
            title = "Импортированная тема";
        }
        int pos = 2 + titleLen;
        AtlasTheme.Palette day = readPalette(data, pos);
        AtlasTheme.Palette night = readPalette(data, pos + PALETTE_BYTES);
        return new AtlasTheme.Spec(newId(), title, DEFAULT_SUBTITLE, day, night, true);
    }

    private static int writePalette(byte[] out, int pos, AtlasTheme.Palette p) {
        pos = writeRgb(out, pos, p.surface);
        pos = writeRgb(out, pos, p.raised);
        pos = writeRgb(out, pos, p.tileOff);
        pos = writeRgb(out, pos, p.stroke);
        pos = writeRgb(out, pos, p.text);
        pos = writeRgb(out, pos, p.textMuted);
        pos = writeRgb(out, pos, p.accent);
        pos = writeRgb(out, pos, p.mediaAccent);
        pos = writeRgb(out, pos, p.softTile);
        pos = writeRgb(out, pos, p.softContent);
        pos = writeRgb(out, pos, p.onAccent);
        pos = writeArgb(out, pos, p.ripple);
        out[pos++] = (byte) clamp(p.strokeAlpha, 0, 255);
        out[pos++] = (byte) clamp(p.defaultOpacity, 0, 100);
        return pos;
    }

    private static AtlasTheme.Palette readPalette(byte[] in, int pos) {
        int surface = readRgb(in, pos); pos += 3;
        int raised = readRgb(in, pos); pos += 3;
        int tileOff = readRgb(in, pos); pos += 3;
        int stroke = readRgb(in, pos); pos += 3;
        int text = readRgb(in, pos); pos += 3;
        int textMuted = readRgb(in, pos); pos += 3;
        int accent = readRgb(in, pos); pos += 3;
        int mediaAccent = readRgb(in, pos); pos += 3;
        int softTile = readRgb(in, pos); pos += 3;
        int softContent = readRgb(in, pos); pos += 3;
        int onAccent = readRgb(in, pos); pos += 3;
        int ripple = readArgb(in, pos); pos += 4;
        int strokeAlpha = in[pos++] & 0xFF;
        int defaultOpacity = clamp(in[pos] & 0xFF, 0, 100);
        return new AtlasTheme.Palette(surface, raised, tileOff, stroke, strokeAlpha,
                text, textMuted, accent, mediaAccent, softTile, softContent, onAccent,
                ripple, defaultOpacity);
    }

    private static int writeRgb(byte[] out, int pos, int color) {
        out[pos++] = (byte) ((color >> 16) & 0xFF);
        out[pos++] = (byte) ((color >> 8) & 0xFF);
        out[pos++] = (byte) (color & 0xFF);
        return pos;
    }

    private static int readRgb(byte[] in, int pos) {
        return 0xFF000000
                | ((in[pos] & 0xFF) << 16)
                | ((in[pos + 1] & 0xFF) << 8)
                | (in[pos + 2] & 0xFF);
    }

    private static int writeArgb(byte[] out, int pos, int color) {
        out[pos++] = (byte) ((color >> 24) & 0xFF);
        return writeRgb(out, pos, color);
    }

    private static int readArgb(byte[] in, int pos) {
        return ((in[pos] & 0xFF) << 24)
                | ((in[pos + 1] & 0xFF) << 16)
                | ((in[pos + 2] & 0xFF) << 8)
                | (in[pos + 3] & 0xFF);
    }

    private static byte[] trimUtf8(String text, int maxBytes) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= maxBytes) {
            return bytes;
        }
        int end = maxBytes;
        while (end > 0 && (bytes[end] & 0xC0) == 0x80) {
            end--;
        }
        byte[] trimmed = new byte[end];
        System.arraycopy(bytes, 0, trimmed, 0, end);
        return trimmed;
    }

    private static int crc16(byte[] data, int offset, int length) {
        int crc = 0xFFFF;
        for (int i = offset; i < offset + length; i++) {
            crc ^= (data[i] & 0xFF) << 8;
            for (int bit = 0; bit < 8; bit++) {
                if ((crc & 0x8000) != 0) {
                    crc = ((crc << 1) ^ 0x1021) & 0xFFFF;
                } else {
                    crc = (crc << 1) & 0xFFFF;
                }
            }
        }
        return crc;
    }

    // ---- Secondary token derivation ----

    /** Recomputes softTile, softContent, onAccent and ripple from surface and accent. */
    static AtlasTheme.Palette deriveSecondary(AtlasTheme.Palette p, boolean night) {
        int softTile = blend(p.surface, p.accent, night ? 0.22f : 0.16f);
        int softContent = bestSoftContent(p.accent, softTile, night);
        int onAccent = bestOnAccent(p.accent);
        int ripple = night ? 0x28FFFFFF : 0x1F000000;
        return new AtlasTheme.Palette(p.surface, p.raised, p.tileOff, p.stroke, p.strokeAlpha,
                p.text, p.textMuted, p.accent, p.mediaAccent, softTile, softContent, onAccent,
                ripple, p.defaultOpacity);
    }

    static int bestOnAccent(int accent) {
        double white = contrast(0xFFFFFFFF, accent);
        double dark = contrast(0xFF111113, accent);
        return white >= dark ? 0xFFFFFFFF : 0xFF111113;
    }

    private static int bestSoftContent(int accent, int softTile, boolean night) {
        int target = night ? 0xFFFFFFFF : 0xFF000000;
        for (float ratio = 0.0f; ratio <= 1.0f; ratio += 0.1f) {
            int candidate = blend(accent, target, ratio);
            if (contrast(candidate, softTile) >= 4.5) {
                return candidate;
            }
        }
        return target;
    }

    static int blend(int a, int b, float ratio) {
        float t = Math.max(0f, Math.min(1f, ratio));
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return 0xFF000000 | (clamp(r, 0, 255) << 16) | (clamp(g, 0, 255) << 8) | clamp(bl, 0, 255);
    }

    static double contrast(int first, int second) {
        double a = luminance(first) + 0.05;
        double b = luminance(second) + 0.05;
        return Math.max(a, b) / Math.min(a, b);
    }

    private static double luminance(int color) {
        return 0.2126 * linear((color >> 16) & 0xFF)
                + 0.7152 * linear((color >> 8) & 0xFF)
                + 0.0722 * linear(color & 0xFF);
    }

    private static double linear(int channel) {
        double value = channel / 255.0;
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    // ---- JSON persistence ----

    private static String toListJson(List<AtlasTheme.Spec> items) {
        JSONArray array = new JSONArray();
        for (AtlasTheme.Spec spec : items) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("id", spec.id);
                obj.put("title", spec.title);
                obj.put("subtitle", spec.subtitle);
                obj.put("day", paletteToJson(spec.day));
                obj.put("night", paletteToJson(spec.night));
                array.put(obj);
            } catch (JSONException ignored) {
            }
        }
        return array.toString();
    }

    private static List<AtlasTheme.Spec> parseListJson(String raw) {
        List<AtlasTheme.Spec> result = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return result;
        }
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                String id = obj.optString("id", "");
                if (id.isEmpty()) continue;
                String title = obj.optString("title", "Моя тема");
                String subtitle = obj.optString("subtitle", DEFAULT_SUBTITLE);
                AtlasTheme.Palette day = paletteFromJson(obj.optJSONObject("day"), AtlasTheme.ATLAS.day);
                AtlasTheme.Palette night = paletteFromJson(obj.optJSONObject("night"), AtlasTheme.ATLAS.night);
                result.add(new AtlasTheme.Spec(id, title, subtitle, day, night, true));
            }
        } catch (JSONException ignored) {
        }
        return result;
    }

    private static JSONObject paletteToJson(AtlasTheme.Palette p) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("surface", p.surface);
        o.put("raised", p.raised);
        o.put("tileOff", p.tileOff);
        o.put("stroke", p.stroke);
        o.put("strokeAlpha", p.strokeAlpha);
        o.put("text", p.text);
        o.put("textMuted", p.textMuted);
        o.put("accent", p.accent);
        o.put("mediaAccent", p.mediaAccent);
        o.put("softTile", p.softTile);
        o.put("softContent", p.softContent);
        o.put("onAccent", p.onAccent);
        o.put("ripple", p.ripple);
        o.put("defaultOpacity", p.defaultOpacity);
        return o;
    }

    private static AtlasTheme.Palette paletteFromJson(JSONObject o, AtlasTheme.Palette fallback) {
        if (o == null) {
            return fallback;
        }
        return new AtlasTheme.Palette(
                o.optInt("surface", fallback.surface),
                o.optInt("raised", fallback.raised),
                o.optInt("tileOff", fallback.tileOff),
                o.optInt("stroke", fallback.stroke),
                clamp(o.optInt("strokeAlpha", fallback.strokeAlpha), 0, 255),
                o.optInt("text", fallback.text),
                o.optInt("textMuted", fallback.textMuted),
                o.optInt("accent", fallback.accent),
                o.optInt("mediaAccent", fallback.mediaAccent),
                o.optInt("softTile", fallback.softTile),
                o.optInt("softContent", fallback.softContent),
                o.optInt("onAccent", fallback.onAccent),
                o.optInt("ripple", fallback.ripple),
                clamp(o.optInt("defaultOpacity", fallback.defaultOpacity), 0, 100));
    }

    static String formatHex(int color, boolean withAlpha) {
        if (withAlpha) {
            return String.format(Locale.US, "#%08X", color);
        }
        return String.format(Locale.US, "#%06X", color & 0xFFFFFF);
    }
}
