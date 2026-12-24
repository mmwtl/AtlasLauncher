package com.mmwtl.atlaslauncher;

import com.mmwtl.bars.BarOptions;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Storage, monochrome PNG normalization, and preview rendering for user-imported bottom bar icons.
 * Each imported PNG/WebP is validated to have transparent background, tightly cropped into a square
 * 192x192 white-mask PNG, and served read-only to {@code com.android.systemui} via {@link ThemeProvider}.
 */
final class BarCustomIcons {
    static final int NORMALIZED_SIZE_PX = 192;
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final int MAX_DECODE_DIM = 1024;
    private static final int VISIBLE_ALPHA = 16;
    private static final int TRANSPARENT_ALPHA = 240;
    private static final String DIR_NAME = "bar_icons";
    private static final String INDEX_NAME = "index.json";
    private static final String DEFAULT_NAME = "Своя иконка";
    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };
    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(24);

    static final class Entry {
        final String token;
        final String id;
        final String name;

        Entry(String token, String name) {
            this.token = token;
            this.id = BarOptions.customIconId(token);
            this.name = cleanName(name);
        }
    }

    static final class Imported {
        final File tempFile;
        final String name;
        final Bitmap bitmap;

        Imported(File tempFile, String name, Bitmap bitmap) {
            this.tempFile = tempFile;
            this.name = cleanName(name);
            this.bitmap = bitmap;
        }

        void discard() {
            //noinspection ResultOfMethodCallIgnored
            tempFile.delete();
        }
    }

    static final class ImportException extends IOException {
        ImportException(String userMessage) {
            super(userMessage);
        }
    }

    private BarCustomIcons() {
    }

    static File dir(Context context) {
        return new File(context.getFilesDir(), DIR_NAME);
    }

    static File file(Context context, String token) {
        String valid = BarOptions.validCustomIconToken(token);
        if (valid == null || context == null) return null;
        File f = new File(dir(context), valid + ".png");
        return f.isFile() ? f : null;
    }

    static boolean exists(Context context, String id) {
        String token = BarOptions.customIconToken(id);
        return token != null && file(context, token) != null;
    }

    static boolean isSupportedHeader(byte[] header, int len) {
        if (header == null || len < 8) return false;
        boolean png = true;
        for (int i = 0; i < PNG_SIGNATURE.length; i++) {
            if (header[i] != PNG_SIGNATURE[i]) {
                png = false;
                break;
            }
        }
        if (png) return true;
        return len >= 12
                && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P';
    }

    static String cleanName(String raw) {
        if (raw == null) return DEFAULT_NAME;
        String trimmed = raw.trim();
        int slash = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
        if (slash >= 0) trimmed = trimmed.substring(slash + 1).trim();
        String lower = trimmed.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".png")) trimmed = trimmed.substring(0, trimmed.length() - 4).trim();
        else if (lower.endsWith(".webp")) trimmed = trimmed.substring(0, trimmed.length() - 5).trim();
        if (trimmed.isEmpty()) return DEFAULT_NAME;
        if (trimmed.length() > 40) trimmed = trimmed.substring(0, 40).trim();
        return trimmed.isEmpty() ? DEFAULT_NAME : trimmed;
    }

    static Imported read(Context context, Uri uri) throws IOException {
        if (uri == null || !"content".equals(uri.getScheme())) {
            throw new ImportException("Не удалось открыть файл");
        }
        String name = displayName(context, uri);
        File rawTemp = File.createTempFile("bar-icon-src-", ".tmp", context.getCacheDir());
        File outTemp = File.createTempFile("bar-icon-", ".png", context.getCacheDir());
        Bitmap decoded = null;
        try {
            byte[] header = new byte[12];
            int headerRead = 0;
            try (InputStream input = context.getContentResolver().openInputStream(uri);
                 FileOutputStream out = new FileOutputStream(rawTemp)) {
                if (input == null) throw new ImportException("Не удалось открыть файл");
                byte[] buffer = new byte[16384];
                int total = 0;
                for (int count; (count = input.read(buffer)) != -1; ) {
                    if (headerRead < header.length) {
                        int copy = Math.min(count, header.length - headerRead);
                        System.arraycopy(buffer, 0, header, headerRead, copy);
                        headerRead += copy;
                    }
                    total += count;
                    if (total > MAX_BYTES) {
                        throw new ImportException("Файл больше 8 МБ");
                    }
                    out.write(buffer, 0, count);
                }
            }
            if (!isSupportedHeader(header, headerRead)) {
                throw new ImportException("Поддерживаются только PNG и WebP");
            }

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(rawTemp.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw new ImportException("Не удалось прочитать изображение");
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            int sample = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / sample > MAX_DECODE_DIM) sample *= 2;
            opts.inSampleSize = sample;
            decoded = BitmapFactory.decodeFile(rawTemp.getAbsolutePath(), opts);
            if (decoded == null) {
                throw new ImportException("Не удалось декодировать изображение");
            }

            Bitmap normalized = normalizeToMonochromeMask(decoded);
            try (FileOutputStream out = new FileOutputStream(outTemp)) {
                if (!normalized.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw new ImportException("Не удалось сохранить иконку");
                }
            }
            return new Imported(outTemp, name, normalized);
        } catch (IOException | RuntimeException error) {
            //noinspection ResultOfMethodCallIgnored
            outTemp.delete();
            throw error;
        } finally {
            if (decoded != null) decoded.recycle();
            //noinspection ResultOfMethodCallIgnored
            rawTemp.delete();
        }
    }

    private static Bitmap normalizeToMonochromeMask(Bitmap src) throws ImportException {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] pixels = new int[w * h];
        src.getPixels(pixels, 0, w, 0, 0, w, h);

        int minX = w;
        int minY = h;
        int maxX = -1;
        int maxY = -1;
        boolean hasTransparent = false;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int alpha = (pixels[row + x] >>> 24) & 0xFF;
                if (alpha < TRANSPARENT_ALPHA) hasTransparent = true;
                if (alpha < VISIBLE_ALPHA) continue;
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
            }
        }
        if (maxX < minX || maxY < minY) {
            throw new ImportException("Изображение пустое");
        }
        if (!hasTransparent) {
            throw new ImportException("Нужен PNG или WebP с прозрачным фоном");
        }

        int cw = maxX - minX + 1;
        int ch = maxY - minY + 1;
        int side = Math.max(cw, ch);
        float scale = NORMALIZED_SIZE_PX / (float) side;
        float dw = cw * scale;
        float dh = ch * scale;
        float left = (NORMALIZED_SIZE_PX - dw) / 2f;
        float top = (NORMALIZED_SIZE_PX - dh) / 2f;

        Bitmap out = Bitmap.createBitmap(NORMALIZED_SIZE_PX, NORMALIZED_SIZE_PX, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(src, new Rect(minX, minY, maxX + 1, maxY + 1),
                new RectF(left, top, left + dw, top + dh), paint);

        int[] outPx = new int[NORMALIZED_SIZE_PX * NORMALIZED_SIZE_PX];
        out.getPixels(outPx, 0, NORMALIZED_SIZE_PX, 0, 0, NORMALIZED_SIZE_PX, NORMALIZED_SIZE_PX);
        for (int i = 0; i < outPx.length; i++) {
            int alpha = (outPx[i] >>> 24) & 0xFF;
            outPx[i] = alpha == 0 ? 0 : (alpha << 24) | 0x00FFFFFF;
        }
        out.setPixels(outPx, 0, NORMALIZED_SIZE_PX, 0, 0, NORMALIZED_SIZE_PX, NORMALIZED_SIZE_PX);
        return out;
    }

    static synchronized Entry save(Context context, Imported imported) {
        if (context == null || imported == null || !imported.tempFile.isFile()) return null;
        File directory = dir(context);
        if (!directory.isDirectory() && !directory.mkdirs()) return null;
        List<Entry> existing = list(context);
        String token = UUID.randomUUID().toString();
        File target = new File(directory, token + ".png");
        if (!moveFile(imported.tempFile, target)) return null;

        Entry entry = new Entry(token, imported.name);
        List<Entry> entries = new ArrayList<>();
        entries.add(entry);
        for (Entry prev : existing) {
            if (!token.equals(prev.token)) entries.add(prev);
        }
        writeIndex(directory, entries);
        if (imported.bitmap != null && !imported.bitmap.isRecycled()) {
            CACHE.put(token, imported.bitmap);
        }
        return entry;
    }

    static synchronized List<Entry> list(Context context) {
        List<Entry> result = new ArrayList<>();
        if (context == null) return result;
        File directory = dir(context);
        if (!directory.isDirectory()) return result;

        List<String> seen = new ArrayList<>();
        File indexFile = new File(directory, INDEX_NAME);
        if (indexFile.isFile()) {
            try {
                String text = readText(indexFile);
                JSONArray array = new JSONArray(text);
                for (int i = 0; i < array.length(); i++) {
                    JSONObject obj = array.optJSONObject(i);
                    if (obj == null) continue;
                    String token = BarOptions.validCustomIconToken(obj.optString("token", ""));
                    if (token == null || seen.contains(token)) continue;
                    if (!new File(directory, token + ".png").isFile()) continue;
                    seen.add(token);
                    result.add(new Entry(token, obj.optString("name", DEFAULT_NAME)));
                }
            } catch (IOException | JSONException ignored) {
            }
        }

        File[] files = directory.listFiles();
        if (files != null) {
            Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            for (File f : files) {
                String name = f.getName();
                if (!name.endsWith(".png")) continue;
                String token = BarOptions.validCustomIconToken(name.substring(0, name.length() - 4));
                if (token == null || seen.contains(token)) continue;
                seen.add(token);
                result.add(new Entry(token, DEFAULT_NAME));
            }
        }
        return result;
    }

    static synchronized boolean delete(Context context, SharedPreferences prefs, String token) {
        String valid = BarOptions.validCustomIconToken(token);
        if (context == null || valid == null) return false;
        File directory = dir(context);
        File target = new File(directory, valid + ".png");
        boolean removed = target.delete();
        CACHE.remove(valid);

        List<Entry> remaining = new ArrayList<>();
        for (Entry entry : list(context)) {
            if (!valid.equals(entry.token)) remaining.add(entry);
        }
        if (directory.isDirectory()) writeIndex(directory, remaining);

        if (prefs != null) {
            String fullId = BarOptions.customIconId(valid);
            SharedPreferences.Editor edit = prefs.edit();
            boolean changed = false;
            for (String action : BarOptions.ACTIONS) {
                String key = BarOptions.icon(action);
                if (fullId.equals(prefs.getString(key, ""))) {
                    edit.remove(key);
                    changed = true;
                }
            }
            for (String key : new String[]{
                    SystemUiBarsConfig.BOTTOM_SHORTCUT_NAV_ICON,
                    SystemUiBarsConfig.BOTTOM_SHORTCUT_MUSIC_ICON,
                    SystemUiBarsConfig.BOTTOM_SHORTCUT_CUSTOM_ICON,
                    SystemUiBarsConfig.BOTTOM_SHORTCUT_CUSTOM2_ICON,
                    SystemUiBarsConfig.BOTTOM_SHORTCUT_CUSTOM3_ICON
            }) {
                if (fullId.equals(prefs.getString(key, ""))) {
                    edit.remove(key);
                    changed = true;
                }
            }
            if (changed) edit.apply();
        }
        return removed;
    }

    static String labelFor(Context context, String id) {
        String token = BarOptions.customIconToken(id);
        if (token == null || context == null) return null;
        for (Entry entry : list(context)) {
            if (token.equals(entry.token)) return entry.name;
        }
        return file(context, token) != null ? DEFAULT_NAME : null;
    }

    static Bitmap load(Context context, String idOrToken) {
        if (context == null || idOrToken == null) return null;
        String token = BarOptions.customIconToken(idOrToken);
        if (token == null) token = BarOptions.validCustomIconToken(idOrToken);
        if (token == null) return null;
        Bitmap cached = CACHE.get(token);
        if (cached != null && !cached.isRecycled()) return cached;
        File f = file(context, token);
        if (f == null) return null;
        Bitmap bitmap = BitmapFactory.decodeFile(f.getAbsolutePath());
        if (bitmap != null) CACHE.put(token, bitmap);
        return bitmap;
    }

    static Drawable preview(Context context, String idOrToken, int color) {
        Bitmap bitmap = load(context, idOrToken);
        return bitmap == null ? null : previewBitmap(bitmap, color);
    }

    static Drawable previewBitmap(Bitmap bitmap, int color) {
        return new MaskDrawable(bitmap, color);
    }

    private static final class MaskDrawable extends Drawable {
        private final Bitmap bitmap;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF dst = new RectF();

        MaskDrawable(Bitmap bitmap, int color) {
            this.bitmap = bitmap;
            paint.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
        }

        @Override
        public void draw(Canvas canvas) {
            if (bitmap == null || bitmap.isRecycled()) return;
            Rect b = getBounds();
            int size = Math.min(b.width(), b.height());
            if (size <= 0) return;
            float u = size / 24f;
            float ox = b.exactCenterX() - 12f * u;
            float oy = b.exactCenterY() - 12f * u;
            dst.set(ox + 3f * u, oy + 3f * u, ox + 21f * u, oy + 21f * u);
            canvas.drawBitmap(bitmap, null, dst, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static String displayName(Context context, Uri uri) {
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                return cleanName(cursor.getString(0));
            }
        } catch (RuntimeException ignored) {
        }
        return DEFAULT_NAME;
    }

    private static boolean moveFile(File src, File dst) {
        if (src.renameTo(dst)) return true;
        try (InputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) != -1; ) out.write(buf, 0, n);
            //noinspection ResultOfMethodCallIgnored
            src.delete();
            return true;
        } catch (IOException error) {
            //noinspection ResultOfMethodCallIgnored
            dst.delete();
            return false;
        }
    }

    private static void writeIndex(File directory, List<Entry> entries) {
        JSONArray array = new JSONArray();
        for (Entry entry : entries) {
            JSONObject obj = new JSONObject();
            try {
                obj.put("token", entry.token);
                obj.put("name", entry.name);
                array.put(obj);
            } catch (JSONException ignored) {
            }
        }
        File temp = new File(directory, INDEX_NAME + ".tmp");
        File target = new File(directory, INDEX_NAME);
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(array.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException error) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return;
        }
        if (!temp.renameTo(target)) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            //noinspection ResultOfMethodCallIgnored
            temp.renameTo(target);
        }
    }

    private static String readText(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] data = new byte[(int) Math.min(file.length(), 256 * 1024)];
            int offset = 0;
            while (offset < data.length) {
                int n = in.read(data, offset, data.length - offset);
                if (n < 0) break;
                offset += n;
            }
            return new String(data, 0, offset, StandardCharsets.UTF_8);
        }
    }
}
