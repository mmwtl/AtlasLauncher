package com.ecarx.systemui.plugin;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioManager;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Vertical media volume popup anchored above the compact volume button in the bottom dock.
 */
final class DockVolumePopup {
    private static final long AUTO_DISMISS_MS = 3_500L;
    private static final long CAR_VOLUME_SETTLE_MS = 1_500L;

    private final Context context;
    private final WindowManager windowManager;
    private final CarVolumeBridge carVolume;
    private final Runnable onVolumeChanged;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private View popupRoot;
    private GradientDrawable cardBg;
    private TextView levelView;
    private VerticalSliderView sliderView;
    private FrameLayout muteButton;
    private ImageView muteIconView;
    private BarIcons.IconDrawable speakerIcon;
    private BarIcons.IconDrawable muteIcon;

    private boolean lightStyle;
    private int surfaceColor = 0xFF10141C;
    private int primaryColor = 0xFFF3F6FA;
    private int accentColor;
    private int barHeightPx = 120;

    private boolean touching;
    private int volumeTarget;
    private int sentCarLevel;
    private long lastCarStep;

    private final Runnable autoDismissTask = this::dismiss;
    private final Runnable carVolumeStep = this::stepCarVolume;

    DockVolumePopup(Context context, WindowManager windowManager,
                    CarVolumeBridge carVolume, Runnable onVolumeChanged) {
        this.context = context;
        this.windowManager = windowManager;
        this.carVolume = carVolume;
        this.onVolumeChanged = onVolumeChanged;
    }

    boolean isShowing() {
        return popupRoot != null;
    }

    void setAppearance(boolean light, int surface, int primary, int accent, int barHeightPx) {
        this.lightStyle = light;
        this.surfaceColor = surface;
        this.primaryColor = primary;
        this.accentColor = accent;
        this.barHeightPx = barHeightPx;
        applyColors();
    }

    void toggle(View anchor, boolean preview) {
        if (popupRoot != null) {
            dismiss();
        } else {
            show(anchor, preview);
        }
    }

