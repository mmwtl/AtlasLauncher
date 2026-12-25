package com.ecarx.systemui.plugin;

import com.mmwtl.bars.BarOptions;
import com.mmwtl.bars.CarShortcutIcons;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.util.Log;
import android.util.LruCache;

import java.io.InputStream;

/**
 * Pure-Canvas geometric icons for the custom status bar and navigation bar.
 * Avoids APK resource ID lookups inside {@code com.android.systemui} so rendering never breaks
 * regardless of how {@code PathClassLoader} resolves plugin resources.
 */
final class BarIcons {
    // AtlasDim MdiIcons: car-seat and weather-partly-cloudy from Pictogrammers
    // @mdi/svg 7.4.47 (Apache 2.0). Converted the 24x24 contours to Android paths.
    private static final Path CAR_SEAT = cabinPath();

    private static Path cabinPath() {
        Path p = new Path();
        p.moveTo(7, 18);
        p.cubicTo(7, 18, 4, 10, 4, 6);
        p.cubicTo(4, 2, 6, 2, 6, 2);
        p.lineTo(7, 2);
        p.cubicTo(7, 2, 8, 2, 8, 3);
        p.cubicTo(8, 4, 7, 4, 7, 6);
        p.cubicTo(7, 8, 10, 10, 10, 13);
        p.cubicTo(10, 16, 7, 18, 7, 18);
        p.close();
        p.moveTo(12, 17);
        p.cubicTo(11, 17, 8, 19.5f, 8, 19.5f);
        p.cubicTo(7.7f, 19.7f, 7.8f, 20, 8, 20.3f);
        p.cubicTo(8, 20.3f, 9, 22.1f, 11, 22.1f);
        p.lineTo(17, 22.1f);
        p.cubicTo(18.1f, 22.1f, 19, 21.2f, 19, 20.1f);
        p.lineTo(19, 19.1f);
        p.cubicTo(19, 18, 18.1f, 17.1f, 17, 17.1f);
        p.lineTo(12, 17.1f);
        p.close();
        return p;
    }

    private static final Path PARTLY_CLOUDY = outsidePath();

    private static Path outsidePath() {
        Path p = new Path();
        p.moveTo(12.74f, 5.47f);
        p.cubicTo(15.1f, 6.5f, 16.35f, 9.03f, 15.92f, 11.46f);
        p.cubicTo(17.19f, 12.56f, 18, 14.19f, 18, 16);
        p.lineTo(18, 16.17f);
        p.cubicTo(18.31f, 16.06f, 18.65f, 16, 19, 16);
        p.cubicTo(20.657f, 16, 22, 17.343f, 22, 19);
        p.cubicTo(22, 20.657f, 20.657f, 22, 19, 22);
        p.lineTo(6, 22);
        p.cubicTo(3.791f, 22, 2, 20.209f, 2, 18);
        p.cubicTo(2, 15.791f, 3.791f, 14, 6, 14);
        p.lineTo(6.27f, 14);
        p.cubicTo(5, 12.45f, 4.6f, 10.24f, 5.5f, 8.26f);
        p.cubicTo(6.72f, 5.5f, 9.97f, 4.24f, 12.74f, 5.47f);
        p.close();
        p.moveTo(11.93f, 7.3f);
        p.cubicTo(10.16f, 6.5f, 8.09f, 7.31f, 7.31f, 9.07f);
        p.cubicTo(6.85f, 10.09f, 6.93f, 11.22f, 7.41f, 12.13f);
        p.cubicTo(8.5f, 10.83f, 10.16f, 10, 12, 10);
        p.cubicTo(12.7f, 10, 13.38f, 10.12f, 14, 10.34f);
        p.cubicTo(13.94f, 9.06f, 13.18f, 7.86f, 11.93f, 7.3f);
        p.close();
        p.moveTo(13.55f, 3.64f);
        p.cubicTo(13, 3.4f, 12.45f, 3.23f, 11.88f, 3.12f);
        p.lineTo(14.37f, 1.82f);
        p.lineTo(15.27f, 4.71f);
        p.cubicTo(14.76f, 4.29f, 14.19f, 3.93f, 13.55f, 3.64f);
        p.close();
        p.moveTo(6.09f, 4.44f);
        p.cubicTo(5.6f, 4.79f, 5.17f, 5.19f, 4.8f, 5.63f);
        p.lineTo(4.91f, 2.82f);
        p.lineTo(7.87f, 3.5f);
        p.cubicTo(7.25f, 3.71f, 6.65f, 4.03f, 6.09f, 4.44f);
        p.close();
        p.moveTo(18, 9.71f);
        p.cubicTo(17.91f, 9.12f, 17.78f, 8.55f, 17.59f, 8);
        p.lineTo(19.97f, 9.5f);
        p.lineTo(17.92f, 11.73f);
        p.cubicTo(18.03f, 11.08f, 18.05f, 10.4f, 18, 9.71f);
        p.close();
        p.moveTo(3.04f, 11.3f);
        p.cubicTo(3.11f, 11.9f, 3.24f, 12.47f, 3.43f, 13);
        p.lineTo(1.06f, 11.5f);
        p.lineTo(3.1f, 9.28f);
        p.cubicTo(3, 9.93f, 2.97f, 10.61f, 3.04f, 11.3f);
        p.close();
        p.moveTo(19, 18);
        p.lineTo(16, 18);
        p.lineTo(16, 16);
        p.cubicTo(16, 13.791f, 14.209f, 12, 12, 12);
        p.cubicTo(9.791f, 12, 8, 13.791f, 8, 16);
        p.lineTo(6, 16);
        p.cubicTo(4.895f, 16, 4, 16.895f, 4, 18);
        p.cubicTo(4, 19.105f, 4.895f, 20, 6, 20);
        p.lineTo(19, 20);
        p.cubicTo(19.552f, 20, 20, 19.552f, 20, 19);
        p.cubicTo(20, 18.448f, 19.552f, 18, 19, 18);
        p.close();
        return p;
    }

    enum Kind {
        BACK,
        HOME, HOME_SOLID, FAN,
        RECENTS,
        ALL_APPS,
        CAR_SETTINGS,
        NAV,
        MUSIC,
        SOURCE_BT, SOURCE_RADIO, SOURCE_USB, SOURCE_ONLINE, SOURCE_PROJECTION,
        SHORTCUT,
        PHONE,
        RADIO,
        CARPLAY_MONO,
        ANDROID_AUTO_MONO,
        CAMERA_360_DIGITS,
        CAMERA_360,
        CAMERA,
        VIDEO,
        MESSAGES,
        BROWSER,
        MAP,
        BOLT,
        MIC,
        RADAR,
        SPEED,
        WHEEL,
        FUEL,
        WEATHER,
        SUN,
        MOON,
        BOOK,
        HEADPHONES,
        FOLDER,
        WRENCH,
        GRID,
        CLIMATE,
        VOL_DOWN,
        VOL_UP,
        TEMP_DOWN,
        TEMP_UP,
        TEMP_CHEVRON_DOWN,
        TEMP_CHEVRON_UP,
        VOLUME,
        VOLUME_MUTE,
        BELL,
        WIFI,
        HOTSPOT,
        WPC,
        WPC_IDLE, WPC_OFF,
        WPC_FAST,
        WPC_FULL,
        WPC_ERROR,
        USB,
        GPS,
        OUTSIDE, CABIN, FRONT_AIR, WINDSHIELD, REAR_HEAT, DRIVER_HEAT, PASSENGER_HEAT,
        REAR_LEFT_HEAT, REAR_RIGHT_HEAT,
        BLUETOOTH,
        NETWORK,
        SETTINGS,
        CARPLAY,
        ANDROID_AUTO,
        MEDIA_PLAY,
        MEDIA_PAUSE,
        MEDIA_PREV,
        MEDIA_NEXT
    }

    private static final LruCache<String, Bitmap> CUSTOM_CACHE = new LruCache<>(16);

    private BarIcons() {
    }

