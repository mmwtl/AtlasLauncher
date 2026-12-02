# API синхронизации тем AtlasLauncher / AtlasLauncher Theme Sync API

Документ описывает открытый протокол (v3), по которому сторонние виджеты и приложения могут получать активную цветовую тему, готовые цвета палитры, режим день/ночь и параметры карточек из `AtlasLauncher`.

This document describes the public protocol (v3) that third-party widgets and apps can use to read the active colour theme, resolved palette tokens, day/night mode, and card styling from `AtlasLauncher`.

---

## Обзор / Overview

**RU:** Вместо жёсткой привязки к `theme_id` сторонним виджетам рекомендуется использовать **готовые цветовые токены** (`color_*`, `effective_opacity`, `card_radius_dp`). Тогда при добавлении новых тем или ручного выбора цветов в будущих версиях `AtlasLauncher` виджет подхватит их автоматически без обновления своего кода.

**EN:** Instead of hardcoding palettes by `theme_id`, third-party widgets should consume the **resolved colour tokens** (`color_*`, `effective_opacity`, `card_radius_dp`). This keeps widgets forward-compatible with new built-in themes and future custom user colours in `AtlasLauncher`.

---

## Каналы доставки / Delivery Channels

### 1. `AppWidgetOptions` (рекомендуется для `AppWidget` / recommended for `AppWidget`)

**RU:** `AtlasLauncher` автоматически записывает токены текущей темы в `AppWidgetOptions` каждого виджета на рабочем столе (при размещении, пересоздании, изменении темы и смене системного день/ночь в режиме «Авто»). Ключи имеют префикс `atlas_theme_`.
- Будит обычный `AppWidgetProvider` через `onAppWidgetOptionsChanged(...)` без фонового сервиса.
- Не требует `<queries>` в `AndroidManifest.xml` (Android 11+).

**EN:** `AtlasLauncher` writes the active theme tokens into each hosted widget's `AppWidgetOptions` (on placement, recreation, theme change, and system day/night change in Auto mode). Keys are prefixed with `atlas_theme_`.
- Wakes up a regular `AppWidgetProvider` via `onAppWidgetOptionsChanged(...)` with no foreground service required.
- Does not require `<queries>` in `AndroidManifest.xml` (Android 11+).

### 2. Read-only `ContentProvider` (для сервисов, оверлеев и экранов настроек / for services, overlays, and settings)

Провайдер открыт для чтения сторонним приложениям без специального разрешения или общей подписи APK.

Third-party apps can read the provider without a special permission or a shared signing key.

- Authority: `com.geely.atlaslauncher.theme`
- URI:
  - `content://com.geely.atlaslauncher.theme/current` — текущая активная палитра / current active palette
  - `content://com.geely.atlaslauncher.theme/day` — дневная палитра / day palette
  - `content://com.geely.atlaslauncher.theme/night` — ночная палитра / night palette
- `ContentResolver.call(uri, "getTheme", arg, null)` — возвращает `Bundle` с теми же ключами (`arg`: `null` / `"current"`, `"day"` или `"night"`).
- `ContentObserver` на `content://com.geely.atlaslauncher.theme/current` получает `onChange` при любом изменении темы.

**Android 11+ (`targetSdk >= 30`):** добавьте в `AndroidManifest.xml` / add to `AndroidManifest.xml`:

```xml
<queries>
    <provider android:authorities="com.geely.atlaslauncher.theme" />
</queries>
```

### 3. Явный Broadcast / Explicit Broadcast (`ACTION_THEME_CHANGED`)

- Action: `com.geely.atlaslauncher.action.THEME_CHANGED`
**RU:** Если приложению нужны уведомления, объявите в манифесте экспортированный `<receiver>` с этим action в `<intent-filter>`. Лаунчер находит такие приложения и отправляет сигнал каждому пакету. В `onReceive()` проверьте action и перечитайте палитру из `ContentProvider` (пример ниже). Лаунчер прикладывает поля v3 к сообщению, но такой же сигнал может отправить другое приложение. Источником цветов для отрисовки служит ответ провайдера.

**EN:** To receive notifications, declare an exported receiver with this action in its manifest intent filter. The launcher discovers matching apps and sends the signal to each package. In `onReceive()`, check the action and read the palette from the content provider as shown below. The launcher includes the v3 fields in the intent extras, but another app can send the same action. Use the provider response as the source of colours.

---

## Поля протокола v3 / Protocol v3 Fields

В `AppWidgetOptions` к каждому имени ключа добавляется префикс `atlas_theme_` (например, `atlas_theme_color_surface`). В `ContentProvider` (`Cursor` / `call("getTheme")`) и `ACTION_THEME_CHANGED` используются имена без префикса.

In `AppWidgetOptions`, every key is prefixed with `atlas_theme_` (e.g. `atlas_theme_color_surface`). `ContentProvider` (`Cursor` / `call("getTheme")`) and `ACTION_THEME_CHANGED` use the unprefixed names below.

