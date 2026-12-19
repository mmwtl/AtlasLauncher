package com.ecarx.systemui.plugin;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static android.view.View.GONE;
import static android.view.View.INVISIBLE;
import static android.view.View.VISIBLE;

final class MediaCard {
    private final Context context;
    private final MediaSessionTracker tracker;
    private final int ink;
    private final int muted;
    private final int tile;
    private final int inverse;
    final TextView source;
    private final TextView title;
    private final TextView artist;
    private final TextView elapsed;
    private final TextView duration;
    private final ImageView cover;
    private final ImageView play;
    private final ImageView leftOuterAction;
    private final ImageView leftInnerAction;
    private final ImageView rightInnerAction;
    private final ImageView rightOuterAction;
    private final SeekBar progress;
    private final LinearLayout times;
    private final LinearLayout controls;
    private final LinearLayout customActionsRow;
    private MediaSessionTracker.Snapshot state;
    private List<MediaSessionTracker.CustomAction> renderedCustomActions;
    private boolean dragging;
    private final MediaCover artwork;
    private final Runnable tick = this::refreshPosition;

    MediaCard(LinearLayout parent, MediaSessionTracker tracker, StatusPopupController popup) {
        context = parent.getContext();
        this.tracker = tracker;
        ink = popup.primaryTextColor();
        muted = popup.mutedTextColor();
        tile = popup.tileBgColor();
        inverse = popup.inverseColor();
        source = label(22, muted);
        BarIcons.IconDrawable note = BarIcons.of(BarIcons.Kind.MUSIC, muted);
        note.setBounds(0, 0, dp(32), dp(32));
        source.setCompoundDrawables(note, null, null, null);
        source.setCompoundDrawablePadding(dp(14));
        source.setGravity(Gravity.CENTER_VERTICAL);

        View.OnClickListener open = v -> {
            popup.dismiss();
            tracker.openPlayer();
        };
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        cover = new ImageView(context);
        artwork = new MediaCover(cover, BarIcons.of(BarIcons.Kind.MUSIC, muted), dp(42));
        cover.setBackground(background(tile, 22));
        cover.setClipToOutline(true);
        cover.setOnClickListener(open);
        cover.setContentDescription("Открыть плеер");
        row.addView(cover, new LayoutParams(dp(160), dp(160)));
        LinearLayout details = new LinearLayout(context);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(dp(24), 0, 0, 0);
        title = label(31, ink);
        title.setSingleLine(false);
        title.setMaxLines(2);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        artist = label(24, muted);
        details.addView(title);
        details.addView(artist);
        progress = new SeekBar(context) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) dragging = false;
                return super.dispatchTouchEvent(event);
            }
        };
        progress.setMax(10000);
        progress.setContentDescription("Позиция воспроизведения");
        ColorStateList accent = ColorStateList.valueOf(popup.progressColor());
        progress.setProgressTintList(accent);
        progress.setThumbTintList(accent);
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(tile));
        progress.setPadding(dp(12), 0, dp(12), 0);
        progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) {
                dragging = true;
            }

            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser) elapsed.setText(time(state.duration * value / bar.getMax()));
            }

            @Override public void onStopTrackingTouch(SeekBar bar) {
                if (dragging) tracker.seekTo(state.duration * bar.getProgress() / bar.getMax());
                dragging = false;
            }
        });
        details.addView(progress, new LayoutParams(-1, dp(56)));
        times = new LinearLayout(context);
        elapsed = label(19, muted);
        duration = label(19, muted);
        times.addView(elapsed, new LayoutParams(0, -2, 1));
        times.addView(duration);
        details.addView(times);
        row.addView(details, new LayoutParams(0, -2, 1));
        parent.addView(row);

        controls = new LinearLayout(context);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(0, dp(28), 0, dp(28));
        leftOuterAction = addSideActionSlot(controls, 0, dp(20));
        leftInnerAction = addSideActionSlot(controls, 0, dp(24));
        control(controls, BarIcons.Kind.MEDIA_PREV, "Предыдущий трек", tracker::previous, false);
        play = control(controls, BarIcons.Kind.MEDIA_PLAY, "Воспроизвести", tracker::playPause, true);
        control(controls, BarIcons.Kind.MEDIA_NEXT, "Следующий трек", tracker::next, false);
        rightInnerAction = addSideActionSlot(controls, dp(24), 0);
        rightOuterAction = addSideActionSlot(controls, dp(20), 0);
        parent.addView(controls);

        customActionsRow = new LinearLayout(context);
        customActionsRow.setGravity(Gravity.CENTER);
        customActionsRow.setPadding(0, 0, 0, dp(24));
        customActionsRow.setVisibility(GONE);
        parent.addView(customActionsRow);

        TextView button = label(23, ink);
        button.setText("Открыть плеер");
        button.setGravity(Gravity.CENTER);
        button.setBackground(background(tile, 36));
        button.setOnClickListener(open);
        parent.addView(button, new LayoutParams(-1, dp(72)));
    }

    void update(MediaSessionTracker.Snapshot next) {
        if (state == null || !state.title.equals(next.title) || !state.artist.equals(next.artist)
                || !state.packageName.equals(next.packageName) || state.duration != next.duration
                || !state.source.equals(next.source) || state.fromWidget != next.fromWidget
                || !next.canSeek) dragging = false;
        state = next;
        source.setText(next.source.isEmpty() ? "Медиаплеер" : next.source);
        title.setText(next.title.isEmpty() ? next.displayLabel() : next.title);
        artist.setText(next.artist);
        artist.setVisibility(next.title.isEmpty() || next.artist.isEmpty() ? GONE : VISIBLE);
        play.setImageDrawable(BarIcons.of(next.playing
                ? BarIcons.Kind.MEDIA_PAUSE : BarIcons.Kind.MEDIA_PLAY, inverse));
        play.setContentDescription(next.playing ? "Пауза" : "Воспроизвести");
        artwork.update(next);
        progress.setEnabled(next.canSeek);
        if (progress.getThumb() != null) progress.getThumb().setAlpha(next.canSeek ? 255 : 0);
        updateCustomActions(next.customActions);
        refreshPosition();
    }

    private void updateCustomActions(List<MediaSessionTracker.CustomAction> nextActions) {
        List<MediaSessionTracker.CustomAction> actions = nextActions == null
                ? Collections.emptyList() : nextActions;
        if (actions.equals(renderedCustomActions)) return;
        renderedCustomActions = actions;
        customActionsRow.removeAllViews();

        List<MediaSessionTracker.CustomAction> validActions = new ArrayList<>(actions.size());
        List<Drawable> validIcons = new ArrayList<>(actions.size());
        for (MediaSessionTracker.CustomAction action : actions) {
            Drawable icon = CustomActionIcons.load(context, action);
            if (icon == null) continue;
            validActions.add(action);
            validIcons.add(icon);
        }

        int count = validActions.size();
        if (count == 0) {
            clearSideAction(leftOuterAction, GONE);
            clearSideAction(leftInnerAction, GONE);
            clearSideAction(rightInnerAction, GONE);
            clearSideAction(rightOuterAction, GONE);
            customActionsRow.setVisibility(GONE);
            controls.setPadding(0, dp(28), 0, dp(28));
        } else if (count == 1) {
            clearSideAction(leftOuterAction, GONE);
            clearSideAction(leftInnerAction, INVISIBLE);
            bindCustomAction(rightInnerAction, validActions.get(0), validIcons.get(0));
            clearSideAction(rightOuterAction, GONE);
            customActionsRow.setVisibility(GONE);
            controls.setPadding(0, dp(28), 0, dp(28));
        } else if (count == 2) {
            clearSideAction(leftOuterAction, GONE);
            bindCustomAction(leftInnerAction, validActions.get(0), validIcons.get(0));
            bindCustomAction(rightInnerAction, validActions.get(1), validIcons.get(1));
            clearSideAction(rightOuterAction, GONE);
            customActionsRow.setVisibility(GONE);
            controls.setPadding(0, dp(28), 0, dp(28));
        } else if (count == 3) {
            clearSideAction(leftOuterAction, INVISIBLE);
            bindCustomAction(leftInnerAction, validActions.get(0), validIcons.get(0));
            bindCustomAction(rightInnerAction, validActions.get(1), validIcons.get(1));
            bindCustomAction(rightOuterAction, validActions.get(2), validIcons.get(2));
            customActionsRow.setVisibility(GONE);
            controls.setPadding(0, dp(28), 0, dp(28));
        } else if (count == 4) {
            bindCustomAction(leftOuterAction, validActions.get(0), validIcons.get(0));
            bindCustomAction(leftInnerAction, validActions.get(1), validIcons.get(1));
            bindCustomAction(rightInnerAction, validActions.get(2), validIcons.get(2));
            bindCustomAction(rightOuterAction, validActions.get(3), validIcons.get(3));
            customActionsRow.setVisibility(GONE);
            controls.setPadding(0, dp(28), 0, dp(28));
        } else {
            clearSideAction(leftOuterAction, GONE);
            clearSideAction(leftInnerAction, GONE);
            clearSideAction(rightInnerAction, GONE);
            clearSideAction(rightOuterAction, GONE);
            int size = dp(72);
            int gap = dp(20);
            for (int i = 0; i < count; i++) {
                ImageView button = makeCustomActionButton();
                bindCustomAction(button, validActions.get(i), validIcons.get(i));
                LayoutParams lp = new LayoutParams(size, size);
                if (i > 0) lp.leftMargin = gap;
                customActionsRow.addView(button, lp);
            }
            customActionsRow.setVisibility(VISIBLE);
            controls.setPadding(0, dp(28), 0, dp(20));
        }
    }

    private ImageView addSideActionSlot(LinearLayout parent, int leftMargin, int rightMargin) {
        ImageView button = makeCustomActionButton();
        button.setVisibility(GONE);
        LayoutParams lp = new LayoutParams(dp(72), dp(72));
        lp.leftMargin = leftMargin;
        lp.rightMargin = rightMargin;
        parent.addView(button, lp);
        return button;
    }

    private ImageView makeCustomActionButton() {
        ImageView button = new ImageView(context);
        int padding = dp(18);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        button.setPadding(padding, padding, padding, padding);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(ink),
                background(tile, 36), null));
        button.setImageTintList(ColorStateList.valueOf(ink));
        return button;
    }

    private void bindCustomAction(ImageView button, MediaSessionTracker.CustomAction action, Drawable icon) {
        button.setImageDrawable(icon);
        button.setContentDescription(action.label());
        button.setOnClickListener(v -> tracker.customAction(action));
        button.setClickable(true);
        button.setVisibility(VISIBLE);
    }

    private static void clearSideAction(ImageView button, int visibility) {
        button.setImageDrawable(null);
        button.setContentDescription(null);
        button.setOnClickListener(null);
        button.setClickable(false);
        button.setVisibility(visibility);
    }

    private void refreshPosition() {
        progress.removeCallbacks(tick);
        long position = state.positionNow();
        progress.setVisibility(position < 0 ? GONE : VISIBLE);
        times.setVisibility(progress.getVisibility());
        if (position < 0) return;
        if (!dragging) {
            elapsed.setText(time(position));
            duration.setText(time(state.duration));
            progress.setProgress((int) (position * progress.getMax() / state.duration));
        }
        if (state.playing && state.positionElapsed > 0 && state.speed != 0 && position < state.duration) {
            progress.postDelayed(tick, 500);
        }
    }

    void stop() {
        progress.removeCallbacks(tick);
        artwork.update(null);
    }

    private ImageView control(LinearLayout parent, BarIcons.Kind icon, String label,
                              Runnable action, boolean main) {
        ImageView button = new ImageView(context);
        int size = dp(main ? 104 : 84);
        int padding = dp(main ? 24 : 20);
        button.setPadding(padding, padding, padding, padding);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(main ? inverse : ink),
                background(main ? ink : tile, 52), null));
        button.setImageDrawable(BarIcons.of(icon, main ? inverse : ink));
        button.setOnClickListener(v -> action.run());
        button.setContentDescription(label);
        LayoutParams lp = new LayoutParams(size, size);
        if (main) lp.leftMargin = lp.rightMargin = dp(38);
        parent.addView(button, lp);
        return button;
    }

    private GradientDrawable background(int color, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    private TextView label(int size, int color) {
        TextView label = new TextView(context);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setSingleLine();
        label.setEllipsize(TextUtils.TruncateAt.END);
        return label;
    }

    private static String time(long ms) {
        return String.format(Locale.ROOT, "%d:%02d", ms / 60000, ms / 1000 % 60);
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