    static Bitmap loadCustomIcon(Context context, String iconId) {
        String token = BarOptions.customIconToken(iconId);
        if (token == null || context == null) return null;
        Bitmap cached = CUSTOM_CACHE.get(token);
        if (cached != null && !cached.isRecycled()) return cached;
        Uri uri = Uri.parse("content://" + BarConfig.AUTHORITY + "/" + BarOptions.CUSTOM_ICON_PATH + "/" + token);
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            Bitmap bitmap = BitmapFactory.decodeStream(in);
            if (bitmap != null && bitmap.getWidth() > 0 && bitmap.getHeight() > 0) {
                CUSTOM_CACHE.put(token, bitmap);
                return bitmap;
            }
        } catch (Throwable error) {
            Log.d(SystemActions.TAG, "Custom bar icon unavailable: " + token + " (" + error.getMessage() + ")");
        }
        return null;
    }

    static IconDrawable of(Kind kind, int color) {
        return new IconDrawable(kind, color);
    }

    static Kind shortcutKind(String iconId, Kind fallback) {
        if (iconId == null || iconId.isEmpty()) return fallback;
        switch (iconId) {
            case "home_outline": return Kind.HOME;
            case "home_solid": return Kind.HOME_SOLID;
            case "fan_outline": return Kind.CLIMATE;
            case "fan": return Kind.FAN;
            case "nav": return Kind.NAV;
            case "music": return Kind.MUSIC;
            case "phone": return Kind.PHONE;
            case "radio": return Kind.RADIO;
            case "carplay": return Kind.CARPLAY_MONO;
            case "android_auto": return Kind.ANDROID_AUTO_MONO;
            case "car": return Kind.CAMERA_360_DIGITS;
            case "camera_360": return Kind.CAMERA_360;
            case "camera": return Kind.CAMERA;
            case "video": return Kind.VIDEO;
            case "messages": return Kind.MESSAGES;
            case "browser": return Kind.BROWSER;
            case "map": return Kind.MAP;
            case "bolt": return Kind.BOLT;
            case "mic": return Kind.MIC;
            case "radar": return Kind.RADAR;
            case "speed": return Kind.SPEED;
            case "wheel": return Kind.WHEEL;
            case "fuel": return Kind.FUEL;
            case "weather": return Kind.WEATHER;
            case "sun": return Kind.SUN;
            case "moon": return Kind.MOON;
            case "book": return Kind.BOOK;
            case "headphones": return Kind.HEADPHONES;
            case "folder": return Kind.FOLDER;
            case "wrench": return Kind.WRENCH;
            case "grid": return Kind.GRID;
            case "star": return Kind.SHORTCUT;
            default: return fallback;
        }
    }

    static final class IconDrawable extends Drawable {
        private Kind kind;
        private Bitmap customBitmap;
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private int cachedTintColor;
        private boolean hasCachedTint;
        private final Path path = new Path();
        private final RectF rect = new RectF();
        private int color;
        private int level = 4; // Used for Wi-Fi / network bars (0..4) or connected badge (1/0).
        private boolean enabled = true;
        // Only top-bar indicators use connection states. Popup rows keep their own icon styling.
        private ConnectivityHelper.InternetState internetState;
        private boolean accentBadge = false;
        private int badgeColor = 0xFF38BDF8;
        private boolean slashed = false;

        IconDrawable(Kind kind, int color) {
            this.kind = kind;
            this.color = color;
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
            fillPaint.setStyle(Paint.Style.FILL);
        }

        void setIconColor(int color) {
            if (this.color != color) {
                this.color = color;
                invalidateSelf();
            }
        }

        private String heatLevel;
        private boolean oemHeat;

        String heatLevel() {
            return heatLevel;
        }

        void setHeatLevel(String value) {
            heatLevel = value;
            invalidateSelf();
        }

        void setOemHeat(boolean value) {
            if (oemHeat != value) {
                oemHeat = value;
                invalidateSelf();
            }
        }

        private void drawHeatLevel(Canvas canvas, float u, float x, float baseline, float size) {
            fillPaint.setTextAlign(Paint.Align.CENTER);
            fillPaint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            fillPaint.setTextSize(size * u);
            canvas.drawText(heatLevel, x * u, baseline * u, fillPaint);
        }

        void setKind(Kind newKind) {
            if (newKind != null && (this.kind != newKind || this.customBitmap != null)) {
                this.kind = newKind;
                this.customBitmap = null;
                invalidateSelf();
            }
        }

        void setIcon(Kind newKind, Bitmap newCustomBitmap) {
            Kind resolved = newKind != null ? newKind : this.kind;
            if (this.kind != resolved || this.customBitmap != newCustomBitmap) {
                this.kind = resolved;
                this.customBitmap = newCustomBitmap;
                invalidateSelf();
            }
        }

        void setSlashed(boolean slashed) {
            if (this.slashed != slashed) {
                this.slashed = slashed;
                invalidateSelf();
            }
        }

        void setHotspotState(boolean enabled, int clients) {
            setConnectionState(enabled, clients, ConnectivityHelper.InternetState.UNKNOWN);
        }

        void setConnectionState(boolean enabled, boolean connected) {
            setConnectionState(enabled, connected ? 1 : 0, ConnectivityHelper.InternetState.UNKNOWN);
        }

        void setConnectionState(boolean enabled, int level, ConnectivityHelper.InternetState internet) {
            if (this.enabled == enabled && this.level == level && internetState == internet) return;
            this.enabled = enabled;
            this.level = level;
            internetState = internet;
            invalidateSelf();
        }

        private boolean connecting;
        private final Runnable nextFrame = this::invalidateSelf;

        void setConnecting(boolean value) {
            if (connecting == value) return;
            connecting = value;
            if (!value) unscheduleSelf(nextFrame);
            invalidateSelf();
        }

        void setSignalState(boolean enabled, int level, boolean accentBadge, int badgeColor) {
            boolean changed = this.enabled != enabled || this.level != level
                    || this.accentBadge != accentBadge || this.badgeColor != badgeColor;
            this.enabled = enabled;
            this.level = level;
            this.accentBadge = accentBadge;
            this.badgeColor = badgeColor;
            if (changed) invalidateSelf();
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int size = Math.min(b.width(), b.height());
            if (size <= 0) return;

            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float u = size / 24f; // 24x24 virtual viewport

            boolean indicator = internetState != null;
            boolean active = enabled && (!indicator || level != 0);
            int activeColor = active ? color : withAlpha(color, indicator ? 118 : 95);
            int mutedColor = withAlpha(color, 75);
            strokePaint.setColor(activeColor);
            strokePaint.setStrokeWidth(Math.max(1.5f, 2.1f * u));
            fillPaint.setColor(activeColor);

            canvas.save();
            canvas.translate(cx - 12f * u, cy - 12f * u);

            if (customBitmap != null && !customBitmap.isRecycled()) {
                if (!hasCachedTint || cachedTintColor != activeColor) {
                    bitmapPaint.setColorFilter(new PorterDuffColorFilter(activeColor, PorterDuff.Mode.SRC_IN));
                    cachedTintColor = activeColor;
                    hasCachedTint = true;
                }
                rect.set(3f * u, 3f * u, 21f * u, 21f * u);
                canvas.drawBitmap(customBitmap, null, rect, bitmapPaint);
            } else if (oemHeat && OemHeatIcons.draw(canvas, kind, heatLevel, size, activeColor, fillPaint)) {
                // Drawn by OemHeatIcons.
            } else switch (kind) {
                case BACK:
                    path.reset();
                    path.moveTo(15.5f * u, 5f * u);
                    path.lineTo(8.5f * u, 12f * u);
                    path.lineTo(15.5f * u, 19f * u);
                    canvas.drawPath(path, strokePaint);
                    break;

                case HOME_SOLID:
                    CarShortcutIcons.home(canvas, u, fillPaint, path);
                    break;
                case FAN:
                    CarShortcutIcons.fan(canvas, u, fillPaint, path);
                    break;
                case HOME:
                    CarShortcutIcons.homeOutline(canvas, u, strokePaint, path);
                    break;

                case RECENTS:
                    rect.set(5.5f * u, 5.5f * u, 18.5f * u, 18.5f * u);
                    canvas.drawRoundRect(rect, 3f * u, 3f * u, strokePaint);
                    break;

                case ALL_APPS:
                    float r = 1.85f * u;
                    for (int row = 0; row < 3; row++) {
                        for (int col = 0; col < 3; col++) {
                            canvas.drawCircle((6f + col * 6f) * u, (6f + row * 6f) * u, r, fillPaint);
                        }
                    }
                    break;

                case CAR_SETTINGS:
                    // Stock OneOS front-facing Geely car silhouette (ic_mycar):
                    // trapezoidal windshield, side mirror tabs, sculpted lower bumper & angled headlights.
                    strokePaint.setStrokeWidth(Math.max(1.5f, 1.7f * u));
                    path.reset();
                    // Continuous outer silhouette: left A-pillar -> roof -> right A-pillar -> right fender
                    // -> sculpted raised center bumper -> left fender -> beltline
                    path.moveTo(4.0f * u, 9.85f * u);
                    path.lineTo(5.8f * u, 6.6f * u);
                    path.quadTo(6.5f * u, 5.3f * u, 8.0f * u, 5.3f * u);
                    path.lineTo(16.0f * u, 5.3f * u);
                    path.quadTo(17.5f * u, 5.3f * u, 18.2f * u, 6.6f * u);
                    path.lineTo(20.0f * u, 9.85f * u);
                    path.quadTo(21.7f * u, 10.4f * u, 21.7f * u, 12.2f * u);
                    path.lineTo(21.7f * u, 17.55f * u);
                    path.quadTo(21.7f * u, 18.7f * u, 20.55f * u, 18.7f * u);
                    path.lineTo(19.45f * u, 18.7f * u);
                    path.quadTo(18.55f * u, 18.7f * u, 17.95f * u, 17.95f * u);
                    path.quadTo(17.25f * u, 17.1f * u, 16.2f * u, 17.1f * u);
                    path.lineTo(7.8f * u, 17.1f * u);
                    path.quadTo(6.75f * u, 17.1f * u, 6.05f * u, 17.95f * u);
                    path.quadTo(5.45f * u, 18.7f * u, 4.55f * u, 18.7f * u);
                    path.lineTo(3.45f * u, 18.7f * u);
                    path.quadTo(2.3f * u, 18.7f * u, 2.3f * u, 17.55f * u);
                    path.lineTo(2.3f * u, 12.2f * u);
                    path.quadTo(2.3f * u, 10.4f * u, 4.0f * u, 9.85f * u);
                    path.close();
                    // Horizontal hood / beltline + wing mirror stubs
                    path.moveTo(1.55f * u, 9.45f * u);
                    path.lineTo(4.0f * u, 9.85f * u);
                    path.lineTo(20.0f * u, 9.85f * u);
                    path.lineTo(22.45f * u, 9.45f * u);
                    canvas.drawPath(path, strokePaint);
                    // Left angled headlight swoosh
                    path.reset();
                    path.moveTo(4.45f * u, 11.9f * u);
                    path.quadTo(5.85f * u, 13.15f * u, 8.2f * u, 13.85f * u);
                    path.quadTo(8.5f * u, 14.4f * u, 7.65f * u, 14.75f * u);
                    path.quadTo(5.65f * u, 14.65f * u, 4.5f * u, 13.7f * u);
                    path.close();
                    canvas.drawPath(path, fillPaint);
                    // Right angled headlight swoosh (mirror)
                    path.reset();
                    path.moveTo(19.55f * u, 11.9f * u);
                    path.quadTo(18.15f * u, 13.15f * u, 15.8f * u, 13.85f * u);
                    path.quadTo(15.5f * u, 14.4f * u, 16.35f * u, 14.75f * u);
                    path.quadTo(18.35f * u, 14.65f * u, 19.5f * u, 13.7f * u);
                    path.close();
                    canvas.drawPath(path, fillPaint);
                    break;

                case NAV:
                    // Navigation arrow
                    strokePaint.setStrokeWidth(Math.max(1.4f, 2f * u));
                    path.reset();
                    path.moveTo(12f * u, 4.2f * u);
                    path.lineTo(19f * u, 19.2f * u);
                    path.lineTo(12f * u, 15.6f * u);
                    path.lineTo(5f * u, 19.2f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                // AtlasMediaWidget SourceGlyphView, using the same square viewport.
                case SOURCE_BT: {
                    float centerX = size / 2f;
                    float top = size * 0.16f;
                    float bottom = size * 0.84f;
                    float right = size * 0.78f;
                    strokePaint.setStrokeWidth(Math.max(2f, size * 0.1f));
                    path.reset();
                    path.moveTo(centerX, top);
                    path.lineTo(right, size * 0.36f);
                    path.lineTo(centerX, size * 0.5f);
                    path.lineTo(right, size * 0.68f);
                    path.lineTo(centerX, bottom);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    canvas.drawLine(size * 0.23f, size * 0.31f, right, size * 0.68f, strokePaint);
                    canvas.drawLine(size * 0.23f, size * 0.69f, right, size * 0.36f, strokePaint);
                    break;
                }
                case SOURCE_RADIO: {
                    strokePaint.setStrokeWidth(Math.max(2f, size * 0.085f));
                    canvas.drawRoundRect(size * 0.13f, size * 0.34f, size * 0.87f, size * 0.84f,
                            size * 0.1f, size * 0.1f, strokePaint);
                    canvas.drawLine(size * 0.28f, size * 0.34f, size * 0.72f, size * 0.09f, strokePaint);
                    canvas.drawCircle(size * 0.35f, size * 0.59f, size * 0.12f, fillPaint);
                    canvas.drawRoundRect(size * 0.55f, size * 0.52f, size * 0.76f, size * 0.58f,
                            size * 0.03f, size * 0.03f, fillPaint);
                    canvas.drawRoundRect(size * 0.55f, size * 0.65f, size * 0.76f, size * 0.71f,
                            size * 0.03f, size * 0.03f, fillPaint);
                    break;
                }
                case SOURCE_ONLINE: {
                    float centerX = size * 0.5f;
                    float centerY = size * 0.54f;
                    strokePaint.setStrokeWidth(Math.max(2f, size * 0.075f));
                    canvas.drawCircle(centerX, centerY, size * 0.34f, strokePaint);
                    canvas.drawOval(size * 0.34f, size * 0.2f, size * 0.66f, size * 0.88f, strokePaint);
                    canvas.drawLine(size * 0.18f, centerY, size * 0.82f, centerY, strokePaint);
                    canvas.drawArc(size * 0.2f, size * 0.32f, size * 0.8f, size * 0.76f, 200f, 140f, false, strokePaint);
                    canvas.drawArc(size * 0.2f, size * 0.32f, size * 0.8f, size * 0.76f, 20f, 140f, false, strokePaint);
                    break;
                }
                case SOURCE_PROJECTION: {
                    strokePaint.setStrokeWidth(Math.max(2f, size * 0.075f));
                    canvas.drawRoundRect(size * 0.18f, size * 0.09f, size * 0.64f, size * 0.91f,
                            size * 0.09f, size * 0.09f, strokePaint);
                    canvas.drawLine(size * 0.35f, size * 0.18f, size * 0.47f, size * 0.18f, strokePaint);
                    canvas.drawCircle(size * 0.41f, size * 0.8f, size * 0.025f, strokePaint);
                    canvas.drawArc(size * 0.48f, size * 0.27f, size * 0.83f, size * 0.67f,
                            -70f, 140f, false, strokePaint);
                    canvas.drawArc(size * 0.55f, size * 0.35f, size * 0.75f, size * 0.59f,
                            -70f, 140f, false, strokePaint);
                    break;
                }
                case SOURCE_USB:
                    // AtlasMediaWidget ic_source_usb.xml (512 x 512).
                    canvas.scale(size / 512f, size / 512f);
                    path.reset();
                    path.setFillType(Path.FillType.EVEN_ODD);
                    path.addRoundRect(144, 16, 368, 208, 16, 16, Path.Direction.CW);
                    path.addRect(176, 48, 336, 176, Path.Direction.CW);
                    path.addOval(208, 96, 240, 160, Path.Direction.CW);
                    path.addOval(272, 96, 304, 160, Path.Direction.CW);
                    canvas.drawPath(path, fillPaint);
                    path.reset();
                    path.addRoundRect(96, 176, 416, 496, 48, 48, Path.Direction.CW);
                    path.addRoundRect(128, 208, 384, 464, 32, 32, Path.Direction.CW);
                    path.addRoundRect(144, 400, 368, 432, 16, 16, Path.Direction.CW);
                    canvas.drawPath(path, fillPaint);
                    path.setFillType(Path.FillType.WINDING);
                    break;
                case MUSIC:
                    // Beamed musical note
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.9f * u));
                    path.reset();
                    path.moveTo(9.5f * u, 16.5f * u);
                    path.lineTo(9.5f * u, 7f * u);
                    path.lineTo(18.5f * u, 5.2f * u);
                    path.lineTo(18.5f * u, 14.8f * u);
                    canvas.drawPath(path, strokePaint);
                    canvas.drawCircle(7.5f * u, 17f * u, 2.2f * u, fillPaint);
                    canvas.drawCircle(16.5f * u, 15.2f * u, 2.2f * u, fillPaint);
                    break;

                case SHORTCUT:
                    // 4-point star badge for custom app shortcut
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.9f * u));
                    path.reset();
                    path.moveTo(12f * u, 4.2f * u);
                    path.quadTo(12f * u, 12f * u, 19.8f * u, 12f * u);
                    path.quadTo(12f * u, 12f * u, 12f * u, 19.8f * u);
                    path.quadTo(12f * u, 12f * u, 4.2f * u, 12f * u);
                    path.quadTo(12f * u, 12f * u, 12f * u, 4.2f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case PHONE:
                    // Classic handset silhouette
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    path.reset();
                    path.moveTo(6.6f * u, 4.6f * u);
                    path.lineTo(9.4f * u, 4.6f * u);
                    path.lineTo(10.5f * u, 8.7f * u);
                    path.lineTo(8.5f * u, 10.3f * u);
                    path.quadTo(9.9f * u, 13.7f * u, 13.7f * u, 15.5f * u);
                    path.lineTo(15.3f * u, 13.5f * u);
                    path.lineTo(19.4f * u, 14.6f * u);
                    path.lineTo(19.4f * u, 17.4f * u);
                    path.quadTo(19.4f * u, 19.4f * u, 17.2f * u, 19.4f * u);
                    path.cubicTo(10.4f * u, 19.1f * u, 4.9f * u, 13.6f * u, 4.6f * u, 6.8f * u);
                    path.quadTo(4.6f * u, 4.6f * u, 6.6f * u, 4.6f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case RADIO:
                    // Compact radio tuner: tilted antenna + rounded body + dial + speaker bars
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    canvas.drawLine(6.2f * u, 9.2f * u, 16.5f * u, 4.6f * u, strokePaint);
                    rect.set(4.2f * u, 9.2f * u, 19.8f * u, 19.2f * u);
                    canvas.drawRoundRect(rect, 2.5f * u, 2.5f * u, strokePaint);
                    canvas.drawCircle(8.6f * u, 14.2f * u, 2.2f * u, strokePaint);
                    canvas.drawLine(13.2f * u, 12.6f * u, 16.8f * u, 12.6f * u, strokePaint);
                    canvas.drawLine(13.2f * u, 15.8f * u, 16.8f * u, 15.8f * u, strokePaint);
                    break;

                case CARPLAY_MONO:
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    CarShortcutIcons.carPlay(canvas, u, strokePaint, fillPaint, path);
                    break;
                case ANDROID_AUTO_MONO:
                    CarShortcutIcons.androidAuto(canvas, u, fillPaint, path);
                    break;
                case CAMERA_360:
                    CarShortcutIcons.camera360(canvas, u, strokePaint, path);
                    break;
                case CAMERA_360_DIGITS:
                    CarShortcutIcons.camera360Digits(canvas, u, strokePaint, path);
                    break;
                case CAMERA:
                    // Dashcam / 360 camera: body + top hump + central lens
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    path.reset();
                    path.moveTo(4.0f * u, 9.4f * u);
                    path.quadTo(4.0f * u, 7.8f * u, 5.6f * u, 7.8f * u);
                    path.lineTo(8.0f * u, 7.8f * u);
                    path.lineTo(9.4f * u, 5.6f * u);
                    path.lineTo(14.6f * u, 5.6f * u);
                    path.lineTo(16.0f * u, 7.8f * u);
                    path.lineTo(18.4f * u, 7.8f * u);
                    path.quadTo(20.0f * u, 7.8f * u, 20.0f * u, 9.4f * u);
                    path.lineTo(20.0f * u, 17.2f * u);
                    path.quadTo(20.0f * u, 18.8f * u, 18.4f * u, 18.8f * u);
                    path.lineTo(5.6f * u, 18.8f * u);
                    path.quadTo(4.0f * u, 18.8f * u, 4.0f * u, 17.2f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    canvas.drawCircle(12f * u, 13.3f * u, 3.0f * u, strokePaint);
                    break;

                case VIDEO:
                    // Rounded media player frame + play triangle
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    rect.set(4.0f * u, 5.6f * u, 20.0f * u, 18.4f * u);
                    canvas.drawRoundRect(rect, 3.0f * u, 3.0f * u, strokePaint);
                    path.reset();
                    path.moveTo(10.0f * u, 9.2f * u);
                    path.lineTo(15.6f * u, 12.0f * u);
                    path.lineTo(10.0f * u, 14.8f * u);
                    path.close();
                    canvas.drawPath(path, fillPaint);
                    break;

                case MESSAGES:
                    // Clean speech bubble with bottom-left tail
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    path.reset();
                    path.moveTo(6.4f * u, 5.2f * u);
                    path.lineTo(17.6f * u, 5.2f * u);
                    path.quadTo(19.8f * u, 5.2f * u, 19.8f * u, 7.4f * u);
                    path.lineTo(19.8f * u, 14.4f * u);
                    path.quadTo(19.8f * u, 16.6f * u, 17.6f * u, 16.6f * u);
                    path.lineTo(9.8f * u, 16.6f * u);
                    path.lineTo(5.2f * u, 19.4f * u);
                    path.lineTo(6.2f * u, 16.4f * u);
                    path.quadTo(4.2f * u, 16.0f * u, 4.2f * u, 14.2f * u);
                    path.lineTo(4.2f * u, 7.4f * u);
                    path.quadTo(4.2f * u, 5.2f * u, 6.4f * u, 5.2f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case BROWSER:
                    // Globe with meridian ellipse and equator line
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.8f * u));
                    canvas.drawCircle(12f * u, 12f * u, 7.6f * u, strokePaint);
                    rect.set(8.4f * u, 4.4f * u, 15.6f * u, 19.6f * u);
                    canvas.drawOval(rect, strokePaint);
                    canvas.drawLine(4.6f * u, 12f * u, 19.4f * u, 12f * u, strokePaint);
                    break;

                case MAP:
                    // Location teardrop pin + inner dot
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    path.reset();
                    path.moveTo(12f * u, 19.8f * u);
                    path.cubicTo(12f * u, 19.8f * u, 18.2f * u, 14.2f * u, 18.2f * u, 10.0f * u);
                    path.cubicTo(18.2f * u, 6.5f * u, 15.4f * u, 4.0f * u, 12f * u, 4.0f * u);
                    path.cubicTo(8.6f * u, 4.0f * u, 5.8f * u, 6.5f * u, 5.8f * u, 10.0f * u);
                    path.cubicTo(5.8f * u, 14.2f * u, 12f * u, 19.8f * u, 12f * u, 19.8f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    canvas.drawCircle(12f * u, 10.0f * u, 2.2f * u, strokePaint);
                    break;

                case BOLT:
                    // Crisp lightning bolt
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    path.reset();
                    path.moveTo(13.4f * u, 4.0f * u);
                    path.lineTo(6.4f * u, 13.0f * u);
                    path.lineTo(11.6f * u, 13.0f * u);
                    path.lineTo(10.6f * u, 20.0f * u);
                    path.lineTo(17.6f * u, 11.0f * u);
                    path.lineTo(12.4f * u, 11.0f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case MIC:
                    // Voice assistant microphone capsule + U-cradle + stand
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    rect.set(9.2f * u, 4.2f * u, 14.8f * u, 13.0f * u);
                    canvas.drawRoundRect(rect, 2.8f * u, 2.8f * u, strokePaint);
                    rect.set(6.4f * u, 7.6f * u, 17.6f * u, 16.0f * u);
                    canvas.drawArc(rect, 0f, 180f, false, strokePaint);
                    canvas.drawLine(12f * u, 16.0f * u, 12f * u, 19.6f * u, strokePaint);
                    canvas.drawLine(8.8f * u, 19.6f * u, 15.2f * u, 19.6f * u, strokePaint);
                    break;

                case RADAR:
                    // Speed camera / radar detector: concentric scan rings + sweep line + target dot
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.75f * u));
                    canvas.drawCircle(12f * u, 12f * u, 7.8f * u, strokePaint);
                    canvas.drawCircle(12f * u, 12f * u, 4.2f * u, strokePaint);
                    canvas.drawLine(12f * u, 12f * u, 17.4f * u, 6.6f * u, strokePaint);
                    canvas.drawCircle(12f * u, 12f * u, 1.5f * u, fillPaint);
                    break;

                case SPEED:
                    // Gauge / speedometer / OBD: open dial arc + needle + pivot
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    rect.set(4.2f * u, 5.2f * u, 19.8f * u, 20.8f * u);
                    canvas.drawArc(rect, 150f, 240f, false, strokePaint);
                    canvas.drawLine(12f * u, 13.2f * u, 16.6f * u, 8.8f * u, strokePaint);
                    canvas.drawCircle(12f * u, 13.2f * u, 1.7f * u, fillPaint);
                    break;

                case WHEEL:
                    if (heatLevel != null) {
                        strokePaint.setStrokeWidth(1.7f * u);
                        canvas.drawCircle(12*u, 12*u, 10*u, strokePaint);
                        canvas.drawLine(2*u, 11*u, 7*u, 12*u, strokePaint);
                        canvas.drawLine(22*u, 11*u, 17*u, 12*u, strokePaint);
                        canvas.drawLine(12*u, 18*u, 12*u, 22*u, strokePaint);
                        drawHeatLevel(canvas, u, 12, 16, 12);
                        break;
                    }
                    // Steering wheel: outer rim + center hub + 3 spokes
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    canvas.drawCircle(12f * u, 12f * u, 7.8f * u, strokePaint);
                    canvas.drawCircle(12f * u, 12f * u, 2.1f * u, strokePaint);
                    canvas.drawLine(4.6f * u, 11.2f * u, 10.0f * u, 11.8f * u, strokePaint);
                    canvas.drawLine(19.4f * u, 11.2f * u, 14.0f * u, 11.8f * u, strokePaint);
                    canvas.drawLine(12f * u, 14.1f * u, 12f * u, 19.6f * u, strokePaint);
                    break;

                case FUEL:
                    // Fuel pump dispenser: pump body + screen + hose & nozzle
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.8f * u));
                    rect.set(4.6f * u, 4.8f * u, 14.2f * u, 19.2f * u);
                    canvas.drawRoundRect(rect, 1.8f * u, 1.8f * u, strokePaint);
                    rect.set(6.8f * u, 7.2f * u, 12.0f * u, 11.0f * u);
                    canvas.drawRect(rect, strokePaint);
                    path.reset();
                    path.moveTo(14.2f * u, 9.2f * u);
                    path.lineTo(16.6f * u, 9.2f * u);
                    path.quadTo(18.0f * u, 9.2f * u, 18.0f * u, 10.8f * u);
                    path.lineTo(18.0f * u, 16.0f * u);
                    path.quadTo(18.0f * u, 17.6f * u, 19.2f * u, 17.6f * u);
                    path.quadTo(20.2f * u, 17.6f * u, 20.2f * u, 16.2f * u);
                    path.lineTo(20.2f * u, 8.6f * u);
                    path.lineTo(17.8f * u, 6.2f * u);
                    canvas.drawPath(path, strokePaint);
                    break;

                case WEATHER:
                    // Clean puffy weather cloud
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    path.reset();
                    path.moveTo(7.0f * u, 17.6f * u);
                    path.lineTo(17.2f * u, 17.6f * u);
                    path.cubicTo(20.2f * u, 17.6f * u, 20.6f * u, 12.6f * u, 17.2f * u, 12.0f * u);
                    path.cubicTo(17.0f * u, 7.6f * u, 11.4f * u, 6.2f * u, 9.2f * u, 10.2f * u);
                    path.cubicTo(5.2f * u, 9.8f * u, 3.6f * u, 13.8f * u, 4.8f * u, 16.4f * u);
                    path.quadTo(5.4f * u, 17.6f * u, 7.0f * u, 17.6f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case SUN:
                    // Brightness / day sun: central circle + 8 short rays
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.8f * u));
                    canvas.drawCircle(12f * u, 12f * u, 3.8f * u, strokePaint);
                    for (int i = 0; i < 8; i++) {
                        double angle = Math.toRadians(i * 45.0);
                        float x1 = 12f * u + (float) (Math.cos(angle) * 6.4f * u);
                        float y1 = 12f * u + (float) (Math.sin(angle) * 6.4f * u);
                        float x2 = 12f * u + (float) (Math.cos(angle) * 8.6f * u);
                        float y2 = 12f * u + (float) (Math.sin(angle) * 8.6f * u);
                        canvas.drawLine(x1, y1, x2, y2, strokePaint);
                    }
                    break;

                case MOON:
                    // Night / dimmer crescent moon
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    path.reset();
                    path.moveTo(14.8f * u, 4.8f * u);
                    path.cubicTo(8.6f * u, 5.2f * u, 4.8f * u, 10.6f * u, 6.4f * u, 15.8f * u);
                    path.cubicTo(8.0f * u, 20.2f * u, 14.6f * u, 20.8f * u, 18.6f * u, 16.8f * u);
                    path.cubicTo(13.6f * u, 17.4f * u, 10.4f * u, 13.0f * u, 12.2f * u, 8.2f * u);
                    path.quadTo(13.0f * u, 6.0f * u, 14.8f * u, 4.8f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case BOOK:
                    // Open book (audiobooks / reader)
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.8f * u));
                    path.reset();
                    path.moveTo(12f * u, 7.0f * u);
                    path.quadTo(8.4f * u, 5.4f * u, 4.2f * u, 6.4f * u);
                    path.lineTo(4.2f * u, 17.6f * u);
                    path.quadTo(8.4f * u, 16.6f * u, 12f * u, 18.4f * u);
                    path.quadTo(15.6f * u, 16.6f * u, 19.8f * u, 17.6f * u);
                    path.lineTo(19.8f * u, 6.4f * u);
                    path.quadTo(15.6f * u, 5.4f * u, 12f * u, 7.0f * u);
                    path.lineTo(12f * u, 18.4f * u);
                    canvas.drawPath(path, strokePaint);
                    break;

                case HEADPHONES:
                    // Over-ear headphones (music / podcasts)
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    rect.set(5.2f * u, 5.0f * u, 18.8f * u, 18.6f * u);
                    canvas.drawArc(rect, 180f, 180f, false, strokePaint);
                    rect.set(4.4f * u, 12.4f * u, 8.0f * u, 18.4f * u);
                    canvas.drawRoundRect(rect, 1.6f * u, 1.6f * u, strokePaint);
                    rect.set(16.0f * u, 12.4f * u, 19.6f * u, 18.4f * u);
                    canvas.drawRoundRect(rect, 1.6f * u, 1.6f * u, strokePaint);
                    break;

                case FOLDER:
                    // File manager folder
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    path.reset();
                    path.moveTo(4.2f * u, 7.4f * u);
                    path.quadTo(4.2f * u, 5.8f * u, 5.8f * u, 5.8f * u);
                    path.lineTo(9.8f * u, 5.8f * u);
                    path.lineTo(11.6f * u, 8.0f * u);
                    path.lineTo(18.2f * u, 8.0f * u);
                    path.quadTo(19.8f * u, 8.0f * u, 19.8f * u, 9.6f * u);
                    path.lineTo(19.8f * u, 17.0f * u);
                    path.quadTo(19.8f * u, 18.6f * u, 18.2f * u, 18.6f * u);
                    path.lineTo(5.8f * u, 18.6f * u);
                    path.quadTo(4.2f * u, 18.6f * u, 4.2f * u, 17.0f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case WRENCH:
                    // Service / tools wrench
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    path.reset();
                    path.moveTo(14.8f * u, 5.0f * u);
                    path.cubicTo(12.2f * u, 5.2f * u, 10.8f * u, 7.8f * u, 11.8f * u, 10.2f * u);
                    path.lineTo(5.6f * u, 16.4f * u);
                    path.quadTo(4.6f * u, 17.4f * u, 5.6f * u, 18.4f * u);
                    path.quadTo(6.6f * u, 19.4f * u, 7.6f * u, 18.4f * u);
                    path.lineTo(13.8f * u, 12.2f * u);
                    path.cubicTo(16.2f * u, 13.2f * u, 18.8f * u, 11.8f * u, 19.0f * u, 9.2f * u);
                    path.lineTo(16.4f * u, 10.2f * u);
                    path.lineTo(13.8f * u, 7.6f * u);
                    path.close();
                    canvas.drawPath(path, strokePaint);
                    break;

                case GRID:
                    // 2x2 rounded app tiles
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.8f * u));
                    rect.set(4.8f * u, 4.8f * u, 10.6f * u, 10.6f * u);
                    canvas.drawRoundRect(rect, 1.8f * u, 1.8f * u, strokePaint);
                    rect.set(13.4f * u, 4.8f * u, 19.2f * u, 10.6f * u);
                    canvas.drawRoundRect(rect, 1.8f * u, 1.8f * u, strokePaint);
                    rect.set(4.8f * u, 13.4f * u, 10.6f * u, 19.2f * u);
                    canvas.drawRoundRect(rect, 1.8f * u, 1.8f * u, strokePaint);
                    rect.set(13.4f * u, 13.4f * u, 19.2f * u, 19.2f * u);
                    canvas.drawRoundRect(rect, 1.8f * u, 1.8f * u, strokePaint);
                    break;

                case CLIMATE:
                    CarShortcutIcons.fanOutline(canvas, u, strokePaint, path);
                    break;

                case VOL_DOWN:
                    canvas.drawLine(6f * u, 12f * u, 18f * u, 12f * u, strokePaint);
                    break;

                case VOL_UP:
                    canvas.drawLine(6f * u, 12f * u, 18f * u, 12f * u, strokePaint);
                    canvas.drawLine(12f * u, 6f * u, 12f * u, 18f * u, strokePaint);
                    break;

                case TEMP_DOWN:
                    path.reset();
                    path.moveTo(14.75f * u, 6.5f * u);
                    path.lineTo(9.25f * u, 12f * u);
                    path.lineTo(14.75f * u, 17.5f * u);
                    canvas.drawPath(path, strokePaint);
                    break;

                case TEMP_UP:
                    path.reset();
                    path.moveTo(9.25f * u, 6.5f * u);
                    path.lineTo(14.75f * u, 12f * u);
                    path.lineTo(9.25f * u, 17.5f * u);
                    canvas.drawPath(path, strokePaint);
                    break;

                case TEMP_CHEVRON_DOWN:
                    path.reset();
                    path.moveTo(6.5f * u, 9.25f * u);
                    path.lineTo(12f * u, 14.75f * u);
                    path.lineTo(17.5f * u, 9.25f * u);
                    canvas.drawPath(path, strokePaint);
                    break;

                case TEMP_CHEVRON_UP:
                    path.reset();
                    path.moveTo(6.5f * u, 14.75f * u);
                    path.lineTo(12f * u, 9.25f * u);
                    path.lineTo(17.5f * u, 14.75f * u);
                    canvas.drawPath(path, strokePaint);
                    break;

                case VOLUME:
                    drawSpeakerBody(canvas, u);
                    strokePaint.setStrokeWidth(Math.max(1.3f, 1.8f * u));
                    rect.set(12.2f * u, 8.5f * u, 17.2f * u, 15.5f * u);
                    canvas.drawArc(rect, -48f, 96f, false, strokePaint);
                    if (level >= 2) {
                        rect.set(14.5f * u, 5.5f * u, 21f * u, 18.5f * u);
                        canvas.drawArc(rect, -52f, 104f, false, strokePaint);
                    }
                    break;

                case VOLUME_MUTE:
                    drawSpeakerBody(canvas, u);
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.9f * u));
                    canvas.drawLine(15.5f * u, 9f * u, 20.5f * u, 15f * u, strokePaint);
                    canvas.drawLine(20.5f * u, 9f * u, 15.5f * u, 15f * u, strokePaint);
                    break;

                case BELL:
                    // Ringtone / notification bell
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.85f * u));
                    canvas.drawLine(12f * u, 3.6f * u, 12f * u, 5.2f * u, strokePaint);
                    path.reset();
                    path.moveTo(6.5f * u, 16.5f * u);
                    path.lineTo(6.5f * u, 11f * u);
                    path.cubicTo(6.5f * u, 7.2f * u, 8.9f * u, 5.2f * u, 12f * u, 5.2f * u);
                    path.cubicTo(15.1f * u, 5.2f * u, 17.5f * u, 7.2f * u, 17.5f * u, 11f * u);
                    path.lineTo(17.5f * u, 16.5f * u);
                    canvas.drawPath(path, strokePaint);
                    canvas.drawLine(4.5f * u, 16.5f * u, 19.5f * u, 16.5f * u, strokePaint);
                    rect.set(9.8f * u, 16.5f * u, 14.2f * u, 20.2f * u);
                    canvas.drawArc(rect, 0f, 180f, false, strokePaint);
                    break;

                case WIFI:
                    strokePaint.setStrokeWidth(Math.max(1.4f, 2f * u));
                    // Leave a gap between the right ends of the arcs and the shield.
                    boolean limited = internetState == ConnectivityHelper.InternetState.LIMITED;
                    for (int ring = 1; ring <= 3; ring++) {
                        float radius = ring * 3.4f * u;
                        boolean lit = enabled && level >= ring;
                        strokePaint.setColor(lit || (indicator && !active) ? activeColor : mutedColor);
                        rect.set(12f * u - radius, 18.5f * u - radius, 12f * u + radius, 18.5f * u + radius);
                        canvas.drawArc(rect, -135f, limited ? 73f : 90f, false, strokePaint);
                    }
                    if (!indicator && !enabled) fillPaint.setColor(mutedColor);
                    canvas.drawCircle(12f * u, 18.8f * u, 1.5f * u, fillPaint);
                    strokePaint.setColor(activeColor);
                    if (!enabled) {
                        canvas.drawLine(4f * u, 4f * u, 20f * u, 20f * u, strokePaint);
                    } else if (internetState == ConnectivityHelper.InternetState.OFFLINE) {
                        canvas.drawLine(20f * u, 14f * u, 20f * u, 18f * u, strokePaint);
                        canvas.drawCircle(20f * u, 21.5f * u, 1.15f * u, fillPaint);
                    } else if (limited) {
                        strokePaint.setStrokeWidth(1.6f * u);
                        path.reset();
                        path.moveTo(19.5f * u, 13f * u);
                        path.lineTo(23f * u, 14.5f * u);
                        path.lineTo(23f * u, 17.5f * u);
                        path.quadTo(23f * u, 20.5f * u, 19.5f * u, 22.5f * u);
                        path.quadTo(16f * u, 20.5f * u, 16f * u, 17.5f * u);
                        path.lineTo(16f * u, 14.5f * u);
                        path.close();
                        canvas.drawPath(path, strokePaint);
                    }
                    break;

                case HOTSPOT:
                    boolean showCount = indicator && enabled && level > 0;
                    if (showCount) {
                        canvas.save();
                        canvas.translate(level > 9 ? -1f * u : 0f, 4f * u);
                        canvas.scale(0.82f, 0.82f);
                    }
                    strokePaint.setStrokeWidth(Math.max(1.3f, 1.85f * u));
                    if (!indicator && !enabled) strokePaint.setColor(mutedColor);
                    canvas.drawCircle(12f * u, 12f * u, 2.0f * u, fillPaint);
                    for (int ring = 1; ring <= 2; ring++) {
                        float rad = ring * 3.8f * u + 1.2f * u;
                        rect.set(12f * u - rad, 12f * u - rad, 12f * u + rad, 12f * u + rad);
                        canvas.drawArc(rect, -42f, 84f, false, strokePaint);
                        canvas.drawArc(rect, 138f, 84f, false, strokePaint);
                    }
                    if (showCount) {
                        canvas.restore();
                        fillPaint.setTextSize((level > 9 ? 9f : 11f) * u);
                        fillPaint.setFakeBoldText(true);
                        fillPaint.setTextAlign(Paint.Align.RIGHT);
                        canvas.drawText(Integer.toString(level), 23.8f * u, (level > 9 ? 7.5f : 9f) * u, fillPaint);
                    } else if (indicator && !enabled) {
                        canvas.drawLine(4f * u, 4f * u, 20f * u, 20f * u, strokePaint);
                    }
                    break;

                case WPC:
                case WPC_IDLE:
                case WPC_OFF:
                case WPC_FAST:
                case WPC_FULL:
                case WPC_ERROR:
                    canvas.scale(u / 2, u / 2);
                    drawCharging(canvas);
                    break;

                case USB:
                    // OneOS ic_usb_connected, 48x48 viewport.
                    canvas.scale(u / 2, u / 2);
                    strokePaint.setStrokeWidth(2);
                    path.reset();
                    path.moveTo(15, 23);
                    path.lineTo(33, 23);
                    path.cubicTo(34.657f, 23, 36, 24.343f, 36, 26);
                    path.lineTo(36, 35);
                    path.quadTo(36, 36, 35, 36);
                    path.lineTo(13, 36);
                    path.quadTo(12, 36, 12, 35);
                    path.lineTo(12, 26);
                    path.cubicTo(12, 24.343f, 13.343f, 23, 15, 23);
                    path.close();
                    path.moveTo(16, 23);
                    path.lineTo(16, 13);
                    path.quadTo(16, 11, 18, 11);
                    path.lineTo(30, 11);
                    path.quadTo(32, 11, 32, 13);
                    path.lineTo(32, 23);
                    canvas.drawPath(path, strokePaint);
                    canvas.drawLine(21, 16, 21, 18, strokePaint);
                    canvas.drawLine(27, 16, 27, 18, strokePaint);
                    break;

                case GPS:
                    // Clean satellite crosshair / location target
                    strokePaint.setStrokeWidth(Math.max(1.3f, 1.85f * u));
                    canvas.drawCircle(12f * u, 12f * u, 5.5f * u, strokePaint);
                    canvas.drawLine(12f * u, 3.2f * u, 12f * u, 6.2f * u, strokePaint);
                    canvas.drawLine(12f * u, 17.8f * u, 12f * u, 20.8f * u, strokePaint);
                    canvas.drawLine(3.2f * u, 12f * u, 6.2f * u, 12f * u, strokePaint);
                    canvas.drawLine(17.8f * u, 12f * u, 20.8f * u, 12f * u, strokePaint);
                    if (!enabled) {
                        canvas.drawLine(5f * u, 5f * u, 19f * u, 19f * u, strokePaint);
                    } else if (indicator && level > 0) {
                        canvas.drawCircle(12f * u, 12f * u, 2.4f * u, fillPaint);
                    } else if (!indicator) {
                        fillPaint.setColor(mutedColor);
                        canvas.drawCircle(12f * u, 12f * u, 1.7f * u, fillPaint);
                    }
                    break;

                case OUTSIDE:
                case CABIN:
                    canvas.scale(u, u);
                    canvas.drawPath(kind == Kind.CABIN ? CAR_SEAT : PARTLY_CLOUDY, fillPaint);
                    break;
                case REAR_LEFT_HEAT:
                case REAR_RIGHT_HEAT:
                case DRIVER_HEAT:
                case PASSENGER_HEAT:
                    boolean rightSeat = kind == Kind.PASSENGER_HEAT || kind == Kind.REAR_RIGHT_HEAT;
                    canvas.save();
                    if (rightSeat) canvas.scale(-1, 1, 12 * u, 12 * u);
                    strokePaint.setStrokeWidth(1.6f * u);
                    if (kind == Kind.REAR_LEFT_HEAT || kind == Kind.REAR_RIGHT_HEAT) {
                        canvas.drawLine(1.5f*u, 3*u, 4.5f*u, 19*u, strokePaint);
                    }
                    path.reset();
                    path.moveTo(5*u, 3*u);
                    path.lineTo(8*u, 19*u);
                    path.lineTo(22*u, 19*u);
                    canvas.drawPath(path, strokePaint);
                    canvas.drawLine(10*u, 22*u, 19*u, 22*u, strokePaint);
                    for (int x = 11; x <= 19; x += 4) {
                        path.reset();
                        path.moveTo(x*u, 16.4f*u);
                        path.cubicTo((x+1.6f)*u, 15.2f*u, (x-1.6f)*u, 14.2f*u, x*u, 13*u);
                        canvas.drawPath(path, strokePaint);
                    }
                    canvas.restore();
                    if (heatLevel != null) drawHeatLevel(canvas, u, rightSeat ? 9 : 15, 10.5f, 13);
                    break;
                case FRONT_AIR:
                case WINDSHIELD:
                case REAR_HEAT:
                    strokePaint.setStrokeWidth(1.5f*u);
                    if (kind == Kind.REAR_HEAT) {
                        canvas.drawRoundRect(2 * u, 5 * u, 22 * u, 19 * u, 2 * u, 2 * u, strokePaint);
                    } else {
                        path.reset();
                        path.moveTo(2 * u, 7 * u);
                        path.quadTo(12 * u, 1 * u, 22 * u, 7 * u);
                        path.lineTo(19 * u, 19 * u);
                        path.lineTo(5 * u, 19 * u);
                        path.close();
                        canvas.drawPath(path, strokePaint);
                    }
                    for (int x = 8; x <= 16; x += 4) {
                        path.reset();
                        path.moveTo(x*u, 16 * u);
                        path.cubicTo((x+3) * u, 13 * u, (x-3) * u, 12 * u, x*u, 8 * u);
                        if (kind == Kind.FRONT_AIR) {
                            path.lineTo((x-1.6f) * u, 10 * u);
                            path.moveTo(x*u, 8 * u);
                            path.lineTo((x+1.6f) * u, 10 * u);
                        }
                        canvas.drawPath(path, strokePaint);
                    }
                    break;
                case BLUETOOTH:
                    strokePaint.setStrokeWidth(Math.max(1.3f, 1.85f * u));
                    path.reset();
                    path.moveTo(7.5f * u, 8.2f * u);
                    path.lineTo(16.2f * u, 15.8f * u);
                    path.lineTo(11.8f * u, 19.8f * u);
                    path.lineTo(11.8f * u, 4.2f * u);
                    path.lineTo(16.2f * u, 8.2f * u);
                    path.lineTo(7.5f * u, 15.8f * u);
                    canvas.drawPath(path, strokePaint);
                    if (indicator && !enabled) {
                        canvas.drawLine(4f * u, 4f * u, 20f * u, 20f * u, strokePaint);
                    } else if (accentBadge || (indicator && active)) {
                        fillPaint.setColor(accentBadge ? badgeColor : activeColor);
                        canvas.drawCircle(18.5f * u, 12f * u, 2.1f * u, fillPaint);
                    }
                    break;

                case NETWORK:
                    float barW = 2.6f * u;
                    float gap = 1.8f * u;
                    float startX = 4.2f * u;
                    for (int i = 0; i < 4; i++) {
                        float h = (4.5f + i * 3.5f) * u;
                        float x = startX + i * (barW + gap);
                        boolean lit = enabled && level > i;
                        fillPaint.setColor(lit ? color : mutedColor);
                        rect.set(x, 19.5f * u - h, x + barW, 19.5f * u);
                        canvas.drawRoundRect(rect, 1.1f * u, 1.1f * u, fillPaint);
                    }
                    if (!enabled) {
                        strokePaint.setColor(activeColor);
                        strokePaint.setStrokeWidth(Math.max(1.3f, 1.7f * u));
                        canvas.drawLine(5f * u, 5f * u, 19f * u, 19f * u, strokePaint);
                    }
                    break;

                case SETTINGS:
                    strokePaint.setStrokeWidth(Math.max(1.4f, 1.9f * u));
                    canvas.drawCircle(12f * u, 12f * u, 3.2f * u, strokePaint);
                    canvas.drawCircle(12f * u, 12f * u, 6.8f * u, strokePaint);
                    for (int i = 0; i < 8; i++) {
                        double angle = i * Math.PI / 4.0;
                        float x1 = 12f * u + (float) (Math.cos(angle) * 6.8f * u);
                        float y1 = 12f * u + (float) (Math.sin(angle) * 6.8f * u);
                        float x2 = 12f * u + (float) (Math.cos(angle) * 9.3f * u);
                        float y2 = 12f * u + (float) (Math.sin(angle) * 9.3f * u);
                        canvas.drawLine(x1, y1, x2, y2, strokePaint);
                    }
                    break;

                case MEDIA_PLAY:
                    path.reset();
                    path.moveTo(8f * u, 5.5f * u);
                    path.lineTo(18.5f * u, 12f * u);
                    path.lineTo(8f * u, 18.5f * u);
                    path.close();
                    canvas.drawPath(path, fillPaint);
                    break;

                case MEDIA_PAUSE:
                    rect.set(6.5f * u, 5.5f * u, 10.3f * u, 18.5f * u);
                    canvas.drawRoundRect(rect, 1.2f * u, 1.2f * u, fillPaint);
                    rect.set(13.7f * u, 5.5f * u, 17.5f * u, 18.5f * u);
                    canvas.drawRoundRect(rect, 1.2f * u, 1.2f * u, fillPaint);
                    break;

                case MEDIA_PREV:
                    rect.set(5.5f * u, 6f * u, 7.8f * u, 18f * u);
                    canvas.drawRoundRect(rect, 0.9f * u, 0.9f * u, fillPaint);
                    path.reset();
                    path.moveTo(18f * u, 6f * u);
                    path.lineTo(9.2f * u, 12f * u);
                    path.lineTo(18f * u, 18f * u);
                    path.close();
                    canvas.drawPath(path, fillPaint);
                    break;

                case MEDIA_NEXT:
                    rect.set(16.2f * u, 6f * u, 18.5f * u, 18f * u);
                    canvas.drawRoundRect(rect, 0.9f * u, 0.9f * u, fillPaint);
                    path.reset();
                    path.moveTo(6f * u, 6f * u);
                    path.lineTo(14.8f * u, 12f * u);
                    path.lineTo(6f * u, 18f * u);
                    path.close();
                    canvas.drawPath(path, fillPaint);
                    break;

                case CARPLAY:
                    // Stock-style rounded CarPlay badge: green when active, muted gray when idle
                    fillPaint.setColor(accentBadge ? badgeColor : enabled ? 0xFF22C55E : 0xFF8C94A0);
                    rect.set(2.0f * u, 2.0f * u, 22.0f * u, 22.0f * u);
                    canvas.drawRoundRect(rect, 5.2f * u, 5.2f * u, fillPaint);
                    strokePaint.setColor(Color.WHITE);
                    strokePaint.setStrokeWidth(Math.max(1.5f, 1.9f * u));
                    rect.set(6.0f * u, 6.0f * u, 18.0f * u, 18.0f * u);
                    if (connecting) {
                        long now = android.os.SystemClock.uptimeMillis();
                        canvas.drawArc(rect, (now % 1000) * 0.36f, 205f, false, strokePaint);
                        unscheduleSelf(nextFrame);
                        scheduleSelf(nextFrame, now + 32);
                    } else {
                        canvas.drawArc(rect, 38f, 284f, false, strokePaint);
                    }
                    fillPaint.setColor(Color.WHITE);
                    path.reset();
                    path.moveTo(10.6f * u, 8.8f * u);
                    path.lineTo(15.8f * u, 12.0f * u);
                    path.lineTo(10.6f * u, 15.2f * u);
                    path.close();
                    canvas.drawPath(path, fillPaint);
                    break;

                case ANDROID_AUTO:
                    // Stock-style rounded Android Auto badge: sky-blue when active, muted gray when idle
                    fillPaint.setColor(accentBadge ? badgeColor : enabled ? 0xFF7DD3FC : 0xFF949CA8);
                    rect.set(2.0f * u, 2.0f * u, 22.0f * u, 22.0f * u);
                    canvas.drawRoundRect(rect, 5.2f * u, 5.2f * u, fillPaint);
                    // Outer arrow chevron
                    fillPaint.setColor(accentBadge ? 0x80000000 : enabled ? 0xFF0284C7 : 0xFF646C78);
                    path.reset();
                    path.moveTo(12.0f * u, 5.2f * u);
                    path.lineTo(18.6f * u, 17.6f * u);
                    path.lineTo(15.6f * u, 17.6f * u);
                    path.lineTo(12.0f * u, 10.6f * u);
                    path.lineTo(8.4f * u, 17.6f * u);
                    path.lineTo(5.4f * u, 17.6f * u);
                    path.close();
                    canvas.drawPath(path, fillPaint);
                    // Inner white navigation arrowhead
                    fillPaint.setColor(Color.WHITE);
                    path.reset();
                    path.moveTo(12.0f * u, 10.4f * u);
                    path.lineTo(16.2f * u, 18.6f * u);
                    path.lineTo(12.0f * u, 16.4f * u);
                    path.lineTo(7.8f * u, 18.6f * u);
                    path.close();
                    canvas.drawPath(path, fillPaint);
                    if (connecting) {
                        strokePaint.setColor(Color.WHITE);
                        strokePaint.setStrokeWidth(Math.max(1.5f, 1.8f * u));
                        rect.set(4.2f * u, 4.2f * u, 19.8f * u, 19.8f * u);
                        long now = android.os.SystemClock.uptimeMillis();
                        canvas.drawArc(rect, (now % 1000) * 0.36f, 150f, false, strokePaint);
                        unscheduleSelf(nextFrame);
                        scheduleSelf(nextFrame, now + 32);
                    }
                    break;
            }

            if (slashed) {
                strokePaint.setColor(activeColor);
                strokePaint.setStrokeWidth(Math.max(1.5f, 2.0f * u));
                canvas.drawLine(4f * u, 4f * u, 20f * u, 20f * u, strokePaint);
            }

            canvas.restore();
        }

        @Override
        protected boolean onLevelChange(int frame) {
            if (kind != Kind.WPC && kind != Kind.WPC_FAST) return false;
            invalidateSelf();
            return true;
        }

        private void drawCharging(Canvas canvas) {
            boolean error = kind == Kind.WPC_ERROR;
            strokePaint.setStrokeWidth(2);
            canvas.save();
            if (error) canvas.translate(1, 0);
            path.reset();
            path.moveTo(31, error ? 26 : 20);
            path.lineTo(31, 13.26f);
            path.cubicTo(31, 11.46f, 29.39f, 10, 27.4f, 10);
            path.lineTo(16.6f, 10);
            path.cubicTo(14.61f, 10, 13, 11.46f, 13, 13.26f);
            path.lineTo(13, 34.74f);
            path.cubicTo(13, 36.54f, 14.61f, 38, 16.6f, 38);
            path.lineTo(error ? 24 : 23.5f, 38);
            canvas.drawPath(path, strokePaint);
            canvas.drawLine(18, 14, 26, 14, strokePaint);
            canvas.restore();

            if (error) {
                fillPaint.setColor(0xFFFF453A);
                path.reset();
                path.setFillType(Path.FillType.EVEN_ODD);
                path.addCircle(32, 34, 5, Path.Direction.CW);
                path.addRoundRect(31.25f, 31, 32.75f, 35, .75f, .75f, Path.Direction.CW);
                path.addCircle(32, 36.35f, .75f, Path.Direction.CW);
                canvas.drawPath(path, fillPaint);
                path.setFillType(Path.FillType.WINDING);
                return;
            }

            canvas.drawRoundRect(29, 22.5f, 33, 24.5f, 1, 1, fillPaint);
            if (kind == Kind.WPC_FULL) {
                canvas.drawRoundRect(26.5f, 25, 35.5f, 39, 2, 2, fillPaint);
                return;
            }

            boolean fast = kind == Kind.WPC_FAST;
            if (fast) {
                path.reset();
                path.moveTo(23, 18);
                path.lineTo(18, 25);
                path.lineTo(22, 25);
                path.lineTo(21, 31);
                path.lineTo(26, 23);
                path.lineTo(23, 23);
                path.close();
                canvas.drawPath(path, fillPaint);
            }
            canvas.drawRoundRect(27.5f, 26, 34.5f, 38, 1, 1, strokePaint);
            if (kind == Kind.WPC_OFF) canvas.drawLine(10, 10, 38, 40, strokePaint);
            if (kind == Kind.WPC_IDLE || kind == Kind.WPC_OFF) return;
            // The original sequences hold the empty and filled battery at either end.
            float progress = fast ? (getLevel() - 17) / 66f : (getLevel() - 15) / 71f;
            progress = Math.max(0, Math.min(1, progress));
            fillPaint.setColor(0xFF32D74B);
            canvas.drawRect(28.5f, 37 - 10 * progress, 33.5f, 37, fillPaint);
        }

        private void drawSpeakerBody(Canvas canvas, float u) {
            path.reset();
            path.moveTo(4f * u, 9.5f * u);
            path.lineTo(8f * u, 9.5f * u);
            path.lineTo(12.5f * u, 5.5f * u);
            path.lineTo(12.5f * u, 18.5f * u);
            path.lineTo(8f * u, 14.5f * u);
            path.lineTo(4f * u, 14.5f * u);
            path.close();
            canvas.drawPath(path, fillPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            strokePaint.setAlpha(alpha);
            fillPaint.setAlpha(alpha);
            bitmapPaint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            strokePaint.setColorFilter(colorFilter);
            fillPaint.setColorFilter(colorFilter);
            bitmapPaint.setColorFilter(colorFilter);
            hasCachedTint = false;
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    static int withAlpha(int color, int alpha) {
        return Color.argb(Math.max(0, Math.min(255, alpha)),
                Color.red(color), Color.green(color), Color.blue(color));
    }
}