| Ключ / Key | Тип / Type | Описание (RU) | Description (EN) |
| --- | --- | --- | --- |
| `version` | `int` | Версия протокола (`3`) | Protocol version (`3`) |
| `theme_id` | `String` | ID активной темы (`"atlas"`, `"cobalt"`, …) | Active theme ID (`"atlas"`, `"cobalt"`, …) |
| `theme_id_day` | `String` | ID дневной темы | Day theme ID |
| `theme_id_night` | `String` | ID ночной темы | Night theme ID |
| `theme_mode` | `int` | `0` = авто, `1` = день, `2` = ночь | `0` = auto, `1` = day, `2` = night |
| `is_night` | `boolean` (`0`/`1` в `Cursor`) | Итоговый активный режим: ночь (`true`) или день (`false`) | Effective active mode: night (`true`) or day (`false`) |
| `widget_opacity` | `int` | Настройка прозрачности: `-1` (по теме) или `0..100` | Configured opacity: `-1` (by theme) or `0..100` |
| `widget_opacity_day` | `int` | Настройка прозрачности для дня (`-1` или `0..100`) | Configured day opacity (`-1` or `0..100`) |
| `widget_opacity_night` | `int` | Настройка прозрачности для ночи (`-1` или `0..100`) | Configured night opacity (`-1` or `0..100`) |
| `effective_opacity` | `int` | Итоговая прозрачность карточки `0..100` | Resolved card opacity `0..100` |
| `card_radius_dp` | `int` | Рекомендуемый радиус скругления карточки в dp (`24`) | Recommended card corner radius in dp (`24`) |
| `color_surface` | `int` (ARGB) | Непрозрачный фон карточки (альфу применять из `effective_opacity`) | Opaque card surface (apply `effective_opacity` as alpha) |
| `color_surface_raised` | `int` (ARGB) | Вложенная плитка / кнопка на карточке | Raised tile / button surface inside the card |
| `color_tile_off` | `int` (ARGB) | Фон выключенной плитки | Inactive tile background |
| `color_stroke` | `int` (ARGB) | Контур карточки (уже с альфой; `0`, если контура нет) | Card border stroke (pre-multiplied alpha; `0` if none) |
| `color_text_primary` | `int` (ARGB) | Основной текст (контрастен к `color_surface`) | Primary text (contrasts with `color_surface`) |
| `color_text_secondary` | `int` (ARGB) | Вторичный текст | Secondary / muted text |
| `color_accent` | `int` (ARGB) | Основной акцентный цвет | Primary accent colour |
| `color_media_accent` | `int` (ARGB) | Акцент для медиаэлементов | Media accent colour |
| `color_soft_tile` | `int` (ARGB) | Мягкая подсветка активной плитки | Soft active tile fill |
| `color_soft_content` | `int` (ARGB) | Текст/иконка поверх `color_soft_tile` | Content colour on `color_soft_tile` |
| `color_on_accent` | `int` (ARGB) | Текст/иконка поверх `color_accent` | Content colour on `color_accent` |
| `color_ripple` | `int` (ARGB) | Цвет нажатия (ripple) | Touch ripple colour |

---

## Пример для `AppWidgetProvider` / `AppWidgetProvider` Example

```java
@Override
public void onUpdate(Context context, AppWidgetManager mgr, int[] appWidgetIds) {
    for (int id : appWidgetIds) {
        renderWidget(context, mgr, id, mgr.getAppWidgetOptions(id));
    }
}

@Override
public void onAppWidgetOptionsChanged(
        Context context, AppWidgetManager mgr, int appWidgetId, Bundle options) {
    renderWidget(context, mgr, appWidgetId, options);
}

private void renderWidget(
        Context context, AppWidgetManager mgr, int appWidgetId, Bundle options) {
    if (options != null && options.getInt("atlas_theme_version", 0) >= 3) {
        int surface = options.getInt("atlas_theme_color_surface", 0xFF232528);
        int text = options.getInt("atlas_theme_color_text_primary", 0xFFF1F2F4);
        int accent = options.getInt("atlas_theme_color_accent", 0xFF7893A0);
        int stroke = options.getInt("atlas_theme_color_stroke", 0);
        int opacity = options.getInt("atlas_theme_effective_opacity", 100);
        int radiusDp = options.getInt("atlas_theme_card_radius_dp", 24);
        int cardFill = (surface & 0x00FFFFFF) | (Math.round(opacity * 255f / 100f) << 24);
        // Draw card with cardFill, stroke, radiusDp, text, accent...
    } else {
        // Fallback to your own day/night theme when hosted outside AtlasLauncher.
    }
}
```

## Пример чтения через `ContentProvider` / `ContentProvider` Example

```java
Uri uri = Uri.parse("content://com.geely.atlaslauncher.theme/current");
Bundle theme = context.getContentResolver().call(uri, "getTheme", null, null);
if (theme != null && theme.getInt("version", 0) >= 3) {
    int surface = theme.getInt("color_surface");
    int text = theme.getInt("color_text_primary");
    int accent = theme.getInt("color_accent");
    int opacity = theme.getInt("effective_opacity", 100);
}
```
