package com.mmwtl.atlaslauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;

import android.content.SharedPreferences;

import com.mmwtl.bars.BarOptions;
import com.mmwtl.bars.LauncherTrace;

import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

public class SystemUiBarsConfigTest {
    @Test
    public void binderFollowsBothStartupModesUnlessExplicitlySet() {
        assertFalse(SystemUiBarsConfig.emulateBinder(prefs, false));
        assertTrue(SystemUiBarsConfig.emulateBinder(prefs, true));
        values.put(SystemUiBarsConfig.AUTO_ENABLE, true);
        assertTrue(SystemUiBarsConfig.emulateBinder(prefs, false));
        values.put(LauncherTrace.EMULATE, false);
        assertFalse(SystemUiBarsConfig.emulateBinder(prefs, false));
        values.clear();
        values.put(LauncherTrace.EMULATE, false);
        assertFalse(SystemUiBarsConfig.emulateBinder(prefs, true));
        values.put(LauncherTrace.EMULATE, true);
        assertTrue(SystemUiBarsConfig.emulateBinder(prefs, false));
    }

    @Test
    public void launcherOptionsAreOffWithoutStartupAndExposedToSystemUi() {
        for (String key : new String[]{LauncherTrace.EMULATE, LauncherTrace.LOG}) {
            assertFalse(SystemUiBarsConfig.isEnabled(null, key));
            assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.BOOL_KEYS).contains(key));
        }
    }

    private final Map<String, Object> values = new HashMap<>();
    private final SharedPreferences prefs = (SharedPreferences) Proxy.newProxyInstance(
            SharedPreferences.class.getClassLoader(), new Class<?>[]{SharedPreferences.class},
            (proxy, method, args) -> {
                if ("contains".equals(method.getName())) return values.containsKey(args[0]);
                if ("edit".equals(method.getName())) {
                    return Proxy.newProxyInstance(SharedPreferences.Editor.class.getClassLoader(),
                            new Class<?>[]{SharedPreferences.Editor.class}, (editor, operation, keys) -> {
                                if ("apply".equals(operation.getName())) return null;
                                values.put((String) keys[0], keys[1]);
                                return editor;
                            });
                }
                return values.getOrDefault(args[0], args[1]);
            });

    @Test
    public void roundingIsSharedAndRelativeToEachBlockHeight() {
        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.INT_KEYS).contains(BarOptions.ROUNDING));
        assertEquals(75, SystemUiBarsConfig.getInt(prefs, BarOptions.ROUNDING));
        values.put(BarOptions.ROUNDING, -5);
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.ROUNDING));
        values.put(BarOptions.ROUNDING, 105);
        assertEquals(100, SystemUiBarsConfig.getInt(prefs, BarOptions.ROUNDING));
        assertEquals(0f, BarOptions.backdropRadius(56, 0), 0f);
        assertEquals(14f, BarOptions.backdropRadius(56, 50), 0f);
        assertEquals(21f, BarOptions.backdropRadius(84, 50), 0f);
        assertEquals(42f, BarOptions.backdropRadius(84, 100), 0f);
    }

    @Test
    public void backdropsHaveIndependentSettingsAndPreserveVehicleDefaults() {
        for (BarOptions.Backdrop group : BarOptions.Backdrop.values()) {
            assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.BOOL_KEYS).contains(group.enabled));
            assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.INT_KEYS).contains(group.transparency));
            assertEquals(group == BarOptions.Backdrop.FUEL, SystemUiBarsConfig.isEnabled(prefs, group.enabled));
            int initial = group == BarOptions.Backdrop.FUEL ? 0 : group == BarOptions.Backdrop.HEATING ? 85 : 35;
            assertEquals(initial, SystemUiBarsConfig.getInt(prefs, group.transparency));
            values.put(group.transparency, 150);
            assertEquals(100, SystemUiBarsConfig.getInt(prefs, group.transparency));
            values.put(group.transparency, -5);
            assertEquals(0, SystemUiBarsConfig.getInt(prefs, group.transparency));
        }
        assertEquals(BarOptions.Backdrop.CONNECTIONS, BarOptions.Backdrop.forItem("gps"));
        assertEquals(BarOptions.Backdrop.CONNECTIONS, BarOptions.Backdrop.forItem("wifi"));
        assertEquals(BarOptions.Backdrop.PROJECTION, BarOptions.Backdrop.forItem("android_auto"));
        assertEquals(BarOptions.Backdrop.PROJECTION, BarOptions.Backdrop.forItem("carplay"));
    }

    @Test
    public void vehicleGroupsPreserveFirstEnabledPositionAndSelection() {
        values.put(SystemUiBarsConfig.TOP_ORDER,
                "clock,indoor,front_air,@center,media,driver_heat,@right,@divider22,ambient,wheel_heat");
        values.put(BarOptions.vehicle("ambient"), true);
        values.put(BarOptions.vehicle("driver_heat"), true);
        values.put(BarOptions.vehicle("wheel_heat"), true);
        SystemUiBarsConfig.migrateVehicleGroups(prefs);
        assertEquals("clock,@center,media,heating,@right,@divider22,temperature", values.get(SystemUiBarsConfig.TOP_ORDER));
        assertTrue(SystemUiBarsConfig.getOrder(prefs, SystemUiBarsConfig.TOP_ORDER,
                SystemUiBarsConfig.DEFAULT_TOP_ORDER).contains("@divider22"));
        assertTrue(SystemUiBarsConfig.isEnabled(prefs, BarOptions.vehicle("temperature")));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.vehicle("indoor")));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.vehicle("front_air")));
        values.put(BarOptions.vehicle("heating"), false);
        SystemUiBarsConfig.migrateVehicleGroups(prefs);
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.vehicle("heating")));
        assertTrue(SystemUiBarsConfig.isEnabled(prefs, BarOptions.vehicle("driver_heat")));
    }

    @Test
    public void temperatureAndFuelHaveIndependentTextSizesAndFuelColor() {
        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.BOOL_KEYS).contains(BarOptions.FUEL_ONLY));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.FUEL_ONLY));
        values.put(BarOptions.FUEL_ONLY, true);
        assertTrue(SystemUiBarsConfig.isEnabled(prefs, BarOptions.FUEL_ONLY));
        assertEquals(100, SystemUiBarsConfig.getInt(prefs, BarOptions.TEMP_TEXT));
        assertEquals(100, SystemUiBarsConfig.getInt(prefs, BarOptions.FUEL_TEXT));
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.FUEL_COLOR));
        values.put(BarOptions.TEMP_TEXT, 180);
        values.put(BarOptions.FUEL_TEXT, 40);
        values.put(BarOptions.FUEL_COLOR, 2);
        assertEquals(150, SystemUiBarsConfig.getInt(prefs, BarOptions.TEMP_TEXT));
        assertEquals(75, SystemUiBarsConfig.getInt(prefs, BarOptions.FUEL_TEXT));
        assertEquals(2, SystemUiBarsConfig.getInt(prefs, BarOptions.FUEL_COLOR));
        assertEquals(100, SystemUiBarsConfig.getInt(prefs, BarOptions.TEXT));
        assertTrue(SystemUiBarsConfig.isEnabled(prefs, BarOptions.FUEL_BACKGROUND));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.FUEL_ICON));
        values.put(BarOptions.FUEL_COLOR, 3);
        assertEquals(3, SystemUiBarsConfig.getInt(prefs, BarOptions.FUEL_COLOR));
        values.put(BarOptions.FUEL_COLOR, 4);
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.FUEL_COLOR));
    }

    @Test
    public void heatOrderRequiresEachIndicatorOnce() {
        assertEquals("23456789", BarOptions.heatOrder("", false));
        assertEquals("23485679", BarOptions.heatOrder("23456788", true));
        assertEquals("65234789", BarOptions.heatOrder("65234789", true));
    }

    @Test
    public void stackedTimeDefaultsToCenter() {
        assertEquals(1, SystemUiBarsConfig.getInt(prefs, BarOptions.TIME_ALIGN));
        values.put(BarOptions.TIME_ALIGN, 0);
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.TIME_ALIGN));
        values.put(BarOptions.TIME_ALIGN, 3);
        assertEquals(1, SystemUiBarsConfig.getInt(prefs, BarOptions.TIME_ALIGN));
    }

    @Test
    public void heatingLayoutRespectsLegacyChoiceUntilExplicitlyChanged() {
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.HEAT_LAYOUT));
        values.put(BarOptions.HEAT_STACK, true);
        assertEquals(1, SystemUiBarsConfig.getInt(prefs, BarOptions.HEAT_LAYOUT));
        values.put(BarOptions.HEAT_LAYOUT, 2);
        assertEquals(2, SystemUiBarsConfig.getInt(prefs, BarOptions.HEAT_LAYOUT));
        values.put(BarOptions.HEAT_LAYOUT, 0);
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.HEAT_LAYOUT));
        values.put(BarOptions.HEAT_LAYOUT, 3);
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.HEAT_LAYOUT));
        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.INT_KEYS).contains(BarOptions.HEAT_ICONS));
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.HEAT_ICONS));
        values.put(BarOptions.HEAT_ICONS, 1);
        assertEquals(1, SystemUiBarsConfig.getInt(prefs, BarOptions.HEAT_ICONS));
        values.put(BarOptions.HEAT_ICONS, 2);
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.HEAT_ICONS));
    }

    @Test
    public void vehicleGroupsDefaultToHiddenWithAllReadingsSelected() {
        values.put(SystemUiBarsConfig.TOP_ORDER, "clock,@center,media,@right,wifi");
        SystemUiBarsConfig.migrateVehicleGroups(prefs);
        java.util.List<String> order = SystemUiBarsConfig.getOrder(prefs, SystemUiBarsConfig.TOP_ORDER,
                SystemUiBarsConfig.DEFAULT_TOP_ORDER);
        assertEquals("clock,temperature,heating,fuel,@center", String.join(",", order.subList(0, 5)));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.vehicle(BarOptions.FUEL)));
        assertTrue(SystemUiBarsConfig.isEnabled(prefs, BarOptions.TEMP_ICONS));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.TEMP_STACK));
        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.BOOL_KEYS).contains(BarOptions.HEAT_STACK));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.HEAT_STACK));
        values.put(BarOptions.HEAT_STACK, true);
        assertTrue(SystemUiBarsConfig.isEnabled(prefs, BarOptions.HEAT_STACK));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.HEAT_BACKGROUND));
        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.INT_KEYS).contains(BarOptions.HEAT_COLOR));
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.HEAT_COLOR));
        for (int choice = 1; choice <= 3; choice++) {
            values.put(BarOptions.HEAT_COLOR, choice);
            assertEquals(choice, SystemUiBarsConfig.getInt(prefs, BarOptions.HEAT_COLOR));
        }
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.COLORS));
        values.put(BarOptions.HEAT_COLOR, 4);
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.HEAT_COLOR));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.TIME_STACK));
        assertEquals(100, SystemUiBarsConfig.getInt(prefs, BarOptions.CLOCK_TEXT));
        assertEquals(100, SystemUiBarsConfig.getInt(prefs, BarOptions.DATE_TEXT));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.vehicle("temperature")));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.vehicle("heating")));
        for (String id : BarOptions.VEHICLE) {
            assertFalse(order.contains(id));
            String key = BarOptions.vehicle(id);
            assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.BOOL_KEYS).contains(key));
            assertTrue(SystemUiBarsConfig.isEnabled(prefs, key));
        }
        for (String id : BarOptions.ACTIONS) {
            assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.STRING_KEYS).contains(BarOptions.icon(id)));
        }
        assertEquals(100, SystemUiBarsConfig.getInt(prefs, BarOptions.ZONES));
        assertEquals(100, SystemUiBarsConfig.getInt(prefs, BarOptions.TEXT));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.GPS_COUNT));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.WPC_PIN));
        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.BOOL_KEYS).contains(BarOptions.WPC_PIN));
        values.put(BarOptions.WPC_PIN, true);
        assertTrue(SystemUiBarsConfig.isEnabled(prefs, BarOptions.WPC_PIN));
        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.INT_KEYS).contains(BarOptions.HIDE_DELAY));
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.HIDE_DELAY));
        values.put(BarOptions.HIDE_DELAY, 7);
        assertEquals(7, SystemUiBarsConfig.getInt(prefs, BarOptions.HIDE_DELAY));
        values.put(BarOptions.HIDE_DELAY, 12);
        assertEquals(10, SystemUiBarsConfig.getInt(prefs, BarOptions.HIDE_DELAY));
        values.put(BarOptions.HIDE_DELAY, 13);
        assertEquals(15, SystemUiBarsConfig.getInt(prefs, BarOptions.HIDE_DELAY));
        values.put(BarOptions.HIDE_DELAY, 20);
        assertEquals(20, SystemUiBarsConfig.getInt(prefs, BarOptions.HIDE_DELAY));
        values.put(BarOptions.HIDE_DELAY, 25);
        assertEquals(25, SystemUiBarsConfig.getInt(prefs, BarOptions.HIDE_DELAY));
        values.put(BarOptions.HIDE_DELAY, 30);
        assertEquals(30, SystemUiBarsConfig.getInt(prefs, BarOptions.HIDE_DELAY));
        values.put(BarOptions.HIDE_DELAY, 99);
        assertEquals(BarOptions.MAX_HIDE_DELAY, SystemUiBarsConfig.getInt(prefs, BarOptions.HIDE_DELAY));
        values.put(BarOptions.HIDE_DELAY, BarOptions.HIDE_DELAY_NEVER);
        assertEquals(BarOptions.HIDE_DELAY_NEVER, SystemUiBarsConfig.getInt(prefs, BarOptions.HIDE_DELAY));
        assertEquals(BarOptions.HIDE_DELAY_VALUES.length - 1, BarOptions.hideDelayIndex(BarOptions.HIDE_DELAY_NEVER));
        values.put(BarOptions.HIDE_DELAY, -3);
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.HIDE_DELAY));
        assertEquals(0, BarOptions.hideDelayIndex(0));

        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.INT_KEYS).contains(BarOptions.BOTTOM_TEMP_STYLE));
        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.INT_KEYS).contains(BarOptions.BOTTOM_TEMP_SPACING));
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.BOTTOM_TEMP_STYLE));
        assertEquals(100, SystemUiBarsConfig.getInt(prefs, BarOptions.BOTTOM_TEMP_SPACING));
        values.put(BarOptions.BOTTOM_TEMP_STYLE, 1);
        assertEquals(1, SystemUiBarsConfig.getInt(prefs, BarOptions.BOTTOM_TEMP_STYLE));
        values.put(BarOptions.BOTTOM_TEMP_STYLE, 2);
        assertEquals(2, SystemUiBarsConfig.getInt(prefs, BarOptions.BOTTOM_TEMP_STYLE));
        values.put(BarOptions.BOTTOM_TEMP_STYLE, 7);
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.BOTTOM_TEMP_STYLE));
        values.put(BarOptions.BOTTOM_TEMP_SPACING, 35);
        assertEquals(35, SystemUiBarsConfig.getInt(prefs, BarOptions.BOTTOM_TEMP_SPACING));
        values.put(BarOptions.BOTTOM_TEMP_SPACING, -10);
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.BOTTOM_TEMP_SPACING));
        values.put(BarOptions.BOTTOM_TEMP_SPACING, 150);
        assertEquals(100, SystemUiBarsConfig.getInt(prefs, BarOptions.BOTTOM_TEMP_SPACING));
    }

    @Test
    public void sourceColorsFollowIndicatorsUnlessOverridden() {
        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.INT_KEYS).contains(BarOptions.MEDIA_COLOR));
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.MEDIA_COLOR));
        for (int mode = 0; mode <= 2; mode++) {
            assertEquals(mode, BarOptions.mediaColorMode(0, mode));
            assertEquals(0, BarOptions.mediaColorMode(1, mode));
            assertEquals(2, BarOptions.mediaColorMode(2, mode));
        }
        values.put(BarOptions.MEDIA_COLOR, 99);
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.MEDIA_COLOR));
    }

    @Test
    public void explicitMediaIconOverridesLegacyCoverAndValuesAreBounded() {
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.MEDIA_ICON));
        values.put(SystemUiBarsConfig.MEDIA_COVER, true);
        assertEquals(1, SystemUiBarsConfig.getInt(prefs, BarOptions.MEDIA_ICON));
        values.put(BarOptions.MEDIA_ICON, 0);
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, BarOptions.MEDIA_ICON));
        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.BOOL_KEYS).contains(BarOptions.ONLINE_APP_ICON));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.ONLINE_APP_ICON));
        values.put(BarOptions.ONLINE_APP_ICON, true);
        values.put(BarOptions.MEDIA_ICON, 3);
        assertTrue(SystemUiBarsConfig.isEnabled(prefs, BarOptions.ONLINE_APP_ICON));
        assertEquals(3, SystemUiBarsConfig.getInt(prefs, BarOptions.MEDIA_ICON));
        values.put(BarOptions.COLORS, 99);
        values.put(BarOptions.TEXT, 0);
        values.put(BarOptions.MEDIA_TRANSPARENCY, 170);
        assertEquals(2, SystemUiBarsConfig.getInt(prefs, BarOptions.COLORS));
        assertEquals(75, SystemUiBarsConfig.getInt(prefs, BarOptions.TEXT));
        assertEquals(100, SystemUiBarsConfig.getInt(prefs, BarOptions.MEDIA_TRANSPARENCY));
    }

    @Test
    public void androidAutoBluetoothRequiresOptInAndKeepsSelectedPhone() {
        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.BOOL_KEYS).contains(BarOptions.AA_BT_AUTO));
        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.STRING_KEYS).contains(BarOptions.AA_BT_PHONE));
        assertEquals("", SystemUiBarsConfig.getTarget(prefs, BarOptions.AA_BT_PHONE));
        values.put(BarOptions.AA_BT_PHONE, "02:00:00:00:00:01");
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.AA_BT_AUTO));
        values.put(BarOptions.AA_BT_AUTO, true);
        assertTrue(SystemUiBarsConfig.isEnabled(prefs, BarOptions.AA_BT_AUTO));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, BarOptions.AA_NO_UI));
        assertEquals("02:00:00:00:00:01", SystemUiBarsConfig.getTarget(prefs, BarOptions.AA_BT_PHONE));
    }

    @Test
    public void androidAutoNoUiIsOptInAndIndependentOfIcon() {
        String key = BarOptions.AA_NO_UI;
        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.BOOL_KEYS).contains(key));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, key));
        values.put(key, true);
        values.put(SystemUiBarsConfig.TOP_ANDROID_AUTO, false);
        assertTrue(SystemUiBarsConfig.isEnabled(prefs, key));
    }

    @Test
    public void carPlayUsbAutoIsOptInAndIndependentOfIcon() {
        String key = SystemUiBarsConfig.CARPLAY_USB_AUTO;
        assertTrue(java.util.Arrays.asList(SystemUiBarsConfig.BOOL_KEYS).contains(key));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, key));
        values.put(key, true);
        values.put(SystemUiBarsConfig.TOP_CARPLAY, false);
        assertTrue(SystemUiBarsConfig.isEnabled(prefs, key));
    }

    @Test
    public void mediaPillDefaultsToOneLineAndScalesIndependently() {
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, SystemUiBarsConfig.MEDIA_COVER));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, SystemUiBarsConfig.MEDIA_TWO_LINES));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, SystemUiBarsConfig.MEDIA_CENTER));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, SystemUiBarsConfig.MEDIA_MARQUEE));
        assertFalse(SystemUiBarsConfig.isEnabled(prefs, SystemUiBarsConfig.BOTTOM_VOLUME_COMPACT));
        values.put(SystemUiBarsConfig.TOP_SCALE_PCT, 125);
        assertEquals(100, SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.MEDIA_TEXT_PCT));
        values.put(SystemUiBarsConfig.MEDIA_TEXT_PCT, 10);
        assertEquals(75, SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.MEDIA_TEXT_PCT));
        values.put(SystemUiBarsConfig.MEDIA_TEXT_PCT, 200);
        assertEquals(150, SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.MEDIA_TEXT_PCT));
        assertEquals(125, SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.TOP_SCALE_PCT));
    }

    @Test
    public void automaticInsetIsIndependentOfLegacyAppearance() {
        assertTrue(SystemUiBarsConfig.isEnabled(prefs, SystemUiBarsConfig.AUTO_INSET));
        assertEquals(60, SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.TOP_TRANSPARENCY));
        values.put(SystemUiBarsConfig.EDGE_TO_EDGE, false);
        assertTrue(SystemUiBarsConfig.isEnabled(prefs, SystemUiBarsConfig.AUTO_INSET));
        assertEquals(10, SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_TRANSPARENCY));
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.TOP_THEME));
    }

    @Test
    public void panelsKeepSeparateThemeAndTransparencyWithinBounds() {
        values.put(SystemUiBarsConfig.TOP_THEME, SystemUiBarsConfig.THEME_ATLAS);
        values.put(SystemUiBarsConfig.BOTTOM_THEME, 3); // Legacy "window" mode maps to default neutral (0)
        values.put(SystemUiBarsConfig.TOP_TRANSPARENCY, -5);
        values.put(SystemUiBarsConfig.BOTTOM_TRANSPARENCY, 105);
        assertEquals(1, SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.TOP_THEME));
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_THEME));
        values.put(SystemUiBarsConfig.BOTTOM_THEME, 2); // Legacy "OneOS" mode maps to default neutral (0)
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_THEME));
        assertEquals(0, SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.TOP_TRANSPARENCY));
        assertEquals(100, SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_TRANSPARENCY));
    }

    @Test
    public void bottomHandleStyleDefaultsToLineAndClampsInvalidValues() {
        assertEquals(SystemUiBarsConfig.HANDLE_LINE,
                SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HANDLE_STYLE));
        values.put(SystemUiBarsConfig.BOTTOM_HANDLE_STYLE, SystemUiBarsConfig.HANDLE_THIN);
        assertEquals(SystemUiBarsConfig.HANDLE_THIN,
                SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HANDLE_STYLE));
        values.put(SystemUiBarsConfig.BOTTOM_HANDLE_STYLE, SystemUiBarsConfig.HANDLE_DOT);
        assertEquals(SystemUiBarsConfig.HANDLE_DOT,
                SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HANDLE_STYLE));
        values.put(SystemUiBarsConfig.BOTTOM_HANDLE_STYLE, SystemUiBarsConfig.HANDLE_HIDDEN);
        assertEquals(SystemUiBarsConfig.HANDLE_HIDDEN,
                SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HANDLE_STYLE));
        values.put(SystemUiBarsConfig.BOTTOM_HANDLE_STYLE, -1);
        assertEquals(SystemUiBarsConfig.HANDLE_LINE,
                SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HANDLE_STYLE));
        values.put(SystemUiBarsConfig.BOTTOM_HANDLE_STYLE, 99);
        assertEquals(SystemUiBarsConfig.HANDLE_LINE,
                SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HANDLE_STYLE));
    }

    @Test
    public void bottomHideModeAndPackagesNormalizeCleanly() {
        assertEquals(SystemUiBarsConfig.HIDE_SELECTED,
                SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HIDE_MODE));
        values.put(SystemUiBarsConfig.BOTTOM_HIDE_MODE, SystemUiBarsConfig.HIDE_ALL_APPS);
        assertEquals(SystemUiBarsConfig.HIDE_ALL_APPS,
                SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HIDE_MODE));
        values.put(SystemUiBarsConfig.BOTTOM_HIDE_MODE, -1);
        assertEquals(SystemUiBarsConfig.HIDE_SELECTED,
                SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HIDE_MODE));
        values.put(SystemUiBarsConfig.BOTTOM_HIDE_MODE, 7);
        assertEquals(SystemUiBarsConfig.HIDE_SELECTED,
                SystemUiBarsConfig.getInt(prefs, SystemUiBarsConfig.BOTTOM_HIDE_MODE));

        java.util.Set<String> parsed = SystemUiBarsConfig.parsePackageSet(" com.b , , com.a,com.b ");
        assertEquals("com.a,com.b", SystemUiBarsConfig.serializePackageSet(parsed));
        assertTrue(SystemUiBarsConfig.parsePackageSet("").isEmpty());
        assertEquals("", SystemUiBarsConfig.serializePackageSet(java.util.Collections.emptyList()));
    }
}
