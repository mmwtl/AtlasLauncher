package com.ecarx.systemui.plugin;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.text.TextUtils;
import android.widget.ImageView;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ForkJoinPool;

final class MediaCover {
    private final ImageView cover;
    private final BarIcons.IconDrawable note;
    private final int padding;
    private Uri coverUri;
    private MediaSessionTracker.Snapshot track;

    MediaCover(ImageView cover, BarIcons.IconDrawable note, int padding) {
        this.cover = cover;
        this.note = note;
        this.padding = padding;
    }

    private String sourcePackage;

    void showSource(String packageName) {
        if (packageName != null && packageName.equals(sourcePackage)) return;
        update(null);
        if (TextUtils.isEmpty(packageName)) return;
        try {
            cover.setImageDrawable(cover.getContext().getPackageManager().getApplicationIcon(packageName));
            sourcePackage = packageName;
        } catch (android.content.pm.PackageManager.NameNotFoundException | SecurityException ignored) {
            // Keep the note for sources without a visible package.
        }
    }

    void update(MediaSessionTracker.Snapshot next) {
        sourcePackage = null;
        boolean sameTrack = track != null && next != null
                && TextUtils.equals(track.title, next.title)
                && TextUtils.equals(track.artist, next.artist)
                && TextUtils.equals(track.source, next.source)
                && TextUtils.equals(track.packageName, next.packageName);
        track = next;
        if (next != null && next.artwork != null) {
            coverUri = null;
            showBitmap(next.artwork);
            return;
        }
        Uri uri = next == null || TextUtils.isEmpty(next.artworkUri) ? null : Uri.parse(next.artworkUri);
        if (uri == null || !"content".equals(uri.getScheme())
                || !MediaSessionTracker.AUTHORITY.equals(uri.getAuthority())) {
            coverUri = null;
            showNote();
            return;
        }
        if (uri.equals(coverUri)) return;
        if (!sameTrack) showNote();
        coverUri = uri;
        ForkJoinPool.commonPool().execute(() -> {
            Bitmap decoded = null;
            try (InputStream stream = cover.getContext().getContentResolver().openInputStream(uri)) {
                decoded = BitmapFactory.decodeStream(stream);
            } catch (IOException | RuntimeException ignored) {
                // A newer revision may have replaced this URI.
            }
            Bitmap bitmap = decoded;
            cover.post(() -> {
                if (uri != coverUri) return;
                if (bitmap == null) {
                    coverUri = null; // Retry on the next state update.
                    return;
                }
                showBitmap(bitmap);
            });
        });
    }

    private void showBitmap(Bitmap bitmap) {
        cover.setPadding(0, 0, 0, 0);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setImageBitmap(bitmap);
    }

    private void showNote() {
        cover.setPadding(padding, padding, padding, padding);
        cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
        cover.setImageDrawable(note);
    }
}
