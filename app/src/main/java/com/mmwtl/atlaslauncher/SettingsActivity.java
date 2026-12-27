package com.mmwtl.atlaslauncher;

import com.mmwtl.bars.LauncherTrace;
import com.mmwtl.bars.BarOptions;
import com.mmwtl.bars.BarOptions.Backdrop;
import com.mmwtl.bars.BarOrder;

import android.Manifest;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.Log;
import android.view.Display;
import android.view.DragEvent;
import android.view.ViewConfiguration;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;

import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.NumberPicker;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Full-screen settings in the look of the other Atlas apps. They only write {@link HomeActivity#PREFS};
 * HOME applies every change itself.
 */
public final class SettingsActivity extends ScaledActivity {
    static final int PAGE_MAIN = 0;
    static final int PAGE_DOCK = 1;
    static final int PAGE_CLOCK = 2;
    static final int PAGE_VOLUME = 3;
    static final int PAGE_CONNECTIVITY = 4;
    static final int PAGE_TEXT = 5;
    static final int PAGE_THEME_EDITOR = 6;
    static final int PAGE_INFO = 7;
    static final int PAGE_ENGINE_HOURS = 8;
    private static final int PAGE_SHORTCUT = 9;
    static final int PAGE_FUEL = 10;
    static final int PAGE_SYSTEM_UI_BARS = 11;
    // Swatches of the text widget's colors; any other color is entered as hex.
    private static final int[] TEXT_COLORS = {Color.BLACK, Color.WHITE, 0xFF9AA0A6, 0xFFE53935, 0xFFFB8C00,
            0xFFFDD835, 0xFF43A047, 0xFF1E88E5, 0xFF8E24AA};
    private static final String EXTRA_PAGE = "page";
    private static final String EXTRA_WIDGET = "widget";
    private static final String EXTRA_COMPONENT = "component";
    private static final String EXTRA_THEME_ID = "theme_id";
    private static final String EXTRA_BASE_THEME_ID = "base_theme_id";
    private static final String EXTRA_THEME_PREF_KEY = "theme_pref_key";
    private static final String EXTRA_THEME_NIGHT = "theme_night";
    static final String TAB = "settings_tab";
    private static final String EDIT_NIGHT = "edit_night";
    private static final String THEME_DRAFT = "theme_draft";
    private static final String GESTURE_FINGERS = "gesture_fingers";
    private static final String SHORTCUT_GESTURE = "shortcut_gesture";
    private static final String BAR_SHORTCUT_KEY = "bar_shortcut_key";
    private static final String BAR_SHORTCUT_TOGGLE_KEY = "bar_shortcut_toggle_key";
    private static final String BAR_ICON_KEY = "bar_icon_key";
    private static final int[] TAB_LABELS = {R.string.settings_tab_appearance, R.string.settings_tab_desktop,
            R.string.settings_tab_bars, R.string.settings_tab_gestures, R.string.settings_tab_system};
    private static final String GIB_LAUNCHER = "com.salat.gbinder/com.salat.gbinder.AppLauncher";
    /** Each entry: section title, then pairs of action and its name. */
    private static final String[][] GESTURE_ACTIONS = {
            {"Регулировка", "VOLUME", "Громкость", "TEMPERATURE_LEFT", "Температура водителя",
                    "TEMPERATURE_RIGHT", "Температура пассажира", "BRIGHTNESS", "Яркость", "FAN", "Обдув"},
            {"Система", GestureMap.HOME, "Главный экран", GestureMap.BACK, "Назад",
                    GestureMap.ALL_APPS, "Все приложения", GestureMap.RECENTS, "Недавние приложения",
                    GestureMap.ASSIST, "Цифровой помощник", GestureMap.SCREENSHOT, "Снимок экрана",
                    GestureMap.WIFI, "Wi-Fi вкл/выкл", GestureMap.BLUETOOTH, "Bluetooth вкл/выкл"},
            {"Музыка", GestureMap.PLAY_PAUSE, "Пауза и продолжение", GestureMap.NEXT_TRACK, "Следующий трек",
                    GestureMap.PREVIOUS_TRACK, "Предыдущий трек", GestureMap.MUTE, "Выключить звук"},
            {"Климат", GestureMap.CLIMATE_SCREEN, "Экран климата", GestureMap.CLIMATE_PANEL, "Скрыть панель климата",
                    GestureMap.CLIMATE_POWER, "Климат вкл/выкл", GestureMap.CLIMATE_AUTO, "AUTO вкл/выкл",
                    GestureMap.AC, "Кондиционер вкл/выкл", GestureMap.RECIRCULATION, "Рециркуляция вкл/выкл",
                    GestureMap.DEFROST_FRONT, "Обдув лобового стекла", GestureMap.DEFROST_REAR, "Обогрев заднего стекла"},
    };
    private static final int PICK_WALLPAPER = 1;
    private static final int PICK_SLIDESHOW = 2;
    private static final int PICK_VIDEO = 3;
    private static final int PICK_BACKUP = 4;
    private static final int PICK_GESTURE_SHORTCUT = 5;
    private static final int PICK_SHORTCUT_ICON = 6;
    private static final int PICK_CLOCK_FONT = 7;
    private static final int PICK_BAR_SHORTCUT = 8;
    private static final int PICK_BAR_ICON = 9;
    private static final int BACKUP_MAX_BYTES = 256 * 1024;
    private static final int LOCATION_PERMISSION = 4;
    private static final int BOTTOM_MARGIN_STEP_PX = 10;
    private static final int MAX_BOTTOM_MARGIN_PX = 300;

    private final List<TextView> tabs = new ArrayList<>();
    private final List<LinearLayout> panels = new ArrayList<>();
    private final ExecutorService imageLoader = Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private ScrollView scroll;
    private ImageView wallpaperPreview;
    private TextView wallpaperKind;
    private int wallpaperPreviewGeneration;
    private List<HomeActivity.AppEntry> apps;
    private LinearLayout wallpaperPresets;
    private LinearLayout slidePresets;
    private LinearLayout ownSlides;
    private LinearLayout modeChoice;
    private LinearLayout wallpaperSection;
    private LinearLayout slideshowSection;
    /** Whether the wallpaper controls edit the night settings; they may differ from the mode on screen. */
    private boolean editNight;
    private LinearLayout redirectState;
    private Runnable refreshOverlayPermission;
    private Runnable refreshPermissions;
    private LinearLayout gestureRows;
    // Index of the finger count shown in the gesture table: two, three, four.
    private int gestureFingers;
    private GestureMap.Gesture shortcutGesture;
    private Runnable refreshClocks;
    private Runnable connectivityChanged;
    private Runnable refreshColorThemes;
    private ThemeEditor.Draft themeDraft;
    /** The clock, volume, Wi-Fi/Bluetooth or text widget whose page is open. */
    private int widgetId;
    private Runnable shortcutChanged;
    private String shortcutComponent;
    private SystemUiBarsController.Listener barsListener;
    private String pendingBarTargetKey;
    private String pendingBarToggleKey;
    private String pendingBarIconKey;
    private Runnable refreshBarTargets;
    private LinearLayout tabBar;
    private LinearLayout searchBarRow;
    private ImageView searchButton;
    private EditText searchInput;
    private LinearLayout searchResultsPanel;
    private boolean searchOpen;
    private List<SettingsSearch.Entry> searchIndex = Collections.emptyList();
    private final Map<View, String> searchCards = new HashMap<>();
    private final Map<View, SettingsSearch.Expander> searchExpanders = new HashMap<>();
    private final Set<View> searchSkippedSubtrees = new HashSet<>();
    private LinearLayout barTopSection;
    private LinearLayout barBottomSection;
    private LinearLayout barTopList;
    private LinearLayout barBottomList;
    private View highlightedView;
    private Drawable highlightedPrevForeground;
    private Runnable clearHighlightTask;

    static void open(Context context, int page) {
        open(context, page, 0);
    }

    static void open(Context context, int page, int widgetId) {
        // A second tap before the settings cover HOME must not open them twice.
        context.startActivity(new Intent(context, SettingsActivity.class).putExtra(EXTRA_PAGE, page)
                .putExtra(EXTRA_WIDGET, widgetId).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    private void openThemeEditor(String editThemeId, String baseThemeId, String applyPrefKey, boolean night) {
        startActivity(new Intent(this, SettingsActivity.class)
                .putExtra(EXTRA_PAGE, PAGE_THEME_EDITOR)
                .putExtra(EXTRA_THEME_ID, editThemeId)
                .putExtra(EXTRA_BASE_THEME_ID, baseThemeId)
                .putExtra(EXTRA_THEME_PREF_KEY, applyPrefKey)
                .putExtra(EXTRA_THEME_NIGHT, night));
    }

    static void openShortcut(Context context, int widgetId, String component) {
        context.startActivity(new Intent(context, SettingsActivity.class)
                .putExtra(EXTRA_PAGE, PAGE_SHORTCUT)
                .putExtra(EXTRA_WIDGET, widgetId)
                .putExtra(EXTRA_COMPONENT, component)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(HomeActivity.PREFS, MODE_PRIVATE);
        int page = getIntent().getIntExtra(EXTRA_PAGE, PAGE_MAIN);
        widgetId = getIntent().getIntExtra(EXTRA_WIDGET, 0);
        shortcutComponent = savedInstanceState != null ? savedInstanceState.getString(EXTRA_COMPONENT)
                : getIntent().getStringExtra(EXTRA_COMPONENT);
        // A file picked after the mode switched, which recreates this activity, still goes to the mode being edited.
        editNight = savedInstanceState != null ? savedInstanceState.getBoolean(EDIT_NIGHT)
                : HomeActivity.nightWallpaper(this);
        if (savedInstanceState != null) {
            gestureFingers = savedInstanceState.getInt(GESTURE_FINGERS);
            String gesture = savedInstanceState.getString(SHORTCUT_GESTURE);
            if (gesture != null) shortcutGesture = GestureMap.Gesture.valueOf(gesture);
            pendingBarTargetKey = savedInstanceState.getString(BAR_SHORTCUT_KEY);
            pendingBarToggleKey = savedInstanceState.getString(BAR_SHORTCUT_TOGGLE_KEY);
            pendingBarIconKey = savedInstanceState.getString(BAR_ICON_KEY);
        }

        LinearLayout root = column();
        root.setBackgroundColor(Ui.BACKGROUND);
        root.addView(buildHeader(page));
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = column();
        // The OEM climate panel covers the bottom of com.geely.* windows without insets; the end of the list
        // scrolls above it.
        content.setPadding(dp(24), dp(8), dp(24), dp(24) + HomeActivity.CLIMATE_PANEL_PX);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        // Dock, clock, volume, Wi-Fi/Bluetooth and text are widgets: their pages open only from the widget's own settings button.
        if (page == PAGE_DOCK) buildDockPage(content);
        else if (page == PAGE_CLOCK) buildClockPage(content);
        else if (page == PAGE_VOLUME) buildVolumePage(content);
        else if (page == PAGE_CONNECTIVITY) buildConnectivityPage(content);
        else if (page == PAGE_TEXT) buildTextPage(content);
        else if (page == PAGE_INFO) buildInfoPage(content);
        else if (page == PAGE_ENGINE_HOURS) buildEngineHoursPage(content);
        else if (page == PAGE_FUEL) buildFuelPage(content);
        else if (page == PAGE_SYSTEM_UI_BARS) buildSystemUiBarsPage(content);
        else if (page == PAGE_SHORTCUT) buildShortcutPage(content);
        else if (page == PAGE_THEME_EDITOR) {
            themeDraft = ThemeEditor.build(this, content,
                    getIntent().getStringExtra(EXTRA_THEME_ID),
                    getIntent().getStringExtra(EXTRA_BASE_THEME_ID),
                    getIntent().getStringExtra(EXTRA_THEME_PREF_KEY),
                    getIntent().getBooleanExtra(EXTRA_THEME_NIGHT, ThemeMode.isNight(this)),
                    savedInstanceState == null ? null : savedInstanceState.getBundle(THEME_DRAFT));
        }
        else {
            buildAppearanceTab(page(content));
            buildDesktopTab(page(content));
            buildSystemUiBarsPage(page(content));
            buildGesturesTab(page(content));
            buildSystemTab(page(content));
            searchResultsPanel = column();
            searchResultsPanel.setVisibility(View.GONE);
            content.addView(searchResultsPanel, new LinearLayout.LayoutParams(-1, -2));
            showTab(prefs.getInt(TAB, 0));
        }
        setContentView(root);
        Ui.applySystemBarInsets(root);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(EDIT_NIGHT, editNight);
        state.putInt(GESTURE_FINGERS, gestureFingers);
        if (shortcutGesture != null) state.putString(SHORTCUT_GESTURE, shortcutGesture.name());
        if (pendingBarTargetKey != null) state.putString(BAR_SHORTCUT_KEY, pendingBarTargetKey);
        if (pendingBarToggleKey != null) state.putString(BAR_SHORTCUT_TOGGLE_KEY, pendingBarToggleKey);
        if (pendingBarIconKey != null) state.putString(BAR_ICON_KEY, pendingBarIconKey);
        if (themeDraft != null) state.putBundle(THEME_DRAFT, themeDraft.saveState());
        if (shortcutComponent != null) state.putString(EXTRA_COMPONENT, shortcutComponent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // The accessibility service may have been enabled in Android settings.
        updateRedirectState();
        if (refreshPermissions != null) refreshPermissions.run();
        if (refreshClocks != null) refreshClocks.run();
        if (refreshOverlayPermission != null) refreshOverlayPermission.run();
        if (refreshColorThemes != null) {
            refreshColorThemes.run();
        }
    }

    @Override
    public void onBackPressed() {
        if (searchOpen) {
            closeSearch();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        clearHighlight();
        if (barsListener != null) {
            SystemUiBarsController.get(this).removeListener(barsListener);
            barsListener = null;
        }
        imageLoader.shutdownNow();
        super.onDestroy();
    }

    // ---- Разметка ----

    private View buildHeader(int page) {
        LinearLayout header = column();
        header.setPadding(dp(24), dp(16), dp(24), dp(12));
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setBaselineAligned(false);
        int title = page == PAGE_DOCK ? R.string.settings_dock : page == PAGE_CLOCK ? R.string.settings_clock
                : page == PAGE_VOLUME ? R.string.settings_volume
                : page == PAGE_CONNECTIVITY ? R.string.settings_connectivity
                : page == PAGE_TEXT ? R.string.settings_text
                : page == PAGE_INFO ? R.string.settings_info
                : page == PAGE_ENGINE_HOURS ? R.string.settings_engine_hours
                : page == PAGE_FUEL ? R.string.settings_fuel
                : page == PAGE_SYSTEM_UI_BARS ? R.string.settings_system_ui_bars
                : page == PAGE_SHORTCUT ? R.string.settings_shortcut
                : page == PAGE_THEME_EDITOR ? R.string.settings_theme_editor : R.string.app_name;
        titleRow.addView(Ui.heading(this, title, 24));
        TextView versionView = Ui.text(this, page == PAGE_MAIN ? version() : "", 12, Ui.TEXT_SECONDARY);
        versionView.setPadding(dp(8), dp(6), 0, 0);
        titleRow.addView(versionView, new LinearLayout.LayoutParams(0, -2, 1));
        if (page == PAGE_MAIN) {
            searchButton = new ImageView(this);
            searchButton.setImageResource(R.drawable.ic_search);
            searchButton.setColorFilter(Ui.TEXT);
            searchButton.setPadding(dp(8), dp(8), dp(8), dp(8));
            searchButton.setBackground(Ui.rounded(Ui.SURFACE, dp(8)));
            searchButton.setContentDescription("Поиск по настройкам");
            searchButton.setOnClickListener(v -> {
                if (searchOpen) closeSearch();
                else openSearch();
            });
            LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(dp(40), dp(40));
            searchLp.leftMargin = dp(12);
            titleRow.addView(searchButton, searchLp);
        }
        ImageView donate = new ImageView(this);
        donate.setImageResource(R.drawable.ic_heart);
        donate.setColorFilter(Ui.ACCENT);
        donate.setPadding(dp(8), dp(8), dp(8), dp(8));
        donate.setBackground(Ui.rounded(Ui.SURFACE, dp(8)));
        donate.setContentDescription(getString(R.string.donate_title));
        donate.setOnClickListener(v -> DonateDialog.show(this));
        LinearLayout.LayoutParams heart = new LinearLayout.LayoutParams(dp(40), dp(40));
        heart.leftMargin = dp(page == PAGE_MAIN ? 8 : 12);
        titleRow.addView(donate, heart);
        header.addView(titleRow);
        if (page != PAGE_MAIN) return header;

        tabBar = new LinearLayout(this);
        for (int i = 0; i < TAB_LABELS.length; i++) {
            int index = i;
            TextView tab = Ui.segment(this, TAB_LABELS[i]);
            tab.setTextSize(15);
            tab.setOnClickListener(v -> showTab(index));
            Ui.addSegment(tabBar, tab);
            tabs.add(tab);
        }
        Ui.topMargin(tabBar, 12);
        header.addView(tabBar);

        searchBarRow = new LinearLayout(this);
        searchBarRow.setOrientation(LinearLayout.HORIZONTAL);
        searchBarRow.setGravity(Gravity.CENTER_VERTICAL);
        searchBarRow.setVisibility(View.GONE);
        AllAppsActivity.SearchBar bar = AllAppsActivity.createSearchBar(
                this, AtlasTheme.palette(this), "Поиск по настройкам", View.NO_ID,
                q -> {
                    if (searchOpen) renderSearchResults(q);
                });
        searchInput = bar.input;
        searchBarRow.addView(bar.container, new LinearLayout.LayoutParams(0, dp(48), 1f));
        TextView cancelSearch = Ui.text(this, "Отмена", 15, Ui.ACCENT);
        cancelSearch.setGravity(Gravity.CENTER);
        cancelSearch.setPadding(dp(14), dp(10), dp(4), dp(10));
        cancelSearch.setClickable(true);
        cancelSearch.setOnClickListener(v -> closeSearch());
        searchBarRow.addView(cancelSearch, new LinearLayout.LayoutParams(-2, -2));
        Ui.topMargin(searchBarRow, 12);
        header.addView(searchBarRow);
        return header;
    }

    private void buildAppearanceTab(LinearLayout page) {
        LinearLayout theme = card(page, "Тема",
                "Тема применяется к лаунчеру и синхронизированным виджетам Atlas.");
        // The theme is set on the resources when an activity starts; this one shows it right away too.
        choice(theme, ThemeMode.KEY, new String[]{"Авто", "День", "Ночь"}, ThemeMode.AUTO, () -> {
            ThemeProvider.notifyChanged(this);
            recreate();
        });
        colorThemeSection(theme);

        LinearLayout background = card(page, "Фон", "Дневной и ночной фоны меняются вместе с темой.");
        toggle(background, "Разные фоны днём и ночью", prefs.getBoolean(HomeActivity.WALLPAPER_BY_MODE, false), on -> {
            SharedPreferences.Editor edit = prefs.edit().putBoolean(HomeActivity.WALLPAPER_BY_MODE, on);
            // The first time the night starts as a copy of the current settings, so nothing is lost at dusk.
            if (on && !prefs.contains(HomeActivity.modeKey(HomeActivity.SLIDESHOW, true))) {
                for (String key : new String[]{HomeActivity.WALLPAPER, HomeActivity.VIDEO_WALLPAPER, HomeActivity.SLIDESHOW_IMAGES})
                    edit.putString(HomeActivity.modeKey(key, true), prefs.getString(key, null));
                edit.putBoolean(HomeActivity.modeKey(HomeActivity.SLIDESHOW, true), prefs.getBoolean(HomeActivity.SLIDESHOW, false));
            }
            edit.apply();
            editNight = HomeActivity.nightWallpaper(this);
            showEditedMode();
        });
        modeChoice = column();
        background.addView(modeChoice);

        LinearLayout options = column();
        slideshowSection = options;
        background.addView(options, margin(12, -2));
        options.addView(hint("Отметьте изображения для плавной смены фона. Интервал общий для дня и ночи."));
        slidePresets = thumbnailRow(options);
        for (int i = 0; i < HomeActivity.PRESET_WALLPAPERS.length; i++) {
            String uri = HomeActivity.presetUri(this, HomeActivity.PRESET_WALLPAPERS[i]);
            ImageView thumbnail = thumbnail(slidePresets, uri, HomeActivity.PRESET_NAMES[i]);
            thumbnail.setOnClickListener(v -> {
                List<String> current = HomeActivity.slideshowImages(this, editNight);
                if (!current.remove(uri)) current.add(uri);
                HomeActivity.saveSlideshowImages(this, editNight, current);
                mark(thumbnail, current.contains(uri));
            });
        }
        ownSlides = column();
        options.addView(ownSlides);
        action(options, "Добавить свои изображения", () -> pickMedia(PICK_SLIDESHOW, true));
        options.addView(label("Как часто менять"));
        TextView interval = Ui.text(this, "", 14, Ui.TEXT);
        SeekBar intervalSlider = new SeekBar(this);
        intervalSlider.setContentDescription("Интервал смены фона");
        Runnable showInterval = () -> {
            int unit = prefs.getInt(HomeActivity.SLIDESHOW_UNIT, 0);
            interval.setVisibility(unit == 0 ? View.GONE : View.VISIBLE);
            intervalSlider.setVisibility(unit == 0 ? View.GONE : View.VISIBLE);
            if (unit == 0) return;
            int value = HomeActivity.slideshowInterval(prefs, unit);
            intervalSlider.setMax(HomeActivity.SLIDESHOW_MAX_INTERVAL[unit] - 1);
            intervalSlider.setProgress(value - 1);
            interval.setText(unit == 1 ? every(value, "минуту", "минуты", "минут") : every(value, "час", "часа", "часов"));
        };
        intervalSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (!user) return;
                prefs.edit().putInt(HomeActivity.SLIDESHOW_INTERVAL, progress + 1).apply();
                showInterval.run();
            }

            @Override public void onStartTrackingTouch(SeekBar bar) { }

            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        choice(options, HomeActivity.SLIDESHOW_UNIT, new String[]{"При включении", "Минуты", "Часы"}, 0, showInterval);
        options.addView(interval, margin(14, -2));
        options.addView(intervalSlider, margin(4, -2));
        showInterval.run();

        LinearLayout wallpaper = column();
        background.addView(wallpaper, margin(16, -2));
        wallpaperSection = wallpaper;
        wallpaperKind = label("");
        wallpaper.addView(wallpaperKind);
        wallpaperPreview = new ImageView(this);
        wallpaperPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        wallpaperPreview.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(8)));
        wallpaperPreview.setClipToOutline(true);
        wallpaper.addView(wallpaperPreview, margin(12, dp(180)));
        LinearLayout picker = expandable(wallpaper, "Выбрать фон");
        picker.addView(hint("Листайте встроенные фоны в сторону. Изображения и видео заполняют экран с обрезкой по краям."));
        wallpaperPresets = thumbnailRow(picker);
        for (int i = 0; i < HomeActivity.PRESET_WALLPAPERS.length; i++) {
            String uri = HomeActivity.presetUri(this, HomeActivity.PRESET_WALLPAPERS[i]);
            thumbnail(wallpaperPresets, uri, HomeActivity.PRESET_NAMES[i]).setOnClickListener(v ->
                    chooseWallpaper(uri));
        }
        action(picker, "Выбрать изображение или анимацию", () -> pickMedia(PICK_WALLPAPER, false));
        action(picker, "Выбрать видео", () -> pickMedia(PICK_VIDEO, false));
        action(picker, "Вернуть стандартный фон", () -> chooseWallpaper(null));

        showEditedMode();
    }

    private void buildDesktopTab(LinearLayout page) {
        LinearLayout desktop = card(page, "Рабочий стол", null);
        toggle(desktop, "Несколько рабочих столов", HomeActivity.MULTIPLE_PAGES,
                HomeActivity.multiplePagesEnabled(this), () -> { });
        desktop.addView(hint("Листайте столы свайпом влево или вправо. При отключении виджеты на других столах сохранятся."));
        toggle(desktop, "Показывать индикаторы стаков", HomeActivity.STACK_INDICATORS, true, () -> { });
        desktop.addView(hint("Точки сбоку показывают, какой виджет открыт в стаке. При редактировании они видны всегда."));
        Button drawer = action(desktop, "", () -> { });
        Runnable refreshAction = () -> drawer.setText("Все приложения: "
                + drawerActionLabel(prefs.getString(HomeActivity.DRAWER_ACTIVITY, "")));
        refreshAction.run();
        drawer.setOnClickListener(v -> chooseDrawerAction(refreshAction));
        desktop.addView(hint("Выбор действует для свайпа вверх и кнопок «Все приложения» в доке и на панели климата."));

        desktop.addView(label("Удержание для редактирования"));
        choice(desktop, HomeActivity.EDIT_DELAY, new String[]{"Стандартно", "1 с", "2 с", "3 с"}, 0, () -> { });

        LinearLayout hide = expandable(desktop, "Скрытие виджетов", () -> {
            boolean tap = prefs.getBoolean(HomeActivity.HIDE_BY_DOUBLE_TAP, false);
            boolean home = prefs.getBoolean(HomeActivity.HIDE_BY_PANEL_HOME, false);
            if (tap && home) return "двойное касание и «Домой»";
            if (tap) return "двойное касание";
            return home ? "кнопка «Домой»" : "выкл";
        });
        hide.addView(hint("Закреплённые виджеты останутся на экране. Чтобы вернуть остальные, повторите действие "
                + "или войдите в режим редактирования."));
        toggle(hide, "Скрывать двойным касанием", HomeActivity.HIDE_BY_DOUBLE_TAP, false, () -> { });
        TextView homeHint = hint("В разделе «Система» → «Панель климата» включите перехват кнопки «Домой» "
                + "и службу специальных возможностей.");
        Runnable syncHomeHint = () -> homeHint.setVisibility(
                prefs.getBoolean(HomeActivity.HIDE_BY_PANEL_HOME, false) ? View.VISIBLE : View.GONE);
        toggle(hide, "Скрывать кнопкой «Домой» панели климата", HomeActivity.HIDE_BY_PANEL_HOME, false, syncHomeHint);
        hide.addView(homeHint);
        syncHomeHint.run();

        LinearLayout shortcuts = card(page, "Ярлыки",
                "Размер значка и подписи зависит от ячейки. Для отдельного ярлыка включите индивидуальный стиль в его настройках.");
        shortcuts.addView(label("Форма иконок"));
        choice(shortcuts, DesktopShortcuts.ICON_SHAPE, new String[]{"Оригинал", "Скруглённая", "Круг", "Квадрат"},
                DesktopShortcuts.SHAPE_ROUNDED, () -> { });
        toggle(shortcuts, "Показывать подписи", DesktopShortcuts.SHOW_LABEL, true, () -> { });
        DesktopShortcuts.addPaddingControl(shortcuts, 0, () -> { });
        LinearLayout shortcutSize = expandable(shortcuts, "Размер при добавлении", () ->
                DesktopShortcuts.defaultWidthDp(prefs) + " × " + DesktopShortcuts.defaultHeightDp(prefs) + " dp");
        String[] sizeLabels = new String[DesktopShortcuts.DEFAULT_SIZE_OPTIONS_DP.length];
        for (int i = 0; i < sizeLabels.length; i++) {
            sizeLabels[i] = String.valueOf(DesktopShortcuts.DEFAULT_SIZE_OPTIONS_DP[i]);
        }
        shortcutSize.addView(label("Ширина (dp)"));
        choice(shortcutSize, sizeLabels,
                DesktopShortcuts.defaultSizeOptionIndex(DesktopShortcuts.defaultWidthDp(prefs)),
                index -> prefs.edit().putInt(DesktopShortcuts.DEFAULT_WIDTH,
                        DesktopShortcuts.DEFAULT_SIZE_OPTIONS_DP[index]).apply());
        shortcutSize.addView(label("Высота (dp)"));
        choice(shortcutSize, sizeLabels,
                DesktopShortcuts.defaultSizeOptionIndex(DesktopShortcuts.defaultHeightDp(prefs)),
                index -> prefs.edit().putInt(DesktopShortcuts.DEFAULT_HEIGHT,
                        DesktopShortcuts.DEFAULT_SIZE_OPTIONS_DP[index]).apply());
        shortcutSize.addView(hint("Действует для новых ярлыков. Уже добавленные ярлыки не изменятся."));

        LinearLayout grid = card(page, "Сетка виджетов", null);
        LinearLayout margins = expandable(grid, "Отступы", () -> {
            int side = prefs.getInt(HomeActivity.WIDGET_SIDE_MARGIN, 0) * HomeActivity.WIDGET_SIZE_UNIT_DP / 2;
            int bottom = prefs.getInt(HomeActivity.WIDGET_BOTTOM_MARGIN, HomeActivity.CLIMATE_PANEL_PX);
            return "по бокам " + side + " dp, снизу " + bottom + " px";
        });
        margins.addView(label("По бокам"));
        choice(margins, HomeActivity.WIDGET_SIDE_MARGIN, new String[]{"Нет", "48 dp", "96 dp"}, 0, () -> { });
        TextView bottomValue = Ui.text(this, "", 14, Ui.TEXT);
        SeekBar bottomSlider = new SeekBar(this);
        bottomSlider.setContentDescription("Отступ виджетов снизу");
        bottomSlider.setMax(MAX_BOTTOM_MARGIN_PX / BOTTOM_MARGIN_STEP_PX);
        Runnable showBottom = () -> {
            String value = "Снизу: " + getString(R.string.pixels, bottomSlider.getProgress() * BOTTOM_MARGIN_STEP_PX);
            bottomValue.setText(value);
        };
        bottomSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                showBottom.run();
            }

            @Override public void onStartTrackingTouch(SeekBar bar) { }

            // Each change reflows the grid, so it is saved once the finger lifts.
            @Override public void onStopTrackingTouch(SeekBar bar) {
                prefs.edit().putInt(HomeActivity.WIDGET_BOTTOM_MARGIN, bar.getProgress() * BOTTOM_MARGIN_STEP_PX).apply();
            }
        });
        bottomSlider.setProgress(prefs.getInt(HomeActivity.WIDGET_BOTTOM_MARGIN, HomeActivity.CLIMATE_PANEL_PX)
                / BOTTOM_MARGIN_STEP_PX);
        showBottom.run();
        margins.addView(bottomValue, margin(14, -2));
        margins.addView(bottomSlider, margin(4, -2));
        margins.addView(hint("150 px оставляют место для панели климата. Если сетка уменьшится, "
                + "виджеты, которые не помещаются, переместятся."));
    }

    private void buildGesturesTab(LinearLayout page) {
        LinearLayout gestures = card(page, "Жесты", null);
        toggle(gestures, "Все приложения свайпом вверх", HomeActivity.SWIPE_UP_ALL_APPS, true, () -> { });
        gestures.addView(hint("Работает на рабочем столе без дополнительных разрешений."));
        toggle(gestures, "Жесты несколькими пальцами", HomeActivity.GESTURES_ENABLED, false, () -> { });
        gestures.addView(hint("В любом приложении начинайте жест между верхней панелью и панелью климата."));
        toggle(gestures, "Жесты важнее приложений", HomeActivity.GESTURES_PRIORITY, false, () -> { });
        gestures.addView(hint("Приоритет предотвращает сдвиг содержимого под пальцами, но может задержать "
                + "масштабирование карты до полусекунды."));
        TextView overlayStatus = hint("Показ поверх других приложений разрешён.");
        gestures.addView(overlayStatus);
        LinearLayout permission = column();
        gestures.addView(permission);
        permission.addView(hint("Разрешите показ поверх приложений для шкалы, карточек и запуска приложений жестами."));
        action(permission, "Разрешить показ поверх приложений  ↗",
                () -> openPermissionSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));

        refreshOverlayPermission = () -> {
            boolean granted = Settings.canDrawOverlays(this);
            overlayStatus.setVisibility(granted ? View.VISIBLE : View.GONE);
            permission.setVisibility(granted ? View.GONE : View.VISIBLE);
        };
        gestures.addView(label("Срабатывание жестов"));
        choice(gestures, HomeActivity.GESTURES_TRIGGER, new String[]{"Раньше", "Средне", "Позже"},
                MultiFingerGestures.TRIGGER_NORMAL, () -> { });
        gestures.addView(hint("Чем раньше срабатывает жест, тем короче движение и выше риск перехватить прокрутку."));

        LinearLayout map = card(page, "Назначение жестов",
                "Нажмите на жест, чтобы выбрать действие. Регулировка занимает оба направления. "
                        + "Свободные жесты остаются у приложения.");
        gestureRows = column();
        map.addView(gestureRows);
        showGestureRows();
        LinearLayout extra = expandable(map, "Дополнительно");
        extra.addView(hint("Для вертикальных жестов двумя пальцами края занимают по четверти экрана. "
                + "Если края свободны или все три действия совпадают, жест работает по всей ширине."));
        action(extra, "Вернуть жесты по умолчанию", () -> {
            prefs.edit().remove(HomeActivity.GESTURES_MAP).apply();
            showGestureRows();
        });

        LinearLayout adjustments = card(page, "Регулировки",
                "Для датчиков и жестов GInputBridge настраивается в разделе «Система» → «Автомобиль и датчики».");
        String[] names = {"Громкость", "Температура", "Яркость", "Обдув"};
        int[] bits = {MultiFingerGestures.SCALE_VOLUME, MultiFingerGestures.SCALE_TEMPERATURE,
                MultiFingerGestures.SCALE_BRIGHTNESS, MultiFingerGestures.SCALE_FAN};
        LinearLayout scale = expandable(adjustments, "Полноэкранная шкала", () -> {
            int kinds = prefs.getInt(HomeActivity.GESTURES_SCALE, 0);
            List<String> selected = new ArrayList<>();
            for (int i = 0; i < bits.length; i++) {
                if ((kinds & bits[i]) != 0) selected.add(names[i].toLowerCase(Locale.ROOT));
            }
            if (selected.isEmpty()) return "выкл";
            return selected.size() == bits.length ? "все регулировки" : TextUtils.join(", ", selected);
        });
        scale.addView(hint("Значение сразу задаётся положением пальцев. Начинайте жест у нужного уровня. "
                + "Остальные регулировки меняются по шагам."));
        for (int i = 0; i < bits.length; i++) {
            int bit = bits[i];
            toggle(scale, names[i], (prefs.getInt(HomeActivity.GESTURES_SCALE, 0) & bit) != 0, checked -> {
                int kinds = prefs.getInt(HomeActivity.GESTURES_SCALE, 0);
                prefs.edit().putInt(HomeActivity.GESTURES_SCALE, checked ? kinds | bit : kinds & ~bit).apply();
            });
        }
        toggle(scale, "Рисовать шкалу поверх экрана", HomeActivity.GESTURES_SCALE_OVERLAY, true, () -> { });
        scale.addView(hint("Шкала видна, пока пальцы на экране. Если скрыть её, управление положением пальцев сохранится."));
    }

    private GestureMap gestureMap() {
        return GestureMap.parse(prefs.getString(HomeActivity.GESTURES_MAP, null));
    }

    /** The gestures of the chosen finger count, a row each; an adjustment holds both directions in one row. */
    private void showGestureRows() {
        gestureRows.removeAllViews();
        GestureMap map = gestureMap();
        choice(gestureRows, new String[]{"Два пальца", "Три пальца", "Четыре пальца"}, gestureFingers, index -> {
            gestureFingers = index;
            showGestureRows();
        });
        if (gestureFingers == 0) {
            gesturePair(map, "В центре экрана  ↑↓", "В центре экрана  ↑", GestureMap.Gesture.TWO_CENTER_UP,
                    "В центре экрана  ↓", GestureMap.Gesture.TWO_CENTER_DOWN);
            gesturePair(map, "У левого края  ↑↓", "У левого края  ↑", GestureMap.Gesture.TWO_LEFT_UP,
                    "У левого края  ↓", GestureMap.Gesture.TWO_LEFT_DOWN);
            gesturePair(map, "У правого края  ↑↓", "У правого края  ↑", GestureMap.Gesture.TWO_RIGHT_UP,
                    "У правого края  ↓", GestureMap.Gesture.TWO_RIGHT_DOWN);
            gesturePair(map, "Вбок  ←→", "Влево  ←", GestureMap.Gesture.TWO_SWIPE_LEFT,
                    "Вправо  →", GestureMap.Gesture.TWO_SWIPE_RIGHT);
        } else if (gestureFingers == 1) {
            gesturePair(map, "Вверх и вниз  ↑↓", "Вверх  ↑", GestureMap.Gesture.THREE_UP,
                    "Вниз  ↓", GestureMap.Gesture.THREE_DOWN);
            gesturePair(map, "Вбок  ←→", "Влево  ←", GestureMap.Gesture.THREE_LEFT,
                    "Вправо  →", GestureMap.Gesture.THREE_RIGHT);
            gestureRow(map, "Касание", GestureMap.Gesture.THREE_TAP);
        } else {
            gesturePair(map, "Вверх и вниз  ↑↓", "Вверх  ↑", GestureMap.Gesture.FOUR_UP,
                    "Вниз  ↓", GestureMap.Gesture.FOUR_DOWN);
            gesturePair(map, "Вбок  ←→", "Влево  ←", GestureMap.Gesture.FOUR_LEFT,
                    "Вправо  →", GestureMap.Gesture.FOUR_RIGHT);
            gestureRow(map, "Свести", GestureMap.Gesture.FOUR_PINCH);
            gestureRow(map, "Развести", GestureMap.Gesture.FOUR_SPREAD);
            gestureRow(map, "Касание", GestureMap.Gesture.FOUR_TAP);
        }
    }

    /** Opposite directions: one row while an adjustment takes both, a row each otherwise. */
    private void gesturePair(GestureMap map, String bothTitle, String firstTitle, GestureMap.Gesture first,
            String secondTitle, GestureMap.Gesture second) {
        String action = map.action(first);
        if (GestureMap.kind(action) != null && action.equals(map.action(second))) {
            gestureRow(map, bothTitle, first);
        } else {
            gestureRow(map, firstTitle, first);
            gestureRow(map, secondTitle, second);
        }
    }

    private void gestureRow(GestureMap map, String title, GestureMap.Gesture gesture) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(8)));
        row.setOnClickListener(v -> chooseGestureAction(gesture));
        row.addView(Ui.text(this, title, 15, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = Ui.text(this, actionLabel(map.action(gesture)) + "  ›", 15,
                map.bound(gesture) ? Ui.ACCENT : Ui.TEXT_SECONDARY);
        value.setSingleLine();
        value.setEllipsize(TextUtils.TruncateAt.END);
        // A long app name must not squeeze out the gesture.
        value.setMaxWidth(dp(280));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.leftMargin = dp(12);
        row.addView(value, params);
        gestureRows.addView(row, margin(6, -2));
    }

    private String actionLabel(String action) {
        if (action.startsWith(GestureMap.APP_PREFIX)) {
            String component = action.substring(GestureMap.APP_PREFIX.length());
            for (HomeActivity.AppEntry app : apps()) {
                if (app.component.flattenToString().equals(component)) return app.label;
            }
            return "Приложение недоступно";
        }
        if (action.startsWith(GestureMap.ACTIVITY_PREFIX)) {
            return activityLabel(action.substring(GestureMap.ACTIVITY_PREFIX.length()));
        }
        if (action.startsWith(GestureMap.SHORTCUT_PREFIX)) {
            GestureShortcut shortcut = GestureShortcut.fromAction(action);
            return shortcut != null ? shortcut.label : "Ярлык недоступен";
        }
        for (String[] section : GESTURE_ACTIONS) {
            for (int i = 1; i < section.length; i += 2) {
                if (section[i].equals(action)) return section[i + 1];
            }
        }
        return "Ничего";
    }

    /** The action list, grouped; adjustments are offered only where the gesture can hold one. */
    private void chooseGestureAction(GestureMap.Gesture gesture) {
        LinearLayout list = column();
        list.setPadding(dp(24), dp(8), dp(24), dp(16));
        ScrollView scroller = new ScrollView(this);
        scroller.addView(list);
        String current = gestureMap().action(gesture);
        AlertDialog[] dialog = new AlertDialog[1];
        Consumer<String> choose = action -> {
            dialog[0].dismiss();
            setGestureAction(gesture, action);
        };
        // First, apart from the sections: removing a binding must be easy to find.
        list.addView(actionOption("Ничего — жест остаётся у приложения", GestureMap.NONE.equals(current),
                v -> choose.accept(GestureMap.NONE)), margin(6, -2));
        for (String[] section : GESTURE_ACTIONS) {
            boolean adjustments = GestureMap.kind(section[1]) != null;
            if (adjustments && !gesture.takesAdjustment()) continue;
            list.addView(label(section[0]));
            for (int i = 1; i < section.length; i += 2) {
                String action = section[i];
                list.addView(actionOption(section[i + 1], action.equals(current), v -> choose.accept(action)), margin(6, -2));
            }
        }
        list.addView(label("Приложение"));
        boolean app = current.startsWith(GestureMap.APP_PREFIX);
        list.addView(actionOption(app ? "Открыть: " + actionLabel(current) : "Открыть приложение…", app, v -> {
            dialog[0].dismiss();
            chooseGestureApp(gesture);
        }), margin(6, -2));
        boolean activity = current.startsWith(GestureMap.ACTIVITY_PREFIX);
        Consumer<ComponentName> setActivity = component ->
                setGestureAction(gesture, GestureMap.ACTIVITY_PREFIX + component.flattenToString());
        list.addView(actionOption(activity ? "Activity: " + actionLabel(current) : "Activity приложения…", activity, v -> {
            dialog[0].dismiss();
            chooseActivityPackage(setActivity);
        }), margin(6, -2));
        list.addView(actionOption("Указать Activity вручную…", false, v -> {
            dialog[0].dismiss();
            enterActivity(activity ? current.substring(GestureMap.ACTIVITY_PREFIX.length()) : "", setActivity);
        }), margin(6, -2));
        boolean shortcut = current.startsWith(GestureMap.SHORTCUT_PREFIX);
        list.addView(actionOption(shortcut ? "Ярлык: " + actionLabel(current) : "Открыть ярлык…", shortcut, v -> {
            dialog[0].dismiss();
            chooseGestureShortcut(gesture);
        }), margin(6, -2));
        dialog[0] = new AlertDialog.Builder(this).setTitle("Действие жеста").setView(scroller)
                .setNegativeButton("Отмена", null).show();
        sized(dialog[0]);
    }

    private Button actionOption(String text, boolean current, View.OnClickListener click) {
        Button option = Ui.button(this, text);
        option.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        if (current) {
            option.setBackground(Ui.rounded(Ui.ACCENT, dp(8)));
            option.setTextColor(Ui.ON_ACCENT);
        }
        option.setOnClickListener(click);
        return option;
    }

    private void chooseGestureApp(GestureMap.Gesture gesture) {
        List<HomeActivity.AppEntry> entries = apps();
        String[] titles = new String[entries.size()];
        for (int i = 0; i < titles.length; i++) titles[i] = entries.get(i).label;
        show(new AlertDialog.Builder(this).setTitle("Открывать приложение").setItems(titles, (dialog, which) ->
                setGestureAction(gesture, GestureMap.APP_PREFIX + entries.get(which).component.flattenToString())));
    }

    private void chooseGestureShortcut(GestureMap.Gesture gesture) {
        PackageManager pm = getPackageManager();
        Intent pick = new Intent(Intent.ACTION_CREATE_SHORTCUT);
        List<ResolveInfo> shortcuts = GestureShortcut.providers(this);
        if (shortcuts.isEmpty()) {
            Toast.makeText(this, "Нет доступных ярлыков", Toast.LENGTH_SHORT).show();
            return;
        }

        LinearLayout list = column();
        list.setPadding(dp(24), dp(8), dp(24), dp(16));
        // Keep the dialog's buttons above the climate panel even when the list is long.
        int maxListHeight = Math.min(dp(560), scroll.getHeight() * 2 / 3);
        ScrollView scroller = new ScrollView(this) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int height = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED ? maxListHeight
                        : Math.min(MeasureSpec.getSize(heightSpec), maxListHeight);
                super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST));
            }
        };
        scroller.addView(list);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Выберите ярлык").setView(scroller)
                .setNegativeButton("Отмена", null).create();
        int iconSize = dp(36);
        for (ResolveInfo shortcut : shortcuts) {
            ActivityInfo activity = shortcut.activityInfo;
            String title = shortcut.loadLabel(pm).toString();
            String app = activity.applicationInfo.loadLabel(pm).toString();
            Button row = actionOption(title, false, v -> {
                dialog.dismiss();
                requestGestureShortcut(gesture, new Intent(pick).setClassName(activity.packageName, activity.name));
            });
            if (!app.equals(title)) {
                SpannableString text = new SpannableString(title + "\n" + app);
                int subtitle = title.length() + 1;
                text.setSpan(new ForegroundColorSpan(Ui.TEXT_SECONDARY), subtitle, text.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                text.setSpan(new RelativeSizeSpan(0.85f), subtitle, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                row.setText(text);
            }
            Drawable icon = shortcut.loadIcon(pm);
            icon.setBounds(0, 0, iconSize, iconSize);
            row.setCompoundDrawablesRelative(icon, null, null, null);
            row.setCompoundDrawablePadding(dp(12));
            list.addView(row, margin(6, -2));
        }
        dialog.show();
        sized(dialog);
    }

    private void requestGestureShortcut(GestureMap.Gesture gesture, Intent pick) {
        try {
            shortcutGesture = gesture;
            startActivityForResult(pick, PICK_GESTURE_SHORTCUT);
        } catch (ActivityNotFoundException | SecurityException error) {
            shortcutGesture = null;
            Toast.makeText(this, "Ярлык недоступен", Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("deprecation") // Legacy shortcut results, as returned by OneOS apps.
    private void saveGestureShortcut(GestureMap.Gesture gesture, Intent result) {
        Intent intent = result.getParcelableExtra(Intent.EXTRA_SHORTCUT_INTENT);
        if (intent == null) {
            Toast.makeText(this, "Приложение не вернуло ярлык для запуска", Toast.LENGTH_SHORT).show();
            return;
        }
        String label = result.getStringExtra(Intent.EXTRA_SHORTCUT_NAME);
        setGestureAction(gesture, new GestureShortcut(TextUtils.isEmpty(label) ? "Ярлык" : label, intent).toAction());
    }

    private void setGestureAction(GestureMap.Gesture gesture, String action) {
        GestureMap map = gestureMap();
        map.set(gesture, action);
        prefs.edit().putString(HomeActivity.GESTURES_MAP, map.toString()).apply();
        showGestureRows();
    }

    private void openPermissionSettings(String action) {
        Intent intent = new Intent(action);
        if (!Settings.ACTION_ACCESSIBILITY_SETTINGS.equals(action))
            intent.setData(Uri.parse("package:" + getPackageName()));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Эта настройка недоступна на устройстве", Toast.LENGTH_SHORT).show();
        }
    }

    private void buildPermissions(LinearLayout page) {
        LinearLayout system = card(page, "Разрешения",
                "Для автоматической выдачи нужен локальный ADB или Telnet.");
        TextView result = hint("");
        result.setVisibility(View.GONE);
        action(system, "Выдать всё автоматически", () -> show(new AlertDialog.Builder(this)
                .setTitle("Выдать все разрешения Atlas?")
                .setMessage("Через локальный ADB или Telnet Atlas получит права на привязку виджетов, "
                        + "изменение системных и защищённых настроек, показ поверх окон и точную геолокацию.\n\n"
                        + "Также включится служба специальных возможностей Atlas. Она может читать содержимое окон "
                        + "для кнопок «Домой» и «Все приложения». Действия кнопок настраиваются отдельно.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Выдать", (dialog, which) -> {
                    result.setVisibility(View.VISIBLE);
                    result.setText("Проверка разрешений…");
                    LauncherPermissions.grant(this, report -> result.post(() -> {
                        result.setText(report);
                        refreshPermissions.run();
                        result.postDelayed(refreshPermissions, 1000);
                        refreshOverlayPermission.run();
                        updateRedirectState();
                    }));
                })));
        Button recentsBtn = action(system, "", () -> {
            int current = LauncherPermissions.recentsSetting(this);
            String status = LauncherPermissions.recentsStatusLabel(current)
                    + (current >= 0 ? " (user_setup_complete=" + current + ")" : "");
            AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                    .setTitle("Недавние приложения OneOS")
                    .setMessage("Сейчас: " + status + ".\n\n"
                            + "Включить (1): экран «Недавние» OneOS начнёт собирать открытые приложения. "
                            + "Важно: при уходе в глубокий сон служба OneOS (LifeControlService) "
                            + "принудительно останавливает (force-stop) все приложения из «Недавних» "
                            + "кроме штатного Launcher3 — из-за этого у сторонних приложений вроде Button "
                            + "или GVision перестаёт срабатывать автозапуск даже после следующих "
                            + "перезагрузок, пока их не открыть вручную.\n\n"
                            + "Выключить (0): новые приложения не будут попадать в «Недавние», "
                            + "и при глубоком сне OneOS не будет их останавливать, сохраняя автозапуск. "
                            + "Уже собранные задачи исчезнут после перезагрузки или смахивания.")
                    .setNegativeButton("Отмена", null);
            Consumer<Boolean> applyRecents = enable -> {
                result.setVisibility(View.VISIBLE);
                result.setText(LauncherPermissions.setRecentsEnabled(this, enable));
                refreshPermissions.run();
            };
            if (current == 1) {
                dialog.setPositiveButton("Выключить (0)", (d, w) -> applyRecents.accept(false));
            } else if (current == 0) {
                dialog.setPositiveButton("Включить (1)", (d, w) -> applyRecents.accept(true));
            } else {
                dialog.setPositiveButton("Включить (1)", (d, w) -> applyRecents.accept(true));
                dialog.setNeutralButton("Выключить (0)", (d, w) -> applyRecents.accept(false));
            }
            show(dialog);
        });
        system.addView(result);
        LinearLayout manual = expandable(system, "Выдать вручную");
        Button accessibility = action(manual, "", () -> openPermissionSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        Button overlay = action(manual, "", () -> openPermissionSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));
        Button write = action(manual, "", () -> openPermissionSettings(Settings.ACTION_MANAGE_WRITE_SETTINGS));
        Button location = action(manual, "", () -> {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
                openPermissionSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            else requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, LOCATION_PERMISSION);
        });
        Button widgets = action(manual, "", () -> show(new AlertDialog.Builder(this)
                .setTitle("Привязка виджетов")
                .setMessage("Удерживайте свободное место на рабочем столе, нажмите «＋» и выберите виджет приложения. "
                        + "Если Android запросит разрешение, подтвердите его.\n\n"
                        + "На прошивках без такого окна выберите «Выдать всё автоматически» или выполните с компьютера:\n\n"
                        + "adb shell appwidget grantbind --package " + getPackageName() + " --user 0")
                .setPositiveButton("Закрыть", null)));
        Button secure = action(manual, "", () -> show(new AlertDialog.Builder(this)
                .setTitle("Защищённые настройки")
                .setMessage("Нужны для прямого переключения GPS. В Android нет ручного переключателя этого права. "
                        + "Выберите «Выдать всё автоматически» или выполните с компьютера:\n\n"
                        + "adb shell pm grant --user 0 " + getPackageName() + " android.permission.WRITE_SECURE_SETTINGS")
                .setPositiveButton("Закрыть", null)));
        refreshPermissions = () -> {
            recentsBtn.setText(getString(R.string.permission_recents,
                    LauncherPermissions.recentsStatusLabel(LauncherPermissions.recentsSetting(this))));
            String service = StockHomeRedirectService.isActive(this) ? "служба работает"
                    : LauncherPermissions.redirectEnabled(this) ? "включена, нет связи" : "выключены";
            accessibility.setText(getString(R.string.permission_accessibility, service));
            overlay.setText(getString(R.string.permission_overlay, permissionStatus(Settings.canDrawOverlays(this))));
            write.setText(getString(R.string.permission_write, permissionStatus(Settings.System.canWrite(this))));
            location.setText(getString(R.string.permission_location, permissionStatus(checkSelfPermission(
                    Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)));
            widgets.setText(getString(R.string.permission_widgets, LauncherPermissions.widgetStatus(this)));
            secure.setText(getString(R.string.permission_secure, permissionStatus(checkSelfPermission(
                    Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED)));
        };
    }

    private static String permissionStatus(boolean granted) {
        return granted ? "разрешено" : "нет разрешения";
    }

    private void buildSystemTab(LinearLayout page) {
        LinearLayout system = card(page, "Система", null);
        action(system, "Настройки HOME в Android  ↗", () -> {
            try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
            catch (ActivityNotFoundException e) { Toast.makeText(this, "Настройки HOME недоступны", Toast.LENGTH_SHORT).show(); }
        });
        action(system, "Открыть штатный Launcher3  ↗", () -> {
            // OneOS Launcher3 has several LAUNCHER activities; the package launch intent may pick CarLink.
            Intent intent = new Intent(Intent.ACTION_MAIN).setClassName("com.android.launcher3", "com.android.launcher3.Launcher")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            StockHomeRedirectService.allowStockLauncherUntil = SystemClock.elapsedRealtime() + 5000;
            // After boot Launcher3 waits on the hidden display; this brings it to the main screen.
            try { startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle()); }
            catch (ActivityNotFoundException | SecurityException e) { Toast.makeText(this, "Штатный Launcher3 недоступен", Toast.LENGTH_SHORT).show(); }
        });
        action(system, "Настройки устройства  ↗", () -> {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (ActivityNotFoundException e) { Toast.makeText(this, "Настройки недоступны", Toast.LENGTH_SHORT).show(); }
        });

        buildPermissions(page);

        LinearLayout carData = card(page, "Автомобиль и датчики", null);
        toggle(carData, "Яркость приборной панели как у экрана", HomeActivity.CLUSTER_BRIGHTNESS, false, () -> { });
        boolean direct = TelemetryHub.directPreferred(prefs);
        toggle(carData, "Работать через GInputBridge", !direct, checked ->
                prefs.edit().putBoolean(TelemetryHub.KEY_CAR_DIRECT, !checked).apply());
        carData.addView(hint(DirectCar.available()
                ? "Общая настройка для датчиков и жестов управления автомобилем. Если выключена, используется ECarX напрямую."
                : "ECarX недоступен. Для датчиков и управления автомобилем используется GInputBridge."));
        LinearLayout adbBody = column();
        Runnable syncAdbVisibility = () -> adbBody.setVisibility(
                prefs.getBoolean(TelemetryHub.KEY_ADB_ENABLED, false) ? View.VISIBLE : View.GONE);
        toggle(carData, "ADB / Telnet для оборотов, передачи и моточасов",
                TelemetryHub.KEY_ADB_ENABLED, false, syncAdbVisibility);

        LinearLayout advanced = expandable(carData, "Дополнительно");
        Button fuelBtn = action(advanced, "", () -> { });
        Runnable refreshFuel = () -> {
            float m = TelemetryHub.fuelMultiplier(prefs);
            float o = TelemetryHub.fuelOffset(prefs);
            int cap = FuelCalculator.capacityLiters(m, o);
            fuelBtn.setText("Формула топлива: " + FuelCalculator.formatCoefficient(m) + "×x + "
                    + FuelCalculator.formatCoefficient(o) + " (бак " + cap + " л)");
        };
        refreshFuel.run();
        fuelBtn.setOnClickListener(v -> editFuelFormula(refreshFuel));

        advanced.addView(adbBody);
        toggle(adbBody, "Считать моточасы в фоне", EngineHoursTracker.KEY_BG_ENABLED, false, () -> { });
        adbBody.addView(hint("Когда включено вместе с ADB или Telnet, служба опрашивает обороты раз в 30 секунд, "
                + "даже если поверх рабочего стола открыт навигатор."));
        TextView probeResult = hint("");
        probeResult.setVisibility(View.GONE);
        adbBody.addView(label("Подключение к VHAL"));
        LinearLayout modes = column();
        adbBody.addView(modes);
        showConnectionModes(modes, probeResult);
        action(adbBody, "Проверить подключение и VHAL", () -> {
            if (probeResult.getTag() != null) return;
            probeResult.setVisibility(View.VISIBLE);
            probeResult.setText("Проверка подключения…");
            Object request = new Object();
            probeResult.setTag(request);
            TelemetryHub.get(this).probeVhal((ok, message) -> {
                if (probeResult.getTag() != request) return;
                probeResult.setTag(null);
                probeResult.setText(message);
            });
        });
        adbBody.addView(probeResult);

        adbBody.addView(label("Частота опроса VHAL на рабочем столе"));
        int pollMs = prefs.getInt(TelemetryHub.KEY_ADB_POLL_MS, TelemetryHub.DEFAULT_ADB_POLL_MS);
        int pollIndex = pollMs <= 1_000 ? 0 : pollMs <= 2_000 ? 1 : 2;
        choice(adbBody, new String[]{"1 секунда", "2 секунды", "5 секунд"}, pollIndex, index -> {
            int ms = index == 0 ? 1_000 : index == 1 ? 2_000 : 5_000;
            prefs.edit().putInt(TelemetryHub.KEY_ADB_POLL_MS, ms).apply();
        });
        adbBody.addView(hint("Используется для живых показателей (обороты, ступень передачи). "
                + "Для одних моточасов всегда используется шаг 30 секунд."));
        syncAdbVisibility.run();

        LinearLayout redirect = card(page, "Панель климата",
                "«Домой» возвращает на AtlasLauncher, если он выбран домашним экраном. «Все приложения» выполняет "
                        + "действие кнопки в доке Atlas даже с другим домашним экраном. "
                        + "Когда функции выключены, служба не получает событий.");
        toggle(redirect, "Скрывать панель на главном экране", HomeActivity.CLIMATE_PANEL_HIDDEN, false, () -> { });
        redirect.addView(hint("Отступ виджетов от нижнего края при этом не меняется: он настраивается на вкладке «Рабочий стол»."));
        toggle(redirect, "«Домой»: возвращать на AtlasLauncher", StockHomeRedirectService.ENABLED, false,
                this::updateRedirectState);
        toggle(redirect, "«Все приложения»: как кнопка в доке", StockHomeRedirectService.ALL_APPS_ENABLED, false,
                this::updateRedirectState);
        redirectState = column();
        redirectState.addView(hint(""));
        action(redirectState, "Специальные возможности Android  ↗",
                () -> openPermissionSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        redirect.addView(redirectState);

        LinearLayout ui = card(page, "Интерфейс настроек",
                "Меняет размер этого экрана без изменения системного масштаба ГУ и рабочего стола.");
        LinearLayout scaleHead = new LinearLayout(this);
        scaleHead.addView(Ui.text(this, "Масштаб", 14, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        TextView scaleValue = Ui.text(this, "", 14, Ui.TEXT_SECONDARY);
        scaleHead.addView(scaleValue);
        ui.addView(scaleHead, margin(14, -2));
        SeekBar scale = new SeekBar(this);
        scale.setMin(MIN_SCALE_TENTHS);
        scale.setMax(MAX_SCALE_TENTHS);
        scale.setContentDescription("Масштаб");
        scale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean user) {
                scaleValue.setText(scaleText(value));
            }

            @Override public void onStartTrackingTouch(SeekBar bar) { }

            @Override public void onStopTrackingTouch(SeekBar bar) {
                if (bar.getProgress() != configuredScaleTenths(SettingsActivity.this)) {
                    setScaleTenths(SettingsActivity.this, bar.getProgress());
                    recreate();
                }
            }
        });
        scale.setProgress(configuredScaleTenths(this));
        scaleValue.setText(scaleText(scale.getProgress()));
        ui.addView(scale, margin(4, -2));

        LinearLayout backup = card(page, "Импорт и экспорт настроек",
                "JSON содержит все настройки лаунчера: фон, рабочий стол с виджетами, док, жесты, встроенные виджеты, "
                        + "тему и масштаб. Экспорт отправляет файл через «Поделиться» — например, себе в Telegram. "
                        + "Разрешения не переносятся. Свои картинки и видео фона и виджеты приложений восстанавливаются, "
                        + "только пока они есть на этом ГУ: после переустановки виджеты приложений нужно добавить заново.");
        action(backup, "Восстановить из локальной копии", () -> HomeSnapshots.choose(this));
        action(backup, "Экспортировать настройки в JSON", this::exportBackup);
        action(backup, "Импортировать настройки из JSON", this::chooseBackup);

        LinearLayout gstore = card(page, getString(R.string.gstore_title), getString(R.string.gstore_hint));
        action(gstore, getString(R.string.gstore_button), () -> GStoreDialog.show(this));
        LinearLayout support = card(page, getString(R.string.donate_title), getString(R.string.donate_hint));
        action(support, getString(R.string.donate_button), () -> DonateDialog.show(this));
    }

    private void buildDockPage(LinearLayout parent) {
        LinearLayout look = card(parent, "Внешний вид", "В режиме «Авто» значки подстраиваются под высоту дока.");
        toggle(look, "Подписи в доке", HomeActivity.DOCK_LABELS, true, () -> { });
        int minSize = HomeActivity.MIN_ICON_DP;
        int size = prefs.contains(HomeActivity.DRAWER_ICON_SIZE)
                ? Math.max(minSize, Math.min(HomeActivity.MAX_ICON_DP, prefs.getInt(HomeActivity.DRAWER_ICON_SIZE, minSize)))
                : 0;
        TextView sizeLabel = Ui.text(this, dockIconSizeLabel(size), 14, Ui.TEXT);
        look.addView(sizeLabel, margin(14, -2));
        SeekBar sizeSlider = new SeekBar(this);
        sizeSlider.setMax(1 + (HomeActivity.MAX_ICON_DP - minSize) / 8);
        sizeSlider.setProgress(size == 0 ? 0 : 1 + (size - minSize) / 8);
        sizeSlider.setContentDescription(sizeLabel.getText());
        sizeSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (!user) return;
                int limit = progress == 0 ? 0 : minSize + (progress - 1) * 8;
                if (limit == 0) prefs.edit().remove(HomeActivity.DRAWER_ICON_SIZE).apply();
                else prefs.edit().putInt(HomeActivity.DRAWER_ICON_SIZE, limit).apply();
                sizeLabel.setText(dockIconSizeLabel(limit));
                bar.setContentDescription(sizeLabel.getText());
            }

            @Override public void onStartTrackingTouch(SeekBar bar) { }

            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        look.addView(sizeSlider, margin(4, -2));
        opacitySlider(look, HomeActivity.DOCK_OPACITY, () -> { });

        LinearLayout drawer = card(parent, "Все приложения",
                "Что открывает кнопка, выбирается в общих настройках AtlasLauncher.");
        toggle(drawer, "Показывать кнопку", HomeActivity.DOCK_APPS, true, () -> { });

        LinearLayout pinned = card(parent, "Закреплённые приложения", "Стрелки меняют порядок, × убирает приложение из дока.");
        LinearLayout selectedApps = column();
        pinned.addView(selectedApps);
        showFavorites(selectedApps);
        action(pinned, "＋  Добавить приложение", () -> pickFavorite(selectedApps));
    }

    private String dockIconSizeLabel(int limit) {
        return "Размер значков · " + (limit == 0 ? "Авто" : "до " + limit + " dp");
    }

    private void buildClockPage(LinearLayout content) {
        LinearLayout preview = card(content, "Предпросмотр", "День и ночь • изменения сохраняются сразу");
        LinearLayout pair = new LinearLayout(this);
        ClockWidget[] clocks = new ClockWidget[2];
        for (int i = 0; i < 2; i++) {
            Context mode = modeContext(i == 1);
            clocks[i] = clockSample(mode);
            clocks[i].setBackground(Ui.rounded(AtlasTheme.palette(mode).tileOff, dp(20)));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(156), 1);
            if (i == 1) params.leftMargin = dp(8);
            pair.addView(clocks[i], params);
        }
        preview.addView(pair, margin(8, -2));

        LinearLayout font = card(content, "Шрифт", "TTF или OTF до 16 МБ. Копия останется в лаунчере.");
        TextView filename = label("");
        font.addView(filename);
        action(font, "Выбрать файл", this::pickClockFont);
        Button reset = action(font, "Сбросить свой шрифт", () -> {
            ClockFont.replace(this, prefs, widgetId, null);
            refreshClocks.run();
        });
        Switch onlyTime = toggle(font, "Свой шрифт только для цифр времени", key(ClockWidget.ONLY_TIME),
                false, () -> refreshClocks.run());
        LinearLayout builtins = column();
        font.addView(builtins);

        LinearLayout time = card(content, "Время", null);
        LinearLayout date = card(content, "Дата и день недели", null);
        LinearLayout dateOptions = column();
        LinearLayout dayOptions = column();
        LinearLayout join = column();
        LinearLayout sizes = card(content, "Размер и расположение", "Если места мало, часы уменьшаются до границ виджета.");
        refreshClocks = () -> {
            for (ClockWidget clock : clocks) clock.update();
            String token = prefs.getString(key(ClockFont.FILE), null);
            boolean loaded = ClockFont.load(this, token) != null;
            filename.setText(loaded ? prefs.getString(key(ClockFont.NAME), "Свой шрифт")
                    : token == null ? "Встроенный шрифт" : "Файл недоступен. Выберите шрифт заново.");
            reset.setVisibility(token == null ? View.GONE : View.VISIBLE);
            onlyTime.setVisibility(loaded ? View.VISIBLE : View.GONE);
            builtins.setVisibility(!loaded || onlyTime.isChecked() ? View.VISIBLE : View.GONE);
            dateOptions.setVisibility(prefs.getBoolean(key(BuiltInWidgets.CLOCK_DATE), true) ? View.VISIBLE : View.GONE);
            dayOptions.setVisibility(prefs.getInt(key(ClockWidget.WEEKDAY), 1) == 0 ? View.GONE : View.VISIBLE);
            join.setVisibility(prefs.getBoolean(key(ClockWidget.SPLIT), false) ? View.GONE : View.VISIBLE);
        };
        clockChoice(builtins, "Встроенный шрифт", BuiltInWidgets.CLOCK_FONT,
                new String[]{"Без засечек", "С засечками", "Моноширинный"}, 0);
        clockChoice(font, "Начертание", BuiltInWidgets.CLOCK_WEIGHT, new String[]{"Тонкий", "Обычный", "Жирный"}, 0);

        Locale locale = getResources().getConfiguration().getLocales().get(0);
        java.util.Calendar sample = java.util.Calendar.getInstance();
        sample.set(2026, java.util.Calendar.SEPTEMBER, 5, 8, 5, 0);
        Date example = sample.getTime();
        String[] times = new String[ClockFormats.TIMES.length];
        times[0] = "Как в системе";
        for (int i = 1; i < times.length; i++) {
            String pattern = ClockFormats.TIMES[i] + (ClockFormats.twelveHour(i, true) ? " a" : "");
            times[i] = new SimpleDateFormat(pattern, locale).format(example);
        }
        clockChoice(time, "Формат времени", BuiltInWidgets.CLOCK_FORMAT, times, 0);
        toggle(time, "Минуты под часами", key(ClockWidget.VERTICAL), false, refreshClocks);
        toggle(time, "AM/PM в размер цифр", key(ClockWidget.LARGE_PERIOD), false, refreshClocks);

        toggle(date, "Показывать дату", key(BuiltInWidgets.CLOCK_DATE), true, refreshClocks);
        date.addView(dateOptions);
        String[] dates = new String[ClockFormats.DATES.length];
        dates[0] = "Как в системе";
        java.text.DateFormat systemDate = android.text.format.DateFormat.getDateFormat(this);
        for (int i = 1; i < dates.length; i++)
            dates[i] = ClockFormats.date(i, example, locale, systemDate);
        clockChoice(dateOptions, "Формат даты", ClockWidget.DATE_FORMAT, dates, ClockFormats.LEGACY_DATE);
        clockChoice(dateOptions, "День недели", ClockWidget.WEEKDAY, new String[]{"Скрыть", "Сб", "Суббота"}, 1);
        dateOptions.addView(dayOptions);
        clockChoice(dayOptions, "Регистр", ClockWidget.LETTER_CASE, new String[]{"Суббота", "суббота", "СУББОТА"}, -1);
        toggle(dayOptions, "Сначала дата", key(ClockWidget.DATE_FIRST), false, refreshClocks);
        toggle(dayOptions, "В две строки", key(ClockWidget.SPLIT), false, refreshClocks);
        dayOptions.addView(join);
        clockChoice(join, "Разделитель", ClockWidget.SEPARATOR,
                new String[]{"Запятая (,)", "Пробел", "Точка (.)", "Дефис (-)", "Черта (|)", "Маркер (•)"}, 0);

        clockChoice(sizes, "Выравнивание", ClockWidget.ALIGN, new String[]{"Слева", "По центру", "Справа"}, 1);
        clockSlider(sizes, "Время", ClockWidget.TIME_SIZE, 50, 200, 5, 100, "%");
        clockSlider(sizes, "Дата", ClockWidget.DATE_SIZE, 50, 200, 5, 100, "%");
        clockSlider(sizes, "День недели", ClockWidget.DAY_SIZE, 50, 200, 5, 100, "%");
        clockSlider(sizes, "Межстрочный интервал", ClockWidget.GAP, 0, 32, 1, 0, " dp");

        LinearLayout colors = card(content, "Цвет", null);
        colors.addView(label("Цвет днём"));
        colorChoice(colors, key(BuiltInWidgets.CLOCK_COLOR_DAY), Color.BLACK, refreshClocks);
        colors.addView(label("Цвет ночью"));
        colorChoice(colors, key(BuiltInWidgets.CLOCK_COLOR_NIGHT), Color.WHITE, refreshClocks);
        refreshClocks.run();
    }

    private ClockWidget clockSample(Context context) {
        HomeActivity.WidgetPlacement placement = new HomeActivity.WidgetPlacement(widgetId, 0, 0, 280, 192);
        placement.clockSize = 64;
        return new ClockWidget(context, placement);
    }

    private void clockChoice(LinearLayout parent, String title, String base, String[] options, int fallback) {
        String pref = key(base);
        // Date and weekday case use -1 for the original style. Keep stored indices unchanged.
        int offset = fallback == -1 ? 1 : 0;
        String[] choices = offset == 0 ? options : new String[options.length + 1];
        if (offset == 1) {
            choices[0] = "Как раньше";
            System.arraycopy(options, 0, choices, 1, options.length);
        }
        Button button = Ui.button(this, "");
        Runnable sync = () -> {
            int index = prefs.getInt(pref, fallback) + offset;
            String value = index >= 0 && index < choices.length ? choices[index] : choices[fallback + offset];
            button.setText(getString(R.string.clock_choice, title, value));
        };
        sync.run();
        button.setOnClickListener(v -> show(new AlertDialog.Builder(this).setTitle(title)
                .setSingleChoiceItems(choices, prefs.getInt(pref, fallback) + offset, (dialog, index) -> {
                    prefs.edit().putInt(pref, index - offset).apply();
                    sync.run();
                    refreshClocks.run();
                    dialog.dismiss();
                }).setNegativeButton("Отмена", null)));
        parent.addView(button, margin(8, -2));
    }

    private void clockSlider(LinearLayout parent, String title, String base, int min, int max,
                             int step, int fallback, String unit) {
        String pref = key(base);
        int value = Math.max(min, Math.min(max, prefs.getInt(pref, fallback)));
        TextView caption = label(getString(R.string.clock_slider, title, value, unit));
        parent.addView(caption);
        SeekBar slider = new SeekBar(this);
        slider.setContentDescription(title);
        slider.setMax((max - min) / step);
        slider.setProgress((value - min) / step);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (!user) return;
                int size = min + progress * step;
                caption.setText(getString(R.string.clock_slider, title, size, unit));
                prefs.edit().putInt(pref, size).apply();
                refreshClocks.run();
            }

            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        parent.addView(slider, margin(4, -2));
    }

    private void pickClockFont() {
        Intent manager = new Intent(Intent.ACTION_GET_CONTENT).setType("*/*");
        Intent system = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        List<Intent> available = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        if (manager.resolveActivity(getPackageManager()) != null) {
            available.add(Intent.createChooser(manager, "Выбрать шрифт"));
            labels.add("Файловый менеджер");
        }
        if (system.resolveActivity(getPackageManager()) != null) {
            available.add(system);
            labels.add("Системный выбор");
        }
        if (available.isEmpty()) {
            Toast.makeText(this, "Установите файловый менеджер с поддержкой выбора файлов", Toast.LENGTH_LONG).show();
        } else if (available.size() == 1) {
            openFontPicker(available.get(0));
        } else {
            show(new AlertDialog.Builder(this).setTitle("Выбор шрифта • TTF или OTF")
                    .setItems(labels.toArray(new String[0]), (dialog, index) -> openFontPicker(available.get(index)))
                    .setNegativeButton("Отмена", null));
        }
    }

    private void openFontPicker(Intent picker) {
        try {
            startActivityForResult(picker, PICK_CLOCK_FONT);
        } catch (ActivityNotFoundException | SecurityException error) {
            Toast.makeText(this, "Выбор файла недоступен", Toast.LENGTH_LONG).show();
        }
    }

    private void readClockFont(Uri uri) {
        imageLoader.execute(() -> {
            try {
                ClockFont font = ClockFont.read(this, uri);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        font.file.delete();
                        return;
                    }
                    Context mode = modeContext(ThemeMode.isNight(this));
                    ClockWidget sample = clockSample(mode);
                    sample.setBackground(Ui.rounded(AtlasTheme.palette(mode).tileOff, dp(20)));
                    sample.preview(font.face);
                    LinearLayout body = column();
                    body.addView(sample, margin(8, dp(156)));
                    AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Применить шрифт?")
                            .setMessage(font.name).setView(body)
                            .setPositiveButton("Применить", (d, which) -> {
                                if (ClockFont.replace(this, prefs, widgetId, font)) refreshClocks.run();
                                else Toast.makeText(this, "Не удалось сохранить шрифт", Toast.LENGTH_LONG).show();
                            }).setNegativeButton("Отмена", null).create();
                    dialog.setOnDismissListener(d -> font.file.delete());
                    dialog.show();
                    sized(dialog);
                });
            } catch (IOException | RuntimeException error) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Не удалось прочитать шрифт. Выберите файл TTF или OTF до 16 МБ.", Toast.LENGTH_LONG).show());
            }
        });
    }

    private void buildVolumePage(LinearLayout content) {
        LinearLayout preview = card(content, "Предпросмотр",
                "Кнопки встают в ряд у широкого виджета и в столбик у высокого.");
        HomeActivity.WidgetPlacement previewPlacement = new HomeActivity.WidgetPlacement(widgetId, 0, 0, 288, 96);
        View volume = BuiltInWidgets.createVolume(this, previewPlacement);
        // Only shows the style: its buttons would change the car's volume.
        FrameLayout frame = new FrameLayout(this) {
            @Override public boolean onInterceptTouchEvent(MotionEvent event) { return true; }
        };
        frame.addView(volume, new FrameLayout.LayoutParams(-1, -1));
        preview.addView(frame, margin(12, dp(96)));
        Runnable changed = () -> BuiltInWidgets.updateVolume(this, volume, previewPlacement);
        toggle(preview, "Кнопка отключения звука", key(BuiltInWidgets.VOLUME_MUTE), true, changed);
        toggle(preview, "Одним блоком", key(BuiltInWidgets.VOLUME_JOINED), false, changed);
        preview.addView(label("Значки"));
        choice(preview, key(BuiltInWidgets.VOLUME_ICONS), new String[]{"Динамик", "Плюс и минус", "Стрелки"}, 0, changed);
        opacitySlider(preview, key(BuiltInWidgets.VOLUME_OPACITY), changed);
    }

    private void buildConnectivityPage(LinearLayout content) {
        LinearLayout preview = card(content, "Предпросмотр",
                "У широкой плитки подпись стоит рядом со значком, у узкой — под ним.");
        HomeActivity.WidgetPlacement previewPlacement = new HomeActivity.WidgetPlacement(widgetId, 0, 0, 384, 96);
        View connectivity = BuiltInWidgets.createConnectivity(this, previewPlacement);
        // Only shows the style: its tiles would switch the car's radios.
        FrameLayout frame = new FrameLayout(this) {
            @Override public boolean onInterceptTouchEvent(MotionEvent event) { return true; }
        };
        frame.addView(connectivity, new FrameLayout.LayoutParams(-1, -1));
        preview.addView(frame, margin(12, dp(96)));
        Runnable changed = () -> BuiltInWidgets.updateConnectivity(this, connectivity, previewPlacement);
        connectivityChanged = changed;
        Switch[] shown = new Switch[4];
        String[] keys = {key(BuiltInWidgets.CONNECTIVITY_WIFI), key(BuiltInWidgets.CONNECTIVITY_BLUETOOTH),
                key(BuiltInWidgets.CONNECTIVITY_HOTSPOT), key(BuiltInWidgets.CONNECTIVITY_GPS)};
        String[] names = {"Wi-Fi", "Bluetooth", "Точка доступа", "GPS"};
        TextView gpsHint = Ui.text(this, "Прямое переключение GPS работает с разрешением WRITE_SECURE_SETTINGS (через ADB); "
                + "без него нажатие открывает системные настройки геолокации.", 13, Ui.TEXT_SECONDARY);
        gpsHint.setVisibility(prefs.getBoolean(keys[3], false) ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 4; i++) {
            int index = i;
            shown[i] = toggle(preview, names[i], prefs.getBoolean(keys[i], i < 2), checked -> {
                // At least one tile stays: an empty widget could not be found to remove.
                if (!checked && Arrays.stream(shown).noneMatch(Switch::isChecked)) {
                    shown[index].setChecked(true);
                    return;
                }
                prefs.edit().putBoolean(keys[index], checked).apply();
                changed.run();
                if (index == 3) {
                    gpsHint.setVisibility(checked ? View.VISIBLE : View.GONE);
                    if (checked && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
                        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, LOCATION_PERMISSION);
                }
            });
        }
        preview.addView(gpsHint, margin(4, -2));
        preview.addView(label("Подпись"));
        choice(preview, key(BuiltInWidgets.CONNECTIVITY_STYLE), new String[]{"Только значки", "Вкл и выкл", "Сеть и устройство"},
                BuiltInWidgets.STYLE_STATE, () -> {
                    changed.run();
                    if (prefs.getInt(key(BuiltInWidgets.CONNECTIVITY_STYLE), BuiltInWidgets.STYLE_STATE) == BuiltInWidgets.STYLE_NETWORK
                            && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
                        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, LOCATION_PERMISSION);
                });
        preview.addView(Ui.text(this, "Обводка карточки — модуль включён без интернета, устройства или сигнала GPS; "
                + "пунктирная обводка с мягкой заливкой на Wi-Fi — активны белые списки (ya.ru отвечает); полная заливка — соединение активно. "
                + "Название сети Wi-Fi и сигнал GPS требуют доступ к местоположению.", 13, Ui.TEXT_SECONDARY), margin(10, -2));
        opacitySlider(preview, key(BuiltInWidgets.CONNECTIVITY_OPACITY), changed);
    }

    private void buildTextPage(LinearLayout content) {
        LinearLayout preview = card(content, "Предпросмотр", "Днём текст показывается дневным цветом, ночью — ночным.");
        HomeActivity.WidgetPlacement previewPlacement = new HomeActivity.WidgetPlacement(widgetId, 0, 0, 288, 96);
        Context[] modes = {modeContext(false), modeContext(true)};
        View[] texts = new View[2];
        for (int i = 0; i < 2; i++) {
            preview.addView(label(i == 0 ? "День" : "Ночь"));
            texts[i] = BuiltInWidgets.createText(modes[i], previewPlacement);
            // Text shrinks only within a fixed height, as in a one-row widget.
            preview.addView(texts[i], margin(8, dp(96)));
        }
        Runnable changed = () -> {
            for (int i = 0; i < 2; i++) BuiltInWidgets.updateText(modes[i], texts[i], previewPlacement);
        };
        EditText input = new EditText(this);
        input.setText(prefs.getString(key(BuiltInWidgets.TEXT_CONTENT), BuiltInWidgets.TEXT_DEFAULT));
        input.setTextColor(Ui.TEXT);
        input.setTextSize(16);
        input.setHint("Текст виджета");
        input.setHintTextColor(Ui.TEXT_SECONDARY);
        input.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(12)));
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }

            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }

            @Override public void afterTextChanged(Editable text) {
                prefs.edit().putString(key(BuiltInWidgets.TEXT_CONTENT), text.toString()).apply();
                changed.run();
            }
        });
        preview.addView(label("Текст"));
        preview.addView(input, margin(10, -2));

        LinearLayout look = card(content, "Шрифт", null);
        look.addView(label("Начертание"));
        choice(look, key(BuiltInWidgets.TEXT_WEIGHT), new String[]{"Тонкий", "Обычный", "Жирный"}, 1, changed);
        look.addView(label("Шрифт"));
        choice(look, key(BuiltInWidgets.TEXT_FONT), new String[]{"Без засечек", "С засечками", "Моноширинный"}, 0, changed);
        LinearLayout head = new LinearLayout(this);
        head.addView(Ui.text(this, "Наибольший размер", 14, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = Ui.text(this, "", 14, Ui.TEXT_SECONDARY);
        head.addView(value);
        look.addView(head, margin(14, -2));
        // 12 to 120 sp in steps of 4.
        SeekBar size = new SeekBar(this);
        size.setMax(27);
        size.setProgress((Math.max(12, Math.min(120, prefs.getInt(key(BuiltInWidgets.TEXT_SIZE), BuiltInWidgets.TEXT_DEFAULT_SIZE))) - 12) / 4);
        size.setContentDescription("Размер текста");
        value.setText(String.valueOf(12 + size.getProgress() * 4));
        size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                value.setText(String.valueOf(12 + progress * 4));
                if (!user) return;
                prefs.edit().putInt(key(BuiltInWidgets.TEXT_SIZE), 12 + progress * 4).apply();
                changed.run();
            }

            @Override public void onStartTrackingTouch(SeekBar bar) { }

            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        look.addView(size, margin(4, -2));

        LinearLayout colors = card(content, "Цвет и подложка", null);
        colors.addView(label("Цвет днём"));
        colorChoice(colors, key(BuiltInWidgets.TEXT_COLOR_DAY), Color.BLACK, changed);
        colors.addView(label("Цвет ночью"));
        colorChoice(colors, key(BuiltInWidgets.TEXT_COLOR_NIGHT), Color.WHITE, changed);
        opacitySlider(colors, key(BuiltInWidgets.TEXT_OPACITY), changed);
    }

    /** A context of this activity with the day or the night resources, for a preview of that mode. */
    private Context modeContext(boolean night) {
        Configuration config = new Configuration(getResources().getConfiguration());
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (night ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        return createConfigurationContext(config);
    }

    /** A row of color swatches and a button for any other color; the color is saved under the key. */
    private void colorChoice(LinearLayout parent, String key, int defaultColor, Runnable changed) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        List<View> swatches = new ArrayList<>();
        TextView other = Ui.text(this, "#", 18, Ui.TEXT);
        other.setGravity(Gravity.CENTER);
        other.setContentDescription("Другой цвет");
        Runnable mark = () -> {
            int color = prefs.getInt(key, defaultColor);
            boolean known = false;
            for (int i = 0; i < TEXT_COLORS.length; i++) {
                boolean selected = TEXT_COLORS[i] == color;
                known |= selected;
                swatches.get(i).setBackground(swatch(TEXT_COLORS[i], selected));
            }
            other.setBackground(swatch(known ? Ui.SURFACE_RAISED : color, !known));
            other.setTextColor(known || Color.luminance(color) < 0.5f ? Ui.TEXT : Color.BLACK);
        };
        Consumer<Integer> choose = color -> {
            prefs.edit().putInt(key, color).apply();
            mark.run();
            changed.run();
        };
        for (int color : TEXT_COLORS) {
            View swatch = new View(this);
            swatch.setContentDescription(String.format("#%06X", color & 0xFFFFFF));
            swatch.setOnClickListener(v -> choose.accept(color));
            swatches.add(swatch);
            row.addView(swatch, swatchParams());
        }
        other.setOnClickListener(v -> enterColor(prefs.getInt(key, defaultColor), choose));
        row.addView(other, swatchParams());
        mark.run();
        parent.addView(row, margin(10, -2));
    }

    private LinearLayout.LayoutParams swatchParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(40), dp(40));
        params.rightMargin = dp(8);
        return params;
    }

    private GradientDrawable swatch(int color, boolean selected) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(color);
        drawable.setStroke(dp(selected ? 3 : 1), selected ? Ui.ACCENT : Ui.SURFACE_RAISED);
        return drawable;
    }

    private void enterColor(int current, Consumer<Integer> chosen) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("RRGGBB");
        input.setText(String.format("%06X", current & 0xFFFFFF));
        input.setPadding(dp(24), dp(16), dp(24), dp(16));
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Цвет текста")
                .setMessage("Шестнадцатеричный код цвета, например FF8800.")
                .setView(input).setNegativeButton("Отмена", null).setPositiveButton("Сохранить", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String hex = input.getText().toString().trim().replaceFirst("^#", "");
            if (!hex.matches("[0-9A-Fa-f]{6}")) {
                input.setError("Формат: RRGGBB");
                return;
            }
            chosen.accept(0xFF000000 | Integer.parseInt(hex, 16));
            dialog.dismiss();
        }));
        dialog.show();
        sized(dialog);
    }

    private void colorThemeSection(LinearLayout parent) {
        final boolean[] editThemeNight = {ThemeMode.isNight(this)};
        final boolean[] separate = {AtlasTheme.isSeparateDayNight(this)};
        final boolean[] listExpanded = {false};

        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView daySegment = Ui.segment(this, "День");
        TextView nightSegment = Ui.segment(this, "Ночь");
        Ui.addSegment(modeRow, daySegment);
        Ui.addSegment(modeRow, nightSegment);

        LinearLayout selectedHeader = new LinearLayout(this);
        selectedHeader.setOrientation(LinearLayout.HORIZONTAL);
        selectedHeader.setGravity(Gravity.CENTER_VERTICAL);
        selectedHeader.setPadding(dp(12), dp(10), dp(12), dp(10));
        selectedHeader.setClickable(true);
        View[] headerDots = new View[3];
        for (int d = 0; d < 3; d++) {
            View dot = new View(this);
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(18), dp(18));
            dotParams.rightMargin = dp(d == 2 ? 10 : 5);
            selectedHeader.addView(dot, dotParams);
            headerDots[d] = dot;
        }
        LinearLayout headerTexts = column();
        TextView headerTitle = Ui.text(this, "", 15, Ui.TEXT);
        TextView headerSubtitle = Ui.text(this, "", 12, Ui.TEXT_SECONDARY);
        headerTexts.addView(headerTitle);
        headerTexts.addView(headerSubtitle);
        selectedHeader.addView(headerTexts, new LinearLayout.LayoutParams(0, -2, 1));
        TextView headerChevron = Ui.text(this, "▾", 18, Ui.ACCENT);
        LinearLayout.LayoutParams chevronParams = new LinearLayout.LayoutParams(-2, -2);
        chevronParams.leftMargin = dp(8);
        selectedHeader.addView(headerChevron, chevronParams);

        LinearLayout listHost = column();

        LinearLayout customActionsRow = new LinearLayout(this);
        customActionsRow.setOrientation(LinearLayout.HORIZONTAL);
        Button editThemeBtn = Ui.button(this, "Редактировать");
        Button shareThemeBtn = Ui.button(this, "Поделиться кодом");
        LinearLayout.LayoutParams actHalf = new LinearLayout.LayoutParams(0, -2, 1);
        actHalf.rightMargin = dp(8);
        customActionsRow.addView(editThemeBtn, actHalf);
        customActionsRow.addView(shareThemeBtn, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout createImportRow = new LinearLayout(this);
        createImportRow.setOrientation(LinearLayout.HORIZONTAL);
        Button createThemeBtn = Ui.button(this, "Создать свою");
        Button importThemeBtn = Ui.button(this, "Импорт по коду");
        LinearLayout.LayoutParams ciHalf = new LinearLayout.LayoutParams(0, -2, 1);
        ciHalf.rightMargin = dp(8);
        createImportRow.addView(createThemeBtn, ciHalf);
        createImportRow.addView(importThemeBtn, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout opacityHead = new LinearLayout(this);
        opacityHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView opacityLabel = Ui.text(this, "Непрозрачность фона виджетов", 14, Ui.TEXT);
        opacityHead.addView(opacityLabel, new LinearLayout.LayoutParams(0, -2, 1));
        TextView opacityValue = Ui.text(this, "", 14, Ui.TEXT_SECONDARY);
        opacityHead.addView(opacityValue);
        Button opacityReset = Ui.button(this, "По теме");
        opacityReset.setTextSize(12);
        opacityReset.setPadding(dp(10), dp(4), dp(10), dp(4));
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(-2, -2);
        resetParams.leftMargin = dp(8);
        opacityHead.addView(opacityReset, resetParams);

        SeekBar opacitySlider = new SeekBar(this);
        opacitySlider.setMax(20);
        opacitySlider.setContentDescription("Непрозрачность фона виджетов");

        final Runnable[] syncRef = new Runnable[1];
        Runnable syncUi = () -> {
            boolean isSep = separate[0];
            boolean targetNight = isSep ? editThemeNight[0] : ThemeMode.isNight(this);
            modeRow.setVisibility(isSep ? View.VISIBLE : View.GONE);
            Ui.setSegmentSelected(this, daySegment, !editThemeNight[0]);
            Ui.setSegmentSelected(this, nightSegment, editThemeNight[0]);

            AtlasTheme.Spec active = AtlasTheme.resolve(this, targetNight);
            int strokeCol = targetNight ? 0x44FFFFFF : 0x33000000;

            GradientDrawable headerBg = Ui.rounded(Ui.SURFACE_RAISED, dp(8));
            headerBg.setStroke(dp(1), Ui.ACCENT);
            selectedHeader.setBackground(headerBg);
            headerTitle.setText(active.title);
            headerSubtitle.setText(active.subtitle);
            headerChevron.setText(listExpanded[0] ? "▴" : "▾");
            AtlasTheme.Palette activePreview = active.palette(targetNight);
            int[] activeDots = {activePreview.surface, activePreview.raised, activePreview.accent};
            for (int d = 0; d < 3; d++) {
                GradientDrawable circle = new GradientDrawable();
                circle.setShape(GradientDrawable.OVAL);
                circle.setColor(activeDots[d]);
                circle.setStroke(dp(1), strokeCol);
                headerDots[d].setBackground(circle);
            }

            customActionsRow.setVisibility(active.custom ? View.VISIBLE : View.GONE);
            createThemeBtn.setText(active.custom ? "Создать копию" : "Создать свою");

            listHost.setVisibility(listExpanded[0] ? View.VISIBLE : View.GONE);
            listHost.removeAllViews();
            if (listExpanded[0]) {
                List<AtlasTheme.Spec> themes = AtlasTheme.all(this);
                for (AtlasTheme.Spec item : themes) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(12), dp(10), dp(12), dp(10));
                    row.setClickable(true);
                    boolean selected = item.id.equals(active.id);
                    GradientDrawable bg = Ui.rounded(Ui.SURFACE_RAISED, dp(8));
                    if (selected) {
                        bg.setStroke(dp(2), Ui.ACCENT);
                    }
                    row.setBackground(bg);

                    AtlasTheme.Palette preview = item.palette(targetNight);
                    int[] dots = {preview.surface, preview.raised, preview.accent};
                    for (int d = 0; d < dots.length; d++) {
                        View dot = new View(this);
                        GradientDrawable circle = new GradientDrawable();
                        circle.setShape(GradientDrawable.OVAL);
                        circle.setColor(dots[d]);
                        circle.setStroke(dp(1), strokeCol);
                        dot.setBackground(circle);
                        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(18), dp(18));
                        dotParams.rightMargin = dp(d == 2 ? 10 : 5);
                        row.addView(dot, dotParams);
                    }
                    LinearLayout texts = column();
                    texts.addView(Ui.text(this, item.title, 15, Ui.TEXT));
                    texts.addView(Ui.text(this, item.subtitle, 12, Ui.TEXT_SECONDARY));
                    row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
                    row.setOnClickListener(v -> {
                        String key = separate[0]
                                ? (editThemeNight[0] ? AtlasTheme.KEY_COLOR_THEME_NIGHT : AtlasTheme.KEY_COLOR_THEME_DAY)
                                : AtlasTheme.KEY_COLOR_THEME;
                        prefs.edit().putString(key, item.id).apply();
                        syncRef[0].run();
                        ThemeProvider.notifyChanged(this);
                    });
                    listHost.addView(row, margin(8, -2));
                }
            }

            opacityLabel.setText(isSep
                    ? (editThemeNight[0]
                            ? "Непрозрачность фона виджетов (ночь)"
                            : "Непрозрачность фона виджетов (день)")
                    : "Непрозрачность фона виджетов");
            int configured = AtlasTheme.widgetOpacity(this, targetNight);
            int effective = AtlasTheme.effectiveOpacity(this, targetNight);
            opacitySlider.setProgress(effective / 5);
            opacityValue.setText(configured < 0 ? "По теме (" + effective + "%)" : configured + "%");
            opacityReset.setVisibility(configured >= 0 ? View.VISIBLE : View.GONE);
        };
        syncRef[0] = syncUi;
        refreshColorThemes = syncUi;

        toggle(parent, "Разные темы для дня и ночи", separate[0], on -> {
            separate[0] = on;
            SharedPreferences.Editor edit = prefs.edit().putBoolean(AtlasTheme.KEY_SEPARATE_DAY_NIGHT, on);
            if (on) {
                String current = prefs.getString(AtlasTheme.KEY_COLOR_THEME, AtlasTheme.ATLAS.id);
                if (!prefs.contains(AtlasTheme.KEY_COLOR_THEME_DAY)) {
                    edit.putString(AtlasTheme.KEY_COLOR_THEME_DAY, current);
                }
                if (!prefs.contains(AtlasTheme.KEY_COLOR_THEME_NIGHT)) {
                    edit.putString(AtlasTheme.KEY_COLOR_THEME_NIGHT, current);
                }
                int currentOpacity = prefs.getInt(AtlasTheme.KEY_WIDGET_OPACITY, AtlasTheme.OPACITY_BY_THEME);
                if (!prefs.contains(AtlasTheme.KEY_WIDGET_OPACITY_DAY)) {
                    edit.putInt(AtlasTheme.KEY_WIDGET_OPACITY_DAY, currentOpacity);
                }
                if (!prefs.contains(AtlasTheme.KEY_WIDGET_OPACITY_NIGHT)) {
                    edit.putInt(AtlasTheme.KEY_WIDGET_OPACITY_NIGHT, currentOpacity);
                }
                editThemeNight[0] = ThemeMode.isNight(this);
            } else {
                boolean sourceNight = editThemeNight[0];
                AtlasTheme.Spec kept = AtlasTheme.resolve(this, sourceNight);
                edit.putString(AtlasTheme.KEY_COLOR_THEME, kept.id);
                int keptOpacity = AtlasTheme.widgetOpacity(this, sourceNight);
                if (keptOpacity >= 0) {
                    edit.putInt(AtlasTheme.KEY_WIDGET_OPACITY, keptOpacity);
                } else {
                    edit.remove(AtlasTheme.KEY_WIDGET_OPACITY);
                }
            }
            edit.apply();
            syncUi.run();
            ThemeProvider.notifyChanged(this);
        });

        daySegment.setOnClickListener(v -> {
            editThemeNight[0] = false;
            syncUi.run();
        });
        nightSegment.setOnClickListener(v -> {
            editThemeNight[0] = true;
            syncUi.run();
        });
        parent.addView(modeRow, margin(10, -2));

        selectedHeader.setOnClickListener(v -> {
            listExpanded[0] = !listExpanded[0];
            syncUi.run();
        });
        parent.addView(selectedHeader, margin(8, -2));
        parent.addView(listHost);

        editThemeBtn.setOnClickListener(v -> {
            boolean targetNight = separate[0] ? editThemeNight[0] : ThemeMode.isNight(this);
            AtlasTheme.Spec active = AtlasTheme.resolve(this, targetNight);
            String key = separate[0]
                    ? (editThemeNight[0] ? AtlasTheme.KEY_COLOR_THEME_NIGHT : AtlasTheme.KEY_COLOR_THEME_DAY)
                    : AtlasTheme.KEY_COLOR_THEME;
            openThemeEditor(active.id, active.id, key, targetNight);
        });
        shareThemeBtn.setOnClickListener(v -> {
            boolean targetNight = separate[0] ? editThemeNight[0] : ThemeMode.isNight(this);
            ThemeEditor.showShareDialog(this, AtlasTheme.resolve(this, targetNight));
        });
        createThemeBtn.setOnClickListener(v -> {
            boolean targetNight = separate[0] ? editThemeNight[0] : ThemeMode.isNight(this);
            AtlasTheme.Spec active = AtlasTheme.resolve(this, targetNight);
            String key = separate[0]
                    ? (editThemeNight[0] ? AtlasTheme.KEY_COLOR_THEME_NIGHT : AtlasTheme.KEY_COLOR_THEME_DAY)
                    : AtlasTheme.KEY_COLOR_THEME;
            openThemeEditor(null, active.id, key, targetNight);
        });
        importThemeBtn.setOnClickListener(v -> ThemeEditor.showImportDialog(this, imported -> {
            String key = separate[0]
                    ? (editThemeNight[0] ? AtlasTheme.KEY_COLOR_THEME_NIGHT : AtlasTheme.KEY_COLOR_THEME_DAY)
                    : AtlasTheme.KEY_COLOR_THEME;
            prefs.edit().putString(key, imported.id).apply();
            syncUi.run();
            ThemeProvider.notifyChanged(this);
            Toast.makeText(this, "Тема «" + imported.title + "» импортирована", Toast.LENGTH_SHORT).show();
        }));
        parent.addView(opacityHead, margin(14, -2));
        opacitySlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (!user) return;
                int percent = progress * 5;
                String key = separate[0]
                        ? (editThemeNight[0] ? AtlasTheme.KEY_WIDGET_OPACITY_NIGHT : AtlasTheme.KEY_WIDGET_OPACITY_DAY)
                        : AtlasTheme.KEY_WIDGET_OPACITY;
                prefs.edit().putInt(key, percent).apply();
                opacityValue.setText(percent + "%");
                opacityReset.setVisibility(View.VISIBLE);
            }

            @Override public void onStartTrackingTouch(SeekBar bar) { }

            @Override public void onStopTrackingTouch(SeekBar bar) {
                ThemeProvider.notifyChanged(SettingsActivity.this);
            }
        });
        opacityReset.setOnClickListener(v -> {
            String key = separate[0]
                    ? (editThemeNight[0] ? AtlasTheme.KEY_WIDGET_OPACITY_NIGHT : AtlasTheme.KEY_WIDGET_OPACITY_DAY)
                    : AtlasTheme.KEY_WIDGET_OPACITY;
            prefs.edit().putInt(key, AtlasTheme.OPACITY_BY_THEME).apply();
            syncUi.run();
            ThemeProvider.notifyChanged(this);
        });
        parent.addView(opacitySlider, margin(4, -2));
        LinearLayout tools = expandable(parent, "Управление темами");
        tools.addView(customActionsRow, margin(10, -2));
        tools.addView(createImportRow, margin(8, -2));
        syncUi.run();
    }

    private void buildShortcutPage(LinearLayout content) {
        LinearLayout preview = card(content, "Предпросмотр",
                "Ярлык размещается прямо на сетке рабочего стола без сторонних виджетов.");
        int previewDp = 144;
        HomeActivity.WidgetPlacement sample = new HomeActivity.WidgetPlacement(widgetId, 0, 0, previewDp, previewDp);
        sample.component = shortcutComponent;
        FrameLayout previewBox = new FrameLayout(this);
        previewBox.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(16)));
        View tile = DesktopShortcuts.createView(this, sample, apps(), null);
        previewBox.addView(tile, new FrameLayout.LayoutParams(dp(previewDp), dp(previewDp), Gravity.CENTER));
        preview.addView(previewBox, margin(12, dp(previewDp + 24)));

        Button clearIconBtn = Ui.button(this, "Вернуть стандартную иконку");
        Runnable refresh = () -> {
            sample.component = shortcutComponent;
            DesktopShortcuts.updateView(this, tile, sample, apps(), null);
            clearIconBtn.setVisibility(DesktopShortcuts.hasCustomIcon(prefs, widgetId) ? View.VISIBLE : View.GONE);
        };
        shortcutChanged = refresh;

        boolean created = GestureShortcut.isShortcut(shortcutComponent);
        LinearLayout targetCard = card(content, created ? "Ярлык и иконка" : "Приложение и иконка", null);
        TextView appInfo = hint((created ? "Ярлык: " : "Приложение: ") + DesktopShortcuts.resolveTarget(this, shortcutComponent, apps()).label);
        targetCard.addView(appInfo);
        if (!created) action(targetCard, "Сменить приложение", () -> {
            List<HomeActivity.AppEntry> entries = apps();
            String[] names = new String[entries.size()];
            for (int i = 0; i < entries.size(); i++) names[i] = entries.get(i).label;
            show(new AlertDialog.Builder(this).setTitle("Выберите приложение")
                    .setItems(names, (d, which) -> {
                        shortcutComponent = entries.get(which).component.flattenToString();
                        prefs.edit().putString(HomeActivity.SHORTCUT_TARGET_PREFIX + widgetId, shortcutComponent).apply();
                        appInfo.setText("Приложение: " + entries.get(which).label);
                        refresh.run();
                    }));
        });
        action(targetCard, "Своя подпись…", () -> {
            EditText input = new EditText(this);
            input.setSingleLine(true);
            input.setHint("Оставьте пустым для исходного названия");
            input.setText(prefs.getString(DesktopShortcuts.perKey(DesktopShortcuts.CUSTOM_LABEL, widgetId), ""));
            input.setPadding(dp(24), dp(16), dp(24), dp(16));
            show(new AlertDialog.Builder(this).setTitle("Подпись ярлыка").setView(input)
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Сохранить", (d, w) -> {
                        String val = input.getText().toString().trim();
                        SharedPreferences.Editor ed = prefs.edit();
                        if (val.isEmpty()) ed.remove(DesktopShortcuts.perKey(DesktopShortcuts.CUSTOM_LABEL, widgetId));
                        else ed.putString(DesktopShortcuts.perKey(DesktopShortcuts.CUSTOM_LABEL, widgetId), val);
                        ed.apply();
                        refresh.run();
                    }));
        });
        action(targetCard, "Выбрать свою иконку", () -> pickMedia(PICK_SHORTCUT_ICON, false));
        clearIconBtn.setOnClickListener(v -> {
            DesktopShortcuts.clearCustomIcon(this, widgetId);
            refresh.run();
        });
        targetCard.addView(clearIconBtn, margin(10, -2));

        LinearLayout styleCard = card(content, "Вид иконки",
                "По умолчанию ярлык следует общим настройкам формы, отступа и подписей со вкладки «Рабочий стол», "
                        + "а размер иконки и текста подстраивается под ячейку.");
        LinearLayout ownControls = column();
        boolean own = prefs.getBoolean(DesktopShortcuts.perKey(DesktopShortcuts.OWN_STYLE, widgetId), false);
        toggle(styleCard, "Индивидуальный стиль для этого ярлыка", own, checked -> {
            if (checked) {
                DesktopShortcuts.copyGlobalToOwn(prefs, widgetId);
                ownControls.removeAllViews();
                addShortcutStyleControls(ownControls, widgetId, refresh);
                ownControls.setVisibility(View.VISIBLE);
            } else {
                prefs.edit().putBoolean(DesktopShortcuts.perKey(DesktopShortcuts.OWN_STYLE, widgetId), false).apply();
                ownControls.setVisibility(View.GONE);
            }
            refresh.run();
        });
        styleCard.addView(ownControls);
        if (own) {
            addShortcutStyleControls(ownControls, widgetId, refresh);
        } else {
            ownControls.setVisibility(View.GONE);
        }
        refresh.run();
    }

    private void addShortcutStyleControls(LinearLayout parent, int targetWidgetId, Runnable changed) {
        String kSize = DesktopShortcuts.perKey(DesktopShortcuts.ICON_SIZE, targetWidgetId);
        String kShape = DesktopShortcuts.perKey(DesktopShortcuts.ICON_SHAPE, targetWidgetId);
        String kShowLabel = DesktopShortcuts.perKey(DesktopShortcuts.SHOW_LABEL, targetWidgetId);
        String kLabelSize = DesktopShortcuts.perKey(DesktopShortcuts.LABEL_SIZE, targetWidgetId);
        String kLabelShadow = DesktopShortcuts.perKey(DesktopShortcuts.LABEL_SHADOW, targetWidgetId);
        String kCard = DesktopShortcuts.perKey(DesktopShortcuts.CARD_ENABLED, targetWidgetId);
        String kOpacity = DesktopShortcuts.perKey(DesktopShortcuts.CARD_OPACITY, targetWidgetId);

        parent.addView(label("Форма иконки"));
        choice(parent, kShape, new String[]{"Оригинал", "Скруглённая", "Круг", "Квадрат"},
                DesktopShortcuts.SHAPE_ROUNDED, changed);

        DesktopShortcuts.addPaddingControl(parent, targetWidgetId, changed);

        int savedSize = prefs.getInt(kSize, DesktopShortcuts.ICON_SIZE_AUTO);
        LinearLayout manualSizeBox = column();
        LinearLayout sizeHead = new LinearLayout(this);
        sizeHead.addView(Ui.text(this, "Размер иконки", 14, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        int sliderDp = savedSize == DesktopShortcuts.ICON_SIZE_AUTO ? DesktopShortcuts.DEFAULT_ICON_DP
                : Math.max(DesktopShortcuts.MIN_ICON_DP, Math.min(DesktopShortcuts.MAX_ICON_DP, savedSize));
        TextView sizeVal = Ui.text(this, sliderDp + " dp", 14, Ui.TEXT_SECONDARY);
        sizeHead.addView(sizeVal);
        manualSizeBox.addView(sizeHead, margin(10, -2));
        SeekBar sizeSlider = new SeekBar(this);
        sizeSlider.setMax((DesktopShortcuts.MAX_ICON_DP - DesktopShortcuts.MIN_ICON_DP) / 4);
        sizeSlider.setProgress((sliderDp - DesktopShortcuts.MIN_ICON_DP) / 4);
        sizeSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                int dpVal = DesktopShortcuts.MIN_ICON_DP + progress * 4;
                sizeVal.setText(dpVal + " dp");
                if (!user) return;
                prefs.edit().putInt(kSize, dpVal).apply();
                changed.run();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        manualSizeBox.addView(sizeSlider, margin(4, -2));
        toggle(parent, "Размер иконки по размеру ячейки", savedSize == DesktopShortcuts.ICON_SIZE_AUTO, auto -> {
            int nextSize = auto ? DesktopShortcuts.ICON_SIZE_AUTO
                    : DesktopShortcuts.MIN_ICON_DP + sizeSlider.getProgress() * 4;
            prefs.edit().putInt(kSize, nextSize).apply();
            manualSizeBox.setVisibility(auto ? View.GONE : View.VISIBLE);
            changed.run();
        });
        manualSizeBox.setVisibility(savedSize == DesktopShortcuts.ICON_SIZE_AUTO ? View.GONE : View.VISIBLE);
        parent.addView(manualSizeBox);

        LinearLayout cardOpacityBox = column();
        opacitySlider(cardOpacityBox, kOpacity, changed);
        boolean savedCard = prefs.getBoolean(kCard, false);
        toggle(parent, "Подложка в теме лаунчера", savedCard, enabled -> {
            prefs.edit().putBoolean(kCard, enabled).apply();
            cardOpacityBox.setVisibility(enabled ? View.VISIBLE : View.GONE);
            changed.run();
        });
        cardOpacityBox.setVisibility(savedCard ? View.VISIBLE : View.GONE);
        parent.addView(cardOpacityBox);

        toggle(parent, "Показывать подпись", kShowLabel, true, changed);
        toggle(parent, "Тень подписи на обоях", kLabelShadow, true, changed);

        int savedLbl = prefs.getInt(kLabelSize, DesktopShortcuts.LABEL_SIZE_AUTO);
        LinearLayout manualLblBox = column();
        LinearLayout lblHead = new LinearLayout(this);
        lblHead.addView(Ui.text(this, "Размер подписи", 14, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        int sliderSp = savedLbl == DesktopShortcuts.LABEL_SIZE_AUTO ? DesktopShortcuts.DEFAULT_LABEL_SP
                : Math.max(DesktopShortcuts.MIN_LABEL_SP, Math.min(DesktopShortcuts.MAX_LABEL_SP, savedLbl));
        TextView lblVal = Ui.text(this, sliderSp + " sp", 14, Ui.TEXT_SECONDARY);
        lblHead.addView(lblVal);
        manualLblBox.addView(lblHead, margin(10, -2));
        SeekBar lblSlider = new SeekBar(this);
        lblSlider.setMax(DesktopShortcuts.MAX_LABEL_SP - DesktopShortcuts.MIN_LABEL_SP);
        lblSlider.setProgress(sliderSp - DesktopShortcuts.MIN_LABEL_SP);
        lblSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                int spVal = DesktopShortcuts.MIN_LABEL_SP + progress;
                lblVal.setText(spVal + " sp");
                if (!user) return;
                prefs.edit().putInt(kLabelSize, spVal).apply();
                changed.run();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        manualLblBox.addView(lblSlider, margin(4, -2));
        toggle(parent, "Размер подписи по размеру ячейки", savedLbl == DesktopShortcuts.LABEL_SIZE_AUTO, auto -> {
            int nextSp = auto ? DesktopShortcuts.LABEL_SIZE_AUTO
                    : DesktopShortcuts.MIN_LABEL_SP + lblSlider.getProgress();
            prefs.edit().putInt(kLabelSize, nextSp).apply();
            manualLblBox.setVisibility(auto ? View.GONE : View.VISIBLE);
            changed.run();
        });
        manualLblBox.setVisibility(savedLbl == DesktopShortcuts.LABEL_SIZE_AUTO ? View.GONE : View.VISIBLE);
        parent.addView(manualLblBox);
    }

    private void buildInfoPage(LinearLayout content) {
        LinearLayout preview = card(content, "Предпросмотр (демо-данные)",
                "Перетаскивайте показатели на предпросмотре, чтобы менять их порядок. Сетка автоматически подстраивается под размер виджета.");
        preview.setClipChildren(false);
        HomeActivity.WidgetPlacement previewPlacement = new HomeActivity.WidgetPlacement(widgetId, 0, 0, 384, 144);
        TelemetryHub.Snapshot demo = InfoWidgets.demoSnapshot();
        Button resetOrderBtn = Ui.button(this, "Сбросить порядок");
        Runnable syncReset = () -> resetOrderBtn.setVisibility(
                InfoWidgets.isDefaultOrder(InfoWidgets.metricOrder(prefs, widgetId)) ? View.GONE : View.VISIBLE);
        InfoWidgets.ReorderablePreview infoPreview = InfoWidgets.createReorderablePreview(
                this, previewPlacement, demo, syncReset);
        preview.addView(infoPreview, margin(12, dp(infoPreview.preferredHeightDp())));
        resetOrderBtn.setOnClickListener(v -> {
            prefs.edit().remove(key(InfoWidgets.INFO_ORDER)).apply();
            syncReset.run();
            infoPreview.refresh();
        });
        preview.addView(resetOrderBtn, margin(10, -2));
        syncReset.run();
        Runnable changed = infoPreview::refresh;

        LinearLayout metricsCard = card(content, "Показатели",
                "Выберите, какие показатели отображать в этом экземпляре инфопанели. Можно добавить несколько "
                        + "инфопанелей на рабочий стол — например, отдельную плитку для одного показателя или общую панель.");
        int count = InfoWidgets.INFO_METRIC_KEYS.length;
        Switch[] switches = new Switch[count];
        for (int i = 0; i < count; i++) {
            int idx = i;
            String k = key(InfoWidgets.INFO_METRIC_KEYS[i]);
            switches[i] = toggle(metricsCard, InfoWidgets.INFO_METRIC_NAMES[i],
                    prefs.getBoolean(k, InfoWidgets.INFO_METRIC_DEFAULTS[i]), checked -> {
                        if (!checked && Arrays.stream(switches).noneMatch(Switch::isChecked)) {
                            switches[idx].setChecked(true);
                            return;
                        }
                        prefs.edit().putBoolean(k, checked).apply();
                        changed.run();
                    });
        }

        LinearLayout lookCard = card(content, "Внешний вид",
                "Источник данных датчиков, формула топлива и ADB или Telnet для VHAL "
                        + "настраиваются на вкладке «Система» общих настроек.");
        toggle(lookCard, "Общей карточкой", key(InfoWidgets.INFO_JOINED), true, changed);
        toggle(lookCard, "Показывать шкалы (топливо, CPU, RAM, обороты)", key(InfoWidgets.INFO_SHOW_BARS), true, changed);
        opacitySlider(lookCard, key(InfoWidgets.INFO_OPACITY), changed);
    }

    private void buildEngineHoursPage(LinearLayout content) {
        LinearLayout preview = card(content, "Предпросмотр",
                "Моточасы считаются по оборотам двигателя (≥ 400 об/мин, чтобы отсечь стартер), получаемым из VHAL через ADB или Telnet.");
        HomeActivity.WidgetPlacement previewPlacement = new HomeActivity.WidgetPlacement(widgetId, 0, 0, 320, 160);
        View ehView = InfoWidgets.createEngineHours(this, previewPlacement, InfoWidgets.demoSnapshot());
        ehView.setMinimumHeight(dp(previewPlacement.height));
        preview.addView(ehView, margin(12, ViewGroup.LayoutParams.WRAP_CONTENT));
        Runnable changed = () -> InfoWidgets.updateEngineHours(this, ehView, previewPlacement, InfoWidgets.demoSnapshot());

        preview.addView(label("Основной счётчик"));
        choice(preview, key(InfoWidgets.EH_PRIMARY), new String[]{"С последнего ТО", "Общие моточасы"}, 0, changed);
        toggle(preview, "Показывать шкалу до ТО", key(InfoWidgets.EH_SHOW_BAR), true, changed);
        toggle(preview, "Показывать общие часы и поездку", key(InfoWidgets.EH_SHOW_SESSION), true, changed);
        opacitySlider(preview, key(InfoWidgets.EH_OPACITY), changed);

        LinearLayout counters = card(content, "Счётчики и интервал ТО",
                "Настройки счётчиков общие для всех виджетов моточасов.");
        EngineHoursTracker tracker = TelemetryHub.get(this).engineHours();
        TextView statsText = hint("");
        Runnable refreshStats = () -> {
            EngineHoursTracker.Snapshot s = tracker.snapshot();
            statsText.setText("С последнего ТО: " + EngineHoursTracker.formatHoursDecimal(s.serviceSeconds)
                    + " из " + s.serviceIntervalHours + " ч\n"
                    + "Всего: " + EngineHoursTracker.formatHoursDecimal(s.totalSeconds)
                    + "  ·  Поездка: " + EngineHoursTracker.formatDuration(s.sessionSeconds));
            changed.run();
        };
        counters.addView(statsText);
        refreshStats.run();

        LinearLayout intHead = new LinearLayout(this);
        intHead.addView(Ui.text(this, "Интервал ТО (моточасы)", 14, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        TextView intVal = Ui.text(this, "", 14, Ui.TEXT_SECONDARY);
        intHead.addView(intVal);
        counters.addView(intHead, margin(14, -2));
        SeekBar intSlider = new SeekBar(this);
        intSlider.setMax((EngineHoursTracker.MAX_SERVICE_INTERVAL_HOURS - EngineHoursTracker.MIN_SERVICE_INTERVAL_HOURS) / 10);
        int savedInterval = EngineHoursTracker.clampInterval(prefs.getInt(EngineHoursTracker.KEY_SERVICE_INTERVAL,
                EngineHoursTracker.DEFAULT_SERVICE_INTERVAL_HOURS));
        intSlider.setProgress((savedInterval - EngineHoursTracker.MIN_SERVICE_INTERVAL_HOURS) / 10);
        intVal.setText(savedInterval + " ч");
        intSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                int hours = EngineHoursTracker.MIN_SERVICE_INTERVAL_HOURS + progress * 10;
                intVal.setText(hours + " ч");
                if (!user) return;
                prefs.edit().putInt(EngineHoursTracker.KEY_SERVICE_INTERVAL, hours).apply();
                tracker.reloadConfig(prefs);
                refreshStats.run();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        counters.addView(intSlider, margin(4, -2));

        toggle(counters, "Считать моточасы в фоне (ADB / Telnet)", EngineHoursTracker.KEY_BG_ENABLED, false, () -> { });
        action(counters, "Задать начальные общие моточасы…", () -> promptEngineHours(
                "Общие моточасы", tracker.snapshot().totalSeconds / 3600.0, hours -> {
                    tracker.setTotalHours(hours, prefs);
                    refreshStats.run();
                }));
        action(counters, "Задать моточасы с последнего ТО…", () -> promptEngineHours(
                "Моточасы с последнего ТО", tracker.snapshot().serviceSeconds / 3600.0, hours -> {
                    tracker.setServiceHours(hours, prefs);
                    refreshStats.run();
                }));
        action(counters, "Сбросить счётчик ТО", () -> show(new AlertDialog.Builder(this)
                .setTitle("Сбросить счётчик ТО?")
                .setMessage(R.string.engine_hours_reset_message)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Сбросить", (d, w) -> {
                    tracker.resetService(prefs);
                    refreshStats.run();
                })));
        action(counters, "Сбросить текущую поездку", () -> {
            tracker.resetSession(prefs);
            refreshStats.run();
        });
    }

    private void buildFuelPage(LinearLayout content) {
        LinearLayout preview = card(content, "Предпросмотр",
                "Виджет следует активной цветовой теме. По нажатию на рабочем столе открываются подробные данные топлива.");
        HomeActivity.WidgetPlacement previewPlacement = new HomeActivity.WidgetPlacement(widgetId, 0, 0, 180, 180);
        View fuelView = FuelWidget.create(this, previewPlacement, FuelWidget.previewSnapshot(prefs));
        FrameLayout previewBox = new FrameLayout(this);
        previewBox.addView(fuelView, new FrameLayout.LayoutParams(dp(180), dp(180), Gravity.CENTER));
        preview.addView(previewBox, margin(12, ViewGroup.LayoutParams.WRAP_CONTENT));
        Runnable changed = () -> FuelWidget.update(this, fuelView, previewPlacement, FuelWidget.previewSnapshot(prefs));
        opacitySlider(preview, key(FuelWidget.FUEL_OPACITY), changed);

        LinearLayout formulaCard = card(content, "Расчёт уровня топлива",
                "Формула бака и источник данных (напрямую от ГУ или через GInputBridge) общие для всех виджетов.");
        Button fuelBtn = action(formulaCard, "", null);
        Runnable refreshFormula = () -> {
            float m = TelemetryHub.fuelMultiplier(prefs);
            float o = TelemetryHub.fuelOffset(prefs);
            int cap = FuelCalculator.capacityLiters(m, o);
            fuelBtn.setText("Формула топлива: " + FuelCalculator.formatCoefficient(m) + "×x + "
                    + FuelCalculator.formatCoefficient(o) + " (бак " + cap + " л)");
            changed.run();
        };
        fuelBtn.setOnClickListener(v -> editFuelFormula(refreshFormula));
        refreshFormula.run();
    }

    private void buildSystemUiBarsPage(LinearLayout content) {
        SystemUiBarsConfig.migrateVehicleGroups(prefs);
        Runnable notify = () -> SystemUiBarsConfig.notifyChanged(this);

        LinearLayout controlCard = card(content, "Бары OneOS",
                "Заменяет штатные верхний и нижний бары OneOS панелями Atlas (требуется локальный ADB или Telnet с root).");
        TextView statusView = hint("Статус: проверка…");
        controlCard.addView(statusView);
        SystemUiBarsController controller = SystemUiBarsController.get(this);
        Button toggleBtn = action(controlCard, "Включить кастомные бары", () -> controller.toggle(this));

        int fixedBottom = SystemUiBarsController.fixedBottomDp(this);
        int currentNavInsetPx = SystemUiBarsController.getSystemNavBarHeightPx(this);
        int currentStatusInsetPx = SystemUiBarsController.getSystemStatusBarHeightPx(this);
        LinearLayout insetCard = barSection(content, "Высота и отступ", () ->
                SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.TOP_HEIGHT_DP) + " / "
                        + SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HEIGHT_DP) + " px"
                        + (fixedBottom > 0 ? "  ·  после применения" :
                        SystemUiBarsConfig.isEnabled(prefs, SystemUiBarsConfig.AUTO_INSET)
                        ? "  ·  с отступом" : "  ·  без отступа"));
        if (fixedBottom == 0) {
            toggle(insetCard, "Отступ по высоте дока", SystemUiBarsConfig.AUTO_INSET, true, notify);
            insetCard.addView(hint("Если прошивка не поддерживает отступ, док останется поверх приложений. "
                    + "Высота дока меняется сразу. Высоту окна верхней панели задаёт OneOS."));
        } else {
            insetCard.addView(hint("Нижний бар зафиксирован. Новую высоту примените в разделе «Автозапуск → Дополнительно»."));
        }

        Supplier<String> autostartSummary = () -> {
            boolean pinnedNow = controller.snapshot().pinned;
            boolean autoNow = prefs.getBoolean(SystemUiBarsConfig.AUTO_ENABLE, false);
            List<String> parts = new ArrayList<>();
            if (pinnedNow) parts.add("Прибиты со старта");
            else if (autoNow) parts.add("Через лаунчер");
            if (prefs.getBoolean(SystemUiBarsConfig.FORCE_LAUNCHER3, false)) parts.add("Launcher3");
            if (SystemUiBarsConfig.emulateBinder(prefs, pinnedNow)) parts.add("Binder");
            if (prefs.getBoolean(LauncherTrace.LOG, false)) parts.add("Лог");
            if (fixedBottom > 0) parts.add("Отступ " + currentNavInsetPx + " px");
            return parts.isEmpty() ? "Выключено" : TextUtils.join(" · ", parts);
        };
        LinearLayout autostart = barSection(content, "Автозапуск", autostartSummary);
        Runnable refreshAutostartHeader = () -> {
            View header = ((ViewGroup) autostart.getParent()).getChildAt(0);
            if (header instanceof ViewGroup && ((ViewGroup) header).getChildCount() > 1) {
                View summaryView = ((ViewGroup) header).getChildAt(1);
                if (summaryView instanceof TextView) {
                    ((TextView) summaryView).setText(autostartSummary.get());
                }
            }
        };

        boolean[] syncingBinder = {false};
        Switch binderSwitch = toggle(autostart, "Эмулировать Binder Launcher3 и дока",
                SystemUiBarsConfig.emulateBinder(prefs, controller.snapshot().pinned), on -> {
                    if (syncingBinder[0]) return;
                    prefs.edit().putBoolean(LauncherTrace.EMULATE, on).apply();
                    refreshAutostartHeader.run();
                });
        Runnable refreshBinder = () -> {
            syncingBinder[0] = true;
            binderSwitch.setChecked(SystemUiBarsConfig.emulateBinder(prefs, controller.snapshot().pinned));
            syncingBinder[0] = false;
        };
        autostart.addView(hint("По умолчанию включено при автозапуске баров обоими способами. "
                + "После смены режима перезагрузите ГУ."));
        toggle(autostart, "Собирать лог запуска", LauncherTrace.LOG, false, () -> {
            refreshAutostartHeader.run();
            controller.configureTraceTags();
        });
        action(autostart, "Сохранить лог запуска", controller::saveLauncherTrace);
        autostart.addView(hint("Включите до перезагрузки. Через 2 минуты сохраните лог в Download через "
                + "локальный ADB или Telnet. Лог содержит список приложений, служб и системные события. "
                + "После теста выключите сбор для восстановления уровней журнала."));

        TextView autoSubheading = Ui.heading(this, "Через лаунчер (mount --bind)", 16);
        LinearLayout.LayoutParams firstSubLp = new LinearLayout.LayoutParams(-1, -2);
        firstSubLp.topMargin = dp(6);
        autostart.addView(autoSubheading, firstSubLp);
        TextView autoHintView = hint("");
        Runnable refreshAutoHint = () -> {
            refreshBinder.run();
            String disabledReason = prefs.getString(SystemUiBarsConfig.AUTO_DISABLED_REASON, "");
            if (disabledReason != null && !disabledReason.isEmpty()) {
                autoHintView.setText("Автозапуск был отключён (" + disabledReason
                        + "). Включите тумблер снова после проверки.");
            } else if (controller.snapshot().pinned) {
                autoHintView.setText("Не требуется, пока бары прибиты со старта. "
                        + "Обычный автозапуск включает бары уже после загрузки лаунчера через mount --bind.");
            } else {
                autoHintView.setText("Когда Android сообщит о завершении загрузки, лаунчер подключится к ADB/Telnet, подменит плагин в памяти "
                        + "и перезапустит SystemUI. После 2 сбоев подряд отключится сам и оставит штатные бары.");
            }
        };
        boolean[] syncingAutoSwitch = {false};
        Switch autoSwitch = toggle(autostart, "Включать автоматически при запуске",
                prefs.getBoolean(SystemUiBarsConfig.AUTO_ENABLE, false), on -> {
                    if (syncingAutoSwitch[0]) return;
                    prefs.edit().putBoolean(SystemUiBarsConfig.AUTO_ENABLE, on).apply();
                    if (on) {
                        SystemUiBarsController.resetAutoEnableHealth(prefs);
                    }
                    refreshAutoHint.run();
                    refreshAutostartHeader.run();
                });
        autostart.addView(autoHintView);
        refreshAutoHint.run();

        View pinDivider = new View(this);
        pinDivider.setBackgroundColor(Ui.SURFACE_RAISED);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(-1, dp(1));
        divLp.topMargin = dp(18);
        divLp.bottomMargin = dp(14);
        autostart.addView(pinDivider, divLp);
        autostart.addView(Ui.heading(this, "Прибить бары со старта (экспериментально)", 16));
        autostart.addView(hint("Компилирует бары в RW-кэш ART (/data/dalvik-cache/arm64/), не трогая системные "
                + "RO-разделы. Бары загружаются сразу при старте ГУ — без мелькания штатных панелей, "
                + "без mount --bind и без ожидания ADB/Telnet."));
        autostart.addView(hint("При обновлении прошивки или сбое SystemUI автоматически вернутся штатные бары."));
        Button pinBtn = action(autostart, "Прибить бары со старта", null);
        Button unpinBtn = action(autostart, "Снять прибитие и вернуть штатные", () -> controller.toggle(this));
        unpinBtn.setVisibility(View.GONE);
        pinBtn.setOnClickListener(v -> confirmPinBars(controller, pinBtn, unpinBtn, () -> {
            syncingAutoSwitch[0] = true;
            autoSwitch.setChecked(prefs.getBoolean(SystemUiBarsConfig.AUTO_ENABLE, false));
            syncingAutoSwitch[0] = false;
            refreshAutoHint.run();
            refreshAutostartHeader.run();
        }));

        LinearLayout advanced = expandable(autostart, "Дополнительно");
        toggle(advanced, "Принудительно запускать Launcher3",
                prefs.getBoolean(SystemUiBarsConfig.FORCE_LAUNCHER3, false), on -> {
                    prefs.edit().putBoolean(SystemUiBarsConfig.FORCE_LAUNCHER3, on).apply();
                    refreshAutostartHeader.run();
                });
        advanced.addView(hint("При загрузке ГУ открывать штатный лаунчер на экране в бардачке "
                + "(дисплей № 2) независимо от режима баров и перехвата Home."));

        View insetDivider = new View(this);
        insetDivider.setBackgroundColor(Ui.SURFACE_RAISED);
        LinearLayout.LayoutParams insetDivLp = new LinearLayout.LayoutParams(-1, dp(1));
        insetDivLp.topMargin = dp(18);
        insetDivLp.bottomMargin = dp(14);
        advanced.addView(insetDivider, insetDivLp);
        advanced.addView(Ui.heading(this, "Зафиксировать нижний бар (системный отступ)", 16));
        advanced.addView(hint("Записывает высоту нижнего бара в системный отступ Android — приложения и клавиатура "
                + "всегда оставляют место под бар с самого старта, даже если бары Atlas выключены. "
                + "Автоматический отступ при этом приостанавливается."));
        advanced.addView(hint("Включение, изменение высоты и отмена перезапускают Android (около 15–20 секунд). "
                + "Системные отступы сейчас: верх " + currentStatusInsetPx + " px, низ " + currentNavInsetPx + " px."));
        Switch includeTop = toggle(advanced, "Также изменить верхний отступ", false, on -> {});
        Button applyInsetBtn = action(advanced, "", null);
        boolean checkInset = fixedBottom == 0 && currentNavInsetPx > 0;
        Button rollbackInsetBtn = action(advanced, checkInset
                ? "Проверить и очистить отступы OneOS" : "Вернуть штатные отступы OneOS", null);
        Runnable refreshInsetControls = () -> {
            int chosenBottom = SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HEIGHT_DP);
            int chosenTop = SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.TOP_HEIGHT_DP);
            boolean changeTop = currentStatusInsetPx != chosenTop;
            includeTop.setVisibility(changeTop ? View.VISIBLE : View.GONE);
            includeTop.setText("Также изменить верхний отступ на " + chosenTop + " px");
            applyInsetBtn.setVisibility(fixedBottom != chosenBottom || (changeTop && includeTop.isChecked())
                    ? View.VISIBLE : View.GONE);
            applyInsetBtn.setText((fixedBottom > 0 ? "Изменить высоту" : "Зафиксировать") + " · " + chosenBottom + " px");
            rollbackInsetBtn.setVisibility(currentNavInsetPx > 0 || (currentStatusInsetPx > 0
                    && currentStatusInsetPx != SystemUiBarsConfig.DEFAULT_TOP_HEIGHT_DP) ? View.VISIBLE : View.GONE);
        };
        insetCard.addView(hint("Верхний бар"));
        includeTop.setOnCheckedChangeListener((v, checked) -> refreshInsetControls.run());
        choice(insetCard, heightPresetLabels(SystemUiBarsConfig.TOP_HEIGHT_PRESETS),
                nearestPresetIndex(SystemUiBarsConfig.TOP_HEIGHT_PRESETS,
                        SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.TOP_HEIGHT_DP)),
                index -> {
                    prefs.edit().putInt(SystemUiBarsConfig.TOP_HEIGHT_DP,
                            SystemUiBarsConfig.TOP_HEIGHT_PRESETS[index]).apply();
                    notify.run();
                    refreshInsetControls.run();
                });

        insetCard.addView(hint("Нижний бар"));
        choice(insetCard, heightPresetLabels(SystemUiBarsConfig.BOTTOM_HEIGHT_PRESETS),
                nearestPresetIndex(SystemUiBarsConfig.BOTTOM_HEIGHT_PRESETS,
                        SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HEIGHT_DP)),
                index -> {
                    prefs.edit().putInt(SystemUiBarsConfig.BOTTOM_HEIGHT_DP,
                            SystemUiBarsConfig.BOTTOM_HEIGHT_PRESETS[index]).apply();
                    notify.run();
                    refreshInsetControls.run();
                });

        applyInsetBtn.setOnClickListener(v -> confirmBarInsetsEnable(controller,
                includeTop.getVisibility() == View.VISIBLE && includeTop.isChecked()
                        ? SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.TOP_HEIGHT_DP) : 0,
                SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HEIGHT_DP),
                applyInsetBtn, rollbackInsetBtn));
        rollbackInsetBtn.setOnClickListener(v -> {
            if (checkInset) {
                controller.checkExternalInset(dp -> {
                    if (!isFinishing() && !isDestroyed()) {
                        confirmBarInsetsDisable(controller, applyInsetBtn, rollbackInsetBtn, dp);
                    }
                });
            } else {
                confirmBarInsetsDisable(controller, applyInsetBtn, rollbackInsetBtn, 0);
            }
        });
        refreshInsetControls.run();

        if (barsListener != null) {
            controller.removeListener(barsListener);
        }
        barsListener = snapshot -> {
            updateRedirectState();
            SystemUiBarsController.State state = snapshot == null
                    ? SystemUiBarsController.State.UNKNOWN : snapshot.state;
            boolean pinned = snapshot != null && snapshot.pinned;
            String msg = snapshot != null && !snapshot.message.isEmpty()
                    ? snapshot.message : SystemUiBarsWidget.statusText(state);
            statusView.setText("Статус: " + msg);
            boolean notBusy = state != SystemUiBarsController.State.BUSY;
            toggleBtn.setEnabled(notBusy);
            applyInsetBtn.setEnabled(notBusy);
            rollbackInsetBtn.setEnabled(notBusy);
            pinBtn.setEnabled(notBusy);
            unpinBtn.setEnabled(notBusy);
            pinBtn.setText(pinned ? "Пересобрать прибитые бары" : "Прибить бары со старта");
            unpinBtn.setVisibility(pinned ? View.VISIBLE : View.GONE);
            refreshAutoHint.run();
            refreshAutostartHeader.run();
            toggleBtn.setText(state == SystemUiBarsController.State.ON
                    ? "Вернуть штатные бары OneOS"
                    : state == SystemUiBarsController.State.BUSY
                    ? "Переключение…"
                    : "Включить кастомные бары");
        };
        controller.addListener(barsListener);
        controller.refreshStatus();

        LinearLayout topCard = barSection(content, "Верхний бар", () -> barSummary(true));
        barTopSection = topCard;
        addBarAppearance(expandable(topCard, "Оформление", () -> "Цвет, прозрачность, масштаб"), true, notify);
        addZoneWidths(topCard, BarOrder.TOP_WIDTHS, notify);
        topCard.addView(hint("Тяните плитку за значок или название. Нажатие меняет зону, шестерёнка открывает настройки элемента. «+» добавляет разделитель."));
        LinearLayout topList = column();
        barTopList = topList;
        searchSkippedSubtrees.add(topList);
        topCard.addView(topList);
        renderReorderableBarList(topList, SystemUiBarsConfig.TOP_ORDER,
                SystemUiBarsConfig.DEFAULT_TOP_ORDER, true, notify);
        toggle(topCard, "Сохранять место скрытых элементов на главном экране", SystemUiBarsConfig.TOP_KEEP_SPACE, true, notify);

        LinearLayout bottomCard = barSection(content, "Нижний бар", () -> barSummary(false));
        barBottomSection = bottomCard;
        addBarAppearance(expandable(bottomCard, "Оформление", () -> "Цвет, прозрачность, масштаб"), false, notify);
        addBottomCollapse(expandable(bottomCard, "Сворачивание", this::bottomCollapseSummary), notify);
        addZoneWidths(bottomCard, BarOrder.BOTTOM_WIDTHS, notify);
        bottomCard.addView(hint("Тяните плитку за значок или название. Нажатие меняет зону, шестерёнка открывает настройки элемента. «+» добавляет разделитель."));
        LinearLayout bottomList = column();
        barBottomList = bottomList;
        searchSkippedSubtrees.add(bottomList);
        bottomCard.addView(bottomList);
        refreshBarTargets = () -> renderReorderableBarList(bottomList, SystemUiBarsConfig.BOTTOM_ORDER,
                SystemUiBarsConfig.DEFAULT_BOTTOM_ORDER, false, notify);
        refreshBarTargets.run();

        LinearLayout actionsCard = barSection(content, "Сброс", () -> "Обе панели");
        action(actionsCard, "Сбросить настройки баров", () -> {
            SharedPreferences.Editor editor = prefs.edit();
            editor.remove(SystemUiBarsConfig.EDGE_TO_EDGE);
            for (String key : SystemUiBarsConfig.BOOL_KEYS) {
                if (LauncherTrace.EMULATE.equals(key)) editor.remove(key);
                else editor.putBoolean(key, SystemUiBarsConfig.defaultBool(key));
            }
            for (String key : SystemUiBarsConfig.STRING_KEYS) {
                editor.remove(key);
            }
            for (String key : SystemUiBarsConfig.INT_KEYS) {
                editor.remove(key);
            }
            editor.apply();
            SystemUiBarsConfig.notifyChanged(this);
            recreate();
        });
    }

    private String barSummary(boolean top) {
        String key = top ? BarOrder.TOP_WIDTHS : BarOrder.BOTTOM_WIDTHS;
        int[] widths = BarOrder.widths(prefs.getString(key, ""));
        String zones = widths == null ? "Авто" : widths[0] + " / " + widths[1] + " / " + widths[2] + "%";
        int scale = SystemUiBarsConfig.getInt(prefs, top ? SystemUiBarsConfig.TOP_SCALE_PCT
                : SystemUiBarsConfig.BOTTOM_SCALE_PCT);
        return "Зоны: " + zones + "  ·  Масштаб " + scale + "%";
    }

    private LinearLayout barSection(LinearLayout parent, String title, Supplier<String> summary) {
        LinearLayout card = Ui.card(this);
        parent.addView(card);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(dp(44));
        header.addView(Ui.heading(this, title, 19), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView detail = Ui.text(this, summary.get(), 14, Ui.TEXT_SECONDARY);
        header.addView(detail);
        TextView arrow = Ui.text(this, "▾", 20, Ui.ACCENT);
        arrow.setGravity(Gravity.END);
        header.addView(arrow, new LinearLayout.LayoutParams(dp(34), -2));
        card.addView(header);
        LinearLayout body = column();
        body.setVisibility(View.GONE);
        card.addView(body);
        header.setOnClickListener(v -> {
            boolean open = body.getVisibility() == View.GONE;
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            arrow.setText(open ? "▴" : "▾");
            detail.setVisibility(open ? View.GONE : View.VISIBLE);
            if (!open) detail.setText(summary.get());
        });
        searchCards.put(card, title);
        searchExpanders.put(body, new SettingsSearch.Expander(title, header, () -> {
            if (body.getVisibility() != View.VISIBLE) header.performClick();
        }));
        return body;
    }

    private void renderReorderableBarList(LinearLayout container, String orderKey, String[] defaults,
                                          boolean isTop, Runnable notify) {
        container.removeAllViews();
        container.setOrientation(LinearLayout.HORIZONTAL);
        List<String> order = SystemUiBarsConfig.getOrder(prefs, orderKey, defaults);
        String[] titles = {"Слева", "По центру", "Справа"};
        int[] bounds = {-1, order.indexOf(BarOrder.CENTER), order.indexOf(BarOrder.RIGHT), order.size()};
        Runnable save = () -> {
            prefs.edit().putString(orderKey, SystemUiBarsConfig.serializeOrder(order)).apply();
            notify.run();
            container.post(() -> renderReorderableBarList(container, orderKey, defaults, isTop, notify));
        };
        for (int zone = 0; zone < titles.length; zone++) {
            LinearLayout col = column();
            col.setPadding(dp(5), dp(10), dp(5), dp(8));
            LinearLayout header = new LinearLayout(this);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.addView(Ui.text(this, titles[zone], 15, Ui.TEXT_SECONDARY),
                    new LinearLayout.LayoutParams(0, -2, 1f));
            Button add = Ui.button(this, "+");
            add.setContentDescription("Добавить разделитель • " + titles[zone]);
            header.addView(add, new LinearLayout.LayoutParams(dp(54), dp(44)));
            col.addView(header);
            container.addView(col, new LinearLayout.LayoutParams(0, -1, 1f));
            int end = bounds[zone + 1];
            add.setOnClickListener(v -> {
                for (int n = 0; n < defaults.length; n++) {
                    String marker = BarOrder.DIVIDER + n;
                    if (!order.contains(marker)) {
                        order.add(end, marker);
                        save.run();
                        return;
                    }
                }
                Toast.makeText(this, "Достигнут предел разделителей", Toast.LENGTH_SHORT).show();
            });
            GradientDrawable marker = Ui.rounded(Ui.ACCENT, dp(2));
            col.setOnDragListener((v, event) -> {
                if (!(event.getLocalState() instanceof View)) return false;
                View source = (View) event.getLocalState();
                if (source.getParent() == null || source.getParent().getParent() != container) return false;
                switch (event.getAction()) {
                    case DragEvent.ACTION_DRAG_ENTERED:
                        col.getOverlay().add(marker);
                        break;
                    case DragEvent.ACTION_DRAG_ENDED:
                        source.setAlpha(1f);
                        col.getOverlay().remove(marker);
                        break;
                    case DragEvent.ACTION_DRAG_EXITED:
                        col.getOverlay().remove(marker);
                        break;
                    case DragEvent.ACTION_DRAG_LOCATION:
                    case DragEvent.ACTION_DROP:
                        int target = end;
                        int y = header.getBottom() + dp(4);
                        for (int j = 1; j < col.getChildCount(); j++) {
                            View child = col.getChildAt(j);
                            if (event.getY() < child.getTop() + child.getHeight() / 2f) {
                                target = order.indexOf(child.getTag());
                                break;
                            }
                            y = child.getBottom() + dp(4);
                        }
                        marker.setBounds(dp(6), y - dp(2), col.getWidth() - dp(6), y + dp(2));
                        if (event.getAction() == DragEvent.ACTION_DROP) {
                            moveBarItem(order, (String) source.getTag(), target, save);
                        }
                        break;
                }
                return true;
            });
            for (int i = bounds[zone] + 1; i < end; i++) {
                String id = order.get(i);
                boolean divider = id.startsWith(BarOrder.DIVIDER);
                String label = divider ? "Разделитель" : barElementLabel(id, isTop);
                String key = barElementPrefKey(id, isTop);
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setTag(id);
                row.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(12)));
                row.setMinimumHeight(dp(58));
                row.setPadding(0, dp(3), dp(6), dp(3));
                col.addView(row, margin(8, -2));
                addBarGrip(row);
                TextView name = Ui.text(this, label, 15, Ui.TEXT);
                name.setPadding(0, dp(6), dp(5), dp(6));
                row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
                row.setOnClickListener(v -> show(new AlertDialog.Builder(this).setTitle(label)
                        .setItems(titles, (dialog, which) -> moveBarItem(order, id, bounds[which + 1], save))));
                attachBarDrag(row, label, id);
                if (divider) {
                    TextView remove = Ui.text(this, "×", 24, Ui.TEXT_SECONDARY);
                    remove.setGravity(Gravity.CENTER);
                    remove.setContentDescription("Удалить разделитель");
                    remove.setOnClickListener(v -> {
                        order.remove(id);
                        save.run();
                    });
                    row.addView(remove, new LinearLayout.LayoutParams(dp(52), dp(50)));
                } else {
                    boolean settings = isTop
                            ? Backdrop.forItem(id) != null || "wpc".equals(id) || "media".equals(id) || "app_chip".equals(id)
                            : java.util.Arrays.asList(BarOptions.ACTIONS).contains(id)
                                    || id.startsWith("shortcut_") || "volume".equals(id)
                                    || "temp_left".equals(id) || "temp_right".equals(id);
                    if (settings) {
                        ImageView gear = new ImageView(this);
                        gear.setImageResource(R.drawable.ic_bar_settings);
                        gear.setColorFilter(Ui.ACCENT);
                        gear.setPadding(dp(9), dp(11), dp(9), dp(11));
                        gear.setContentDescription("Настройки — " + label);
                        gear.setOnClickListener(v -> showBarOptions(id, label, isTop, notify));
                        row.addView(gear, new LinearLayout.LayoutParams(dp(42), dp(46)));
                    }
                    Switch sw = new Switch(this);
                    sw.setContentDescription(label);
                    sw.setChecked(SystemUiBarsConfig.isEnabled(prefs, key));
                    sw.setPadding(dp(6), 0, dp(6), 0);
                    sw.setOnCheckedChangeListener((v, enabled) -> {
                        prefs.edit().putBoolean(key, enabled).apply();
                        notify.run();
                    });
                    row.addView(sw, new LinearLayout.LayoutParams(-2, dp(50)));
                }
            }
        }
    }

    private void addBarGrip(LinearLayout row) {
        TextView grip = Ui.text(this, "⠿", 21, Ui.TEXT_SECONDARY);
        grip.setGravity(Gravity.CENTER);
        grip.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(grip, new LinearLayout.LayoutParams(dp(38), -2));
    }

    private void fillHeatRows(LinearLayout rows, Runnable notify) {
        rows.removeAllViews();
        int layout = SystemUiBarsConfig.getInt(prefs, BarOptions.HEAT_LAYOUT);
        boolean stacked = layout == 1;
        String key = stacked ? BarOptions.HEAT_ROWS : BarOptions.HEAT_ORDER;
        String order = BarOptions.heatOrder(layout == 2 ? null : prefs.getString(key, ""), stacked);
        for (int i = 0; i < order.length(); i++) {
            int index = order.charAt(i) - '0';
            String label = BarOptions.LABELS[index];
            String vehicle = BarOptions.vehicle(BarOptions.VEHICLE[index]);
            if (layout == 2) {
                toggle(rows, label, vehicle, true, notify);
                continue;
            }
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, 0, dp(8), dp(6));
            row.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(8)));
            rows.addView(row, margin(4, -2));
            addBarGrip(row);
            Switch control = toggle(row, label, vehicle, true, notify);
            attachBarDrag(row, label, vehicle);
            control.setOnLongClickListener(v -> {
                boolean started = row.startDragAndDrop(ClipData.newPlainText(label, vehicle),
                        new View.DragShadowBuilder(row), row, View.DRAG_FLAG_OPAQUE);
                if (started) row.setAlpha(.25f);
                return started;
            });
            GradientDrawable marker = Ui.rounded(Ui.ACCENT, dp(2));
            row.setOnDragListener((v, event) -> {
                if (!(event.getLocalState() instanceof View)) return false;
                View source = (View) event.getLocalState();
                if (source.getParent() != rows) return false;
                switch (event.getAction()) {
                    case DragEvent.ACTION_DRAG_ENTERED:
                        if (source == v) break;
                        int y = rows.indexOfChild(source) < rows.indexOfChild(v) ? v.getHeight() - dp(3) : 0;
                        marker.setBounds(0, y, v.getWidth(), y + dp(3));
                        v.getOverlay().add(marker);
                        break;
                    case DragEvent.ACTION_DRAG_EXITED:
                    case DragEvent.ACTION_DRAG_ENDED:
                        v.getOverlay().remove(marker);
                        if (v == source && event.getAction() == DragEvent.ACTION_DRAG_ENDED) v.setAlpha(1f);
                        break;
                    case DragEvent.ACTION_DROP:
                        int from = rows.indexOfChild(source);
                        int to = rows.indexOfChild(v);
                        if (from == to) break;
                        StringBuilder result = new StringBuilder(order);
                        result.deleteCharAt(from).insert(to, order.charAt(from));
                        prefs.edit().putString(key, result.toString()).apply();
                        rows.post(() -> fillHeatRows(rows, notify));
                        notify.run();
                        break;
                }
                return true;
            });
        }
        if (layout != 2) rows.addView(hint("Перетащите строку за точки слева."
                + (stacked ? " Первые четыре значка — верхний ряд, остальные — нижний." : "")));
    }

    private void barChoice(LinearLayout parent, String label, String key, String[] choices, Runnable notify) {
        Button button = action(parent, "", null);
        Runnable refresh = () -> button.setText(TextUtils.concat(label, " · ", choices[SystemUiBarsConfig.getInt(prefs, key)]));
        refresh.run();
        button.setOnClickListener(v -> show(new AlertDialog.Builder(this).setTitle(label)
                .setSingleChoiceItems(choices, SystemUiBarsConfig.getInt(prefs, key), (dialog, index) -> {
                    prefs.edit().putInt(key, index).apply();
                    refresh.run();
                    notify.run();
                    dialog.dismiss();
                })));
    }

    @android.annotation.SuppressLint("MissingPermission")
    private void addAndroidAutoPhone(LinearLayout box, Runnable notify) {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        List<BluetoothDevice> devices = new ArrayList<>();
        if (adapter != null && adapter.isEnabled()) devices.addAll(adapter.getBondedDevices());
        String selected = prefs.getString(BarOptions.AA_BT_PHONE, "");
        String[] names = new String[devices.size()];
        List<String> addresses = new ArrayList<>();
        for (int i = 0; i < devices.size(); i++) {
            BluetoothDevice device = devices.get(i);
            String address = device.getAddress();
            String name = device.getName();
            names[i] = TextUtils.isEmpty(name) ? address : name + " · " + address.substring(12);
            addresses.add(address);
        }
        int current = addresses.indexOf(selected);
        Switch auto = toggle(box, "Автоподключение по Bluetooth", BarOptions.AA_BT_AUTO, false, notify);
        auto.setEnabled(current >= 0 || auto.isChecked());
        Button phone = action(box, current < 0 ? "Выбрать телефон" : "Телефон · " + names[current], null);
        phone.setEnabled(!devices.isEmpty());
        phone.setOnClickListener(v -> show(new AlertDialog.Builder(this).setTitle("Телефон для Android Auto")
                .setSingleChoiceItems(names, addresses.indexOf(prefs.getString(BarOptions.AA_BT_PHONE, "")), (dialog, index) -> {
                    prefs.edit().putString(BarOptions.AA_BT_PHONE, addresses.get(index)).apply();
                    phone.setText("Телефон · " + names[index]);
                    auto.setEnabled(true);
                    notify.run();
                    dialog.dismiss();
                })));
        box.addView(hint(devices.isEmpty() ? "Включите Bluetooth, выполните сопряжение и снова откройте настройки."
                : "Выберите телефон и включите автоподключение. При подключении по Bluetooth Android Auto запустится в фоне."));
    }

    private void showBarOptions(String id, String label, boolean top, Runnable notify) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = column();
        box.setPadding(dp(20), dp(10), dp(20), dp(16));
        scroll.addView(box);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(label).setView(scroll)
                .setPositiveButton("Готово", null).create();
        if (top) {
            LinearLayout backdropOptions = column();
            switch (id) {
                case "media":
                    addMediaOptions(box, notify);
                    toggle(box, "Скрывать на домашнем экране", SystemUiBarsConfig.TOP_HIDE_MEDIA_ON_HOME, false, notify);
                    break;
                case "wpc":
                    Switch charging = toggle(box, "Беспроводная зарядка", false, on -> {});
                    charging.post(() -> updateWirelessCharging(charging, null));
                    toggle(box, "Закрепить иконку", BarOptions.WPC_PIN, false, notify);
                    box.addView(hint("Нажатие на значок в баре переключает зарядку. Закрепите значок, чтобы включать её из бара даже без телефона."));
                    break;
                case "gps":
                    toggle(box, "Количество спутников", BarOptions.GPS_COUNT, false, notify);
                    box.addView(hint("Используется для навигации / всего видно."));
                    break;
                case "carplay":
                    toggle(box, "Автоподключение CarPlay по USB", SystemUiBarsConfig.CARPLAY_USB_AUTO, false, notify);
                    box.addView(hint("Подключать iPhone без выбора между CarPlay и зарядкой. Смена активного устройства требует подтверждения."));
                    break;
                case BarOptions.FUEL:
                    toggle(box, "Только остаток", BarOptions.FUEL_ONLY, false, notify);
                    toggle(box, "Значок бензоколонки", BarOptions.FUEL_ICON, false, notify);
                    addBarSlider(box, "Размер текста", BarOptions.FUEL_TEXT, 75, 150, notify);
                    barChoice(box, "Цвет остатка", BarOptions.FUEL_COLOR,
                            new String[]{"Как в верхнем баре", "Монохромный", "Акцент темы", "По уровню топлива"}, notify);
                    box.addView(hint("По уровню топлива: выше 40% — зелёный, от 20 до 40% — жёлтый, ниже 20% — красный."));
                    break;
                case BarOptions.TEMPERATURE:
                case BarOptions.HEATING:
                    if (BarOptions.TEMPERATURE.equals(id)) {
                        for (int i = 0; i < BarOptions.VEHICLE.length; i++) {
                            if (!id.equals(BarOptions.group(i))) continue;
                            toggle(box, BarOptions.LABELS[i], BarOptions.vehicle(BarOptions.VEHICLE[i]), true, notify);
                        }
                        addBarSlider(box, "Размер текста", BarOptions.TEMP_TEXT, 75, 150, notify);
                        toggle(box, "В две строки", BarOptions.TEMP_STACK, false, notify);
                        toggle(box, "Показывать иконки", BarOptions.TEMP_ICONS, true, notify);
                        box.addView(hint("В первой строке — на улице, во второй — в салоне."));
                    } else {
                        LinearLayout rows = column();
                        box.addView(rows);
                        fillHeatRows(rows, notify);
                        box.addView(hint("В баре видны только работающие обогревы и обдув."));
                        barChoice(box, "Расположение", BarOptions.HEAT_LAYOUT,
                                new String[]{"В одну строку", "В две строки", "Схема автомобиля"}, () -> {
                                    fillHeatRows(rows, notify);
                                    notify.run();
                                });
                        box.addView(hint("На схеме стрелки слева означают обдув, подсветка стекла — обогрев."));
                        barChoice(box, "Иконки", BarOptions.HEAT_ICONS,
                                new String[]{"Atlas", "Штатные Geely"}, notify);
                        box.addView(hint("В штатных иконках уровень обогрева руля и сидений показывается числом полосок."));
                        barChoice(box, "Цвет индикаторов", BarOptions.HEAT_COLOR,
                                new String[]{"Как в верхнем баре", "Монохромные", "Акцент темы", "Цветные"}, notify);
                        barChoice(box, "Обогрев лобового стекла", BarOptions.GLASS,
                                new String[]{"Atlas", "Preface", "Cityray", "Atlas 2026"}, notify);
                    }
                    break;
                case "android_auto":
                    addAndroidAutoPhone(box, notify);
                    toggle(box, "Подключать без открытия проекции", BarOptions.AA_NO_UI, false, notify);
                    box.addView(hint("При ручном подключении Android Auto останется в фоне. Чтобы открыть проекцию, нажмите значок Android Auto в верхнем баре или плитку в панели Bluetooth."));
                    break;
                case "hotspot":
                case "wifi":
                case "bluetooth":
                case "network":
                    break;
                default:
                    boolean app = "app_chip".equals(id);
                    if (!app) {
                        addBarSlider(box, "Размер текста", "clock".equals(id) ? BarOptions.CLOCK_TEXT
                                : BarOptions.DATE_TEXT, 75, 150, notify);
                        toggle(box, "Часы и дата в две строки", BarOptions.TIME_STACK, false, () -> {
                            backdropOptions.removeAllViews();
                            addBackdropOptions(backdropOptions, id, notify);
                            notify.run();
                        });
                        barChoice(box, "Выравнивание в две строки", BarOptions.TIME_ALIGN,
                                new String[]{"По левому краю", "По центру", "По правому краю"}, notify);
                        box.addView(hint("Если включены оба блока, дата появится под временем на месте часов."));
                    }
                    toggle(box, app ? "Скрывать на домашнем экране" : "Скрывать часы и дату на домашнем экране",
                            app ? SystemUiBarsConfig.TOP_HIDE_APP_ON_HOME : SystemUiBarsConfig.TOP_HIDE_CLOCK_ON_HOME,
                            false, notify);
            }
            addBackdropOptions(backdropOptions, id, notify);
            box.addView(backdropOptions);
        } else if ("volume".equals(id)) {
            toggle(box, "Компактная громкость", SystemUiBarsConfig.BOTTOM_VOLUME_COMPACT, false, notify);
            box.addView(hint("Вместо кнопок «−» и «+» останется уровень громкости. Нажатие открывает шкалу."));
        } else if ("temp_left".equals(id) || "temp_right".equals(id)) {
            barChoice(box, "Кнопки регулировки", BarOptions.BOTTOM_TEMP_STYLE,
                    new String[]{"− и +", "< и >", "∨ и ∧"}, notify);
            addBarSlider(box, "Расстояние до кнопок", BarOptions.BOTTOM_TEMP_SPACING, 0, 100, notify);
            box.addView(hint("Общая настройка для температуры водителя и пассажира. "
                    + "Меньшее значение сдвигает кнопки ближе к цифрам."));
        } else {
            boolean shortcut = id.startsWith("shortcut_");
            String key = barElementPrefKey(id, false);
            if (shortcut || "all_apps".equals(id) || "climate".equals(id)) {
                String fallback = shortcut ? "Не выбрано" : "climate".equals(id) ? "Штатный климат OneOS" : "Список приложений Atlas";
                action(box, "Действие · " + describeBarTarget(SystemUiBarsConfig.getTarget(prefs, key + "_target"), fallback), () -> {
                    dialog.dismiss();
                    chooseBarTarget(label, key + "_target", shortcut ? key : null, shortcut ? "Очистить" : fallback);
                });
            }
            String icon = BarOptions.icon(id);
            String current = prefs.getString(icon, "");
            boolean missingCustom = BarOptions.customIconToken(current) != null && !BarCustomIcons.exists(this, current);
            String name = !shortcut && (current.isEmpty() || missingCustom) ? "Стандартная"
                    : BarShortcutIcons.labelFor(this, current, SystemUiBarsConfig.defaultShortcutIcon(icon));
            action(box, "Иконка · " + name, () -> {
                dialog.dismiss();
                chooseBarShortcutIcon(label, icon, notify);
            });
            if (!current.isEmpty()) action(box, "Вернуть стандартную иконку", () -> {
                prefs.edit().remove(icon).apply();
                notify.run();
                dialog.dismiss();
            });
            if (shortcut) box.addView(hint("Для назначенных приложений включите монохромные иконки в оформлении нижнего бара."));
        }
        dialog.show();
        sized(dialog);
    }

    private void updateWirelessCharging(Switch view, Boolean requested) {
        view.setEnabled(false);
        view.setText(requested == null ? "Проверка беспроводной зарядки…" : "Переключение зарядки…");
        java.util.concurrent.ForkJoinPool.commonPool().execute(() -> {
            DirectCar car = DirectCar.connect(getApplicationContext());
            boolean sent = requested != null && car != null && car.setWirelessCharging(requested);
            Boolean state = car == null ? null : car.wirelessCharging();
            for (int i = 0; sent && !requested.equals(state) && i < 5; i++) {
                SystemClock.sleep(200);
                state = car.wirelessCharging();
            }
            Boolean actual = state;
            runOnUiThread(() -> {
                if (requested != null) {
                    String message = BarOptions.chargingMessage(requested.equals(actual) ? actual : null);
                    Toast.makeText(getApplicationContext(), message, Toast.LENGTH_SHORT).show();
                }
                if (!view.isAttachedToWindow()) return;
                view.setOnCheckedChangeListener(null);
                view.setChecked(Boolean.TRUE.equals(actual));
                view.setEnabled(actual != null);
                view.setText(actual == null ? "Беспроводная зарядка недоступна" : "Беспроводная зарядка");
                view.setOnCheckedChangeListener((button, on) -> updateWirelessCharging(view, on));
            });
        });
    }

    private void addBackdropOptions(LinearLayout box, String id, Runnable notify) {
        Backdrop group = Backdrop.forItem(id);
        if (group == null) return;
        boolean stacked = (group == Backdrop.TIME || group == Backdrop.DATE)
                && SystemUiBarsConfig.isEnabled(prefs, BarOptions.TIME_STACK)
                && SystemUiBarsConfig.isEnabled(prefs, SystemUiBarsConfig.TOP_CLOCK)
                && SystemUiBarsConfig.isEnabled(prefs, SystemUiBarsConfig.TOP_DATE);
        Backdrop backdrop = stacked ? Backdrop.TIME : group;
        String title = "Подложка";
        if (stacked) title = "Подложка часов и даты";
        if (group == Backdrop.CONNECTIONS) title = "Подложка подключений";
        if (group == Backdrop.PROJECTION) title = "Подложка CarPlay и Android Auto";
        LinearLayout slider = column();
        Runnable refresh = () -> slider.setVisibility(SystemUiBarsConfig.isEnabled(prefs, backdrop.enabled)
                ? View.VISIBLE : View.GONE);
        toggle(box, title, backdrop.enabled, group == Backdrop.FUEL, () -> {
            refresh.run();
            notify.run();
        });
        addBarSlider(slider, "Прозрачность подложки", backdrop.transparency, 0, 100, notify);
        box.addView(slider);
        refresh.run();
        if (group == Backdrop.CONNECTIONS) {
            box.addView(hint("Общая настройка для GPS, точки доступа, Wi-Fi, Bluetooth и мобильной сети. Подложка объединяет соседние значки."));
        }
    }

    private void addMediaOptions(LinearLayout media, Runnable notify) {
        addBarSlider(media, "Размер текста", SystemUiBarsConfig.MEDIA_TEXT_PCT,
                SystemUiBarsConfig.MIN_SCALE_PCT, SystemUiBarsConfig.MAX_SCALE_PCT, notify);
        LinearLayout source = column();
        Runnable showSource = () -> source.setVisibility(SystemUiBarsConfig.getInt(prefs, BarOptions.MEDIA_ICON) == 2
                ? View.VISIBLE : View.GONE);
        barChoice(media, "Значок", BarOptions.MEDIA_ICON,
                new String[]{"Нота", "Обложка", "Источник", "Без значка"}, () -> {
                    showSource.run();
                    notify.run();
                });
        toggle(source, "Иконка приложения для онлайна", BarOptions.ONLINE_APP_ICON, false, notify);
        barChoice(source, "Цвет иконки", BarOptions.MEDIA_COLOR,
                new String[]{"Как в верхнем баре", "Монохромная", "Оригинальная цветная"}, notify);
        source.addView(hint("В цветном режиме используется иконка приложения, в остальных — логотип из AtlasMediaWidget. Если значок недоступен, останется глобус."));
        showSource.run();
        media.addView(source);
        addBarSlider(media, "Прозрачность подложки", BarOptions.MEDIA_TRANSPARENCY, 0, 100, notify);
        media.addView(hint("100% — без подложки."));
        toggle(media, "Бегущая строка", SystemUiBarsConfig.MEDIA_MARQUEE, false, notify);
        LinearLayout alignment = column();
        Switch twoLines = toggle(media, "Две строки — трек и исполнитель",
                SystemUiBarsConfig.MEDIA_TWO_LINES, false, () -> {
                    alignment.setVisibility(SystemUiBarsConfig.isEnabled(prefs, SystemUiBarsConfig.MEDIA_TWO_LINES)
                            ? View.VISIBLE : View.GONE);
                    notify.run();
                });
        toggle(alignment, "По центру", SystemUiBarsConfig.MEDIA_CENTER, false, notify);
        alignment.setVisibility(twoLines.isChecked() ? View.VISIBLE : View.GONE);
        media.addView(alignment);
        media.addView(hint("Если текст не помещается по высоте, размер уменьшится автоматически."));
    }

    private void attachBarDrag(View row, String label, String id) {
        int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        row.setOnTouchListener(new View.OnTouchListener() {
            float x, y;
            boolean dragging;

            @Override public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        x = event.getX();
                        y = event.getY();
                        dragging = false;
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (!dragging && Math.hypot(event.getX() - x, event.getY() - y) > slop) {
                            dragging = v.startDragAndDrop(ClipData.newPlainText(label, id),
                                    new View.DragShadowBuilder(row) {
                                        @Override public void onProvideShadowMetrics(Point size, Point touch) {
                                            size.set(row.getWidth(), row.getHeight());
                                            touch.set((int) x, (int) y);
                                        }
                                    }, row, View.DRAG_FLAG_OPAQUE);
                            if (dragging) row.setAlpha(0.25f);
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.getParent().requestDisallowInterceptTouchEvent(false);
                        if (!dragging && event.getActionMasked() == MotionEvent.ACTION_UP) v.performClick();
                        break;
                }
                return true;
            }
        });
    }

    private static void moveBarItem(List<String> order, String id, int target, Runnable save) {
        int from = order.indexOf(id);
        if (from < target) target--;
        if (from == target) return;
        order.remove(from);
        order.add(target, id);
        save.run();
    }

    private static String barElementPrefKey(String id, boolean isTop) {
        if (isTop) {
            switch (id) {
                case "clock": return SystemUiBarsConfig.TOP_CLOCK;
                case "date": return SystemUiBarsConfig.TOP_DATE;
                case "app_chip": return SystemUiBarsConfig.TOP_APP_CHIP;
                case "media": return SystemUiBarsConfig.TOP_MEDIA;
                case "carplay": return SystemUiBarsConfig.TOP_CARPLAY;
                case "android_auto": return SystemUiBarsConfig.TOP_ANDROID_AUTO;
                case "volume": return SystemUiBarsConfig.TOP_VOLUME;
                case "wpc": return SystemUiBarsConfig.TOP_WPC;
                case "usb": return SystemUiBarsConfig.TOP_USB;
                case "gps": return SystemUiBarsConfig.TOP_GPS;
                case "hotspot": return SystemUiBarsConfig.TOP_HOTSPOT;
                case "wifi": return SystemUiBarsConfig.TOP_WIFI;
                case "bluetooth": return SystemUiBarsConfig.TOP_BLUETOOTH;
                case "network": return SystemUiBarsConfig.TOP_NETWORK;
                case "settings": return SystemUiBarsConfig.TOP_SETTINGS;
                default: return BarOptions.vehicle(id);
            }
        }
        switch (id) {
            case "back": return SystemUiBarsConfig.BOTTOM_BACK;
            case "home": return SystemUiBarsConfig.BOTTOM_HOME;
            case "recents": return SystemUiBarsConfig.BOTTOM_RECENTS;
            case "all_apps": return SystemUiBarsConfig.BOTTOM_ALL_APPS;
            case "car_settings": return SystemUiBarsConfig.BOTTOM_CAR_SETTINGS;
            case "shortcut_nav": return SystemUiBarsConfig.BOTTOM_SHORTCUT_NAV;
            case "shortcut_music": return SystemUiBarsConfig.BOTTOM_SHORTCUT_MUSIC;
            case "shortcut_custom": return SystemUiBarsConfig.BOTTOM_SHORTCUT_CUSTOM;
            case "shortcut_custom2": return SystemUiBarsConfig.BOTTOM_SHORTCUT_CUSTOM2;
            case "shortcut_custom3": return SystemUiBarsConfig.BOTTOM_SHORTCUT_CUSTOM3;
            case "temp_left": return SystemUiBarsConfig.BOTTOM_TEMP_LEFT;
            case "climate": return SystemUiBarsConfig.BOTTOM_CLIMATE;
            case "temp_right": return SystemUiBarsConfig.BOTTOM_TEMP_RIGHT;
            case "volume": return SystemUiBarsConfig.BOTTOM_VOLUME;
            default: return null;
        }
    }

    private static String barElementLabel(String id, boolean isTop) {
        if (isTop) {
            switch (id) {
                case "clock": return "Часы";
                case "date": return "Дата";
                case "app_chip": return "Текущее приложение";
                case "media": return "Медиаплеер";
                case "carplay": return "CarPlay (при подключении)";
                case "android_auto": return "Android Auto / OpenHeadUnit";
                case "volume": return "Громкость";
                case "wpc": return "Беспроводная зарядка";
                case "usb": return "USB-флешка";
                case "gps": return "GPS";
                case "hotspot": return "Точка доступа";
                case "wifi": return "Wi-Fi";
                case "bluetooth": return "Bluetooth";
                case "network": return "Сеть (4G / LAN / Офлайн)";
                case "settings": return "Настройки";
                case BarOptions.FUEL: return "Топливо";
                case BarOptions.TEMPERATURE: return "Температура";
                case BarOptions.HEATING: return "Обогревы";
                default: return null;
            }
        }
        switch (id) {
            case "back": return "Назад";
            case "home": return "Домой";
            case "recents": return "Недавние";
            case "all_apps": return "Все приложения";
            case "car_settings": return "Настройки авто";
            case "shortcut_nav": return "Навигатор";
            case "shortcut_music": return "Музыка";
            case "shortcut_custom": return "Своё приложение 1";
            case "shortcut_custom2": return "Своё приложение 2";
            case "shortcut_custom3": return "Своё приложение 3";
            case "temp_left": return "Температура водителя";
            case "climate": return "Климат";
            case "temp_right": return "Температура пассажира";
            case "volume": return "Громкость";
            default: return null;
        }
    }

    private void addBarAppearance(LinearLayout parent, boolean top, Runnable notify) {
        String theme = top ? SystemUiBarsConfig.TOP_THEME : SystemUiBarsConfig.BOTTOM_THEME;
        toggle(parent, "Цвета темы Atlas",
                SystemUiBarsConfig.getInt(prefs, theme) == SystemUiBarsConfig.THEME_ATLAS,
                enabled -> {
                    prefs.edit().putInt(theme, enabled ? SystemUiBarsConfig.THEME_ATLAS : 0).apply();
                    notify.run();
                });
        addBarSlider(parent, "Прозрачность фона",
                top ? SystemUiBarsConfig.TOP_TRANSPARENCY : SystemUiBarsConfig.BOTTOM_TRANSPARENCY,
                0, 100, notify);
        parent.addView(hint("При 0% или если приложение не заходит под панель, фон становится плотным по теме."));
        addBarSlider(parent, "Масштаб содержимого",
                top ? SystemUiBarsConfig.TOP_SCALE_PCT : SystemUiBarsConfig.BOTTOM_SCALE_PCT,
                SystemUiBarsConfig.MIN_SCALE_PCT, SystemUiBarsConfig.MAX_SCALE_PCT, notify);
        if (top) {
            addBarSlider(parent, "Размер текста", BarOptions.TEXT, 75, 150, notify);
            addBarSlider(parent, "Скругление подложек", BarOptions.ROUNDING, 0, 100, notify);
            parent.addView(hint("Для всех блоков верхнего бара. 0% — прямые углы, 100% — полукруглые края."));
            barChoice(parent, "Индикаторы", BarOptions.COLORS,
                    new String[]{"Монохромные", "Акцент темы", "Цветные"}, notify);
        } else {
            toggle(parent, "Монохромные иконки ярлыков", SystemUiBarsConfig.BOTTOM_SHORTCUTS_MONOCHROME, false, notify);
            toggle(parent, "Промежутки вместо линий", BarOptions.SPACES, false, notify);
            addBarSlider(parent, "Прозрачность подложек зон", BarOptions.ZONES, 0, 100, notify);
            parent.addView(hint("100% — без подложек. Каждая зона получает отдельный скруглённый фон."));
        }
    }

    private static String hideDelayLabel(int seconds) {
        if (seconds == BarOptions.HIDE_DELAY_NEVER) return "Никогда";
        return seconds == 0 ? "Сразу" : seconds + " с";
    }

    private String bottomCollapseSummary() {
        int mode = SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HIDE_MODE);
        Set<String> appsSet = SystemUiBarsConfig.parsePackageSet(
                SystemUiBarsConfig.getTarget(prefs, SystemUiBarsConfig.BOTTOM_HIDE_APPS));
        String base;
        if (mode == SystemUiBarsConfig.HIDE_ALL_APPS) {
            base = appsSet.isEmpty() ? "Все приложения" : "Все, кроме " + appsSet.size();
        } else {
            base = appsSet.isEmpty() ? "Выключено" : appsSet.size() + " прил.";
        }
        int delay = SystemUiBarsConfig.getInt(prefs, BarOptions.HIDE_DELAY);
        if (delay == BarOptions.HIDE_DELAY_NEVER) return base + " · вручную";
        return delay > 0 ? base + " · " + delay + " с" : base;
    }

    private void addBottomCollapse(LinearLayout parent, Runnable notify) {
        Button pickAppsBtn = Ui.button(this, "");
        Runnable refreshPickBtn = () -> {
            int mode = SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HIDE_MODE);
            Set<String> appsSet = SystemUiBarsConfig.parsePackageSet(
                    SystemUiBarsConfig.getTarget(prefs, SystemUiBarsConfig.BOTTOM_HIDE_APPS));
            String state;
            if (mode == SystemUiBarsConfig.HIDE_ALL_APPS) {
                state = appsSet.isEmpty() ? "все" : "все, кроме " + appsSet.size();
            } else {
                state = appsSet.isEmpty() ? "выключено" : String.valueOf(appsSet.size());
            }
            pickAppsBtn.setText(getString(R.string.bars_hide_apps_button, state));
        };
        parent.addView(pickAppsBtn, margin(10, -2));
        parent.addView(hint("Автоматически сворачивает нижний бар в выбранных приложениях. "
                + "Если выбрать «Все приложения», новые установленные приложения тоже будут учитываться. "
                + "На главном экране видимость задаётся в «Система → Панель климата»."));
        pickAppsBtn.setOnClickListener(v -> chooseBottomHideApps(() -> {
            refreshPickBtn.run();
            notify.run();
        }));
        refreshPickBtn.run();

        int currentDelay = SystemUiBarsConfig.getInt(prefs, BarOptions.HIDE_DELAY);
        LinearLayout delayHead = new LinearLayout(this);
        delayHead.setOrientation(LinearLayout.HORIZONTAL);
        delayHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView delayTitle = Ui.text(this, "Задержка сворачивания", 14, Ui.TEXT_SECONDARY);
        delayHead.addView(delayTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView delayValue = Ui.text(this, hideDelayLabel(currentDelay), 14, Ui.TEXT);
        delayValue.setTypeface(Typeface.DEFAULT_BOLD);
        delayHead.addView(delayValue);
        parent.addView(delayHead);
        Ui.topMargin(delayHead, 14);

        SeekBar delaySlider = new SeekBar(this);
        delaySlider.setContentDescription("Задержка сворачивания");
        delaySlider.setMax(BarOptions.HIDE_DELAY_VALUES.length - 1);
        delaySlider.setProgress(BarOptions.hideDelayIndex(currentDelay));
        delaySlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                int value = BarOptions.HIDE_DELAY_VALUES[progress];
                delayValue.setText(hideDelayLabel(value));
                if (!user) return;
                prefs.edit().putInt(BarOptions.HIDE_DELAY, value).apply();
                notify.run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) { }

            @Override
            public void onStopTrackingTouch(SeekBar bar) { }
        });
        parent.addView(delaySlider, margin(4, -2));
        parent.addView(hint("Таймаут перед повторным сворачиванием бара после свайпа вверх и нажатия кнопок. "
                + "При «Сразу» бар сворачивается сразу при смене окна или потере фокуса, "
                + "при «Никогда» — остаётся на экране, пока вы не свернёте его вручную свайпом вниз."));

        parent.addView(Ui.text(this, "Индикатор свёрнутой панели", 17, Ui.TEXT), margin(16, -2));
        choice(parent, new String[]{"Полоса", "Тонкая", "Точка", "Скрыт"},
                SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HANDLE_STYLE),
                index -> {
                    prefs.edit().putInt(SystemUiBarsConfig.BOTTOM_HANDLE_STYLE, index).apply();
                    notify.run();
                });
        parent.addView(hint("Метка у нижнего края, когда панель скрыта. Даже если индикатор скрыт, "
                + "панель возвращается свайпом вверх от центра нижнего края."));
    }

    private void chooseBottomHideApps(Runnable changed) {
        boolean[] allApps = {SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HIDE_MODE)
                == SystemUiBarsConfig.HIDE_ALL_APPS};
        Set<String> appsSet = new LinkedHashSet<>(SystemUiBarsConfig.parsePackageSet(
                SystemUiBarsConfig.getTarget(prefs, SystemUiBarsConfig.BOTTOM_HIDE_APPS)));
        LinkedHashMap<String, HomeActivity.AppEntry> entriesByPkg = new LinkedHashMap<>();
        LinkedHashMap<String, String> labelsByPkg = new LinkedHashMap<>();
        String selfPkg = getPackageName();
        for (HomeActivity.AppEntry entry : apps()) {
            String pkg = entry.component.getPackageName();
            if (selfPkg.equals(pkg)) continue;
            entriesByPkg.putIfAbsent(pkg, entry);
            labelsByPkg.putIfAbsent(pkg, entry.label);
        }
        for (String savedPkg : appsSet) {
            if (!selfPkg.equals(savedPkg)) {
                labelsByPkg.putIfAbsent(savedPkg, savedPkg);
            }
        }
        List<Map.Entry<String, String>> items = new ArrayList<>(labelsByPkg.entrySet());
        Collator collator = Collator.getInstance(Locale.getDefault());
        items.sort((a, b) -> collator.compare(a.getValue(), b.getValue()));

        LinearLayout root = column();
        root.setPadding(dp(14), dp(8), dp(14), dp(4));

        boolean[] syncing = {false};
        Switch allSwitch = new Switch(this);
        allSwitch.setText("Все приложения (включая новые)");
        allSwitch.setTextColor(Ui.TEXT);
        allSwitch.setTextSize(15);
        allSwitch.setChecked(allApps[0]);
        allSwitch.setPadding(dp(10), dp(8), dp(10), dp(4));
        root.addView(allSwitch, new LinearLayout.LayoutParams(-1, -2));

        TextView statusView = hint("");
        statusView.setPadding(dp(10), 0, dp(10), 0);
        root.addView(statusView);

        View divider = new View(this);
        divider.setBackgroundColor(0x22FFFFFF);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
        divLp.topMargin = dp(10);
        divLp.bottomMargin = dp(6);
        root.addView(divider, divLp);

        LinearLayout list = column();
        int maxListHeight = scroll != null && scroll.getHeight() > 0
                ? Math.min(dp(520), scroll.getHeight() * 3 / 5) : dp(520);
        ScrollView scroller = new ScrollView(this) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int height = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED ? maxListHeight
                        : Math.min(MeasureSpec.getSize(heightSpec), maxListHeight);
                super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST));
            }
        };
        scroller.addView(list);
        root.addView(scroller, new LinearLayout.LayoutParams(-1, -2));

        List<Switch> rowSwitches = new ArrayList<>(items.size());
        Runnable updateStatus = () -> {
            if (allApps[0]) {
                statusView.setText(appsSet.isEmpty()
                        ? getString(R.string.bars_hide_apps_status_all)
                        : getString(R.string.bars_hide_apps_status_all_except, appsSet.size()));
            } else {
                statusView.setText(appsSet.isEmpty()
                        ? getString(R.string.bars_hide_apps_status_off)
                        : getString(R.string.bars_hide_apps_status_selected, appsSet.size()));
            }
        };

        if (items.isEmpty()) {
            list.addView(hint("Приложения не найдены"));
        } else {
            int iconSize = dp(28);
            for (int i = 0; i < items.size(); i++) {
                Map.Entry<String, String> item = items.get(i);
                String pkg = item.getKey();
                HomeActivity.AppEntry entry = entriesByPkg.get(pkg);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(4), dp(10), dp(4));
                if (i % 2 == 0) {
                    row.setBackground(Ui.rounded(0x12FFFFFF, dp(8)));
                }

                if (entry != null && entry.icon != null) {
                    ImageView icon = new ImageView(this);
                    icon.setImageDrawable(entry.icon);
                    icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
                    iconLp.rightMargin = dp(12);
                    row.addView(icon, iconLp);
                }

                Switch sw = new Switch(this);
                sw.setText(item.getValue());
                sw.setTextColor(Ui.TEXT);
                sw.setTextSize(15);
                sw.setChecked(allApps[0] ? !appsSet.contains(pkg) : appsSet.contains(pkg));
                sw.setPadding(0, dp(6), 0, dp(6));
                row.addView(sw, new LinearLayout.LayoutParams(0, -2, 1f));

                row.setOnClickListener(v -> sw.toggle());
                sw.setOnCheckedChangeListener((v, isChecked) -> {
                    if (syncing[0]) return;
                    if (allApps[0]) {
                        if (isChecked) appsSet.remove(pkg);
                        else appsSet.add(pkg);
                        boolean anyChecked = false;
                        for (Switch s : rowSwitches) {
                            if (s.isChecked()) {
                                anyChecked = true;
                                break;
                            }
                        }
                        if (!anyChecked) {
                            allApps[0] = false;
                            appsSet.clear();
                            syncing[0] = true;
                            allSwitch.setChecked(false);
                            syncing[0] = false;
                        }
                    } else {
                        if (isChecked) appsSet.add(pkg);
                        else appsSet.remove(pkg);
                    }
                    updateStatus.run();
                });

                rowSwitches.add(sw);
                list.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
        }

        allSwitch.setOnCheckedChangeListener((v, isChecked) -> {
            if (syncing[0]) return;
            allApps[0] = isChecked;
            appsSet.clear();
            syncing[0] = true;
            for (Switch sw : rowSwitches) {
                sw.setChecked(isChecked);
            }
            syncing[0] = false;
            updateStatus.run();
        });
        updateStatus.run();

        show(new AlertDialog.Builder(this)
                .setTitle("Сворачивать док в приложениях")
                .setView(root)
                .setNeutralButton("Сбросить", (dialog, which) -> {
                    prefs.edit()
                            .putInt(SystemUiBarsConfig.BOTTOM_HIDE_MODE, SystemUiBarsConfig.HIDE_SELECTED)
                            .remove(SystemUiBarsConfig.BOTTOM_HIDE_APPS)
                            .apply();
                    changed.run();
                })
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Готово", (dialog, which) -> {
                    prefs.edit()
                            .putInt(SystemUiBarsConfig.BOTTOM_HIDE_MODE,
                                    allApps[0] ? SystemUiBarsConfig.HIDE_ALL_APPS : SystemUiBarsConfig.HIDE_SELECTED)
                            .putString(SystemUiBarsConfig.BOTTOM_HIDE_APPS,
                                    SystemUiBarsConfig.serializePackageSet(appsSet))
                            .apply();
                    changed.run();
                }));
    }

    private void addZoneWidths(LinearLayout parent, String key, Runnable notify) {
        int[] saved = BarOrder.widths(prefs.getString(key, ""));
        int[] widths = saved == null ? new int[]{33, 34, 33} : saved;
        LinearLayout controls = column();
        controls.setVisibility(saved == null ? View.GONE : View.VISIBLE);
        Runnable save = () -> {
            String value = widths[0] + "," + widths[1] + "," + widths[2];
            prefs.edit().putString(key, controls.getVisibility() == View.VISIBLE ? value : "").apply();
            notify.run();
        };
        toggle(parent, "Задать ширину зон вручную", saved != null, enabled -> {
            controls.setVisibility(enabled ? View.VISIBLE : View.GONE);
            save.run();
        });
        parent.addView(controls);
        controls.addView(hint("Тяните границу между зонами или нажмите на неё для точной настройки. "
                + "Третья зона не меняется."));
        LinearLayout track = new LinearLayout(this);
        controls.addView(track, margin(8, dp(52)));
        TextView[] labels = new TextView[3];
        Runnable update = () -> {
            for (int i = 0; i < 3; i++) {
                labels[i].setText(String.format(java.util.Locale.ROOT, "%d%%", widths[i]));
                ((LinearLayout.LayoutParams) labels[i].getLayoutParams()).weight = widths[i];
            }
            track.requestLayout();
        };
        for (int i = 0; i < 3; i++) {
            labels[i] = Ui.heading(this, "", 16);
            labels[i].setGravity(Gravity.CENTER);
            labels[i].setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(8)));
            track.addView(labels[i], new LinearLayout.LayoutParams(0, -1, widths[i]));
            if (i == 2) break;
            int boundary = i;
            Button grip = Ui.button(this, "↔");
            grip.setPadding(0, 0, 0, 0);
            grip.setTextSize(21);
            grip.setGravity(Gravity.CENTER);
            grip.setBackground(Ui.rounded(Ui.ACCENT, dp(8)));
            grip.setTextColor(Ui.ON_ACCENT);
            String title = i == 0 ? "Ширина левой зоны, %" : "Ширина правой зоны, %";
            grip.setContentDescription(title);
            track.addView(grip, new LinearLayout.LayoutParams(dp(54), -1));
            grip.setOnClickListener(v -> {
                NumberPicker picker = new NumberPicker(this);
                picker.setMinValue(10);
                picker.setMaxValue(widths[boundary] + widths[boundary + 1] - 10);
                picker.setWrapSelectorWheel(false);
                picker.setValue(widths[boundary * 2]);
                show(new AlertDialog.Builder(this).setTitle(title).setView(picker)
                        .setNegativeButton("Отмена", null).setPositiveButton("Применить", (dialog, which) -> {
                            picker.clearFocus();
                            int value = picker.getValue();
                            BarOrder.moveBoundary(widths, boundary, boundary == 0 ? value
                                    : widths[1] + widths[2] - value);
                            update.run();
                            save.run();
                        }));
            });
            attachBoundaryDrag(grip, track, widths, boundary, update, save);
        }
        update.run();
    }

    private void attachBoundaryDrag(View grip, LinearLayout track, int[] widths, int boundary,
                                    Runnable update, Runnable save) {
        int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        grip.setOnTouchListener(new View.OnTouchListener() {
            float startX;
            int startWidth;
            boolean moved;

            @Override public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = event.getRawX();
                        startWidth = widths[boundary];
                        moved = false;
                        track.requestDisallowInterceptTouchEvent(true);
                        break;
                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - startX;
                        if (!moved && Math.abs(dx) < slop) break;
                        moved = true;
                        int span = track.getWidth() - 2 * v.getWidth();
                        int before = widths[boundary];
                        BarOrder.moveBoundary(widths, boundary, startWidth + Math.round(100f * dx / span));
                        if (before != widths[boundary]) {
                            update.run();
                            save.run();
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        track.requestDisallowInterceptTouchEvent(false);
                        if (!moved && event.getActionMasked() == MotionEvent.ACTION_UP) v.performClick();
                        break;
                }
                return true;
            }
        });
    }

    private void addBarSlider(LinearLayout parent, String label, String key, int min, int max, Runnable notify) {
        int current = SystemUiBarsConfig.getInt(prefs, key);
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = Ui.text(this, label, 14, Ui.TEXT_SECONDARY);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView valueView = Ui.text(this, current + "%", 14, Ui.TEXT);
        valueView.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(valueView);
        parent.addView(header);
        Ui.topMargin(header, 8);

        SeekBar slider = new SeekBar(this);
        slider.setContentDescription(label);
        int steps = (max - min)
                / SystemUiBarsConfig.SCALE_STEP_PCT;
        slider.setMax(steps);
        slider.setProgress(Math.max(0, Math.min(steps,
                (current - min) / SystemUiBarsConfig.SCALE_STEP_PCT)));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                int pct = min + progress * SystemUiBarsConfig.SCALE_STEP_PCT;
                valueView.setText(pct + "%");
                if (!user) return;
                prefs.edit().putInt(key, pct).apply();
                notify.run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
            }
        });
        parent.addView(slider);
        Ui.topMargin(slider, 4);
    }

    private static String[] heightPresetLabels(int[] presets) {
        String[] labels = new String[presets.length];
        for (int i = 0; i < presets.length; i++) {
            labels[i] = presets[i] + " px";
        }
        return labels;
    }

    private static int nearestPresetIndex(int[] presets, int value) {
        int best = 0;
        int bestDiff = Integer.MAX_VALUE;
        for (int i = 0; i < presets.length; i++) {
            int diff = Math.abs(presets[i] - value);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = i;
            }
        }
        return best;
    }

    private void confirmPinBars(SystemUiBarsController controller, Button pinBtn, Button unpinBtn,
                                Runnable onCompleteUi) {
        boolean alreadyPinned = controller.snapshot().pinned;
        String title = alreadyPinned ? "Пересобрать прибитые бары?" : "Прибить бары со старта?";
        String message = "Экспериментальный режим. Скомпилирует плагин баров в /data/dalvik-cache/arm64/ "
                + "(RO-разделы не затрагиваются), отключит обычный автозапуск и перезапустит SystemUI для проверки.\n\n"
                + "Если SystemUI не запустится стабильно, выполнится автоматический откат на штатные бары. "
                + "Выполняйте это на стоянке.";
        show(new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("Отмена", null)
                .setPositiveButton(alreadyPinned ? "Пересобрать" : "Прибить", (dialog, which) -> {
                    pinBtn.setEnabled(false);
                    unpinBtn.setEnabled(false);
                    controller.pinBars(onCompleteUi, () -> {
                        pinBtn.setEnabled(true);
                        unpinBtn.setEnabled(true);
                    });
                }));
    }

    private void confirmBarInsetsEnable(SystemUiBarsController controller, int topHeightDp, int bottomHeightDp,
                                        Button applyBtn, Button rollbackBtn) {
        String title = "Зафиксировать нижний бар на " + bottomHeightDp + " px?";
        String message = "Android перезапустится примерно на 15–20 секунд. Сохраните работу и выполняйте это на стоянке.\n\n"
                + "Системный отступ останется и при выключенных барах Atlas. Для отмены выберите «Вернуть штатные отступы OneOS».";
        if (topHeightDp > 0) message += "\n\nВерхний отступ также изменится на " + topHeightDp + " px.";
        show(new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Применить и перезапустить", (dialog, which) -> {
                    applyBtn.setEnabled(false);
                    rollbackBtn.setEnabled(false);
                    controller.enableBarInsets(bottomHeightDp, topHeightDp, () -> {
                        applyBtn.setEnabled(true);
                        rollbackBtn.setEnabled(true);
                    });
                }));
    }

    private void confirmBarInsetsDisable(SystemUiBarsController controller, Button applyBtn, Button rollbackBtn, int checkedDp) {
        show(new AlertDialog.Builder(this)
                .setTitle(checkedDp > 0 ? "В idmap найден отступ " + checkedDp + " dp. Очистить отступы?"
                        : "Вернуть штатные отступы OneOS?")
                .setMessage("Будут восстановлены оба системных отступа и прежняя настройка автоматического отступа. "
                        + "Android перезапустится примерно на 15–20 секунд. Выполняйте это на стоянке.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Откатить и перезапустить", (dialog, which) -> {
                    applyBtn.setEnabled(false);
                    rollbackBtn.setEnabled(false);
                    Runnable onError = () -> {
                        applyBtn.setEnabled(true);
                        rollbackBtn.setEnabled(true);
                    };
                    controller.disableNavBarInset(checkedDp, onError);
                }));
    }

    private void chooseBarShortcutIcon(String title, String iconKey, Runnable notify) {
        String current = iconKey.contains("_shortcut_") ? SystemUiBarsConfig.getShortcutIcon(prefs, iconKey)
                : prefs.getString(iconKey, "");
        ScrollView scroller = new ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(16), dp(12), dp(16), dp(12));
        scroller.addView(container);

        AlertDialog[] dialogRef = new AlertDialog[1];
        int cols = 4;
        List<BarCustomIcons.Entry> custom = BarCustomIcons.list(this);
        if (!custom.isEmpty()) {
            TextView ownTitle = Ui.text(this, "Свои иконки · удерживайте для удаления", 14, Ui.TEXT_SECONDARY);
            ownTitle.setPadding(dp(4), dp(2), dp(4), dp(6));
            container.addView(ownTitle);
            for (int rowStart = 0; rowStart < custom.size(); rowStart += cols) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                for (int c = 0; c < cols; c++) {
                    int idx = rowStart + c;
                    if (idx >= custom.size()) {
                        row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1f));
                        continue;
                    }
                    BarCustomIcons.Entry entry = custom.get(idx);
                    boolean selected = entry.id.equals(current);
                    FrameLayout cell = barIconCell(entry.name, selected,
                            BarShortcutIcons.preview(this, entry.id, selected ? Ui.ACCENT : Ui.TEXT));
                    cell.setOnClickListener(v -> {
                        prefs.edit().putString(iconKey, entry.id).apply();
                        notify.run();
                        if (refreshBarTargets != null) refreshBarTargets.run();
                        if (dialogRef[0] != null) dialogRef[0].dismiss();
                    });
                    cell.setOnLongClickListener(v -> {
                        show(new AlertDialog.Builder(this).setTitle("Удалить иконку?")
                                .setMessage(entry.name)
                                .setPositiveButton("Удалить", (d, w) -> {
                                    BarCustomIcons.delete(this, prefs, entry.token);
                                    notify.run();
                                    if (refreshBarTargets != null) refreshBarTargets.run();
                                    if (dialogRef[0] != null) dialogRef[0].dismiss();
                                    chooseBarShortcutIcon(title, iconKey, notify);
                                })
                                .setNegativeButton("Отмена", null));
                        return true;
                    });
                    row.addView(cell, barIconCellParams());
                }
                container.addView(row, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            TextView builtInTitle = Ui.text(this, "Встроенные", 14, Ui.TEXT_SECONDARY);
            builtInTitle.setPadding(dp(4), dp(10), dp(4), dp(6));
            container.addView(builtInTitle);
        }

        BarShortcutIcons.Option[] options = BarShortcutIcons.OPTIONS;
        for (int rowStart = 0; rowStart < options.length; rowStart += cols) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < cols; c++) {
                int idx = rowStart + c;
                if (idx >= options.length) {
                    row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1f));
                    continue;
                }
                BarShortcutIcons.Option opt = options[idx];
                boolean selected = opt.id.equals(current);
                FrameLayout cell = barIconCell(opt.label, selected,
                        BarShortcutIcons.preview(opt.id, selected ? Ui.ACCENT : Ui.TEXT));
                cell.setOnClickListener(v -> {
                    prefs.edit().putString(iconKey, opt.id).apply();
                    notify.run();
                    if (refreshBarTargets != null) refreshBarTargets.run();
                    if (dialogRef[0] != null) dialogRef[0].dismiss();
                });
                row.addView(cell, barIconCellParams());
            }
            container.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(scroller)
                .setNeutralButton("Импорт PNG / WebP", (d, w) -> pickBarIcon(iconKey))
                .setNegativeButton("Отмена", null)
                .create();
        dialogRef[0] = dialog;
        dialog.show();
        sized(dialog);
    }

    private FrameLayout barIconCell(String description, boolean selected, Drawable drawable) {
        FrameLayout cell = new FrameLayout(this);
        cell.setContentDescription(description);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(selected ? Ui.SURFACE_RAISED : Ui.SURFACE);
        bg.setCornerRadius(dp(12));
        bg.setStroke(selected ? dp(2) : Math.max(1, dp(1)), selected ? Ui.ACCENT : 0x26FFFFFF);
        cell.setBackground(bg);

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(drawable);
        cell.addView(icon, new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER));
        return cell;
    }

    private LinearLayout.LayoutParams barIconCellParams() {
        LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0, dp(64), 1f);
        int m = dp(4);
        cellLp.setMargins(m, m, m, m);
        return cellLp;
    }

    private void pickBarIcon(String iconKey) {
        Intent manager = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*");
        Intent system = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/png", "image/webp"});
        List<Intent> available = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        if (manager.resolveActivity(getPackageManager()) != null) {
            available.add(Intent.createChooser(manager, "Выбрать иконку"));
            labels.add("Файловый менеджер");
        }
        if (system.resolveActivity(getPackageManager()) != null) {
            available.add(system);
            labels.add("Системный выбор");
        }
        if (available.isEmpty()) {
            Toast.makeText(this, "Установите файловый менеджер с поддержкой выбора файлов", Toast.LENGTH_LONG).show();
        } else if (available.size() == 1) {
            openBarIconPicker(iconKey, available.get(0));
        } else {
            show(new AlertDialog.Builder(this).setTitle("Импорт иконки • PNG или WebP")
                    .setItems(labels.toArray(new String[0]), (dialog, index) -> openBarIconPicker(iconKey, available.get(index)))
                    .setNegativeButton("Отмена", null));
        }
    }

    private void openBarIconPicker(String iconKey, Intent picker) {
        pendingBarIconKey = iconKey;
        try {
            startActivityForResult(picker, PICK_BAR_ICON);
        } catch (ActivityNotFoundException | SecurityException error) {
            pendingBarIconKey = null;
            Toast.makeText(this, "Выбор файла недоступен", Toast.LENGTH_LONG).show();
        }
    }

    private void readBarIcon(String iconKey, Uri uri) {
        imageLoader.execute(() -> {
            try {
                BarCustomIcons.Imported imported = BarCustomIcons.read(this, uri);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        imported.discard();
                        return;
                    }
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER);
                    row.setPadding(dp(20), dp(12), dp(20), dp(8));
                    row.addView(barIconPreviewSwatch(imported.bitmap, 0xFF171A21, 0xFFFFFFFF),
                            new LinearLayout.LayoutParams(dp(96), dp(96)));
                    View gap = new View(this);
                    row.addView(gap, new LinearLayout.LayoutParams(dp(16), dp(1)));
                    row.addView(barIconPreviewSwatch(imported.bitmap, 0xFFF2F4F8, 0xFF1A1D24),
                            new LinearLayout.LayoutParams(dp(96), dp(96)));

                    AlertDialog dialog = new AlertDialog.Builder(this)
                            .setTitle("Добавить иконку?")
                            .setMessage(imported.name)
                            .setView(row)
                            .setPositiveButton("Применить", (d, which) -> {
                                BarCustomIcons.Entry saved = BarCustomIcons.save(this, imported);
                                if (saved != null) {
                                    prefs.edit().putString(iconKey, saved.id).apply();
                                    SystemUiBarsConfig.notifyChanged(this);
                                    if (refreshBarTargets != null) refreshBarTargets.run();
                                } else {
                                    Toast.makeText(this, "Не удалось сохранить иконку", Toast.LENGTH_LONG).show();
                                }
                            })
                            .setNegativeButton("Отмена", null)
                            .create();
                    dialog.setOnDismissListener(d -> imported.discard());
                    dialog.show();
                    sized(dialog);
                });
            } catch (BarCustomIcons.ImportException error) {
                runOnUiThread(() -> Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show());
            } catch (IOException | RuntimeException error) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Не удалось прочитать иконку. Выберите PNG или WebP с прозрачным фоном.", Toast.LENGTH_LONG).show());
            }
        });
    }

    private FrameLayout barIconPreviewSwatch(Bitmap bitmap, int bgColor, int fgColor) {
        FrameLayout tile = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(18));
        bg.setStroke(Math.max(1, dp(1)), 0x26888888);
        tile.setBackground(bg);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(BarCustomIcons.previewBitmap(bitmap, fgColor));
        tile.addView(icon, new FrameLayout.LayoutParams(dp(52), dp(52), Gravity.CENTER));
        return tile;
    }

    private void chooseBarTarget(String title, String targetKey, String toggleKey, String resetLabel) {
        String[] options = {resetLabel, "Выбрать приложение…", "Выбрать ярлык…"};
        show(new AlertDialog.Builder(this).setTitle(title).setItems(options, (dialog, which) -> {
            if (which == 0) {
                prefs.edit().remove(targetKey).apply();
                SystemUiBarsConfig.notifyChanged(this);
                if (refreshBarTargets != null) refreshBarTargets.run();
            } else if (which == 1) {
                chooseBarApp(title, targetKey, toggleKey);
            } else {
                chooseBarShortcut(targetKey, toggleKey);
            }
        }));
    }

    private void chooseBarApp(String title, String targetKey, String toggleKey) {
        List<HomeActivity.AppEntry> entries = apps();
        if (entries.isEmpty()) {
            Toast.makeText(this, "Приложения не найдены", Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence[] titles = new CharSequence[entries.size()];
        for (int i = 0; i < entries.size(); i++) titles[i] = entries.get(i).label;
        show(new AlertDialog.Builder(this).setTitle(title).setItems(titles, (dialog, which) -> {
            SharedPreferences.Editor editor = prefs.edit()
                    .putString(targetKey, GestureMap.APP_PREFIX + entries.get(which).component.flattenToString());
            if (toggleKey != null) editor.putBoolean(toggleKey, true);
            editor.apply();
            SystemUiBarsConfig.notifyChanged(this);
            if (refreshBarTargets != null) refreshBarTargets.run();
        }));
    }

    private void chooseBarShortcut(String targetKey, String toggleKey) {
        PackageManager pm = getPackageManager();
        Intent pick = new Intent(Intent.ACTION_CREATE_SHORTCUT);
        List<ResolveInfo> shortcuts = GestureShortcut.providers(this);
        if (shortcuts.isEmpty()) {
            Toast.makeText(this, "Нет доступных ярлыков", Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout list = column();
        list.setPadding(dp(24), dp(8), dp(24), dp(16));
        int maxListHeight = Math.min(dp(560), scroll.getHeight() * 2 / 3);
        ScrollView scroller = new ScrollView(this) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int height = MeasureSpec.getMode(heightSpec) == MeasureSpec.UNSPECIFIED ? maxListHeight
                        : Math.min(MeasureSpec.getSize(heightSpec), maxListHeight);
                super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST));
            }
        };
        scroller.addView(list);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Выберите ярлык").setView(scroller)
                .setNegativeButton("Отмена", null).create();
        int iconSize = dp(36);
        for (ResolveInfo shortcut : shortcuts) {
            ActivityInfo activity = shortcut.activityInfo;
            String label = shortcut.loadLabel(pm).toString();
            String app = activity.applicationInfo.loadLabel(pm).toString();
            Button row = actionOption(label, false, v -> {
                dialog.dismiss();
                try {
                    pendingBarTargetKey = targetKey;
                    pendingBarToggleKey = toggleKey;
                    startActivityForResult(new Intent(pick).setClassName(activity.packageName, activity.name),
                            PICK_BAR_SHORTCUT);
                } catch (ActivityNotFoundException | SecurityException error) {
                    pendingBarTargetKey = null;
                    pendingBarToggleKey = null;
                    Toast.makeText(this, "Ярлык недоступен", Toast.LENGTH_SHORT).show();
                }
            });
            if (!app.equals(label)) {
                SpannableString text = new SpannableString(label + "\n" + app);
                int subtitle = label.length() + 1;
                text.setSpan(new ForegroundColorSpan(Ui.TEXT_SECONDARY), subtitle, text.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                text.setSpan(new RelativeSizeSpan(0.85f), subtitle, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                row.setText(text);
            }
            Drawable icon = shortcut.loadIcon(pm);
            icon.setBounds(0, 0, iconSize, iconSize);
            row.setCompoundDrawablesRelative(icon, null, null, null);
            row.setCompoundDrawablePadding(dp(12));
            list.addView(row, margin(6, -2));
        }
        dialog.show();
        sized(dialog);
    }

    @SuppressWarnings("deprecation")
    private void saveBarShortcut(String targetKey, String toggleKey, Intent result) {
        Intent intent = result.getParcelableExtra(Intent.EXTRA_SHORTCUT_INTENT);
        if (intent == null) {
            Toast.makeText(this, "Приложение не вернуло ярлык для запуска", Toast.LENGTH_SHORT).show();
            return;
        }
        String label = result.getStringExtra(Intent.EXTRA_SHORTCUT_NAME);
        String actionValue = new GestureShortcut(TextUtils.isEmpty(label) ? "Ярлык" : label, intent).toAction();
        SharedPreferences.Editor editor = prefs.edit().putString(targetKey, actionValue);
        if (toggleKey != null) editor.putBoolean(toggleKey, true);
        editor.apply();
        SystemUiBarsConfig.notifyChanged(this);
        if (refreshBarTargets != null) refreshBarTargets.run();
    }

    private String describeBarTarget(String target, String emptyLabel) {
        if (target == null || target.isEmpty()) return emptyLabel;
        if (GestureShortcut.isShortcut(target)) {
            GestureShortcut shortcut = GestureShortcut.fromAction(target);
            return shortcut != null && !TextUtils.isEmpty(shortcut.label) ? shortcut.label : "Ярлык";
        }
        if (target.startsWith(GestureMap.APP_PREFIX)) {
            ComponentName cn = ComponentName.unflattenFromString(target.substring(GestureMap.APP_PREFIX.length()));
            if (cn != null) {
                try {
                    PackageManager pm = getPackageManager();
                    ActivityInfo info = pm.getActivityInfo(cn, 0);
                    CharSequence label = info.loadLabel(pm);
                    if (!TextUtils.isEmpty(label)) return label.toString();
                } catch (PackageManager.NameNotFoundException ignored) {
                }
                return cn.getPackageName();
            }
        }
        return emptyLabel;
    }

    private void editFuelFormula(Runnable onSaved) {
        LinearLayout box = column();
        box.setPadding(dp(24), dp(12), dp(24), dp(8));
        box.addView(Ui.text(this, "литры = значение_датчика × множитель + смещение", 13, Ui.TEXT_SECONDARY));
        EditText multInput = new EditText(this);
        multInput.setSingleLine(true);
        multInput.setHint("Множитель (по умолчанию 0.5)");
        multInput.setText(FuelCalculator.formatCoefficient(TelemetryHub.fuelMultiplier(prefs)));
        box.addView(multInput, margin(10, -2));
        EditText offsetInput = new EditText(this);
        offsetInput.setSingleLine(true);
        offsetInput.setHint("Смещение (по умолчанию 4)");
        offsetInput.setText(FuelCalculator.formatCoefficient(TelemetryHub.fuelOffset(prefs)));
        box.addView(offsetInput, margin(8, -2));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Формула топлива")
                .setView(box)
                .setNeutralButton("Сбросить", (d, w) -> {
                    prefs.edit().remove(TelemetryHub.KEY_FUEL_MULTIPLIER)
                            .remove(TelemetryHub.KEY_FUEL_OFFSET).apply();
                    SystemUiBarsConfig.notifyChanged(this);
                    onSaved.run();
                })
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Сохранить", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                float m = Float.parseFloat(multInput.getText().toString().trim().replace(',', '.'));
                float o = Float.parseFloat(offsetInput.getText().toString().trim().replace(',', '.'));
                if (!FuelCalculator.isValid(m, o)) throw new NumberFormatException();
                prefs.edit().putFloat(TelemetryHub.KEY_FUEL_MULTIPLIER, m)
                        .putFloat(TelemetryHub.KEY_FUEL_OFFSET, o).apply();
                SystemUiBarsConfig.notifyChanged(this);
                onSaved.run();
                dialog.dismiss();
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Некорректные числа", Toast.LENGTH_SHORT).show();
            }
        }));
        dialog.show();
        sized(dialog);
    }

    private void showConnectionModes(LinearLayout modes, TextView result) {
        modes.removeAllViews();
        int mode = VhalConnection.mode(prefs);
        choice(modes, new String[]{"Авто", "Atlas", "Preface", "Telnet", "Свой…"}, mode, selected -> {
            result.setVisibility(View.GONE);
            result.setTag(null);
            if (selected == VhalConnection.CUSTOM) {
                editAdbEndpoint(() -> showConnectionModes(modes, result));
            } else {
                prefs.edit().putInt(VhalConnection.KEY_MODE, selected).apply();
                showConnectionModes(modes, result);
            }
        });
        String description;
        switch (mode) {
            case VhalConnection.ATLAS: description = "ADB · 127.0.0.1:5555"; break;
            case VhalConnection.PREFACE: description = "ADB · 127.0.0.1:7777"; break;
            case VhalConnection.TELNET: description = "Автопоиск локального Telnet"; break;
            case VhalConnection.CUSTOM:
                description = "ADB · " + prefs.getString(TelemetryHub.KEY_ADB_HOST, LocalAdbClient.DEFAULT_HOST)
                        + ":" + prefs.getInt(TelemetryHub.KEY_ADB_PORT, LocalAdbClient.DEFAULT_PORT);
                break;
            default: description = "Последнее подключение, затем ADB (5555, 7777) и локальный Telnet";
        }
        modes.addView(hint(description));
    }

    private void editAdbEndpoint(Runnable onDismiss) {
        LinearLayout box = column();
        box.setPadding(dp(24), dp(12), dp(24), dp(8));
        EditText hostInput = new EditText(this);
        hostInput.setSingleLine(true);
        hostInput.setHint("Хост (127.0.0.1)");
        hostInput.setText(prefs.getString(TelemetryHub.KEY_ADB_HOST, LocalAdbClient.DEFAULT_HOST));
        box.addView(hostInput, margin(4, -2));
        EditText portInput = new EditText(this);
        portInput.setSingleLine(true);
        portInput.setHint("Порт (5555)");
        portInput.setText(String.valueOf(prefs.getInt(TelemetryHub.KEY_ADB_PORT, LocalAdbClient.DEFAULT_PORT)));
        box.addView(portInput, margin(8, -2));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Адрес локального ADB")
                .setView(box)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Сохранить", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String host = hostInput.getText().toString().trim();
            int port;
            try {
                port = Integer.parseInt(portInput.getText().toString().trim());
            } catch (NumberFormatException e) {
                port = -1;
            }
            if (!LocalAdbClient.isValidHost(host) || !LocalAdbClient.isValidPort(port)) {
                Toast.makeText(this, "Некорректный адрес или порт", Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.edit().putString(TelemetryHub.KEY_ADB_HOST, host)
                    .putInt(TelemetryHub.KEY_ADB_PORT, port)
                    .putInt(VhalConnection.KEY_MODE, VhalConnection.CUSTOM).apply();
            dialog.dismiss();
        }));
        dialog.setOnDismissListener(d -> onDismiss.run());
        dialog.show();
        sized(dialog);
    }

    private void promptEngineHours(String title, double currentHours, Consumer<Double> onValue) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("Например: 120.5");
        input.setText(String.format(Locale.US, "%.1f", currentHours));
        input.setPadding(dp(24), dp(16), dp(24), dp(16));
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage("Введите значение в часах:")
                .setView(input)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Сохранить", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                double val = Double.parseDouble(input.getText().toString().trim().replace(',', '.'));
                if (!Double.isFinite(val) || val < 0 || val > 100_000) throw new NumberFormatException();
                onValue.accept(val);
                dialog.dismiss();
            } catch (NumberFormatException e) {
                input.setError("Введите неотрицательное число");
            }
        }));
        dialog.show();
        sized(dialog);
    }

    /** Opacity of the widget cards in steps of 5%. */
    private void opacitySlider(LinearLayout parent, String key, Runnable changed) {
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(this, "Непрозрачность фона", 14, Ui.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = Ui.text(this, "", 14, Ui.TEXT_SECONDARY);
        head.addView(value);
        Button reset = Ui.button(this, "По теме");
        reset.setTextSize(12);
        reset.setPadding(dp(10), dp(4), dp(10), dp(4));
        LinearLayout.LayoutParams resetParams = new LinearLayout.LayoutParams(-2, -2);
        resetParams.leftMargin = dp(8);
        head.addView(reset, resetParams);
        parent.addView(head, margin(14, -2));

        SeekBar slider = new SeekBar(this);
        slider.setMax(20);
        slider.setContentDescription("Непрозрачность фона");
        Runnable syncUi = () -> {
            boolean custom = prefs.contains(key);
            int effective = custom
                    ? Math.max(0, Math.min(100, prefs.getInt(key, 100)))
                    : AtlasTheme.effectiveOpacity(this, ThemeMode.isNight(this));
            slider.setProgress(effective / 5);
            value.setText(custom ? effective + "%" : "По теме (" + effective + "%)");
            reset.setVisibility(custom ? View.VISIBLE : View.GONE);
        };
        syncUi.run();
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                int percent = progress * 5;
                value.setText(percent + "%");
                if (!user) return;
                prefs.edit().putInt(key, percent).apply();
                reset.setVisibility(View.VISIBLE);
                changed.run();
            }

            @Override public void onStartTrackingTouch(SeekBar bar) { }

            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        reset.setOnClickListener(v -> {
            prefs.edit().remove(key).apply();
            syncUi.run();
            changed.run();
        });
        parent.addView(slider, margin(4, -2));
    }

    /** Settings key of the widget whose page is open. */
    private String key(String base) {
        return BuiltInWidgets.key(base, widgetId);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request != LOCATION_PERMISSION) return;
        if (connectivityChanged != null) connectivityChanged.run();
        if (refreshPermissions == null) return;
        refreshPermissions.run();
        if (results.length > 0 && results[0] != PackageManager.PERMISSION_GRANTED
                && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION))
            show(new AlertDialog.Builder(this).setTitle("Геолокация недоступна")
                    .setMessage("В настройках AtlasLauncher откройте «Разрешения» и разрешите доступ к местоположению.")
                    .setNegativeButton("Отмена", null)
                    .setPositiveButton("Открыть настройки", (dialog, which) ->
                            openPermissionSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)));
    }

    // ---- Фон ----

    private String editKey(String key) {
        return HomeActivity.modeKey(key, editNight);
    }

    /** Shows the wallpaper settings of the mode being edited. */
    private void showEditedMode() {
        boolean byMode = prefs.getBoolean(HomeActivity.WALLPAPER_BY_MODE, false);
        modeChoice.removeAllViews();
        if (byMode) {
            modeChoice.addView(label("Какой режим настроить"));
            choice(modeChoice, new String[]{"День", "Ночь"}, editNight ? 1 : 0, index -> {
                editNight = index == 1;
                showEditedMode();
            });
        }
        boolean slideshow = prefs.getBoolean(editKey(HomeActivity.SLIDESHOW), false);
        choice(modeChoice, new String[]{"Один фон", "Слайд-шоу"}, slideshow ? 1 : 0, index -> {
            boolean on = index == 1;
            if (on == slideshow) return;
            SharedPreferences.Editor edit = prefs.edit().putBoolean(editKey(HomeActivity.SLIDESHOW), on);
            if (on) edit.remove(editKey(HomeActivity.VIDEO_WALLPAPER));
            edit.apply();
            if (on) releaseUnusedFiles();
            showEditedMode();
        });
        wallpaperSection.setVisibility(slideshow ? View.GONE : View.VISIBLE);
        slideshowSection.setVisibility(slideshow ? View.VISIBLE : View.GONE);
        List<String> slides = HomeActivity.slideshowImages(this, editNight);
        for (int i = 0; i < slidePresets.getChildCount(); i++) {
            View thumbnail = slidePresets.getChildAt(i);
            mark(thumbnail, slides.contains(thumbnail.getTag()));
        }
        showOwnSlides();
        showWallpaperPreview();
    }

    private void chooseWallpaper(String uri) {
        SharedPreferences.Editor edit = prefs.edit().putBoolean(editKey(HomeActivity.SLIDESHOW), false)
                .remove(editKey(HomeActivity.VIDEO_WALLPAPER));
        (uri == null ? edit.remove(editKey(HomeActivity.WALLPAPER)) : edit.putString(editKey(HomeActivity.WALLPAPER), uri)).apply();
        releaseUnusedFiles();
        showEditedMode();
    }

    /** Gives up access to picked files no background uses any more; Android keeps only so many grants. */
    private void releaseUnusedFiles() {
        List<String> used = new ArrayList<>();
        // Both modes count: the night settings wait for their mode, and for the switch when it is off.
        for (boolean night : new boolean[]{false, true}) {
            used.addAll(HomeActivity.slideshowImages(this, night));
            used.add(prefs.getString(HomeActivity.modeKey(HomeActivity.WALLPAPER, night), null));
            used.add(prefs.getString(HomeActivity.modeKey(HomeActivity.VIDEO_WALLPAPER, night), null));
        }
        for (UriPermission permission : getContentResolver().getPersistedUriPermissions()) {
            if (used.contains(permission.getUri().toString())) continue;
            try {
                getContentResolver().releasePersistableUriPermission(permission.getUri(),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
                // The permission is already gone.
            }
        }
    }

    private void showWallpaperPreview() {
        int generation = ++wallpaperPreviewGeneration;
        String saved = prefs.getString(editKey(HomeActivity.WALLPAPER), null);
        String video = prefs.getString(editKey(HomeActivity.VIDEO_WALLPAPER), null);
        wallpaperKind.setText(video == null ? "Изображение или анимация" : "Видео · повтор без звука");
        for (int i = 0; i < wallpaperPresets.getChildCount(); i++) {
            View thumbnail = wallpaperPresets.getChildAt(i);
            mark(thumbnail, video == null && thumbnail.getTag().equals(saved));
        }
        int maxSize = dp(720);
        imageLoader.execute(() -> {
            Bitmap bitmap = video != null ? VideoWallpaperView.preview(this, Uri.parse(video), maxSize)
                    : saved == null ? null : HomeActivity.decodeWallpaper(this, Uri.parse(saved), maxSize);
            runOnUiThread(() -> {
                if (isDestroyed() || generation != wallpaperPreviewGeneration) return;
                if (bitmap != null) wallpaperPreview.setImageBitmap(bitmap);
                else wallpaperPreview.setImageResource(R.drawable.coastal_twilight);
                if (video != null && bitmap == null) wallpaperKind.setText("Видео · предпросмотр недоступен");
            });
        });
    }

    private void showOwnSlides() {
        ownSlides.removeAllViews();
        List<String> slides = HomeActivity.slideshowImages(this, editNight);
        if (slides.stream().allMatch(HomeActivity::isPresetUri)) return;
        ownSlides.addView(label("Свои изображения · нажмите, чтобы убрать"));
        LinearLayout own = thumbnailRow(ownSlides);
        for (String uri : slides) {
            if (HomeActivity.isPresetUri(uri)) continue;
            ImageView thumbnail = thumbnail(own, uri, "Своё изображение");
            mark(thumbnail, true);
            thumbnail.setOnClickListener(v -> {
                List<String> current = HomeActivity.slideshowImages(this, editNight);
                current.remove(uri);
                HomeActivity.saveSlideshowImages(this, editNight, current);
                showOwnSlides();
                // The wallpaper on screen keeps its image until the slideshow replaces it.
                releaseUnusedFiles();
            });
        }
    }

    private void pickMedia(int request, boolean multiple) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(request == PICK_VIDEO ? "video/*" : "image/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple);
        try { startActivityForResult(intent, request); }
        catch (ActivityNotFoundException e) { Toast.makeText(this, "Выбор файла недоступен", Toast.LENGTH_SHORT).show(); }
    }

    /** As in the Atlas widgets: a dated file in the cache, sent through the share sheet. */
    private void exportBackup() {
        String name = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date())
                + "_" + SettingsBackup.FILE_NAME;
        Uri uri;
        try {
            uri = BackupProvider.publish(this, name, SettingsBackup.read(this).toJson(appVersion()));
        } catch (IOException | RuntimeException e) {
            Log.w("AtlasLauncher", "Cannot export settings", e);
            Toast.makeText(this, "Не удалось экспортировать настройки", Toast.LENGTH_LONG).show();
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND).setType(SettingsBackup.MIME)
                .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(name, uri));
        try {
            startActivity(Intent.createChooser(send, "Экспорт настроек").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Нет приложений, которые могут принять файл", Toast.LENGTH_LONG).show();
        }
    }

    private String appVersion() {
        try {
            String name = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return name == null ? "" : name;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    /** The system document picker, any type: JSON sent through messengers often arrives without one. */
    private void chooseBackup() {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{SettingsBackup.MIME, "application/octet-stream",
                        "text/plain", "*/*"});
        try { startActivityForResult(picker, PICK_BACKUP); }
        catch (ActivityNotFoundException e) { Toast.makeText(this, "В прошивке нет системного выбора файлов", Toast.LENGTH_LONG).show(); }
    }

    private void readBackup(Uri uri) {
        String text;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Cannot open " + uri);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                if (out.size() > BACKUP_MAX_BYTES) throw new IOException("Settings file is larger than 256 KB");
            }
            text = new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            Log.w("AtlasLauncher", "Cannot read settings " + uri, e);
            Toast.makeText(this, "Не удалось прочитать настройки", Toast.LENGTH_LONG).show();
            return;
        }
        SettingsBackup backup = SettingsBackup.parse(text);
        if (backup == null) {
            Toast.makeText(this, "Это не файл настроек AtlasLauncher", Toast.LENGTH_LONG).show();
            return;
        }
        int lost = backup.widgets.size() - backup.restorableWidgets(this).size();
        show(new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Импортировать настройки?")
                .setMessage("Текущие настройки и рабочий стол будут заменены настройками из файла. Виджетов в файле — "
                        + backup.widgets.size() + (lost > 0 ? ", из них " + lost + " не восстановятся: таких виджетов "
                        + "приложений нет на этом ГУ, их нужно добавить заново." : "."))
                .setPositiveButton("Импортировать", (dialog, which) -> {
                    backup.apply(this);
                    releaseUnusedFiles();
                    ThemeProvider.notifyChanged(this);
                    Toast.makeText(this, "Настройки импортированы", Toast.LENGTH_SHORT).show();
                    // The theme and the interface scale may have changed too.
                    recreate();
                })
                .setNegativeButton("Отмена", null));
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == PICK_GESTURE_SHORTCUT) {
            GestureMap.Gesture gesture = shortcutGesture;
            shortcutGesture = null;
            if (gesture != null && result == RESULT_OK && data != null) saveGestureShortcut(gesture, data);
            return;
        }
        if (request == PICK_BAR_SHORTCUT) {
            String targetKey = pendingBarTargetKey;
            String toggleKey = pendingBarToggleKey;
            pendingBarTargetKey = null;
            pendingBarToggleKey = null;
            if (targetKey != null && result == RESULT_OK && data != null) {
                saveBarShortcut(targetKey, toggleKey, data);
            }
            return;
        }
        if (request == PICK_BAR_ICON) {
            String iconKey = pendingBarIconKey;
            pendingBarIconKey = null;
            if (iconKey == null || result != RESULT_OK || data == null) return;
            Uri uri = data.getData();
            if (uri == null && data.getClipData() != null && data.getClipData().getItemCount() > 0) {
                uri = data.getClipData().getItemAt(0).getUri();
            }
            if (uri != null) readBarIcon(iconKey, uri);
            else Toast.makeText(this, "Файловый менеджер не вернул файл", Toast.LENGTH_LONG).show();
            return;
        }
        if (result != RESULT_OK || data == null) return;
        if (request == PICK_CLOCK_FONT) {
            Uri uri = data.getData();
            if (uri == null && data.getClipData() != null && data.getClipData().getItemCount() > 0)
                uri = data.getClipData().getItemAt(0).getUri();
            if (uri != null) readClockFont(uri);
            else Toast.makeText(this, "Файловый менеджер не вернул файл", Toast.LENGTH_LONG).show();
            return;
        }
        if (request == PICK_BACKUP && data.getData() != null) {
            readBackup(data.getData());
            return;
        }
        if ((request == PICK_WALLPAPER || request == PICK_VIDEO) && data.getData() != null) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (request == PICK_VIDEO) {
                    prefs.edit().putString(editKey(HomeActivity.VIDEO_WALLPAPER), uri.toString())
                            .putBoolean(editKey(HomeActivity.SLIDESHOW), false).apply();
                    releaseUnusedFiles();
                    showEditedMode();
                } else chooseWallpaper(uri.toString());
            } catch (SecurityException e) {
                Toast.makeText(this, "Нет доступа к файлу", Toast.LENGTH_SHORT).show();
            }
        } else if (request == PICK_SHORTCUT_ICON && data.getData() != null) {
            Uri uri = data.getData();
            imageLoader.execute(() -> {
                boolean ok = DesktopShortcuts.importCustomIcon(this, widgetId, uri);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    if (!ok) Toast.makeText(this, "Не удалось загрузить иконку", Toast.LENGTH_SHORT).show();
                    else if (shortcutChanged != null) shortcutChanged.run();
                });
            });
        } else if (request == PICK_SLIDESHOW) {
            ClipData clip = data.getClipData();
            int count = clip != null ? clip.getItemCount() : data.getData() != null ? 1 : 0;
            List<String> slides = HomeActivity.slideshowImages(this, editNight);
            boolean denied = false;
            for (int i = 0; i < count; i++) {
                Uri uri = clip != null ? clip.getItemAt(i).getUri() : data.getData();
                try {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    if (!slides.contains(uri.toString())) slides.add(uri.toString());
                } catch (SecurityException e) {
                    denied = true;
                }
            }
            HomeActivity.saveSlideshowImages(this, editNight, slides);
            if (denied) Toast.makeText(this, "Нет доступа к части изображений", Toast.LENGTH_SHORT).show();
            showOwnSlides();
        }
    }

    private LinearLayout thumbnailRow(LinearLayout parent) {
        HorizontalScrollView row = new HorizontalScrollView(this);
        row.setHorizontalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        row.addView(content);
        parent.addView(row, margin(8, -2));
        return content;
    }

    private ImageView thumbnail(LinearLayout row, String uri, String name) {
        ImageView thumbnail = new ImageView(this);
        // Twice the thumbnail height at most: power-of-two sampling keeps it at least as large as the tile.
        int maxSize = dp(192);
        imageLoader.execute(() -> {
            Bitmap bitmap = HomeActivity.decodeWallpaper(this, Uri.parse(uri), maxSize);
            runOnUiThread(() -> thumbnail.setImageBitmap(bitmap));
        });
        thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbnail.setContentDescription(name);
        thumbnail.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(8)));
        thumbnail.setClipToOutline(true);
        thumbnail.setTag(uri);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(72), dp(96));
        params.rightMargin = dp(8);
        row.addView(thumbnail, params);
        return thumbnail;
    }

    private void mark(View thumbnail, boolean marked) {
        GradientDrawable frame = null;
        if (marked) {
            frame = Ui.rounded(Color.TRANSPARENT, dp(8));
            frame.setStroke(dp(3), Ui.ACCENT);
        }
        thumbnail.setForeground(frame);
    }

    // ---- Док и «Все приложения» ----

    private List<HomeActivity.AppEntry> apps() {
        // Querying loads every icon; do it at most once if HOME has not loaded the apps yet.
        if (apps == null) apps = HomeActivity.loadedApps != null ? HomeActivity.loadedApps : HomeActivity.queryApps(this);
        return apps;
    }

    private List<String> favorites() {
        List<String> favorites = new ArrayList<>();
        try {
            JSONArray saved = new JSONArray(prefs.getString(HomeActivity.FAVORITES, "[]"));
            for (int i = 0; i < saved.length(); i++) favorites.add(saved.getString(i));
        } catch (JSONException e) {
            favorites.clear();
        }
        return favorites;
    }

    private void saveFavorites(List<String> favorites, LinearLayout selectedApps) {
        prefs.edit().putString(HomeActivity.FAVORITES, new JSONArray(favorites).toString()).apply();
        showFavorites(selectedApps);
    }

    private void showFavorites(LinearLayout selectedApps) {
        selectedApps.removeAllViews();
        List<String> favorites = favorites();
        if (favorites.isEmpty()) {
            selectedApps.addView(hint("Нет закреплённых приложений"));
            return;
        }
        List<HomeActivity.AppEntry> apps = apps();
        for (int i = 0; i < favorites.size(); i++) {
            String flattened = favorites.get(i);
            HomeActivity.AppEntry app = apps.stream()
                    .filter(entry -> entry.component.flattenToString().equals(flattened)).findFirst().orElse(null);
            String title = app != null ? app.label
                    : ComponentName.unflattenFromString(flattened).getPackageName() + " · недоступно";
            int index = i;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            ImageView icon = new ImageView(this);
            if (app != null) icon.setImageDrawable(app.icon);
            row.addView(icon, new LinearLayout.LayoutParams(dp(36), dp(36)));
            TextView name = Ui.text(this, title, 15, app != null ? Ui.TEXT : Ui.TEXT_SECONDARY);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0, -2, 1);
            nameParams.leftMargin = dp(12);
            row.addView(name, nameParams);
            row.addView(rowButton("←", "Передвинуть " + title + " влево", i > 0, () -> {
                Collections.swap(favorites, index, index - 1);
                saveFavorites(favorites, selectedApps);
            }));
            row.addView(rowButton("→", "Передвинуть " + title + " вправо", i < favorites.size() - 1, () -> {
                Collections.swap(favorites, index, index + 1);
                saveFavorites(favorites, selectedApps);
            }));
            row.addView(rowButton("×", "Убрать " + title + " из дока", true, () -> {
                favorites.remove(index);
                saveFavorites(favorites, selectedApps);
            }));
            selectedApps.addView(row, margin(8, -2));
        }
    }

    private Button rowButton(String text, String description, boolean enabled, Runnable action) {
        Button button = Ui.button(this, text);
        button.setTextSize(18);
        button.setPadding(0, 0, 0, 0);
        button.setContentDescription(description);
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1 : 0.4f);
        button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(44), dp(44));
        params.leftMargin = dp(6);
        button.setLayoutParams(params);
        return button;
    }

    private void pickFavorite(LinearLayout selectedApps) {
        List<String> favorites = favorites();
        List<HomeActivity.AppEntry> available = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (HomeActivity.AppEntry app : apps()) {
            if (favorites.contains(app.component.flattenToString())) continue;
            available.add(app);
            String packageName = app.component.getPackageName();
            names.add(packageName.equals(getPackageName()) ? app.label : app.label + " · " + packageName);
        }
        if (available.isEmpty()) {
            Toast.makeText(this, "Все приложения уже добавлены", Toast.LENGTH_SHORT).show();
            return;
        }
        show(new AlertDialog.Builder(this).setTitle("Добавить в док")
                .setItems(names.toArray(new String[0]), (dialog, which) -> {
                    favorites.add(available.get(which).component.flattenToString());
                    saveFavorites(favorites, selectedApps);
                }));
    }

    private String drawerActionLabel(String target) {
        if (target.isEmpty()) return "встроенный каталог";
        if (target.equals(GIB_LAUNCHER)) return "GLauncher (GIB)";
        return activityLabel(target);
    }

    /** "App · Activity" of a flattened component, or the component itself when it is not installed. */
    private String activityLabel(String target) {
        ComponentName component = ComponentName.unflattenFromString(target);
        if (component == null) return target;
        PackageManager pm = getPackageManager();
        try {
            ActivityInfo activity = pm.getActivityInfo(component, 0);
            String app = String.valueOf(activity.applicationInfo.loadLabel(pm));
            String name = String.valueOf(activity.loadLabel(pm));
            return name.equals(app) ? app : app + " · " + name;
        } catch (PackageManager.NameNotFoundException e) {
            return target + " · недоступно";
        }
    }

    private void chooseDrawerAction(Runnable onChanged) {
        String[] choices = {"Встроенный каталог", "GLauncher (GIB)", "Activity установленного приложения", "Указать Activity вручную"};
        show(new AlertDialog.Builder(this).setTitle("Открывать по кнопке «Все приложения»")
                .setItems(choices, (dialog, which) -> {
                    if (which == 0) {
                        prefs.edit().remove(HomeActivity.DRAWER_ACTIVITY).apply();
                        onChanged.run();
                    } else if (which == 1) {
                        prefs.edit().putString(HomeActivity.DRAWER_ACTIVITY, GIB_LAUNCHER).apply();
                        onChanged.run();
                    } else if (which == 2) {
                        chooseActivityPackage(component -> saveDrawerActivity(component, onChanged));
                    } else {
                        enterActivity(prefs.getString(HomeActivity.DRAWER_ACTIVITY, ""),
                                component -> saveDrawerActivity(component, onChanged));
                    }
                }));
    }

    private void saveDrawerActivity(ComponentName component, Runnable onChanged) {
        prefs.edit().putString(HomeActivity.DRAWER_ACTIVITY, component.flattenToString()).apply();
        onChanged.run();
    }

    /** Every package with an Activity we may start, not only those in the catalog: OEM screens often have no launcher icon. */
    private void chooseActivityPackage(Consumer<ComponentName> chosen) {
        PackageManager pm = getPackageManager();
        imageLoader.execute(() -> {
            List<String[]> found = new ArrayList<>();
            for (ApplicationInfo app : pm.getInstalledApplications(0)) {
                List<ActivityInfo> activities = launchableActivities(app.packageName);
                if (activities != null && !activities.isEmpty()) {
                    String label = app.loadLabel(pm).toString().trim();
                    found.add(new String[] {label.isEmpty() ? app.packageName : label, app.packageName});
                }
            }
            Collator collator = Collator.getInstance(Locale.getDefault());
            Collections.sort(found, (a, b) -> collator.compare(a[0], b[0]));
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                String[] titles = new String[found.size()];
                for (int i = 0; i < titles.length; i++) titles[i] = found.get(i)[0] + "\n" + found.get(i)[1];
                show(new AlertDialog.Builder(this).setTitle("Выберите приложение")
                        .setItems(titles, (dialog, which) -> choosePackageActivity(found.get(which)[1], chosen)));
            });
        });
    }

    /** Exported, enabled Activities that need no permission we lack; null if the package is gone. */
    @SuppressWarnings("deprecation")
    private List<ActivityInfo> launchableActivities(String packageName) {
        List<ActivityInfo> launchable = new ArrayList<>();
        try {
            ActivityInfo[] activities = getPackageManager().getPackageInfo(packageName, PackageManager.GET_ACTIVITIES).activities;
            if (activities != null) for (ActivityInfo activity : activities) {
                if (!activity.exported || !activity.enabled || !activity.applicationInfo.enabled) continue;
                if (activity.permission != null && checkSelfPermission(activity.permission) != PackageManager.PERMISSION_GRANTED) continue;
                launchable.add(activity);
            }
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
        return launchable;
    }

    private void choosePackageActivity(String packageName, Consumer<ComponentName> chosen) {
        List<ComponentName> components = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        List<ActivityInfo> activities = launchableActivities(packageName);
        if (activities == null) {
            Toast.makeText(this, "Приложение больше не установлено", Toast.LENGTH_SHORT).show();
            return;
        }
        for (ActivityInfo activity : activities) {
            ComponentName component = new ComponentName(packageName, activity.name);
            components.add(component);
            titles.add(activity.loadLabel(getPackageManager()) + "\n" + activity.name);
        }
        if (components.isEmpty()) {
            Toast.makeText(this, "Нет доступных для внешнего запуска Activity", Toast.LENGTH_LONG).show();
            return;
        }
        show(new AlertDialog.Builder(this).setTitle("Activity для запуска")
                .setItems(titles.toArray(new String[0]), (dialog, which) -> chosen.accept(components.get(which))));
    }

    private void enterActivity(String current, Consumer<ComponentName> chosen) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("package.name/.ActivityName");
        input.setText(current);
        input.setPadding(dp(24), dp(16), dp(24), dp(16));
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Activity для запуска")
                .setMessage("Укажите пакет и класс Activity через /. Приложение должно разрешать её внешний запуск.")
                .setView(input).setNegativeButton("Отмена", null).setPositiveButton("Сохранить", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            ComponentName component = ComponentName.unflattenFromString(input.getText().toString().trim());
            if (component == null || component.getPackageName().isEmpty() || component.getClassName().isEmpty()) {
                input.setError("Формат: package.name/.ActivityName");
                return;
            }
            chosen.accept(component);
            dialog.dismiss();
        }));
        dialog.show();
        sized(dialog);
    }

    // ---- Состояние ----

    private void showTab(int index) {
        index = Math.max(0, Math.min(tabs.size() - 1, index));
        for (int i = 0; i < tabs.size(); i++) {
            Ui.setSegmentSelected(this, tabs.get(i), i == index);
            panels.get(i).setVisibility(i == index ? View.VISIBLE : View.GONE);
        }
        scroll.scrollTo(0, 0);
        prefs.edit().putInt(TAB, index).apply();
    }

    private void updateRedirectState() {
        if (redirectState == null) return;
        boolean enabled = prefs.getBoolean(StockHomeRedirectService.ENABLED, false)
                || prefs.getBoolean(StockHomeRedirectService.ALL_APPS_ENABLED, false);
        redirectState.setVisibility(enabled ? View.VISIBLE : View.GONE);
        if (!enabled) return;
        boolean paused = SystemUiBarsController.get(this).snapshot().customActive;
        redirectState.getChildAt(1).setVisibility(paused ? View.GONE : View.VISIBLE);
        ((TextView) redirectState.getChildAt(0)).setText(paused
                ? "Бары Atlas обрабатывают кнопки напрямую. Перехват возобновится при возврате штатных баров."
                : StockHomeRedirectService.isActive(this)
                ? "Служба работает."
                : "Служба не работает: включите «" + getString(R.string.stock_home_redirect_label)
                        + "» в специальных возможностях Android. Если она уже включена, но AtlasLauncher "
                        + "останавливали принудительно, перезагрузите ГУ.");
    }

    // ---- Элементы ----

    private LinearLayout page(LinearLayout content) {
        LinearLayout page = column();
        content.addView(page, new LinearLayout.LayoutParams(-1, -2));
        panels.add(page);
        return page;
    }

    private LinearLayout card(LinearLayout parent, String title, String description) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.heading(this, title, 20));
        if (description != null) card.addView(hint(description));
        parent.addView(card);
        searchCards.put(card, title);
        return card;
    }

    /** "Раз в минуту", "Раз в 2 минуты", "Раз в 21 минуту", "Раз в 5 минут". */
    private static String every(int count, String one, String few, String many) {
        if (count == 1) return "Раз в " + one;
        int tens = count % 100 / 10, last = count % 10;
        String word = tens != 1 && last == 1 ? one : tens != 1 && last >= 2 && last <= 4 ? few : many;
        return "Раз в " + count + " " + word;
    }

    private TextView label(String text) {
        TextView view = Ui.text(this, text, 14, Ui.TEXT_SECONDARY);
        view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        Ui.topMargin(view, 14);
        return view;
    }

    private TextView hint(String text) {
        TextView view = Ui.text(this, text, 13, Ui.TEXT_SECONDARY);
        view.setLineSpacing(0, 1.15f);
        Ui.topMargin(view, 6);
        return view;
    }

    private LinearLayout expandable(LinearLayout parent, String title) {
        return expandable(parent, title, () -> "");
    }

    private LinearLayout expandable(LinearLayout parent, String title, Supplier<String> summary) {
        LinearLayout body = column();
        body.setVisibility(View.GONE);
        Supplier<String> collapsed = () -> {
            String value = summary.get();
            return title + (value.isEmpty() ? "" : " — " + value) + "  ▾";
        };
        String expanded = title + "  ▴";
        Button button = Ui.button(this, collapsed.get());
        button.setOnClickListener(v -> {
            boolean show = body.getVisibility() != View.VISIBLE;
            body.setVisibility(show ? View.VISIBLE : View.GONE);
            button.setText(show ? expanded : collapsed.get());
        });
        parent.addView(button, margin(10, -2));
        parent.addView(body);
        searchExpanders.put(body, new SettingsSearch.Expander(title, button, () -> {
            if (body.getVisibility() != View.VISIBLE) button.performClick();
        }));
        return body;
    }

    // ---- Поиск по настройкам ----

    private void openSearch() {
        if (searchResultsPanel == null || searchInput == null) return;
        searchIndex = buildSearchIndex();
        searchOpen = true;
        clearHighlight();
        if (tabBar != null) tabBar.setVisibility(View.GONE);
        if (searchBarRow != null) searchBarRow.setVisibility(View.VISIBLE);
        if (searchButton != null) searchButton.setColorFilter(Ui.ACCENT);
        for (LinearLayout panel : panels) panel.setVisibility(View.GONE);
        searchResultsPanel.setVisibility(View.VISIBLE);
        scroll.scrollTo(0, 0);
        renderSearchResults(searchInput.getText().toString());
        searchInput.requestFocus();
        searchInput.post(() -> {
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            if (imm != null) imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private void closeSearch() {
        if (!searchOpen) return;
        searchOpen = false;
        hideSearchKeyboard();
        if (searchInput != null) searchInput.setText("");
        if (searchBarRow != null) searchBarRow.setVisibility(View.GONE);
        if (tabBar != null) tabBar.setVisibility(View.VISIBLE);
        if (searchButton != null) searchButton.setColorFilter(Ui.TEXT);
        if (searchResultsPanel != null) searchResultsPanel.setVisibility(View.GONE);
        int activeTab = Math.max(0, Math.min(panels.size() - 1, prefs.getInt(TAB, 0)));
        for (int i = 0; i < panels.size(); i++) {
            panels.get(i).setVisibility(i == activeTab ? View.VISIBLE : View.GONE);
        }
    }

    private void hideSearchKeyboard() {
        if (searchInput == null) return;
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
        searchInput.clearFocus();
    }

    private List<SettingsSearch.Entry> buildSearchIndex() {
        String[] tabNames = new String[TAB_LABELS.length];
        for (int i = 0; i < TAB_LABELS.length; i++) tabNames[i] = getString(TAB_LABELS[i]);
        List<ViewGroup> tabGroups = new ArrayList<>(panels.size());
        tabGroups.addAll(panels);
        return SettingsSearch.collectFromTabs(tabGroups, tabNames, searchCards, searchExpanders,
                searchSkippedSubtrees, buildExtraSearchEntries());
    }

    private List<SettingsSearch.Entry> buildExtraSearchEntries() {
        List<SettingsSearch.Entry> extra = new ArrayList<>();
        int barsTab = 2;
        Runnable notify = () -> SystemUiBarsConfig.notifyChanged(this);

        for (int pass = 0; pass < 2; pass++) {
            boolean isTop = pass == 0;
            LinearLayout section = isTop ? barTopSection : barBottomSection;
            LinearLayout list = isTop ? barTopList : barBottomList;
            if (section == null || list == null) continue;
            SettingsSearch.Expander barExp = searchExpanders.get(section);
            List<Runnable> expList = barExp == null
                    ? Collections.emptyList() : Collections.singletonList(barExp.open);
            String barName = isTop ? "Верхний бар" : "Нижний бар";
            String basePath = "Бары → " + barName;
            String[] defaults = isTop ? SystemUiBarsConfig.DEFAULT_TOP_ORDER : SystemUiBarsConfig.DEFAULT_BOTTOM_ORDER;
            for (String id : defaults) {
                String label = barElementLabel(id, isTop);
                if (label == null) continue;
                View tile = list.findViewWithTag(id);
                View target = tile != null ? tile : list;
                extra.add(new SettingsSearch.Entry(barsTab, label, basePath,
                        barElementKeywords(id, isTop), true, target, expList, null));

                boolean hasGear = isTop
                        ? Backdrop.forItem(id) != null || "wpc".equals(id) || "media".equals(id) || "app_chip".equals(id)
                        : Arrays.asList(BarOptions.ACTIONS).contains(id)
                                || id.startsWith("shortcut_") || "volume".equals(id)
                                || "temp_left".equals(id) || "temp_right".equals(id);
                if (!hasGear) continue;
                Runnable openGear = () -> showBarOptions(id, label, isTop, notify);
                String itemPath = basePath + " → " + label;
                if (isTop) {
                    if ("media".equals(id)) {
                        extra.add(new SettingsSearch.Entry(barsTab, "Медиаплеер · вид, обложка и подложка", itemPath,
                                "обложка нота источник цвет иконки две строки по центру бегущая строка размер текста прозрачность подложки онлайн",
                                true, target, expList, openGear));
                        extra.add(new SettingsSearch.Entry(barsTab, "Скрывать медиаплеер на домашнем экране", itemPath,
                                "главный экран рабочий стол скрыть", true, target, expList, openGear));
                    } else if ("clock".equals(id) || "date".equals(id)) {
                        extra.add(new SettingsSearch.Entry(barsTab, "Часы и дата в две строки", itemPath,
                                "подложка прозрачность размер текста скрывать на домашнем экране",
                                true, target, expList, openGear));
                        extra.add(new SettingsSearch.Entry(barsTab, "Подложка · " + label, itemPath,
                                "прозрачность подложки фон блока", true, target, expList, openGear));
                    } else if ("app_chip".equals(id)) {
                        extra.add(new SettingsSearch.Entry(barsTab, "Скрывать текущее приложение на домашнем экране", itemPath,
                                "название приложения главный экран скрыть", true, target, expList, openGear));
                    } else if (BarOptions.FUEL.equals(id)) {
                        extra.add(new SettingsSearch.Entry(barsTab, "Топливо · только остаток, цвет и подложка", itemPath,
                                "остаток бензоколонка значок размер текста прозрачность подложки цвет остатка литры",
                                true, target, expList, openGear));
                    } else if (BarOptions.TEMPERATURE.equals(id)) {
                        extra.add(new SettingsSearch.Entry(barsTab, "Температура · улица, салон и подложка", itemPath,
                                "в две строки показывать иконки размер текста прозрачность подложки",
                                true, target, expList, openGear));
                    } else if (BarOptions.HEATING.equals(id)) {
                        extra.add(new SettingsSearch.Entry(barsTab, "Обогревы · иконки, схема автомобиля, цвет и подложка", itemPath,
                                "расположение в одну строку в две строки схема авто иконки atlas штатные geely полоски уровни лобовое стекло обдув руль сиденья заднее стекло цвет индикаторов прозрачность подложки",
                                true, target, expList, openGear));
                    } else if ("wpc".equals(id)) {
                        extra.add(new SettingsSearch.Entry(barsTab, "Беспроводная зарядка · управление и закрепление",
                                itemPath, "включить выключить закрепить иконку телефон", true, target, expList, openGear));
                    } else if ("gps".equals(id)) {
                        extra.add(new SettingsSearch.Entry(barsTab, "Количество спутников GPS", itemPath,
                                "спутники навигация подложка подключений прозрачность",
                                true, target, expList, openGear));
                    } else if ("android_auto".equals(id)) {
                        extra.add(new SettingsSearch.Entry(barsTab, "Подключать без открытия проекции", itemPath,
                                "Android Auto Open Headunit AA в фоне автоподключение по Bluetooth телефон", true, target, expList, openGear));
                    } else if ("carplay".equals(id)) {
                        extra.add(new SettingsSearch.Entry(barsTab, "Автоподключение CarPlay по USB", itemPath,
                                "iphone usb проекция подложка carplay android auto прозрачность",
                                true, target, expList, openGear));
                        extra.add(new SettingsSearch.Entry(barsTab, "Подложка CarPlay и Android Auto", itemPath,
                                "прозрачность подложки проекция", true, target, expList, openGear));
                    } else if ("wifi".equals(id)) {
                        extra.add(new SettingsSearch.Entry(barsTab, "Подложка подключений", itemPath,
                                "gps wifi bluetooth точка доступа мобильная сеть прозрачность подложки",
                                true, target, expList, openGear));
                    }
                } else if ("volume".equals(id)) {
                    extra.add(new SettingsSearch.Entry(barsTab, "Компактная громкость", itemPath,
                            "убрать плюс минус шкала звук", true, target, expList, openGear));
                } else if ("temp_left".equals(id) || "temp_right".equals(id)) {
                    extra.add(new SettingsSearch.Entry(barsTab, "Кнопки и расстояние · " + label, itemPath,
                            "стрелки вверх вниз плюс минус < > ∨ ∧ отступ расстояние ближе цифры температура климат",
                            true, target, expList, openGear));
                } else {
                    String extraKw = "иконка значок свои иконки импорт png webp монохром";
                    if (id.startsWith("shortcut_") || "all_apps".equals(id) || "climate".equals(id)) {
                        extraKw += " действие приложение ярлык назначить";
                    }
                    extra.add(new SettingsSearch.Entry(barsTab, "Иконка · " + label, itemPath,
                            extraKw, true, target, expList, openGear));
                }
            }
        }
        return extra;
    }

    private static String barElementKeywords(String id, boolean isTop) {
        if ("wpc".equals(id)) return "зарядка телефон батарея";
        if ("usb".equals(id)) return "флешка накопитель";
        if ("app_chip".equals(id)) return "название приложения";
        if ("climate".equals(id)) return "вентилятор кондиционер печка";
        if ("car_settings".equals(id)) return "машина авто настройки";
        if (isTop && Backdrop.forItem(id) != null) return "подложка прозрачность";
        return "";
    }

    private void renderSearchResults(String rawQuery) {
        if (searchResultsPanel == null) return;
        searchResultsPanel.removeAllViews();
        String trimmed = rawQuery == null ? "" : rawQuery.trim();
        if (trimmed.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            empty.addView(Ui.text(this, "Введите название настройки, раздела или кнопки бара.", 14, Ui.TEXT_SECONDARY));
            String[] suggestions = {"Подложка", "Иконки", "Автозапуск", "Отступ", "Жесты", "Климат", "JSON"};
            HorizontalScrollView chipsScroll = new HorizontalScrollView(this);
            chipsScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = new LinearLayout(this);
            chips.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < suggestions.length; i++) {
                String chipText = suggestions[i];
                TextView chip = Ui.text(this, chipText, 14, Ui.TEXT);
                chip.setBackground(Ui.rounded(Ui.SURFACE_RAISED, dp(16)));
                chip.setPadding(dp(14), dp(8), dp(14), dp(8));
                chip.setClickable(true);
                chip.setOnClickListener(v -> {
                    searchInput.setText(chipText);
                    searchInput.setSelection(chipText.length());
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                if (i > 0) lp.leftMargin = dp(8);
                chips.addView(chip, lp);
            }
            chipsScroll.addView(chips);
            empty.addView(chipsScroll, margin(14, -2));
            searchResultsPanel.addView(empty);
            return;
        }

        List<SettingsSearch.Entry> matches = SettingsSearch.filter(searchIndex, trimmed);
        if (matches.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            empty.addView(Ui.text(this, "Ничего не найдено по запросу «" + trimmed + "»", 15, Ui.TEXT_SECONDARY));
            searchResultsPanel.addView(empty);
            return;
        }

        LinearLayout card = Ui.card(this);
        int limit = Math.min(matches.size(), 40);
        for (int i = 0; i < limit; i++) {
            SettingsSearch.Entry entry = matches.get(i);
            if (i > 0) {
                View divider = new View(this);
                divider.setBackgroundColor(Ui.SURFACE_RAISED);
                card.addView(divider, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(4), dp(12), dp(4), dp(12));
            row.setClickable(true);

            LinearLayout texts = column();
            TextView titleView = Ui.text(this, entry.title, 16, Ui.TEXT);
            titleView.setTypeface(Typeface.DEFAULT_BOLD);
            texts.addView(titleView);
            if (!entry.path.isEmpty()) {
                TextView pathView = Ui.text(this, entry.path, 13, Ui.TEXT_SECONDARY);
                Ui.topMargin(pathView, 3);
                texts.addView(pathView);
            }
            row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView chevron = Ui.text(this, "›", 20, Ui.TEXT_SECONDARY);
            chevron.setPadding(dp(10), 0, dp(2), 0);
            row.addView(chevron);
            row.setOnClickListener(v -> openSearchResult(entry));
            card.addView(row);
        }
        searchResultsPanel.addView(card);
        scroll.scrollTo(0, 0);
    }

    private void openSearchResult(SettingsSearch.Entry entry) {
        closeSearch();
        showTab(entry.tabIndex);
        for (Runnable expand : entry.expanders) expand.run();
        scroll.post(() -> {
            View visibleTarget = resolveVisibleTarget(entry.target, panels.get(entry.tabIndex));
            if (visibleTarget != null) {
                scrollToView(visibleTarget);
                highlightView(visibleTarget);
            }
            if (entry.onOpen != null) entry.onOpen.run();
        });
    }

    private View resolveVisibleTarget(View target, View panelRoot) {
        View cur = target;
        while (cur != null && cur != panelRoot) {
            if (cur.getVisibility() == View.VISIBLE && cur.getHeight() > 0) {
                boolean hiddenAncestor = false;
                ViewParent p = cur.getParent();
                while (p instanceof View && p != panelRoot) {
                    if (((View) p).getVisibility() != View.VISIBLE) {
                        hiddenAncestor = true;
                        break;
                    }
                    p = p.getParent();
                }
                if (!hiddenAncestor) return cur;
            }
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return target != null && target.getVisibility() == View.VISIBLE ? target : null;
    }

    private void scrollToView(View target) {
        View rootChild = scroll.getChildAt(0);
        if (target == null || rootChild == null) return;
        int y = 0;
        View cur = target;
        while (cur != null && cur != rootChild) {
            y += cur.getTop();
            ViewParent parent = cur.getParent();
            cur = parent instanceof View ? (View) parent : null;
        }
        int offset = Math.max(0, y - scroll.getHeight() / 3);
        scroll.smoothScrollTo(0, offset);
    }

    private void highlightView(View view) {
        clearHighlight();
        if (view == null) return;
        highlightedView = view;
        highlightedPrevForeground = view.getForeground();
        GradientDrawable glow = new GradientDrawable();
        glow.setColor((Ui.ACCENT & 0x00FFFFFF) | 0x26000000);
        glow.setStroke(dp(2), Ui.ACCENT);
        glow.setCornerRadius(dp(12));
        view.setForeground(glow);
        clearHighlightTask = this::clearHighlight;
        view.postDelayed(clearHighlightTask, 1500);
    }

    private void clearHighlight() {
        if (highlightedView != null) {
            if (clearHighlightTask != null) highlightedView.removeCallbacks(clearHighlightTask);
            highlightedView.setForeground(highlightedPrevForeground);
            highlightedView = null;
            highlightedPrevForeground = null;
            clearHighlightTask = null;
        }
    }

    private Button action(LinearLayout parent, String text, Runnable action) {
        Button button = Ui.button(this, text);
        button.setOnClickListener(v -> action.run());
        parent.addView(button, margin(10, -2));
        return button;
    }

    private Switch toggle(LinearLayout parent, String text, String key, boolean defaultValue, Runnable changed) {
        return toggle(parent, text, prefs.getBoolean(key, defaultValue), checked -> {
            prefs.edit().putBoolean(key, checked).apply();
            changed.run();
        });
    }

    private Switch toggle(LinearLayout parent, String text, boolean checked, Consumer<Boolean> changed) {
        Switch view = new Switch(this);
        view.setText(text);
        view.setTextColor(Ui.TEXT);
        view.setTextSize(15);
        view.setChecked(checked);
        view.setPadding(0, dp(10), 0, dp(4));
        view.setOnCheckedChangeListener((v, value) -> changed.accept(value));
        parent.addView(view, new LinearLayout.LayoutParams(-1, -2));
        return view;
    }

    /** A segmented row; the index of the chosen option is saved under the key. */
    private void choice(LinearLayout parent, String key, String[] options, int defaultValue, Runnable changed) {
        choice(parent, options, prefs.getInt(key, defaultValue), index -> {
            prefs.edit().putInt(key, index).apply();
            changed.run();
        });
    }

    private void choice(LinearLayout parent, String[] options, int selected, Consumer<Integer> changed) {
        LinearLayout row = new LinearLayout(this);
        List<TextView> segments = new ArrayList<>();
        for (int i = 0; i < options.length; i++) {
            int index = i;
            TextView segment = Ui.text(this, options[i], 14, Ui.TEXT);
            segment.setGravity(Gravity.CENTER);
            segment.setMaxLines(1);
            segment.setPadding(dp(8), dp(11), dp(8), dp(11));
            segment.setClickable(true);
            segment.setOnClickListener(v -> {
                for (int j = 0; j < segments.size(); j++) Ui.setSegmentSelected(this, segments.get(j), j == index);
                changed.accept(index);
            });
            Ui.setSegmentSelected(this, segment, i == selected);
            Ui.addSegment(row, segment);
            segments.add(segment);
        }
        parent.addView(row, margin(10, -2));
    }

    private void show(AlertDialog.Builder builder) {
        sized(builder.show());
    }

    /** The scale of the activity stretches dialogs past the screen edge. */
    private void sized(AlertDialog dialog) {
        int screen = getResources().getDisplayMetrics().widthPixels;
        dialog.getWindow().setLayout(Math.min(screen - dp(48), dp(640)), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout.LayoutParams margin(int top, int height) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, height);
        params.topMargin = dp(top);
        return params;
    }

    private static String scaleText(int tenths) {
        return (tenths / 10) + "." + (tenths % 10) + "×";
    }

    @SuppressWarnings("deprecation")
    private String version() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName + " (" + info.versionCode + ")";
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    private int dp(int value) {
        return Ui.dp(this, value);
    }
}
