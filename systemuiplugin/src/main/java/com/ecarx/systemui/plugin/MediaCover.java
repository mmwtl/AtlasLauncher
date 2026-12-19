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

    MediaCover(ImageView cover, BarIcons.IconDrawable note, int padding) {
        this.cover = cover;
        this.note = note;
        this.padding = padding;
    }

    void update(MediaSessionTracker.Snapshot next) {
        if (next != null && next.artwork != null) {
            coverUri = null;
            cover.setPadding(0, 0, 0, 0);
            cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cover.setImageBitmap(next.artwork);
            return;
        }
        Uri uri = next == null || TextUtils.isEmpty(next.artworkUri) ? null : Uri.parse(next.artworkUri);
        if (uri != null && uri.equals(coverUri)) return;
        coverUri = null;
        cover.setPadding(padding, padding, padding, padding);
        cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
        cover.setImageDrawable(note);
        if (uri == null || !"content".equals(uri.getScheme())
                || !MediaSessionTracker.AUTHORITY.equals(uri.getAuthority())) return;
        coverUri = uri;
        ForkJoinPool.commonPool().execute(() -> {
            try (InputStream stream = cover.getContext().getContentResolver().openInputStream(uri)) {
                Bitmap bitmap = BitmapFactory.decodeStream(stream);
                cover.post(() -> {
                    if (uri.equals(coverUri) && bitmap != null) {
                        cover.setPadding(0, 0, 0, 0);
                        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        cover.setImageBitmap(bitmap);
                    }
                });
            } catch (IOException | RuntimeException ignored) {
                // Source changed or the widget no longer has a cover.
            }
        });
    }
}
