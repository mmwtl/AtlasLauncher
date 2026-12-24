package com.ecarx.systemui.plugin;

import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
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
    private String iconPackage;
    private boolean originalIcon;
    private int iconResId;
    private int iconTint;
    private MediaSessionTracker.Snapshot track;

    MediaCover(ImageView cover, BarIcons.IconDrawable note, int padding) {
        this.cover = cover;
        this.note = note;
        this.padding = padding;
    }

    void setIconTint(int color) {
        iconTint = color;
        if (!originalIcon && iconPackage != null && cover.getDrawable() != note) {
            cover.getDrawable().setTint(color);
        }
    }

    void showPlayerIcon(String packageName, boolean original, int playerIconResId) {
        int id = original ? 0 : playerIconResId;
        if (packageName.equals(iconPackage) && original == originalIcon && id == iconResId) return;
        update(null);
        if (!original && id == 0) return;
        iconPackage = packageName;
        originalIcon = original;
        iconResId = id;
        PackageManager pm = cover.getContext().getPackageManager();
        ForkJoinPool.commonPool().execute(() -> {
            try {
                Drawable icon;
                if (original) {
                    icon = pm.getApplicationIcon(packageName);
                } else {
                    String widget = MediaSessionTracker.MEDIA_WIDGET_PACKAGE;
                    Resources resources = pm.getResourcesForApplication(widget);
                    if (!widget.equals(resources.getResourcePackageName(id))
                            || !"drawable".equals(resources.getResourceTypeName(id))) return;
                    icon = resources.getDrawable(id, null).mutate();
                }
                cover.post(() -> {
                    if (!packageName.equals(iconPackage) || original != originalIcon || id != iconResId) return;
                    if (!original) icon.setTint(iconTint);
                    cover.setImageDrawable(icon);
                });
            } catch (PackageManager.NameNotFoundException | Resources.NotFoundException | SecurityException ignored) {
                // Keep the globe if the player or widget resource is unavailable.
            }
        });
    }

    void update(MediaSessionTracker.Snapshot next) {
        iconPackage = null;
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