    void show(View anchor, boolean preview) {
        if (windowManager == null || context == null) return;
        dismiss();

        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        int screenW = dm.widthPixels;
        int screenH = dm.heightPixels;
        int cardW = dp(112);
        int marginH = dp(16);

        int anchorCenterX = screenW - cardW / 2 - marginH;
        int bottomMargin = barHeightPx + dp(12);
        if (anchor != null && anchor.getWidth() > 0) {
            int[] loc = new int[2];
            anchor.getLocationOnScreen(loc);
            anchorCenterX = loc[0] + anchor.getWidth() / 2;
            int fromBottom = screenH - loc[1];
            if (fromBottom >= barHeightPx && fromBottom < screenH / 2) {
                bottomMargin = fromBottom + dp(12);
            }
        }
        int leftMargin = Math.max(marginH, Math.min(anchorCenterX - cardW / 2, screenW - cardW - marginH));

        View root = buildView(cardW, leftMargin, bottomMargin);
        int[] types;
        if (context instanceof AccessibilityService) {
            types = new int[]{
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            };
        } else if (preview) {
            types = new int[]{WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY};
        } else {
            types = new int[]{
                    NavBarController.TYPE_OEM_DOCK,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            };
        }

        for (int type : types) {
            try {
                WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        type,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                );
                lp.gravity = Gravity.TOP | Gravity.START;
                if (type == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) {
                    if (Build.VERSION.SDK_INT >= 30) lp.setFitInsetsTypes(0);
                } else if (type == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) {
                    lp.packageName = context.getPackageName();
                } else {
                    lp.token = new Binder();
                    lp.packageName = "com.android.systemui";
                }
                lp.setTitle("AtlasDockVolumePopup");
                windowManager.addView(root, lp);
                popupRoot = root;
                applyColors();
                updateVolume(readVolume());
                scheduleAutoDismiss();
                return;
            } catch (Throwable t) {
                Log.w(SystemActions.TAG, "DockVolumePopup attach failed for type=" + type, t);
                try {
                    windowManager.removeViewImmediate(root);
                } catch (Throwable ignored) {
                }
                root = buildView(cardW, leftMargin, bottomMargin);
            }
        }
        clearViewRefs();
    }

    void dismiss() {
        handler.removeCallbacks(autoDismissTask);
        cancelCarVolumeSteps();
        touching = false;
        View old = popupRoot;
        popupRoot = null;
        clearViewRefs();
        if (old != null && windowManager != null) {
            try {
                windowManager.removeViewImmediate(old);
            } catch (Throwable t) {
                try {
                    windowManager.removeView(old);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    void updateVolume(SystemActions.VolumeState vol) {
        if (popupRoot == null || vol == null || touching) return;
        applyVolumeViews(vol);
    }

    private void applyVolumeViews(SystemActions.VolumeState vol) {
        if (levelView != null) {
            levelView.setText(vol.label());
        }
        if (muteIconView != null) {
            if (vol.muted) {
                muteIconView.setImageDrawable(muteIcon);
            } else {
                if (speakerIcon != null) speakerIcon.setSignalState(true, vol.isLoud() ? 2 : 1, false, 0);
                muteIconView.setImageDrawable(speakerIcon);
            }
        }
        if (sliderView != null) {
            float fraction = vol.muted ? 0f : Math.max(0f, Math.min(1f, vol.level / (float) Math.max(1, vol.max)));
            sliderView.setFraction(fraction);
        }
    }

    private View buildView(int cardW, int leftMargin, int bottomMargin) {
        FrameLayout backdrop = new FrameLayout(context);
        backdrop.setBackgroundColor(Color.TRANSPARENT);
        backdrop.setOnClickListener(v -> dismiss());

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(16), dp(18), dp(16), dp(14));
        card.setClickable(true);
        cardBg = new GradientDrawable();
        cardBg.setCornerRadius(dp(28));
        card.setBackground(cardBg);

        levelView = new TextView(context);
        levelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23);
        levelView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        levelView.setIncludeFontPadding(false);
        levelView.setSingleLine(true);
        levelView.setGravity(Gravity.CENTER);
        card.addView(levelView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        sliderView = new VerticalSliderView(context);
        sliderView.setContentDescription("Громкость мультимедиа");
        LinearLayout.LayoutParams sliderLp = new LinearLayout.LayoutParams(dp(64), dp(256));
        sliderLp.topMargin = dp(14);
        sliderLp.bottomMargin = dp(12);
        card.addView(sliderView, sliderLp);

        muteButton = new FrameLayout(context);
        muteButton.setContentDescription("Выключить звук");
        muteButton.setOnClickListener(v -> {
            toggleMute();
            scheduleAutoDismiss();
        });
        speakerIcon = BarIcons.of(BarIcons.Kind.VOLUME, primaryColor);
        muteIcon = BarIcons.of(BarIcons.Kind.VOLUME_MUTE, primaryColor);
        muteIconView = new ImageView(context);
        muteIconView.setImageDrawable(speakerIcon);
        muteButton.addView(muteIconView, new FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER));
        card.addView(muteButton, new LinearLayout.LayoutParams(dp(68), dp(54)));

        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                cardW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        cardLp.leftMargin = leftMargin;
        cardLp.bottomMargin = bottomMargin;
        backdrop.addView(card, cardLp);
        return backdrop;
    }

    private void applyColors() {
        if (popupRoot == null) return;
        if (cardBg != null) {
            cardBg.setColor(BarConfig.background(surfaceColor, 3));
            cardBg.setStroke(Math.max(1, dp(1)), lightStyle ? 0x1A000000 : 0x24FFFFFF);
        }
        if (levelView != null) levelView.setTextColor(primaryColor);
        if (speakerIcon != null) speakerIcon.setIconColor(primaryColor);
        if (muteIcon != null) muteIcon.setIconColor(primaryColor);
        if (muteButton != null) {
            GradientDrawable mask = new GradientDrawable();
            mask.setColor(Color.WHITE);
            mask.setCornerRadius(dp(18));
            int ripple = lightStyle ? 0x22000000 : 0x2EFFFFFF;
            muteButton.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), null, mask));
        }
        if (sliderView != null) {
            int track = lightStyle ? 0x18000000 : 0x22FFFFFF;
            int fill = accentColor != 0 ? accentColor : primaryColor;
            sliderView.setColors(track, fill);
        }
    }

    private void clearViewRefs() {
        cardBg = null;
        levelView = null;
        sliderView = null;
        muteButton = null;
        muteIconView = null;
        speakerIcon = null;
        muteIcon = null;
    }

    private void scheduleAutoDismiss() {
        handler.removeCallbacks(autoDismissTask);
        if (!touching && popupRoot != null) {
            handler.postDelayed(autoDismissTask, AUTO_DISMISS_MS);
        }
    }

    private SystemActions.VolumeState readVolume() {
        SystemActions.VolumeState car = carVolume != null ? carVolume.readGroup(SystemActions.CAR_GROUP_MEDIA) : null;
        if (car != null) return car;
        return SystemActions.readVolume(context);
    }

    private void setVolumeFraction(float fraction) {
        SystemActions.VolumeState state = readVolume();
        int target = Math.round(Math.max(0f, Math.min(1f, fraction)) * state.max);
        if (!state.carScale) {
            if (state.level != target || (state.muted && target > 0)) {
                try {
                    AudioManager audio = context.getSystemService(AudioManager.class);
                    if (audio != null) {
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
                    }
                } catch (RuntimeException e) {
                    Log.w(SystemActions.TAG, "DockVolumePopup setStreamVolume failed", e);
                }
            }
            SystemActions.VolumeState updated = readVolume();
            applyVolumeViews(updated);
            if (onVolumeChanged != null) onVolumeChanged.run();
            return;
        }

        if (carVolume != null && carVolume.setGroupVolume(SystemActions.CAR_GROUP_MEDIA, target)) {
            SystemActions.VolumeState updated = new SystemActions.VolumeState(target, state.max, target == 0, true);
            applyVolumeViews(updated);
            if (onVolumeChanged != null) onVolumeChanged.run();
            return;
        }

        handler.removeCallbacks(carVolumeStep);
        if (lastCarStep == 0 || SystemClock.uptimeMillis() - lastCarStep > CAR_VOLUME_SETTLE_MS) {
            sentCarLevel = state.level;
        }
        volumeTarget = target;
        if (state.muted && target > 0 && target == state.level && target == sentCarLevel) {
            SystemActions.adjustVolume(context, AudioManager.ADJUST_UNMUTE, 0);
        }
        applyVolumeViews(new SystemActions.VolumeState(target, state.max, target == 0, true));
        stepCarVolume();
    }

    private void stepCarVolume() {
        int step = Integer.compare(volumeTarget, sentCarLevel);
        if (step == 0) {
            if (onVolumeChanged != null) onVolumeChanged.run();
            return;
        }
        SystemActions.adjustVolume(context,
                step > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
        sentCarLevel += step;
        lastCarStep = SystemClock.uptimeMillis();
        if (sentCarLevel != volumeTarget) {
            handler.postDelayed(carVolumeStep, 16);
        } else if (onVolumeChanged != null) {
            handler.postDelayed(onVolumeChanged, 100);
        }
    }

    private void cancelCarVolumeSteps() {
        handler.removeCallbacks(carVolumeStep);
        lastCarStep = 0;
    }

    private void toggleMute() {
        cancelCarVolumeSteps();
        if (carVolume != null && carVolume.toggleGroupMute(SystemActions.CAR_GROUP_MEDIA)) {
            handler.postDelayed(() -> {
                SystemActions.VolumeState vol = readVolume();
                if (popupRoot != null) applyVolumeViews(vol);
                if (onVolumeChanged != null) onVolumeChanged.run();
            }, 120);
            return;
        }
        SystemActions.adjustVolume(context, AudioManager.ADJUST_TOGGLE_MUTE, 0);
        handler.postDelayed(() -> {
            SystemActions.VolumeState vol = readVolume();
            if (popupRoot != null) applyVolumeViews(vol);
            if (onVolumeChanged != null) onVolumeChanged.run();
        }, 120);
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private final class VerticalSliderView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds = new RectF();
        private final Path clipPath = new Path();
        private int trackColor = 0x22FFFFFF;
        private int fillColor = Color.WHITE;
        private float fraction;

        VerticalSliderView(Context context) {
            super(context);
        }

        void setColors(int track, int fill) {
            this.trackColor = track;
            this.fillColor = fill;
            invalidate();
        }

        void setFraction(float newFraction) {
            float clamped = Math.max(0f, Math.min(1f, newFraction));
            if (this.fraction != clamped) {
                this.fraction = clamped;
                invalidate();
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                touching = true;
                handler.removeCallbacks(autoDismissTask);
                updateFromTouch(event.getY());
                return true;
            }
            if (!touching) return true;
            if (action == MotionEvent.ACTION_MOVE) {
                updateFromTouch(event.getY());
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                    || action == MotionEvent.ACTION_POINTER_DOWN) {
                if (action == MotionEvent.ACTION_UP) {
                    updateFromTouch(event.getY());
                    performClick();
                } else {
                    cancelCarVolumeSteps();
                }
                touching = false;
                scheduleAutoDismiss();
            }
            return true;
        }

        @Override
        public boolean performClick() {
            return super.performClick();
        }

        private void updateFromTouch(float y) {
            int h = getHeight();
            if (h <= 0) return;
            float next = 1f - Math.max(0f, Math.min(1f, y / h));
            setFraction(next);
            setVolumeFraction(next);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float radius = dp(20);
            bounds.set(0, 0, w, h);
            clipPath.reset();
            clipPath.addRoundRect(bounds, radius, radius, Path.Direction.CW);

            canvas.save();
            canvas.clipPath(clipPath);

            paint.setColor(trackColor);
            canvas.drawRect(bounds, paint);

            if (fraction > 0f) {
                float fillTop = h * (1f - fraction);
                paint.setColor(fillColor);
                canvas.drawRect(0, fillTop, w, h, paint);
            }

            canvas.restore();
        }
    }
}
