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
    private int iconTint;
    private MediaSessionTracker.Snapshot track;

    MediaCover(ImageView cover, BarIcons.IconDrawable note, int padding) {
        this.cover = cover;
        this.note = note;
        this.padding = padding;
    }

    // AtlasMediaWidget PlayerIconStyle.CURATED. Resolve by name because resource
    // IDs belong to the installed widget build and can change between versions.
    static String playerLogo(String packageName) {
        return switch (packageName) {
            case "com.aimp.player" -> "ic_player_aimp";
            case "com.foobar2000.foobar2000" -> "ic_player_foobar2000";
            case "ru.mts.music.android" -> "ic_player_kionmusic";
            case "com.badmanners.murglar2" -> "ic_player_murglar";
            case "in.krosbits.musicolet" -> "ic_player_musicolet";
            case "com.maxmpz.audioplayer" -> "ic_player_poweramp";
            case "io.stellio.music" -> "ic_player_stellio";
            case "ru.chan.music" -> "ic_player_wavesofsound";
            case "ru.yandex.music" -> "ic_player_yandexmusic";
            case "ru.yandex.radio" -> "ic_player_yandexradio";
            case "com.zvooq.openplay" -> "ic_player_zvuk";
            case "com.apple.android.music" -> "ic_player_applemusic";
            case "com.audible.application" -> "ic_player_audible";
            case "fm.castbox.audiobook.radio.podcast" -> "ic_player_castbox";
            case "deezer.android.app" -> "ic_player_deezer";
            case "org.xbmc.kodi" -> "ic_player_kodi";
            case "com.plexapp.android" -> "ic_player_plex";
            case "au.com.shiftyjelly.pocketcasts" -> "ic_player_pocketcasts";
            case "com.bambuna.podcastaddict" -> "ic_player_podcastaddict";
            case "com.soundcloud.android" -> "ic_player_soundcloud";
            case "com.spotify.music" -> "ic_player_spotify";
            case "com.aspiro.tidal" -> "ic_player_tidal";
            case "com.uma.musicvk" -> "ic_player_vkmusic";
            case "com.vkontakte.android" -> "ic_player_vk";
            case "org.videolan.vlc" -> "ic_player_vlc";
            case "com.google.android.apps.youtube.music" -> "ic_player_youtubemusic";
            default -> null;
        };
    }

    void setIconTint(int color) {
        iconTint = color;
        if (!originalIcon && iconPackage != null && cover.getDrawable() != note) {
            cover.getDrawable().setTint(color);
        }
    }

    void showPlayerIcon(String packageName, boolean original) {
        if (packageName.equals(iconPackage) && original == originalIcon) return;
        update(null);
        String logo = original ? null : playerLogo(packageName);
        if (!original && logo == null) return;
        iconPackage = packageName;
        originalIcon = original;
        PackageManager pm = cover.getContext().getPackageManager();
        ForkJoinPool.commonPool().execute(() -> {
            try {
                Drawable icon;
                if (original) {
                    icon = pm.getApplicationIcon(packageName);
                } else {
                    String widget = MediaSessionTracker.MEDIA_WIDGET_PACKAGE;
                    Resources resources = pm.getResourcesForApplication(widget);
                    int id = resources.getIdentifier(logo, "drawable", widget);
                    if (id == 0) return;
                    icon = resources.getDrawable(id, null).mutate();
                }
                cover.post(() -> {
                    if (!packageName.equals(iconPackage) || original != originalIcon) return;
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
