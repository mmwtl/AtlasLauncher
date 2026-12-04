package com.mmwtl.atlaslauncher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Full-screen editor for user-created themes, plus HSV/HEX colour picker and
 * share-code export/import dialogs.
 */
final class ThemeEditor {
    private static final int[] QUICK_COLORS = {
            0xFF12161F, 0xFF232528, 0xFFF2F4F8, 0xFFFFFFFF,
            0xFF3B82F6, 0xFF26A69A, 0xFFD98A3C, 0xFFD9415A,
            0xFF28B478, 0xFF7666ED
    };

    private static final class MutablePalette {
        int surface;
        int raised;
        int tileOff;
        int stroke;
        int strokeAlpha;
        int text;
        int textMuted;
        int accent;
        int mediaAccent;
        int softTile;
        int softContent;
        int onAccent;
        int ripple;
        int defaultOpacity;

        MutablePalette(AtlasTheme.Palette p) {
            copyFrom(p);
        }

        void copyFrom(AtlasTheme.Palette p) {
            surface = p.surface;
            raised = p.raised;
            tileOff = p.tileOff;
            stroke = p.stroke;
            strokeAlpha = p.strokeAlpha;
            text = p.text;
            textMuted = p.textMuted;
            accent = p.accent;
            mediaAccent = p.mediaAccent;
            softTile = p.softTile;
            softContent = p.softContent;
            onAccent = p.onAccent;
            ripple = p.ripple;
            defaultOpacity = p.defaultOpacity;
        }

        AtlasTheme.Palette freeze() {
            return new AtlasTheme.Palette(surface, raised, tileOff, stroke, strokeAlpha,
                    text, textMuted, accent, mediaAccent, softTile, softContent, onAccent,
                    ripple, defaultOpacity);
        }
    }

    static final class Draft {
        private final String id;
        private final MutablePalette day;
        private final MutablePalette night;
        private String title;
        private boolean editNight;
        private boolean advancedOpen;

        private Draft(String id, String title, AtlasTheme.Palette day, AtlasTheme.Palette night,
                boolean editNight) {
            this.id = id;
            this.title = title;
            this.day = new MutablePalette(day);
            this.night = new MutablePalette(night);
            this.editNight = editNight;
        }

        private Draft(Bundle state) {
            this(state.getString("id"), state.getString("title"),
                    (AtlasTheme.Palette) state.getSerializable("day"),
                    (AtlasTheme.Palette) state.getSerializable("night"), state.getBoolean("edit_night"));
            advancedOpen = state.getBoolean("advanced_open");
        }

        Bundle saveState() {
            Bundle state = new Bundle();
            state.putString("id", id);
            state.putString("title", title);
            state.putSerializable("day", day.freeze());
            state.putSerializable("night", night.freeze());
            state.putBoolean("edit_night", editNight);
            state.putBoolean("advanced_open", advancedOpen);
            return state;
        }

        private AtlasTheme.Spec toSpec(String name) {
            return new AtlasTheme.Spec(id, name, CustomThemes.DEFAULT_SUBTITLE,
                    day.freeze(), night.freeze(), true);
        }

        private MutablePalette palette() {
            return editNight ? night : day;
        }
    }

    private ThemeEditor() { }

