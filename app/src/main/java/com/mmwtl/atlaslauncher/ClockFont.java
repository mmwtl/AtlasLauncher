package com.mmwtl.atlaslauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.LruCache;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

/** A picker grant may expire as soon as the settings close. Keep a validated private copy instead. */
final class ClockFont {
    static final String FILE = "clock_font_file";
    static final String NAME = "clock_font_name";
    private static final LruCache<String, Typeface> CACHE = new LruCache<>(6);
    private static final int MAX_BYTES = 16 * 1024 * 1024;

    final File file;
    final String name;
    final Typeface face;

    private ClockFont(File file, String name, Typeface face) {
        this.file = file;
        this.name = name;
        this.face = face;
    }

    private static File local(Context context, String token) {
        return new File(context.getFilesDir(), "clock-" + token);
    }

    static Typeface load(Context context, String token) {
        if (token == null || !token.matches("[0-9a-f-]{36}")) return null;
        Typeface cached = CACHE.get(token);
        if (cached != null) return cached;
        File file = local(context, token);
        if (!file.isFile()) return null;
        try {
            Typeface face = new Typeface.Builder(file).build();
            if (face != null) CACHE.put(token, face);
            return face;
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    private static String displayName(Context context, Uri uri) {
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getString(0);
        } catch (RuntimeException ignored) {
            // Some file managers only implement openFile.
        }
        return "Свой шрифт";
    }

    static ClockFont read(Context context, Uri uri) throws IOException {
        if (!"content".equals(uri.getScheme())) throw new IOException("Expected a content URI");
        String name = displayName(context, uri);
        File temp = File.createTempFile("clock-", ".tmp", context.getCacheDir());
        try {
            try (InputStream input = context.getContentResolver().openInputStream(uri);
                 FileOutputStream out = new FileOutputStream(temp)) {
                if (input == null) throw new IOException("Cannot open font");
                byte[] buffer = new byte[16384];
                int total = 0;
                for (int count; (count = input.read(buffer)) != -1; ) {
                    total += count;
                    if (total > MAX_BYTES) throw new IOException("Font exceeds 16 MiB");
                    out.write(buffer, 0, count);
                }
            }
            try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.FileInputStream(temp))) {
                int header = in.readInt();
                if (header != 0x00010000 && header != 0x4f54544f && header != 0x74727565)
                    throw new IOException("Expected TrueType or OpenType");
            }
            Typeface face = new Typeface.Builder(temp).build();
            if (face == null) throw new IOException("Invalid font");
            return new ClockFont(temp, name, face);
        } catch (IOException | RuntimeException error) {
            temp.delete();
            throw error;
        }
    }

    static boolean replace(Context context, SharedPreferences prefs, int id, ClockFont font) {
        String key = BuiltInWidgets.key(FILE, id);
        String label = BuiltInWidgets.key(NAME, id);
        String old = prefs.getString(key, null);
        SharedPreferences.Editor edit = prefs.edit();
        if (font == null) {
            edit.remove(key).remove(label);
        } else {
            String token = UUID.randomUUID().toString();
            if (!font.file.renameTo(local(context, token))) return false;
            CACHE.put(token, font.face);
            edit.putString(key, token).putString(label, font.name);
        }
        edit.apply();
        if (old != null && old.matches("[0-9a-f-]{36}") && !prefs.getAll().containsValue(old)) {
            CACHE.remove(old);
            local(context, old).delete();
        }
        return true;
    }
}
