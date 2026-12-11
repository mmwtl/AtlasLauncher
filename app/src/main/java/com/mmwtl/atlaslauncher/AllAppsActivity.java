package com.mmwtl.atlaslauncher;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Display;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The built-in "All apps" catalog. A dialog-styled activity in its own task, so the dock, the climate panel and
 * the four-finger gesture open it over whatever is on screen, AtlasLauncher or another app. It closes when it
 * leaves the screen, and opening it again while it is shown closes it.
 */
public final class AllAppsActivity extends Activity {
    static final int ICON_DP = 76;
    static final String SHORTCUT_DRAG_MIME = "application/vnd.atlaslauncher.shortcut";
    static final String EXTRA_FROM_PULL_UP = "from_pull_up";
    static HomeActivity.AppEntry draggedShortcut;
    private boolean draggingShortcut;
    // Read by the climate panel service on the main thread.
    static boolean shown;
    private final List<HomeActivity.AppEntry> visible = new ArrayList<>();
    private List<HomeActivity.AppEntry> apps = new ArrayList<>();
    private AtlasTheme.Palette palette;
    private int iconShape;
    private BaseAdapter adapter;
    private EditText search;
    private TextView emptyView;

    /** Opens the "All apps" activity chosen in AtlasLauncher settings, or toggles the built-in catalog. */
    static void open(Context context) {
        open(context, false);
    }