    static Draft build(Activity activity, LinearLayout content, String editThemeId,
            String baseThemeId, String applyPrefKey, boolean initialNight, Bundle savedDraft) {
        AtlasTheme.Spec existing = CustomThemes.findById(activity, editThemeId);
        final Draft draft;
        if (savedDraft != null) {
            draft = new Draft(savedDraft);
        } else {
            AtlasTheme.Spec source = existing != null ? existing : AtlasTheme.resolveById(activity, baseThemeId);
            String id = existing != null ? existing.id : CustomThemes.newId();
            String title = existing != null ? existing.title : source.title + " (своя)";
            draft = new Draft(id, title, source.day, source.night, initialNight);
        }

        // ---- Preview card ----
        LinearLayout previewCard = Ui.card(activity);
        previewCard.addView(Ui.heading(activity, "Предпросмотр", 18));

        LinearLayout modeRow = new LinearLayout(activity);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView daySeg = Ui.segment(activity, "День");
        TextView nightSeg = Ui.segment(activity, "Ночь");
        Ui.addSegment(modeRow, daySeg);
        Ui.addSegment(modeRow, nightSeg);
        previewCard.addView(modeRow, margin(activity, 12));

        // Backdrop behind the sample card so opacity and stroke are visible.
        LinearLayout previewStage = new LinearLayout(activity);
        previewStage.setOrientation(LinearLayout.VERTICAL);
        previewStage.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14));
        LinearLayout sampleWidget = new LinearLayout(activity);
        sampleWidget.setOrientation(LinearLayout.VERTICAL);
        sampleWidget.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 14));

        LinearLayout sampleHeader = new LinearLayout(activity);
        sampleHeader.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout sampleTexts = column(activity);
        TextView sampleTitle = Ui.heading(activity, "Виджет Atlas", 16);
        TextView sampleSub = Ui.text(activity, "Вторичный текст и статус", 12, Ui.TEXT_SECONDARY);
        sampleTexts.addView(sampleTitle);
        sampleTexts.addView(sampleSub);
        sampleHeader.addView(sampleTexts, new LinearLayout.LayoutParams(0, -2, 1));
        TextView sampleRaised = Ui.text(activity, "Кнопка", 12, Ui.TEXT);
        sampleRaised.setPadding(dp(activity, 12), dp(activity, 6), dp(activity, 12), dp(activity, 6));
        sampleHeader.addView(sampleRaised);
        sampleWidget.addView(sampleHeader);

        LinearLayout sampleTiles = new LinearLayout(activity);
        sampleTiles.setOrientation(LinearLayout.HORIZONTAL);
        TextView tileAccent = sampleTile(activity, "Активно");
        TextView tileSoft = sampleTile(activity, "Мягко");
        TextView tileOff = sampleTile(activity, "Выкл");
        LinearLayout.LayoutParams tp1 = new LinearLayout.LayoutParams(0, -2, 1);
        tp1.rightMargin = dp(activity, 8);
        LinearLayout.LayoutParams tp2 = new LinearLayout.LayoutParams(0, -2, 1);
        tp2.rightMargin = dp(activity, 8);
        LinearLayout.LayoutParams tp3 = new LinearLayout.LayoutParams(0, -2, 1);
        sampleTiles.addView(tileAccent, tp1);
        sampleTiles.addView(tileSoft, tp2);
        sampleTiles.addView(tileOff, tp3);
        sampleWidget.addView(sampleTiles, margin(activity, 12));

        View mediaBarTrack = new View(activity);
        LinearLayout mediaBarWrap = new LinearLayout(activity);
        mediaBarWrap.setOrientation(LinearLayout.HORIZONTAL);
        View mediaBarFill = new View(activity);
        mediaBarWrap.addView(mediaBarFill, new LinearLayout.LayoutParams(0, dp(activity, 5), 6));
        mediaBarWrap.addView(mediaBarTrack, new LinearLayout.LayoutParams(0, dp(activity, 5), 4));
        sampleWidget.addView(mediaBarWrap, margin(activity, 12));

        previewStage.addView(sampleWidget);
        previewCard.addView(previewStage, margin(activity, 12));
        content.addView(previewCard);

        // ---- Name and base preset card ----
        LinearLayout metaCard = Ui.card(activity);
        metaCard.addView(Ui.heading(activity, "Название и основа", 18));
        EditText nameInput = new EditText(activity);
        nameInput.setSingleLine(true);
        nameInput.setText(draft.title);
        nameInput.setHint("Название темы");
        nameInput.setTextColor(Ui.TEXT);
        nameInput.setHintTextColor(Ui.TEXT_SECONDARY);
        nameInput.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(activity, 8)));
        nameInput.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        nameInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                draft.title = s.toString();
            }
        });
        metaCard.addView(nameInput, margin(activity, 10));

        Button pickBase = Ui.button(activity, "Взять цвета из готовой темы…");
        metaCard.addView(pickBase, margin(activity, 10));
        content.addView(metaCard);

        // ---- Main colors card ----
        LinearLayout colorsCard = Ui.card(activity);
        TextView colorsTitle = Ui.heading(activity, "Основные цвета", 18);
        colorsCard.addView(colorsTitle);
        LinearLayout mainRows = column(activity);
        colorsCard.addView(mainRows, margin(activity, 6));

        // Stroke alpha & default opacity sliders
        LinearLayout strokeHead = new LinearLayout(activity);
        strokeHead.setGravity(Gravity.CENTER_VERTICAL);
        strokeHead.addView(Ui.text(activity, "Прозрачность контура", 14, Ui.TEXT),
                new LinearLayout.LayoutParams(0, -2, 1));
        TextView strokeValue = Ui.text(activity, "", 14, Ui.TEXT_SECONDARY);
        strokeHead.addView(strokeValue);
        colorsCard.addView(strokeHead, margin(activity, 14));
        SeekBar strokeSlider = new SeekBar(activity);
        strokeSlider.setMax(255);
        colorsCard.addView(strokeSlider, margin(activity, 4));

        LinearLayout opacityHead = new LinearLayout(activity);
        opacityHead.setGravity(Gravity.CENTER_VERTICAL);
        opacityHead.addView(Ui.text(activity, "Непрозрачность карточек по умолчанию", 14, Ui.TEXT),
                new LinearLayout.LayoutParams(0, -2, 1));
        TextView opacityValue = Ui.text(activity, "", 14, Ui.TEXT_SECONDARY);
        opacityHead.addView(opacityValue);
        colorsCard.addView(opacityHead, margin(activity, 12));
        SeekBar opacitySlider = new SeekBar(activity);
        opacitySlider.setMax(20);
        colorsCard.addView(opacitySlider, margin(activity, 4));
        content.addView(colorsCard);

        // ---- Advanced colors card ----
        LinearLayout advCard = Ui.card(activity);
        LinearLayout advHeader = new LinearLayout(activity);
        advHeader.setGravity(Gravity.CENTER_VERTICAL);
        advHeader.setClickable(true);
        advHeader.addView(Ui.heading(activity, "Дополнительные цвета", 18),
                new LinearLayout.LayoutParams(0, -2, 1));
        TextView advChevron = Ui.text(activity, "▾", 18, Ui.ACCENT);
        advHeader.addView(advChevron);
        advCard.addView(advHeader);

        LinearLayout advBody = column(activity);
        Button autoDerive = Ui.button(activity, "Подобрать автоматически от фона и акцента");
        advBody.addView(autoDerive, margin(activity, 10));
        LinearLayout advRows = column(activity);
        advBody.addView(advRows, margin(activity, 6));
        advCard.addView(advBody);
        content.addView(advCard);

        // ---- Action buttons ----
        LinearLayout actionsCard = Ui.card(activity);
        Button saveButton = Ui.button(activity, "Сохранить и применить");
        saveButton.setBackground(Ui.rounded(Ui.ACCENT, dp(activity, 8)));
        saveButton.setTextColor(Ui.ON_ACCENT);
        saveButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        actionsCard.addView(saveButton, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout secondaryActions = new LinearLayout(activity);
        secondaryActions.setOrientation(LinearLayout.HORIZONTAL);
        Button shareButton = Ui.button(activity, "Поделиться кодом");
        LinearLayout.LayoutParams shareParams = new LinearLayout.LayoutParams(0, -2, 1);
        secondaryActions.addView(shareButton, shareParams);
        if (existing != null) {
            Button deleteButton = Ui.button(activity, "Удалить");
            deleteButton.setTextColor(0xFFFF8A80);
            LinearLayout.LayoutParams delParams = new LinearLayout.LayoutParams(0, -2, 1);
            delParams.leftMargin = dp(activity, 10);
            secondaryActions.addView(deleteButton, delParams);
            deleteButton.setOnClickListener(v -> confirmDelete(activity, draft.id, draft.title));
        }
        actionsCard.addView(secondaryActions, margin(activity, 10));
        content.addView(actionsCard);

        // ---- Sync UI ----
        final Runnable[] syncRef = new Runnable[1];
        Runnable sync = () -> {
            MutablePalette p = draft.palette();
            Ui.setSegmentSelected(activity, daySeg, !draft.editNight);
            Ui.setSegmentSelected(activity, nightSeg, draft.editNight);
            colorsTitle.setText(draft.editNight ? "Основные цвета (ночь)" : "Основные цвета (день)");

            // Update preview
            previewStage.setBackground(Ui.rounded(draft.editNight ? 0xFF0A0D12 : 0xFFCFD6DF, dp(activity, 12)));
            int cardBg = AtlasTheme.withAlpha(p.surface, Math.round(p.defaultOpacity * 2.55f));
            GradientDrawable cardDrawable = Ui.rounded(cardBg, dp(activity, 18));
            if (p.strokeAlpha > 0) {
                cardDrawable.setStroke(Math.max(1, dp(activity, 1)),
                        AtlasTheme.withAlpha(p.stroke, p.strokeAlpha));
            }
            sampleWidget.setBackground(cardDrawable);
            sampleTitle.setTextColor(p.text);
            sampleSub.setTextColor(p.textMuted);
            sampleRaised.setBackground(Ui.rounded(p.raised, dp(activity, 8)));
            sampleRaised.setTextColor(p.text);

            tileAccent.setBackground(Ui.rounded(p.accent, dp(activity, 10)));
            tileAccent.setTextColor(p.onAccent);
            tileSoft.setBackground(Ui.rounded(p.softTile, dp(activity, 10)));
            tileSoft.setTextColor(p.softContent);
            tileOff.setBackground(Ui.rounded(p.tileOff, dp(activity, 10)));
            tileOff.setTextColor(p.textMuted);
            mediaBarFill.setBackground(Ui.rounded(p.mediaAccent, dp(activity, 3)));
            mediaBarTrack.setBackground(Ui.rounded(p.tileOff, dp(activity, 3)));

            // Sliders
            strokeSlider.setProgress(p.strokeAlpha);
            strokeValue.setText(p.strokeAlpha == 0 ? "Выкл" : Math.round(p.strokeAlpha * 100f / 255f) + "%");
            opacitySlider.setProgress(p.defaultOpacity / 5);
            opacityValue.setText(p.defaultOpacity + "%");

            // Color rows
            mainRows.removeAllViews();
            addColorRow(activity, mainRows, "Фон карточки", () -> p.surface, c -> p.surface = c, false, syncRef[0]);
            addColorRow(activity, mainRows, "Приподнятый фон / кнопки", () -> p.raised, c -> p.raised = c, false, syncRef[0]);
            addColorRow(activity, mainRows, "Неактивная плитка", () -> p.tileOff, c -> p.tileOff = c, false, syncRef[0]);
            addColorRow(activity, mainRows, "Акцент", () -> p.accent, c -> p.accent = c, false, syncRef[0]);
            addColorRow(activity, mainRows, "Акцент медиа", () -> p.mediaAccent, c -> p.mediaAccent = c, false, syncRef[0]);
            addColorRow(activity, mainRows, "Основной текст", () -> p.text, c -> p.text = c, false, syncRef[0]);
            addColorRow(activity, mainRows, "Вторичный текст", () -> p.textMuted, c -> p.textMuted = c, false, syncRef[0]);
            addColorRow(activity, mainRows, "Контур карточки", () -> p.stroke, c -> p.stroke = c, false, syncRef[0]);

            advChevron.setText(draft.advancedOpen ? "▴" : "▾");
            advBody.setVisibility(draft.advancedOpen ? View.VISIBLE : View.GONE);
            advRows.removeAllViews();
            if (draft.advancedOpen) {
                addColorRow(activity, advRows, "Мягкая плитка", () -> p.softTile, c -> p.softTile = c, false, syncRef[0]);
                addColorRow(activity, advRows, "Текст мягкой плитки", () -> p.softContent, c -> p.softContent = c, false, syncRef[0]);
                addColorRow(activity, advRows, "Текст на акценте", () -> p.onAccent, c -> p.onAccent = c, false, syncRef[0]);
                addColorRow(activity, advRows, "Эффект нажатия", () -> p.ripple, c -> p.ripple = c, true, syncRef[0]);
            }
        };
        syncRef[0] = sync;

        daySeg.setOnClickListener(v -> {
            draft.editNight = false;
            sync.run();
        });
        nightSeg.setOnClickListener(v -> {
            draft.editNight = true;
            sync.run();
        });
        advHeader.setOnClickListener(v -> {
            draft.advancedOpen = !draft.advancedOpen;
            sync.run();
        });
        autoDerive.setOnClickListener(v -> {
            MutablePalette p = draft.palette();
            p.copyFrom(CustomThemes.deriveSecondary(p.freeze(), draft.editNight));
            sync.run();
            Toast.makeText(activity, "Дополнительные цвета подобраны", Toast.LENGTH_SHORT).show();
        });
        strokeSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (!user) return;
                draft.palette().strokeAlpha = progress;
                sync.run();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        opacitySlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (!user) return;
                draft.palette().defaultOpacity = progress * 5;
                sync.run();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        pickBase.setOnClickListener(v -> showBasePresetDialog(activity, draft.editNight, (preset, both) -> {
            if (both) {
                draft.day.copyFrom(preset.day);
                draft.night.copyFrom(preset.night);
            } else {
                draft.palette().copyFrom(preset.palette(draft.editNight));
            }
            sync.run();
        }));
        shareButton.setOnClickListener(v -> showShareDialog(activity, draft.toSpec(draft.title)));
        saveButton.setOnClickListener(v -> {
            String finalTitle = draft.title.trim();
            if (finalTitle.isEmpty()) {
                finalTitle = "Моя тема";
            }
            AtlasTheme.Spec spec = draft.toSpec(finalTitle);
            CustomThemes.save(activity, spec);
            String targetKey = applyPrefKey == null || applyPrefKey.isEmpty()
                    ? AtlasTheme.KEY_COLOR_THEME : applyPrefKey;
            activity.getSharedPreferences(HomeActivity.PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(targetKey, spec.id)
                    .apply();
            ThemeProvider.notifyChanged(activity);
            Toast.makeText(activity, "Тема сохранена и применена", Toast.LENGTH_SHORT).show();
            activity.finish();
        });

        sync.run();
        return draft;
    }

    private interface BasePresetPicked {
        void onPicked(AtlasTheme preset, boolean bothModes);
    }

    private static void showBasePresetDialog(Activity activity, boolean isNight, BasePresetPicked picked) {
        AtlasTheme[] presets = AtlasTheme.values();
        String[] labels = new String[presets.length];
        for (int i = 0; i < presets.length; i++) {
            labels[i] = presets[i].title;
        }
        showSized(activity, new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Взять цвета из темы")
                .setItems(labels, (dialog, which) -> {
                    AtlasTheme chosen = presets[which];
                    String modeName = isNight ? "только для ночи" : "только для дня";
                    showSized(activity, new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                            .setTitle(chosen.title)
                            .setMessage("Скопировать цвета этой темы в день и ночь или " + modeName + "?")
                            .setPositiveButton("День и ночь", (d, w) -> picked.onPicked(chosen, true))
                            .setNeutralButton(isNight ? "Только ночь" : "Только день", (d, w) -> picked.onPicked(chosen, false))
                            .setNegativeButton("Отмена", null)
                            .create());
                })
                .setNegativeButton("Отмена", null)
                .create());
    }

    private static void confirmDelete(Activity activity, String themeId, String title) {
        showSized(activity, new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Удалить тему?")
                .setMessage("Тема «" + (title == null || title.trim().isEmpty() ? "Моя тема" : title.trim())
                        + "» будет удалена.")
                .setPositiveButton("Удалить", (d, w) -> {
                    CustomThemes.delete(activity, themeId);
                    ThemeProvider.notifyChanged(activity);
                    Toast.makeText(activity, "Тема удалена", Toast.LENGTH_SHORT).show();
                    activity.finish();
                })
                .setNegativeButton("Отмена", null)
                .create());
    }

    private static void addColorRow(Activity activity, LinearLayout parent, String label,
            IntSupplier getter, IntConsumer setter, boolean allowAlpha, Runnable changed) {
        int color = getter.getAsInt();
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
        row.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(activity, 8)));
        row.setClickable(true);

        View dot = new View(activity);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(color);
        circle.setStroke(dp(activity, 1), 0x55FFFFFF);
        dot.setBackground(circle);
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(activity, 24), dp(activity, 24));
        dotParams.rightMargin = dp(activity, 12);
        row.addView(dot, dotParams);

        row.addView(Ui.text(activity, label, 14, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        TextView hexView = Ui.text(activity, CustomThemes.formatHex(color, allowAlpha), 13, Ui.TEXT_SECONDARY);
        hexView.setTypeface(Typeface.MONOSPACE);
        row.addView(hexView);

        row.setOnClickListener(v -> showColorPicker(activity, label, getter.getAsInt(), allowAlpha, chosen -> {
            setter.accept(chosen);
            changed.run();
        }));
        parent.addView(row, margin(activity, 6));
    }

    // ---- Visual HSV + HEX colour picker ----

    static void showColorPicker(Activity activity, String title, int initialColor,
            boolean allowAlpha, IntConsumer onChosen) {
        final float[] hsv = new float[3];
        Color.colorToHSV(initialColor, hsv);
        final int[] alpha = {allowAlpha ? Color.alpha(initialColor) : 255};
        final boolean[] updating = {false};

        LinearLayout body = column(activity);
        body.setPadding(dp(activity, 20), dp(activity, 12), dp(activity, 20), dp(activity, 8));

        // Before -> After strip
        LinearLayout compare = new LinearLayout(activity);
        compare.setOrientation(LinearLayout.HORIZONTAL);
        View beforeView = new View(activity);
        beforeView.setBackground(Ui.rounded(initialColor, dp(activity, 8)));
        View afterView = new View(activity);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, dp(activity, 40), 1);
        half.rightMargin = dp(activity, 8);
        compare.addView(beforeView, half);
        compare.addView(afterView, new LinearLayout.LayoutParams(0, dp(activity, 40), 1));
        body.addView(compare);

        // Quick swatches
        LinearLayout swatches = new LinearLayout(activity);
        swatches.setOrientation(LinearLayout.HORIZONTAL);
        swatches.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(swatches, margin(activity, 12));

        // HSV sliders
        SeekBar hueBar = addSliderRow(activity, body, "Оттенок", 360);
        SeekBar satBar = addSliderRow(activity, body, "Насыщенность", 100);
        SeekBar valBar = addSliderRow(activity, body, "Яркость", 100);
        SeekBar alphaBar = allowAlpha ? addSliderRow(activity, body, "Прозрачность", 255) : null;

        // HEX input
        EditText hexInput = new EditText(activity);
        hexInput.setSingleLine(true);
        hexInput.setTypeface(Typeface.MONOSPACE);
        hexInput.setHint(allowAlpha ? "AARRGGBB" : "RRGGBB");
        hexInput.setTextColor(Ui.TEXT);
        hexInput.setHintTextColor(Ui.TEXT_SECONDARY);
        hexInput.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(activity, 8)));
        hexInput.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
        body.addView(hexInput, margin(activity, 12));

        Runnable syncFromHsv = () -> {
            updating[0] = true;
            int color = Color.HSVToColor(alpha[0], hsv);
            GradientDrawable previewBg = Ui.rounded(color, dp(activity, 8));
            previewBg.setStroke(dp(activity, 1), 0x44FFFFFF);
            afterView.setBackground(previewBg);
            hueBar.setProgress(Math.round(hsv[0]));
            satBar.setProgress(Math.round(hsv[1] * 100f));
            valBar.setProgress(Math.round(hsv[2] * 100f));
            if (alphaBar != null) {
                alphaBar.setProgress(alpha[0]);
            }
            String hex = CustomThemes.formatHex(color, allowAlpha).substring(1);
            if (!hex.equalsIgnoreCase(hexInput.getText().toString().trim().replaceFirst("^#", ""))) {
                hexInput.setText(hex);
                hexInput.setSelection(hex.length());
            }
            hexInput.setError(null);
            updating[0] = false;
        };

        for (int swatchColor : QUICK_COLORS) {
            View dot = new View(activity);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(swatchColor);
            circle.setStroke(dp(activity, 1), 0x55FFFFFF);
            dot.setBackground(circle);
            dot.setOnClickListener(v -> {
                Color.colorToHSV(swatchColor, hsv);
                syncFromHsv.run();
            });
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(dp(activity, 26), dp(activity, 26));
            sp.rightMargin = dp(activity, 6);
            swatches.addView(dot, sp);
        }

        SeekBar.OnSeekBarChangeListener barListener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (!user || updating[0]) return;
                if (bar == hueBar) hsv[0] = progress;
                else if (bar == satBar) hsv[1] = progress / 100f;
                else if (bar == valBar) hsv[2] = progress / 100f;
                else if (bar == alphaBar) alpha[0] = progress;
                syncFromHsv.run();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        };
        hueBar.setOnSeekBarChangeListener(barListener);
        satBar.setOnSeekBarChangeListener(barListener);
        valBar.setOnSeekBarChangeListener(barListener);
        if (alphaBar != null) {
            alphaBar.setOnSeekBarChangeListener(barListener);
        }

        hexInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                if (updating[0]) return;
                Integer color = parseHexColor(s, allowAlpha);
                if (color == null) return;
                hexInput.setError(null);
                Color.colorToHSV(color, hsv);
                if (allowAlpha) {
                    alpha[0] = Color.alpha(color);
                }
                updating[0] = true;
                GradientDrawable previewBg = Ui.rounded(color, dp(activity, 8));
                previewBg.setStroke(dp(activity, 1), 0x44FFFFFF);
                afterView.setBackground(previewBg);
                hueBar.setProgress(Math.round(hsv[0]));
                satBar.setProgress(Math.round(hsv[1] * 100f));
                valBar.setProgress(Math.round(hsv[2] * 100f));
                if (alphaBar != null) {
                    alphaBar.setProgress(alpha[0]);
                }
                updating[0] = false;
            }
        });

        syncFromHsv.run();

        AlertDialog dialog = new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(title)
                .setView(body)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Выбрать", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Integer color = parseHexColor(hexInput.getText(), allowAlpha);
            if (color == null) {
                hexInput.requestFocus();
                hexInput.setError("Формат: " + hexInput.getHint());
                return;
            }
            onChosen.accept(color);
            dialog.dismiss();
        }));
        showSized(activity, dialog);
    }

    private static Integer parseHexColor(CharSequence input, boolean allowAlpha) {
        String hex = input.toString().trim().replaceFirst("^#", "");
        if (!hex.matches(allowAlpha ? "[0-9A-Fa-f]{8}" : "[0-9A-Fa-f]{6}")) return null;
        int color = (int) Long.parseLong(hex, 16);
        return allowAlpha ? color : 0xFF000000 | color;
    }

    private static SeekBar addSliderRow(Activity activity, LinearLayout parent, String label, int max) {
        parent.addView(Ui.text(activity, label, 12, Ui.TEXT_SECONDARY), margin(activity, 8));
        SeekBar bar = new SeekBar(activity);
        bar.setMax(max);
        parent.addView(bar, margin(activity, 2));
        return bar;
    }

    // ---- Share & Import dialogs ----

    static void showShareDialog(Activity activity, AtlasTheme.Spec spec) {
        String code = CustomThemes.encode(spec);
        LinearLayout body = column(activity);
        body.setPadding(dp(activity, 20), dp(activity, 12), dp(activity, 20), dp(activity, 8));
        body.addView(Ui.text(activity,
                "Отсканируйте QR-код телефоном или скопируйте строку ниже. "
                        + "Вставить её можно в «Оформление → Импорт по коду».",
                13, Ui.TEXT_SECONDARY));

        try {
            QrCode qr = QrCode.encodeText(code);
            Bitmap bmp = qr.toBitmap(6, 3);
            BitmapDrawable drawable = new BitmapDrawable(activity.getResources(), bmp);
            drawable.setFilterBitmap(false);
            ImageView qrView = new ImageView(activity);
            qrView.setImageDrawable(drawable);
            qrView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            qrView.setBackground(Ui.rounded(0xFFFFFFFF, dp(activity, 10)));
            qrView.setPadding(dp(activity, 8), dp(activity, 8), dp(activity, 8), dp(activity, 8));
            qrView.setContentDescription("QR-код темы");
            LinearLayout.LayoutParams qrParams = new LinearLayout.LayoutParams(dp(activity, 240), dp(activity, 240));
            qrParams.gravity = Gravity.CENTER_HORIZONTAL;
            qrParams.topMargin = dp(activity, 12);
            body.addView(qrView, qrParams);
        } catch (IllegalArgumentException ignored) {
            // Fall back to text-only code if ever exceeded.
        }

        TextView codeBox = Ui.text(activity, code, 12, Ui.TEXT);
        codeBox.setTypeface(Typeface.MONOSPACE);
        codeBox.setTextIsSelectable(true);
        codeBox.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(activity, 8)));
        codeBox.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
        body.addView(codeBox, margin(activity, 12));

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(body);

        AlertDialog.Builder builder = new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Код темы «" + spec.title + "»")
                .setView(scroll)
                .setPositiveButton("Копировать", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("AtlasTheme", code));
                        Toast.makeText(activity, "Код темы скопирован", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Закрыть", null);

        Intent shareIntent = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "Тема AtlasLauncher: " + spec.title)
                .putExtra(Intent.EXTRA_TEXT, code);
        if (shareIntent.resolveActivity(activity.getPackageManager()) != null) {
            builder.setNeutralButton("Отправить…", (d, w) ->
                    activity.startActivity(Intent.createChooser(shareIntent, "Поделиться кодом темы")));
        }
        showSized(activity, builder.create());
    }

    static void showImportDialog(Activity activity, Consumer<AtlasTheme.Spec> onImported) {
        LinearLayout body = column(activity);
        body.setPadding(dp(activity, 20), dp(activity, 12), dp(activity, 20), dp(activity, 8));
        body.addView(Ui.text(activity, "Вставьте код темы, начинающийся с ATLAS1:", 13, Ui.TEXT_SECONDARY));

        EditText input = new EditText(activity);
        input.setHint("ATLAS1:...");
        input.setTypeface(Typeface.MONOSPACE);
        input.setTextSize(12);
        input.setTextColor(Ui.TEXT);
        input.setHintTextColor(Ui.TEXT_SECONDARY);
        input.setMinLines(3);
        input.setMaxLines(5);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(activity, 8)));
        input.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
        body.addView(input, margin(activity, 10));

        Button pasteButton = Ui.button(activity, "Вставить из буфера");
        body.addView(pasteButton, margin(activity, 8));

        LinearLayout previewBox = column(activity);
        previewBox.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
        previewBox.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(activity, 8)));
        TextView previewTitle = Ui.text(activity, "", 14, Ui.TEXT);
        previewBox.addView(previewTitle);
        LinearLayout previewDots = new LinearLayout(activity);
        previewDots.setOrientation(LinearLayout.HORIZONTAL);
        previewDots.setGravity(Gravity.CENTER_VERTICAL);
        previewBox.addView(previewDots, margin(activity, 8));
        previewBox.setVisibility(View.GONE);
        body.addView(previewBox, margin(activity, 10));

        TextView statusText = Ui.text(activity, "", 12, 0xFFFF8A80);
        statusText.setVisibility(View.GONE);
        body.addView(statusText, margin(activity, 6));

        final AtlasTheme.Spec[] parsedRef = {null};
        AlertDialog dialog = new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Импорт темы по коду")
                .setView(body)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Импортировать", null)
                .create();

        Runnable validate = () -> {
            String raw = input.getText().toString().trim();
            if (raw.isEmpty()) {
                parsedRef[0] = null;
                previewBox.setVisibility(View.GONE);
                statusText.setVisibility(View.GONE);
                return;
            }
            AtlasTheme.Spec decoded = CustomThemes.decode(raw);
            parsedRef[0] = decoded;
            if (decoded == null) {
                previewBox.setVisibility(View.GONE);
                statusText.setText("Неверный код темы. Проверьте, что код скопирован полностью.");
                statusText.setVisibility(View.VISIBLE);
            } else {
                statusText.setVisibility(View.GONE);
                previewTitle.setText("Найдена тема: " + decoded.title);
                previewDots.removeAllViews();
                previewDots.addView(Ui.text(activity, "День:", 12, Ui.TEXT_SECONDARY));
                addPreviewDots(activity, previewDots, decoded.day, false);
                TextView nightLbl = Ui.text(activity, "Ночь:", 12, Ui.TEXT_SECONDARY);
                LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-2, -2);
                nlp.leftMargin = dp(activity, 12);
                previewDots.addView(nightLbl, nlp);
                addPreviewDots(activity, previewDots, decoded.night, true);
                previewBox.setVisibility(View.VISIBLE);
            }
        };

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                validate.run();
            }
        });
        pasteButton.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip().getItemCount() == 0) {
                Toast.makeText(activity, "Буфер обмена пуст", Toast.LENGTH_SHORT).show();
                return;
            }
            CharSequence clip = cm.getPrimaryClip().getItemAt(0).coerceToText(activity);
            if (clip != null) {
                input.setText(clip.toString());
                input.setSelection(input.getText().length());
            }
        });

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (parsedRef[0] == null) {
                validate.run();
                if (parsedRef[0] == null) {
                    statusText.setText("Вставьте корректный код ATLAS1:...");
                    statusText.setVisibility(View.VISIBLE);
                    return;
                }
            }
            CustomThemes.save(activity, parsedRef[0]);
            onImported.accept(parsedRef[0]);
            dialog.dismiss();
        }));
        showSized(activity, dialog);
    }

    /** The scale of ScaledActivity stretches AlertDialogs past the screen edge without an explicit width. */
    private static void showSized(Activity activity, AlertDialog dialog) {
        dialog.show();
        if (dialog.getWindow() != null) {
            int screen = activity.getResources().getDisplayMetrics().widthPixels;
            dialog.getWindow().setLayout(
                    Math.min(screen - dp(activity, 48), dp(activity, 640)),
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static void addPreviewDots(Activity activity, LinearLayout row,
            AtlasTheme.Palette palette, boolean night) {
        int[] colors = {palette.surface, palette.raised, palette.accent};
        int stroke = night ? 0x44FFFFFF : 0x33000000;
        for (int c : colors) {
            View dot = new View(activity);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(c);
            circle.setStroke(dp(activity, 1), stroke);
            dot.setBackground(circle);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(activity, 16), dp(activity, 16));
            lp.leftMargin = dp(activity, 5);
            row.addView(dot, lp);
        }
    }

    private static TextView sampleTile(Activity activity, String text) {
        TextView tile = Ui.text(activity, text, 13, Ui.TEXT);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(activity, 8), dp(activity, 10), dp(activity, 8), dp(activity, 10));
        return tile;
    }

    private static LinearLayout column(Context context) {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private static LinearLayout.LayoutParams margin(Context context, int topDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(context, topDp);
        return params;
    }

    private static int dp(Context context, int value) {
        return Ui.dp(context, value);
    }
}