    @SuppressWarnings("deprecation")
    static void open(Context context, boolean fromPullUp) {
        // The gesture service runs in its own process; MULTI_PROCESS rereads the file HOME changed.
        String target = context.getSharedPreferences(HomeActivity.PREFS, Context.MODE_MULTI_PROCESS)
                .getString(HomeActivity.DRAWER_ACTIVITY, "");
        // A start from a service may otherwise follow focus to the display the climate panel just moved
        // Launcher3 forward on.
        Bundle options = ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle();
        if (!target.isEmpty()) {
            ComponentName component = ComponentName.unflattenFromString(target);
            try {
                if (component == null) throw new ActivityNotFoundException();
                context.startActivity(new Intent(Intent.ACTION_MAIN).setComponent(component)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED), options);
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                Toast.makeText(context, "Выбранная Activity недоступна. Открыт встроенный каталог.", Toast.LENGTH_LONG).show();
            }
        }
        Intent intent = new Intent(context, AllAppsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (fromPullUp) intent.putExtra(EXTRA_FROM_PULL_UP, true);
        context.startActivity(intent, options);
        if (fromPullUp && context instanceof Activity) {
            ((Activity) context).overridePendingTransition(0, 0);
        }
    }

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(ThemeMode.apply(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        shown = true;
        palette = AtlasTheme.palette(this);
        SharedPreferences prefs = getSharedPreferences(HomeActivity.PREFS, MODE_PRIVATE);
        iconShape = DesktopShortcuts.resolveStyle(prefs, 0).shape;

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(18), dp(22), dp(12));
        content.setBackground(AtlasTheme.panelDrawable(this, 30, palette));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label(this, "Все приложения", 22, palette.text, true);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Button close = createCloseButton(this, palette, "Закрыть список приложений", this::finish);
        titleRow.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(-1, dp(56));
        titleParams.bottomMargin = dp(10);
        content.addView(titleRow, titleParams);

        // An id lets the query survive the recreation when the day/night mode switches.
        SearchBar searchBar = createSearchBar(this, palette, "Поиск приложений", android.R.id.edit, q -> filter());
        search = searchBar.input;
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(-1, dp(54));
        searchParams.bottomMargin = dp(12);
        content.addView(searchBar.container, searchParams);

        FrameLayout listHost = new FrameLayout(this);
        GridView grid = createAppsGrid(this);
        adapter = new BaseAdapter() {
            @Override public int getCount() { return visible.size(); }
            @Override public Object getItem(int position) { return visible.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View old, ViewGroup parent) {
                View tile = createAppTile(AllAppsActivity.this, palette, visible.get(position), iconShape, ICON_DP);
                tile.setLayoutParams(new AbsListView.LayoutParams(-1, dp(ICON_DP + 62)));
                return tile;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, position, id) -> launch(visible.get(position)));
        grid.setOnItemLongClickListener((parent, view, position, id) ->
                startShortcutDrag(view, visible.get(position), content));
        listHost.addView(grid, new FrameLayout.LayoutParams(-1, -1));

        emptyView = createEmptyLabel(this, palette, "Ничего не найдено");
        listHost.addView(emptyView, new FrameLayout.LayoutParams(-1, -1));
        content.addView(listHost, new LinearLayout.LayoutParams(-1, 0, 1));

        content.setOnDragListener((view, event) -> {
            if (!draggingShortcut) return false;
            if (event.getAction() == DragEvent.ACTION_DRAG_ENDED) {
                draggingShortcut = false;
                draggedShortcut = null;
                finish();
            }
            return event.getAction() != DragEvent.ACTION_DROP;
        });

        setContentView(content);
        styleOverlayWindow(getWindow(), this);
        boolean fromPullUp = getIntent().getBooleanExtra(EXTRA_FROM_PULL_UP, false);
        if (fromPullUp && getWindow() != null) {
            getWindow().setWindowAnimations(R.style.Animation_AtlasLauncher_AllApps_FromPull);
        }
        if (fromPullUp && state == null) {
            listHost.setAlpha(0f);
            listHost.setTranslationY(dp(18));
            listHost.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(140)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }

        // HOME keeps the loaded list; the process may also have been started by a service before HOME loaded it.
        if (HomeActivity.loadedApps != null) {
            apps = HomeActivity.loadedApps;
            filter();
        } else {
            new Thread(() -> {
                List<HomeActivity.AppEntry> loaded = HomeActivity.queryApps(this);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    apps = loaded;
                    filter();
                });
            }).start();
        }
    }

    private boolean startShortcutDrag(View tile, HomeActivity.AppEntry app, View content) {
        View icon = ((ViewGroup) tile).getChildAt(0);
        // Keep the app in this process. The cross-window clip carries only a type marker.
        ClipData clip = new ClipData("AtlasLauncher", new String[]{SHORTCUT_DRAG_MIME}, new ClipData.Item(""));
        draggingShortcut = true;
        draggedShortcut = app;
        if (!icon.startDragAndDrop(clip, new View.DragShadowBuilder(icon), null, View.DRAG_FLAG_GLOBAL)) {
            draggingShortcut = false;
            draggedShortcut = null;
            return false;
        }
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(), 0);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        content.setAlpha(0f);
        startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        return true;
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // The panel button, the dock tile and the gesture act as a toggle.
        finish();
    }

    @Override protected void onStop() {
        super.onStop();
        // Covered by a launched app, HOME or Launcher3: the catalog does not wait in the background.
        if (!draggingShortcut && !isChangingConfigurations()) finish();
    }

    @Override protected void onDestroy() {
        if (draggingShortcut) draggedShortcut = null;
        shown = false;
        super.onDestroy();
    }

    private void filter() {
        String query = search.getText().toString().trim().toLowerCase(Locale.getDefault());
        visible.clear();
        for (HomeActivity.AppEntry app : apps)
            if (app.label.toLowerCase(Locale.getDefault()).contains(query)) visible.add(app);
        adapter.notifyDataSetChanged();
        if (emptyView != null) {
            emptyView.setVisibility(!apps.isEmpty() && visible.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void launch(HomeActivity.AppEntry app) {
        try {
            startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(app.component)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            finish();
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Не удалось открыть " + app.label, Toast.LENGTH_SHORT).show();
        }
    }

    static final class SearchBar {
        final LinearLayout container;
        final EditText input;

        SearchBar(LinearLayout container, EditText input) {
            this.container = container;
            this.input = input;
        }
    }

    static SearchBar createSearchBar(Context context, AtlasTheme.Palette palette, String hint,
                                     int editId, Consumer<String> onQuery) {
        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(AtlasTheme.inputDrawable(context, 18, palette));
        bar.setPadding(Ui.dp(context, 16), 0, Ui.dp(context, 8), 0);

        ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.ic_search);
        icon.setImageTintList(ColorStateList.valueOf(palette.textMuted));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(Ui.dp(context, 20), Ui.dp(context, 20));
        iconParams.rightMargin = Ui.dp(context, 12);
        bar.addView(icon, iconParams);

        EditText input = new EditText(context);
        if (editId != View.NO_ID) input.setId(editId);
        input.setSingleLine(true);
        input.setHint(hint);
        input.setTextColor(palette.text);
        input.setHintTextColor(palette.textMuted);
        input.setTextSize(16);
        input.setBackground(null);
        input.setPadding(0, 0, 0, 0);
        input.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(input, new LinearLayout.LayoutParams(0, -1, 1));

        Button clear = new Button(context);
        clear.setText("×");
        clear.setContentDescription("Очистить поиск");
        clear.setTextColor(palette.textMuted);
        clear.setTextSize(19);
        clear.setTypeface(null, Typeface.BOLD);
        clear.setIncludeFontPadding(false);
        clear.setPadding(0, 0, 0, 0);
        clear.setMinimumWidth(0);
        clear.setMinWidth(0);
        clear.setMinimumHeight(0);
        clear.setMinHeight(0);
        clear.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.ripple),
                null, Ui.rounded(Color.WHITE, Ui.dp(context, 19))));
        clear.setVisibility(View.GONE);
        clear.setOnClickListener(v -> input.setText(""));
        bar.addView(clear, new LinearLayout.LayoutParams(Ui.dp(context, 38), Ui.dp(context, 38)));

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                clear.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);
                onQuery.accept(s.toString());
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        return new SearchBar(bar, input);
    }

    static Button createCloseButton(Context context, AtlasTheme.Palette palette,
                                    String contentDescription, Runnable onClick) {
        Button close = new Button(context);
        close.setText("×");
        close.setContentDescription(contentDescription);
        close.setTextColor(palette.text);
        close.setTextSize(20);
        close.setTypeface(null, Typeface.BOLD);
        close.setIncludeFontPadding(false);
        close.setPadding(0, 0, 0, 0);
        close.setMinimumWidth(0);
        close.setMinWidth(0);
        close.setMinimumHeight(0);
        close.setMinHeight(0);
        close.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.ripple),
                AtlasTheme.inputDrawable(context, 24, palette), null));
        close.setOnClickListener(v -> onClick.run());
        return close;
    }

    static GridView createAppsGrid(Context context) {
        GridView grid = new GridView(context);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(Ui.dp(context, ICON_DP + 56));
        grid.setHorizontalSpacing(Ui.dp(context, 8));
        grid.setVerticalSpacing(Ui.dp(context, 8));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalScrollBarEnabled(false);
        grid.setClipToPadding(false);
        grid.setPadding(0, Ui.dp(context, 4), 0, Ui.dp(context, 16));
        grid.setVerticalFadingEdgeEnabled(true);
        grid.setFadingEdgeLength(Ui.dp(context, 20));
        return grid;
    }

    static View createAppTile(Context context, AtlasTheme.Palette palette, HomeActivity.AppEntry app,
                              int iconShape, int iconDp) {
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        tile.setPadding(Ui.dp(context, 6), Ui.dp(context, 10), Ui.dp(context, 6), Ui.dp(context, 8));
        tile.setBackground(new RippleDrawable(ColorStateList.valueOf(palette.ripple),
                null, Ui.rounded(Color.WHITE, Ui.dp(context, 20))));

        ImageView icon = new ImageView(context);
        icon.setImageDrawable(DesktopShortcuts.cloneDrawable(app.icon));
        icon.setScaleType(iconShape != DesktopShortcuts.SHAPE_ORIGINAL
                ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
        DesktopShortcuts.applyIconShape(icon, iconShape);
        tile.addView(icon, new LinearLayout.LayoutParams(Ui.dp(context, iconDp), Ui.dp(context, iconDp)));

        TextView title = label(context, app.label, 13.5f, palette.text, false);
        title.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        title.setMaxLines(2);
        title.setIncludeFontPadding(false);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(-1, Ui.dp(context, 36));
        labelParams.topMargin = Ui.dp(context, 8);
        tile.addView(title, labelParams);
        tile.setContentDescription(app.label);
        return tile;
    }

    static TextView createEmptyLabel(Context context, AtlasTheme.Palette palette, String text) {
        TextView view = label(context, text, 16, palette.textMuted, false);
        view.setGravity(Gravity.CENTER);
        view.setVisibility(View.GONE);
        return view;
    }

    static int overlayWidth(Context context) {
        return Math.min(context.getResources().getDisplayMetrics().widthPixels - Ui.dp(context, 32),
                Ui.dp(context, 1120));
    }

    static int overlayHeight(Context context) {
        return Math.min(context.getResources().getDisplayMetrics().heightPixels - Ui.dp(context, 64),
                Ui.dp(context, 1360));
    }

    static void styleOverlayWindow(Window window, Context context) {
        if (window == null) return;
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(0.44f);
        window.setLayout(overlayWidth(context), overlayHeight(context));
    }

    private static TextView label(Context context, String value, float sizeSp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(sizeSp);
        if (bold) view.setTypeface(null, Typeface.BOLD);
        return view;
    }

    private int dp(int value) { return Ui.dp(this, value); }
}
