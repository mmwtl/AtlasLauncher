package com.mmwtl.atlaslauncher;

import com.mmwtl.atlaslauncher.SystemUiBarsController.StartupGate;
import com.mmwtl.bars.BarOrder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SystemUiBarsControllerTest {
    @Test
    public void removesGlobalFullImmersionButKeepsPackageRules() {
        assertEquals("", SystemUiBarsController.withoutForcedNavigation("immersive.full=*"));
        String remaining = "immersive.full=*,-app:immersive.status=other";
        assertEquals(remaining, SystemUiBarsController.withoutForcedNavigation(
                "immersive.navigation=*:" + remaining + ":immersive.full=*"));
    }

    @Test
    public void removesOnlyGlobalForcedNavigation() {
        assertEquals("", SystemUiBarsController.withoutForcedNavigation("immersive.navigation=*"));
        assertEquals("immersive.status=*:immersive.navigation=app",
                SystemUiBarsController.withoutForcedNavigation(
                        "immersive.status=*:immersive.navigation=*:immersive.navigation=app"));
        String excluded = "immersive.navigation=*,-app:immersive.full=other";
        assertEquals(excluded, SystemUiBarsController.withoutForcedNavigation(excluded));
    }


    @Test
    public void pauseRedirectOnlyWhileCustomBarsAreConfirmed() {
        SystemUiBarsController.Snapshot bars = new SystemUiBarsController.Snapshot(SystemUiBarsController.State.UNKNOWN, "");
        assertFalse(bars.customActive);
        for (boolean active : new boolean[]{false, true, false}) {
            bars = new SystemUiBarsController.Snapshot(active ? SystemUiBarsController.State.ON
                    : SystemUiBarsController.State.OFF, "", bars.customActive);
            assertEquals(active, bars.customActive);
            bars = new SystemUiBarsController.Snapshot(SystemUiBarsController.State.BUSY, "", bars.customActive);
            assertEquals(active, bars.customActive);
            bars = new SystemUiBarsController.Snapshot(SystemUiBarsController.State.ERROR, "", bars.customActive);
            assertEquals(active, bars.customActive);
        }
    }

    @Test
    public void parsesProcMountsOutputAccurately() {
        String mounted = "/dev/block/dm-0 /system ext4 ro,seclabel,relatime 0 0\n"
                + "/dev/block/by-name/userdata /system/priv-app/oneOS_SystemUIPlugin/oneOS_SystemUIPlugin.apk ext4 rw,seclabel 0 0\n"
                + "/dev/block/by-name/userdata /system/priv-app/oneOS_SystemUIPlugin/oat ext4 rw,seclabel 0 0\n";
        assertTrue(SystemUiBarsController.isMountedFromProcMounts(mounted));

        String mountCmdFormat = "/dev/block/by-name/userdata on /system/priv-app/oneOS_SystemUIPlugin/oneOS_SystemUIPlugin.apk type ext4 (rw)\n";
        assertTrue(SystemUiBarsController.isMountedFromProcMounts(mountCmdFormat));

        String unmounted = "/dev/block/dm-0 /system ext4 ro,seclabel,relatime 0 0\n"
                + "/dev/block/by-name/userdata /data ext4 rw,nosuid,nodev 0 0\n";
        assertFalse(SystemUiBarsController.isMountedFromProcMounts(unmounted));
        assertFalse(SystemUiBarsController.isMountedFromProcMounts(""));
        assertFalse(SystemUiBarsController.isMountedFromProcMounts(null));

        // Partial path match must not count as mounted.
        String partial = "/dev/block/dm-0 /system/priv-app/oneOS_SystemUIPlugin/oneOS_SystemUIPlugin.apk.bak ext4 rw 0 0\n";
        assertFalse(SystemUiBarsController.isMountedFromProcMounts(partial));
    }

    @Test
    public void updateOnlyRefreshesAnActiveAtlasPlugin() {
        String active = "521 26 254:16 /local/tmp/atlas_systemui_plugin.apk "
                + SystemUiBarsController.TARGET_APK_PATH + " rw - ext4 /dev/block/userdata rw";
        assertTrue(SystemUiBarsController.hasAtlasBars("other mount\n" + active));
        assertFalse(SystemUiBarsController.hasAtlasBars(active.replace("atlas_", "other_")));
        assertFalse(SystemUiBarsController.hasAtlasBars(active.replace(".apk rw", ".apk.bak rw")));
        assertFalse(SystemUiBarsController.hasAtlasBars(""));
    }

    @Test
    public void enableScriptStagesBindsAndRestartsSystemUiSafely() {
        String script = SystemUiBarsController.buildEnableScript("/data/user/0/com.geely.atlaslauncher/no_backup/atlas_systemui_plugin.apk", 10015);
        assertTrue(script.contains("'/data/user/0/com.geely.atlaslauncher/no_backup/atlas_systemui_plugin.apk'"));
        assertTrue(script.contains(SystemUiBarsController.STAGED_APK_PATH));
        assertTrue(script.contains(SystemUiBarsController.EMPTY_OAT_DIR));
        assertTrue(script.contains(SystemUiBarsController.TARGET_APK_PATH));
        assertTrue(script.contains(SystemUiBarsController.TARGET_OAT_DIR));
        assertTrue(script.contains("chmod 644"));
        assertTrue(script.contains("chmod 755"));
        assertTrue(script.contains("nsenter -t 1 -m --"));
        assertTrue(script.contains("mount --bind"));
        assertTrue(script.contains("umount -l"));
        assertTrue(script.contains(SystemUiBarsController.systemUiPidCommand(10015)));
        assertFalse("Must not use pkill -f on own command line", script.contains("pkill -f"));
        assertTrue(script.contains(SystemUiBarsController.MARKER_MOUNT_OK));
    }

    @Test
    public void disableScriptUnmountsBothPathsAndRestartsSystemUi() {
        String script = SystemUiBarsController.buildDisableScript(true, 10015);
        assertTrue(script.contains(SystemUiBarsController.TARGET_APK_PATH));
        assertTrue(script.contains(SystemUiBarsController.TARGET_OAT_DIR));
        assertTrue(script.contains("nsenter -t 1 -m --"));
        assertTrue(script.contains("umount -l \"$TAPK\""));
        assertTrue(script.contains("umount -l \"$TOAT\""));
        assertTrue(script.contains(SystemUiBarsController.MARKER_UMOUNT_OK));
        assertTrue(script.contains(SystemUiBarsController.MARKER_RESTART_UNCONFIRMED));
        assertTrue(script.contains("settings delete global atlas_raised_dock_height_px"));
        assertTrue(script.contains("ps -A -o UID,PID,NAME"));
        assertTrue(script.contains("kill $PIDS"));
    }

    @Test
    public void disableScriptSeparatesUnmountConfirmationFromSystemUiRestart() throws Exception {
        String stock = "/dev/block/system /system ext4 ro 0 0\n";
        String script = SystemUiBarsController.buildDisableScript(true, 10015).replace("/proc/mounts", "-");
        String baseStubs = "nsenter() { shift 4; \"$@\"; }; umount() { :; }; settings() { :; }; ";

        // 1. Normal kill succeeds -> unmount and restart both confirmed.
        assertDisableRestartOutcome(baseStubs
                        + "ps() { printf '1000 5414 com.android.systemui\\n10015 4261 com.android.systemui\\n'; }; "
                        + "kill() { [ \"$1\" = 4261 ]; }; ",
                script, stock, false);

        // 2. Crash-loop race: PID 4261 exits before kill (rc=1), new PID 4305 spawns -> confirmed.
        assertDisableRestartOutcomeWithTwoStagePs(baseStubs, script, stock,
                "printf '10015 4261 com.android.systemui\\n'",
                "printf '10015 4305 com.android.systemui\\n'",
                false);

        // 3. EPERM: kill fails and original PID 4261 is still alive -> unmount OK, restart unconfirmed.
        assertDisableRestartOutcome(baseStubs
                        + "ps() { printf '10015 4261 com.android.systemui\\n'; }; "
                        + "kill() { return 1; }; ",
                script, stock, true);

        // 4. Initial ps fails -> unmount OK, restart unconfirmed.
        assertDisableRestartOutcome(baseStubs + "ps() { return 1; }; kill() { return 0; }; ",
                script, stock, true);

        // 5. Initial ps returns empty output -> unmount OK, restart unconfirmed.
        assertDisableRestartOutcome(baseStubs + "ps() { :; }; kill() { return 0; }; ",
                script, stock, true);

        // 6. Kill fails and follow-up ps fails -> unmount OK, restart unconfirmed.
        assertDisableRestartOutcomeWithTwoStagePs(baseStubs, script, stock,
                "printf '10015 4261 com.android.systemui\\n'",
                "return 1",
                true);

        // 7. Only Geely Recents (UID 1000) is present -> untouched, confirmed.
        assertDisableRestartOutcome(baseStubs
                        + "ps() { printf '1000 5414 com.android.systemui\\n'; }; "
                        + "kill() { return 99; }; ",
                script, stock, false);
    }

    private static void assertDisableRestartOutcomeWithTwoStagePs(String baseStubs, String script, String mounts,
                                                                  String firstPs, String secondPs,
                                                                  boolean expectRestartUnconfirmed) throws Exception {
        java.io.File marker = java.io.File.createTempFile("atlas_ps_stage", ".flag");
        assertTrue(marker.delete());
        try {
            String path = SystemUiBarsController.shellQuote(marker.getAbsolutePath());
            String stubs = baseStubs
                    + "ps() { if [ ! -f " + path + " ]; then : > " + path + "; " + firstPs
                    + "; else " + secondPs + "; fi; }; kill() { return 1; }; ";
            assertDisableRestartOutcome(stubs, script, mounts, expectRestartUnconfirmed);
            assertTrue("Expected two ps calls across kill failure", marker.exists());
        } finally {
            //noinspection ResultOfMethodCallIgnored
            marker.delete();
        }
    }

    private static void assertDisableRestartOutcome(String stubs, String script, String mounts,
                                                    boolean expectRestartUnconfirmed) throws Exception {
        Process process = new ProcessBuilder("sh", "-c", stubs + script).start();
        try (java.io.OutputStream input = process.getOutputStream()) {
            input.write(mounts.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        assertEquals(0, process.waitFor());
        String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(output.contains(SystemUiBarsController.MARKER_UMOUNT_OK));
        assertEquals(expectRestartUnconfirmed, output.contains(SystemUiBarsController.MARKER_RESTART_UNCONFIRMED));
    }

    @Test
    public void rollbackRequiresReadableMountsAndBothPathsUnmounted() throws Exception {
        String stock = "/dev/block/system /system ext4 ro 0 0\n";
        String script = SystemUiBarsController.buildDisableScript(false, 10015);
        // Stub every device operation. Only the mount table check runs against stdin.
        String stubs = "nsenter() { shift 4; \"$@\"; }; umount() { :; }; settings() { :; }; ";
        for (String mounts : new String[]{stock, "", stock + "dev " + SystemUiBarsController.TARGET_APK_PATH
                + " ext4 rw 0 0\n", stock + "dev " + SystemUiBarsController.TARGET_OAT_DIR + " ext4 rw 0 0\n", null}) {
            String source = mounts == null ? "/dev/null/missing" : "-";
            Process process = new ProcessBuilder("sh", "-c", stubs + script.replace("/proc/mounts", source)).start();
            try (java.io.OutputStream input = process.getOutputStream()) {
                if (mounts != null) input.write(mounts.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            boolean restored = stock.equals(mounts);
            assertEquals(restored ? 0 : 1, process.waitFor());
            String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertEquals(restored ? SystemUiBarsController.MARKER_UMOUNT_OK
                    : SystemUiBarsController.MARKER_UMOUNT_FAIL, output.trim());
        }
    }

    @Test
    public void combinedDisableDefersRestartUntilInsetsAreRestored() {
        String script = SystemUiBarsController.buildDisableScript(false, 10015);
        assertTrue(script.contains("umount -l \"$TAPK\""));
        assertTrue(script.contains(SystemUiBarsController.MARKER_UMOUNT_OK));
        assertFalse(script.contains(SystemUiBarsController.MARKER_RESTART_UNCONFIRMED));
        assertFalse(script.contains("kill $PIDS"));
        assertFalse(script.contains("killall"));
    }

    @Test
    public void zygoteRestartDistinguishesConfirmationAmbiguousTransportAndExplicitFailure() throws Exception {
        assertTrue(SystemUiBarsController.executeZygoteRestart(cmd -> ""));
        assertFalse(SystemUiBarsController.executeZygoteRestart(cmd -> {
            throw new java.io.EOFException("closed");
        }));
        assertFalse(SystemUiBarsController.executeZygoteRestart(cmd -> {
            throw new java.net.SocketException("Connection reset");
        }));
        assertFalse(SystemUiBarsController.executeZygoteRestart(cmd -> {
            throw new java.net.SocketException("Broken pipe");
        }));
        assertFalse(SystemUiBarsController.executeZygoteRestart(cmd -> {
            throw new java.net.SocketTimeoutException("timed out");
        }));
        org.junit.Assert.assertThrows(java.net.ConnectException.class,
                () -> SystemUiBarsController.executeZygoteRestart(cmd -> {
                    throw new java.net.ConnectException("Connection refused");
                }));
        java.io.IOException explicit = org.junit.Assert.assertThrows(java.io.IOException.class,
                () -> SystemUiBarsController.executeZygoteRestart(cmd -> {
                    throw new java.io.IOException("Ошибка команды Telnet (код 1): Permission denied");
                }));
        assertTrue(explicit.getMessage().contains("Permission denied"));
    }

    @Test
    public void rollbackToastReportsCauseResultAndAutoEnableState() {
        assertEquals("Сбой запуска баров Atlas — выполнен откат на штатные",
                SystemUiBarsController.formatRollbackToast(true, false));
        assertEquals("Сбой запуска баров Atlas — подмена снята, перезапуск SystemUI не подтверждён",
                SystemUiBarsController.formatRollbackToast(false, false));
        assertEquals("Сбой запуска баров Atlas — выполнен откат на штатные. Автозапуск отключён",
                SystemUiBarsController.formatRollbackToast(true, true));
        assertEquals("Сбой запуска баров Atlas — подмена снята, перезапуск SystemUI не подтверждён. Автозапуск отключён",
                SystemUiBarsController.formatRollbackToast(false, true));
    }

    @Test
    public void shellQuoteEscapesSingleQuotes() {
        assertEquals("'simple/path.apk'", SystemUiBarsController.shellQuote("simple/path.apk"));
        assertEquals("'a'\"'\"'b'", SystemUiBarsController.shellQuote("a'b"));
    }

    @Test
    public void formatsFriendlyAdbConnectionErrors() {
        assertEquals("ADB недоступен (проверьте локальный ADB)",
                SystemUiBarsController.shortError(new java.net.ConnectException("ECONNREFUSED")));
        assertEquals("Таймаут подключения к ADB",
                SystemUiBarsController.shortError(new java.net.SocketTimeoutException("timed out")));
        assertEquals("Истекло время ожидания Telnet",
                SystemUiBarsController.shortError(new java.net.SocketTimeoutException("Истекло время ожидания Telnet")));
        assertEquals("adbd не поддерживает root",
                SystemUiBarsController.shortError(new java.io.IOException("adbd не поддерживает root\ndetails")));
        assertEquals("Ошибка связи",
                SystemUiBarsController.shortError(new java.io.IOException("")));
    }

    @Test
    public void buildsRootFileCommandsForAllRootMethods() {
        assertEquals("/system/bin/sh '/data/local/tmp/bars_cmd.sh'",
                SystemUiBarsController.buildRootFileCommand(
                        "/data/local/tmp/bars_cmd.sh", SystemUiBarsController.RootMethod.DIRECT));
        assertEquals("su root /system/bin/sh '/data/local/tmp/bars_cmd.sh'",
                SystemUiBarsController.buildRootFileCommand(
                        "/data/local/tmp/bars_cmd.sh", SystemUiBarsController.RootMethod.SU_ROOT));
        assertEquals("su 0 /system/bin/sh '/data/local/tmp/bars_cmd.sh'",
                SystemUiBarsController.buildRootFileCommand(
                        "/data/local/tmp/bars_cmd.sh", SystemUiBarsController.RootMethod.SU_ZERO));
        assertEquals("su -c '/system/bin/sh '\"'\"'/data/local/tmp/bars_cmd.sh'\"'\"''",
                SystemUiBarsController.buildRootFileCommand(
                        "/data/local/tmp/bars_cmd.sh", SystemUiBarsController.RootMethod.SU_DASH_C));
    }

    @Test
    public void supportsDynamicPluginApkAndOatPaths() {
        String customApk = "/system/priv-app/OneOS-SystemUIPlugin/OneOS-SystemUIPlugin.apk";
        String customOat = "/system/priv-app/OneOS-SystemUIPlugin/oat";
        assertEquals(customOat, SystemUiBarsController.oatDirForApk(customApk));
        assertEquals(SystemUiBarsController.TARGET_OAT_DIR, SystemUiBarsController.oatDirForApk(""));
        assertEquals(SystemUiBarsController.TARGET_OAT_DIR, SystemUiBarsController.oatDirForApk("relative.apk"));

        String mounts = "/dev/block/by-name/userdata " + customApk + " ext4 rw,seclabel 0 0\n";
        assertTrue(SystemUiBarsController.isMountedFromProcMounts(mounts, customApk));
        assertFalse(SystemUiBarsController.isMountedFromProcMounts(mounts, SystemUiBarsController.TARGET_APK_PATH));

        String mountInfo = "521 26 254:16 /local/tmp/atlas_systemui_plugin.apk "
                + customApk + " rw - ext4 /dev/block/userdata rw";
        assertTrue(SystemUiBarsController.hasAtlasBars(mountInfo, customApk));
        assertFalse(SystemUiBarsController.hasAtlasBars(mountInfo, SystemUiBarsController.TARGET_APK_PATH));

        String enable = SystemUiBarsController.buildEnableScript(
                "/data/user/0/com.geely.atlaslauncher/no_backup/atlas_systemui_plugin.apk",
                customApk, customOat, 10015);
        assertTrue(enable.contains(customApk));
        assertTrue(enable.contains(customOat));
        assertFalse(enable.contains(SystemUiBarsController.TARGET_APK_PATH));

        String disable = SystemUiBarsController.buildDisableScript(customApk, customOat, true, 10015);
        assertTrue(disable.contains(customApk));
        assertTrue(disable.contains(customOat));
        assertFalse(disable.contains(SystemUiBarsController.TARGET_APK_PATH));
    }

    @Test
    public void builtInIdMatchingKeepsExistingKindsAndSupportsSystemUiBarsWidget() {
        int step = 10;
        int fuel = -1;
        int info = -7;
        int systemUiBars = -10;
        assertTrue(BuiltInWidgets.isKind(-1, fuel, step));
        assertTrue(BuiltInWidgets.isKind(-11, fuel, step));
        assertTrue(BuiltInWidgets.isKind(-7, info, step));
        assertTrue(BuiltInWidgets.isKind(-17, info, step));
        assertTrue(BuiltInWidgets.isKind(-10, systemUiBars, step));
        assertTrue(BuiltInWidgets.isKind(-20, systemUiBars, step));
        assertFalse(BuiltInWidgets.isKind(0, systemUiBars, step));
        assertFalse(BuiltInWidgets.isKind(10, systemUiBars, step));
        assertFalse(BuiltInWidgets.isKind(-1, systemUiBars, step));
        assertFalse(BuiltInWidgets.isKind(-10, fuel, step));
    }

    @Test
    public void idmapScriptsOnlyTouchResourceCacheAndSupportCleanRollback() {
        String readScript = SystemUiBarsController.buildReadIdmapBase64Script();
        assertTrue(readScript.contains(SystemUiBarsController.IDMAP_TARGET_PATH));
        assertTrue(readScript.contains(SystemUiBarsController.MARKER_IDMAP_MISSING));
        assertTrue(readScript.contains("base64"));
        assertFalse("Must preserve newlines for Telnet marker detection", readScript.contains("tr -d"));

        String installWithBackup = SystemUiBarsController.buildInstallIdmapScript("/data/local/tmp/staged.idmap", true);
        assertTrue(installWithBackup.contains(SystemUiBarsController.IDMAP_TARGET_PATH));
        assertTrue(installWithBackup.contains(SystemUiBarsController.IDMAP_BACKUP_PATH));
        assertTrue(installWithBackup.contains("[ -f \"$B\" ] || cp \"$T\" \"$B\""));
        assertTrue(installWithBackup.contains("chmod 644"));
        assertTrue(installWithBackup.contains("restorecon"));
        assertTrue(installWithBackup.contains("mv -f"));
        assertTrue(installWithBackup.contains(SystemUiBarsController.MARKER_IDMAP_OK));
        assertFalse("Must never remount RO partitions", installWithBackup.contains("remount"));

        String installNoBackup = SystemUiBarsController.buildInstallIdmapScript("/data/local/tmp/staged.idmap", false);
        assertFalse(installNoBackup.contains("cp \"$T\" \"$B\""));

        String restoreScript = SystemUiBarsController.buildRestoreIdmapScript();
        assertTrue(restoreScript.contains(SystemUiBarsController.IDMAP_TARGET_PATH));
        assertTrue(restoreScript.contains(SystemUiBarsController.IDMAP_BACKUP_PATH));
        assertTrue(restoreScript.contains("rm -f \"$T\""));
        assertTrue(restoreScript.contains(SystemUiBarsController.MARKER_IDMAP_RESTORED));
        assertFalse("Must never remount RO partitions", restoreScript.contains("remount"));
    }

    @Test
    public void homeWaitsForBootAndEnablesBarsOnlyOnce() {
        StartupGate gate = new StartupGate();
        assertEquals(StartupGate.Action.WAIT_FOR_BOOT, gate.onHomeStarted(true, false));
        assertEquals(StartupGate.Action.NONE, gate.onHomeStarted(true, false));
        assertTrue(gate.onBootCompleted());
        assertFalse(gate.onBootCompleted());
        assertEquals(StartupGate.Action.NONE, gate.onHomeStarted(true, true));
    }

    @Test
    public void bootWithoutHomeDoesNotStartBars() {
        StartupGate gate = new StartupGate();
        assertFalse(gate.onBootCompleted());
        assertEquals(StartupGate.Action.ENABLE, gate.onHomeStarted(true, false));
        assertFalse(gate.onBootCompleted());
    }

    @Test
    public void recreatedProcessCanUseBootAlreadyDelivered() {
        StartupGate gate = new StartupGate();
        assertEquals(StartupGate.Action.ENABLE, gate.onHomeStarted(true, true));
        assertEquals(StartupGate.Action.NONE, gate.onHomeStarted(true, true));
        assertFalse(gate.onBootCompleted());
    }

    @Test
    public void disabledAutoStartDoesNotDelayPinnedBarsPolicyOrEnableOnBoot() {
        StartupGate gate = new StartupGate();
        assertEquals(StartupGate.Action.SYNC_POLICY, gate.onHomeStarted(false, false));
        assertFalse(gate.onBootCompleted());
        assertEquals(StartupGate.Action.NONE, gate.onHomeStarted(true, true));
    }

    @Test
    public void autoEnableCircuitBreakerTripsAfterTwoFailures() {
        assertFalse(SystemUiBarsController.shouldAutoEnable(false, 0));
        assertTrue(SystemUiBarsController.shouldAutoEnable(true, 0));
        assertTrue(SystemUiBarsController.shouldAutoEnable(true, 1));
        assertFalse(SystemUiBarsController.shouldAutoEnable(true, 2));
        assertFalse(SystemUiBarsController.shouldAutoEnable(true, 5));
    }

    @Test
    public void systemUiPidIgnoresGeelyRecentsAndOtherProcessesOfSameUid() throws Exception {
        String rows = "1000 5414 com.android.systemui\n10015 4872 com.android.systemui\n"
                + "10015 5000 com.android.systemui:service\n";
        String command = "ps() { printf '%s' '" + rows + "'; }; "
                + SystemUiBarsController.systemUiPidCommand(10015);
        Process process = new ProcessBuilder("sh", "-c", command).start();
        assertEquals(0, process.waitFor());
        assertEquals("4872\n", new String(process.getInputStream().readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    public void systemUiPidStabilityDetectsCrashLoopsAndEmptyOutput() {
        assertTrue(SystemUiBarsController.isSystemUiPidStable("1423\n", "1423\r\n"));
        assertTrue(SystemUiBarsController.isSystemUiPidStable(" 1423 ", "1423"));
        assertFalse(SystemUiBarsController.isSystemUiPidStable("1423\n", "1980\n"));
        assertFalse(SystemUiBarsController.isSystemUiPidStable("", "1423"));
        assertFalse(SystemUiBarsController.isSystemUiPidStable("1423", ""));
        assertFalse(SystemUiBarsController.isSystemUiPidStable(null, "1423"));
        assertFalse(SystemUiBarsController.isSystemUiPidStable("error", "error"));
    }

    @Test
    public void normalizesAndSerializesBarElementOrderSafely() {
        java.util.List<String> defaults = BarOrder.parse("", SystemUiBarsConfig.DEFAULT_BOTTOM_ORDER);
        assertEquals(SystemUiBarsConfig.DEFAULT_BOTTOM_ORDER.length + 2, defaults.size());
        assertEquals("back", defaults.get(0));
        assertEquals("volume", defaults.get(defaults.size() - 1));

        // Custom order with duplicates, unknown items, and missing items must be sanitized cleanly.
        java.util.List<String> custom = BarOrder.parse(
                "volume, climate, unknown_id, volume, back", SystemUiBarsConfig.DEFAULT_BOTTOM_ORDER);
        assertEquals(SystemUiBarsConfig.DEFAULT_BOTTOM_ORDER.length + 2, custom.size());
        assertEquals("volume", custom.get(0));
        assertEquals("@center", custom.get(1));
        assertEquals("climate", custom.get(2));
        assertEquals("@right", custom.get(3));
        assertEquals("back", custom.get(4));
        assertTrue(SystemUiBarsConfig.serializeOrder(custom).startsWith("volume,@center,climate,@right,back,"));
        assertTrue(custom.contains("shortcut_custom2"));
        assertTrue(custom.contains("shortcut_custom3"));
    }

    @Test
    public void keepsEmptyZonesAndSeveralCenteredItemsAcrossReload() {
        String[] top = SystemUiBarsConfig.DEFAULT_TOP_ORDER;
        java.util.List<String> order = BarOrder.parse("@center,media,clock,date,@right,wifi", top);
        int center = order.indexOf(BarOrder.CENTER);
        assertEquals("@center,media,clock,date,@right", String.join(",", order.subList(center, center + 5)));
        assertEquals(order, BarOrder.parse(SystemUiBarsConfig.serializeOrder(order), top));
        assertEquals(BarOrder.parse("clock,media,wifi", top),
                BarOrder.parse("@right,clock,media,@center,wifi", top));
        assertTrue(SystemUiBarsConfig.defaultBool(SystemUiBarsConfig.TOP_KEEP_SPACE));
        assertFalse(SystemUiBarsConfig.defaultBool(SystemUiBarsConfig.TOP_HIDE_MEDIA_ON_HOME));
        assertFalse(SystemUiBarsConfig.defaultBool(SystemUiBarsConfig.TOP_HIDE_APP_ON_HOME));
    }

    @Test
    public void keepsManualDividersUniqueAndInOrder() {
        String[] defaults = SystemUiBarsConfig.DEFAULT_BOTTOM_ORDER;
        java.util.List<String> order = BarOrder.parse("back,@divider0,home,@center,@divider1,climate,"
                + "@divider0,@divider999,@right,volume", defaults);
        assertEquals("back,@divider0,home,@center,@divider1,climate,@right,volume",
                String.join(",", order.subList(0, 8)));
        assertEquals(order, BarOrder.parse(SystemUiBarsConfig.serializeOrder(order), defaults));
    }

    @Test
    public void movingBoundaryLeavesOppositeZoneFixed() {
        assertTrue(BarOrder.widths("") == null);
        assertTrue(BarOrder.widths("20,30,40") == null);
        assertTrue(BarOrder.widths("0,50,50") == null);
        for (int boundary = 0; boundary < 2; boundary++) {
            int[] widths = BarOrder.widths("30,40,30");
            for (int value = 0; value <= 100; value++) {
                BarOrder.moveBoundary(widths, boundary, value);
                assertEquals(30, widths[boundary == 0 ? 2 : 0]);
                assertEquals(Math.max(10, Math.min(60, value)), widths[boundary]);
                assertEquals(100, widths[0] + widths[1] + widths[2]);
                for (int width : widths) assertTrue(width >= 10);
            }
        }
        int[] widths = BarOrder.widths("30,40,30");
        BarOrder.moveBoundary(widths, 0, 40);
        BarOrder.moveBoundary(widths, 1, 25);
        assertEquals(40, widths[0]);
        assertEquals(25, widths[1]);
        assertEquals(35, widths[2]);
    }

    @Test
    public void normalizesShortcutIconsAndSlotDefaults() {
        assertFalse(SystemUiBarsConfig.defaultBool(SystemUiBarsConfig.BOTTOM_SHORTCUT_CUSTOM2));
        assertFalse(SystemUiBarsConfig.defaultBool(SystemUiBarsConfig.BOTTOM_SHORTCUT_CUSTOM3));
        assertEquals("nav", SystemUiBarsConfig.defaultShortcutIcon(SystemUiBarsConfig.BOTTOM_SHORTCUT_NAV_ICON));
        assertEquals("music", SystemUiBarsConfig.defaultShortcutIcon(SystemUiBarsConfig.BOTTOM_SHORTCUT_MUSIC_ICON));
        assertEquals("star", SystemUiBarsConfig.defaultShortcutIcon(SystemUiBarsConfig.BOTTOM_SHORTCUT_CUSTOM_ICON));
        assertEquals("phone", SystemUiBarsConfig.defaultShortcutIcon(SystemUiBarsConfig.BOTTOM_SHORTCUT_CUSTOM2_ICON));
        assertEquals("camera", SystemUiBarsConfig.defaultShortcutIcon(SystemUiBarsConfig.BOTTOM_SHORTCUT_CUSTOM3_ICON));
        assertEquals("radio", BarShortcutIcons.normalize("radio", "star"));
        assertEquals("radar", BarShortcutIcons.normalize("radar", "star"));
        assertEquals("moon", BarShortcutIcons.normalize("moon", "star"));
        assertEquals("fuel", BarShortcutIcons.normalize("fuel", "star"));
        assertEquals("carplay", BarShortcutIcons.normalize("carplay", "star"));
        assertEquals("android_auto", BarShortcutIcons.normalize("android_auto", "star"));
        assertEquals("camera_360", BarShortcutIcons.normalize("camera_360", "star"));
        assertEquals("car", BarShortcutIcons.normalize("car", "star"));
        assertEquals("home_solid", BarShortcutIcons.normalize("home_solid", "star"));
        assertEquals("fan", BarShortcutIcons.normalize("fan", "star"));
        assertEquals("home_outline", BarShortcutIcons.normalize("home_outline", "star"));
        assertEquals("fan_outline", BarShortcutIcons.normalize("fan_outline", "star"));
        assertEquals(32, BarShortcutIcons.OPTIONS.length);
        assertEquals("phone", BarShortcutIcons.normalize("nonexistent", "phone"));
        assertEquals("camera", BarShortcutIcons.normalize("", "camera"));

        String uuid = "123e4567-e89b-12d3-a456-426614174000";
        assertEquals("custom:" + uuid, BarShortcutIcons.normalize("custom:" + uuid, "star"));
        assertEquals("Своя иконка", BarShortcutIcons.labelFor("custom:" + uuid, "star"));
        assertEquals("star", BarShortcutIcons.normalize("custom:../escape", "star"));
        assertEquals("star", BarShortcutIcons.normalize("custom:UPPERCASE", "star"));
        assertEquals("star", BarShortcutIcons.normalize("custom:short", "star"));
        assertEquals(uuid, com.mmwtl.bars.BarOptions.customIconToken("custom:" + uuid));
        assertNull(com.mmwtl.bars.BarOptions.customIconToken("custom:../etc/passwd"));
        assertNull(com.mmwtl.bars.BarOptions.validCustomIconToken("1234567"));

        byte[] pngHeader = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        byte[] webpHeader = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};
        byte[] jpegHeader = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F', 0, 1};
        assertTrue(BarCustomIcons.isSupportedHeader(pngHeader, pngHeader.length));
        assertTrue(BarCustomIcons.isSupportedHeader(webpHeader, webpHeader.length));
        assertFalse(BarCustomIcons.isSupportedHeader(jpegHeader, jpegHeader.length));
        assertFalse(BarCustomIcons.isSupportedHeader(new byte[]{1, 2, 3}, 3));
        assertEquals("my_car", BarCustomIcons.cleanName("/storage/my_car.PNG"));
        assertEquals("icon", BarCustomIcons.cleanName("icon.webp"));
        assertEquals("Своя иконка", BarCustomIcons.cleanName("   .png  "));

        // Top bar projection toggles default to enabled and appear in normalized top order
        assertTrue(SystemUiBarsConfig.defaultBool(SystemUiBarsConfig.TOP_CARPLAY));
        assertTrue(SystemUiBarsConfig.defaultBool(SystemUiBarsConfig.TOP_ANDROID_AUTO));
        assertFalse(SystemUiBarsConfig.defaultBool(SystemUiBarsConfig.TOP_HIDE_CLOCK_ON_HOME));
        java.util.List<String> topOrder = BarOrder.parse(
                "clock,wifi", SystemUiBarsConfig.DEFAULT_TOP_ORDER);
        assertTrue(topOrder.contains("carplay"));
        assertTrue(topOrder.contains("android_auto"));
        assertTrue(topOrder.contains("wpc"));
        assertTrue(topOrder.contains("usb"));
        assertTrue(SystemUiBarsConfig.defaultBool(SystemUiBarsConfig.TOP_WPC));
        assertTrue(SystemUiBarsConfig.defaultBool(SystemUiBarsConfig.TOP_USB));
    }

    @Test
    public void snapshotTracksPinnedStateAcrossBusyAndError() {
        SystemUiBarsController.Snapshot pinned = new SystemUiBarsController.Snapshot(
                SystemUiBarsController.State.ON, "Активны (прибиты)", false, true);
        assertTrue(pinned.customActive);
        assertTrue(pinned.pinned);

        SystemUiBarsController.Snapshot busy = new SystemUiBarsController.Snapshot(
                SystemUiBarsController.State.BUSY, "Проверка…", pinned.customActive, pinned.pinned);
        assertTrue(busy.customActive);
        assertTrue(busy.pinned);

        SystemUiBarsController.Snapshot error = new SystemUiBarsController.Snapshot(
                SystemUiBarsController.State.ERROR, "Ошибка", busy.customActive, busy.pinned);
        assertTrue(error.customActive);
        assertTrue(error.pinned);

        SystemUiBarsController.Snapshot off = new SystemUiBarsController.Snapshot(
                SystemUiBarsController.State.OFF, "Штатные", error.customActive, error.pinned);
        assertFalse(off.customActive);
        assertFalse(off.pinned);
    }

    @Test
    public void parsesPinnedStatusAndBuildsPinScripts() throws Exception {
        assertTrue(SystemUiBarsController.isPinnedFromStatus(
                "/dev/block/dm-0 / ext4 ro 0 0\n" + SystemUiBarsController.MARKER_DALVIK_PINNED + "\n"));
        assertFalse(SystemUiBarsController.isPinnedFromStatus("/dev/block/dm-0 / ext4 ro 0 0\n"));
        assertFalse(SystemUiBarsController.isPinnedFromStatus(""));
        assertFalse(SystemUiBarsController.isPinnedFromStatus(null));

        String dex2oat = SystemUiBarsController.buildDex2OatScript(
                "/data/user/0/pkg/no_backup/atlas_dalvik_stage.apk",
                SystemUiBarsController.TARGET_APK_PATH,
                "/data/user/0/pkg/no_backup/atlas_dalvik_raw.odex",
                "/data/user/0/pkg/no_backup/atlas_dalvik_raw.vdex",
                "/apex/com.android.art/javalib/core-oj.jar:/system/framework/framework.jar",
                10070);
        assertTrue(dex2oat.contains("--copy-dex-files=always"));
        assertTrue(dex2oat.contains("--compiler-filter=speed"));
        assertTrue(dex2oat.contains("--class-loader-context='PCL[]{}'"));
        assertTrue(dex2oat.contains("chown 10070:10070"));
        assertTrue(dex2oat.contains(SystemUiBarsController.MARKER_DEX2OAT_OK));

        String install = SystemUiBarsController.buildInstallDalvikCacheScript(
                "/data/user/0/pkg/no_backup/atlas_dalvik_patched.odex",
                "/data/user/0/pkg/no_backup/atlas_dalvik_patched.vdex",
                SystemUiBarsController.TARGET_APK_PATH,
                10015);
        assertTrue(install.contains("/data/dalvik-cache/arm64/system@priv-app@oneOS_SystemUIPlugin@oneOS_SystemUIPlugin.apk@classes.dex"));
        assertTrue(install.contains("/data/dalvik-cache/arm64/system@priv-app@oneOS_SystemUIPlugin@oneOS_SystemUIPlugin.apk@classes.vdex"));
        assertTrue(install.contains("chown 1000:10015"));
        assertTrue(install.contains(SystemUiBarsController.MARKER_PIN_OK));
        assertTrue(install.contains(SystemUiBarsController.systemUiPidCommand(10015)));

        // Verify pinned check snippet and unpin script against temporary files in POSIX sh.
        java.io.File tempDir = java.nio.file.Files.createTempDirectory("atlas_dalvik_test").toFile();
        try {
            java.io.File fakeDex = new java.io.File(tempDir, "fake.dex");
            java.io.File fakeVdex = new java.io.File(tempDir, "fake.vdex");
            java.nio.file.Files.write(fakeDex.toPath(),
                    "\0\0oat\n183\0--dex-file=/data/local/tmp/atlas_dalvik_stage.apk\0".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            java.nio.file.Files.write(fakeVdex.toPath(), new byte[]{1, 2, 3, 4});

            String checkScript = SystemUiBarsController.buildPinnedCheckSnippet(SystemUiBarsController.TARGET_APK_PATH)
                    .replace(DalvikCachePluginPatcher.dalvikCacheDexPath(SystemUiBarsController.TARGET_APK_PATH), fakeDex.getAbsolutePath())
                    .replace(DalvikCachePluginPatcher.dalvikCacheVdexPath(SystemUiBarsController.TARGET_APK_PATH), fakeVdex.getAbsolutePath());
            Process checkProc = new ProcessBuilder("sh", "-c", checkScript).start();
            assertEquals(0, checkProc.waitFor());
            String checkOut = new String(checkProc.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(SystemUiBarsController.isPinnedFromStatus(checkOut));

            String unpinScript = "settings() { :; }; sync() { :; }; "
                    + SystemUiBarsController.buildUnpinScript(SystemUiBarsController.TARGET_APK_PATH, false, 10015)
                    .replace(DalvikCachePluginPatcher.dalvikCacheDexPath(SystemUiBarsController.TARGET_APK_PATH), fakeDex.getAbsolutePath())
                    .replace(DalvikCachePluginPatcher.dalvikCacheVdexPath(SystemUiBarsController.TARGET_APK_PATH), fakeVdex.getAbsolutePath());
            Process unpinProc = new ProcessBuilder("sh", "-c", unpinScript).start();
            assertEquals(0, unpinProc.waitFor());
            String unpinOut = new String(unpinProc.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertTrue(unpinOut.contains(SystemUiBarsController.MARKER_UNPIN_OK));
            assertFalse(fakeDex.exists());
            assertFalse(fakeVdex.exists());
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tempDir.delete();
        }
    }

    @Test
    public void detectsBindMountLocallyFromProcMountsFile() throws Exception {
        java.io.File mounts = java.io.File.createTempFile("atlas_mounts", ".txt");
        try {
            java.nio.file.Files.write(mounts.toPath(),
                    ("/dev/block/dm-0 /system ext4 ro 0 0\n"
                            + "/dev/block/userdata " + SystemUiBarsController.TARGET_APK_PATH + " ext4 rw 0 0\n")
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            assertTrue(SystemUiBarsController.isMountedLocally(mounts, SystemUiBarsController.TARGET_APK_PATH));
            assertFalse(SystemUiBarsController.isMountedLocally(mounts, "/system/priv-app/other/other.apk"));

            java.nio.file.Files.write(mounts.toPath(),
                    "/dev/block/dm-0 /system ext4 ro 0 0\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            assertFalse(SystemUiBarsController.isMountedLocally(mounts, SystemUiBarsController.TARGET_APK_PATH));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            mounts.delete();
        }
        assertFalse(SystemUiBarsController.isMountedLocally(mounts, SystemUiBarsController.TARGET_APK_PATH));
    }

    @Test
    public void desktopBottomInsetDeduplicatesExternalBarsWithoutBreakingAtlasBars() {
        // Stock OneOS (no external inset): 0 inset, desktop relies on widgetBottomMargin.
        assertEquals(0, SystemUiBarsController.resolveDesktopBottomInset(0, false, false, 0, 0, false, 150));

        // Climate panel hidden always clears bottom inset.
        assertEquals(0, SystemUiBarsController.resolveDesktopBottomInset(124, true, true, 120, 120, true, 150));
        assertEquals(0, SystemUiBarsController.resolveDesktopBottomInset(124, true, false, 0, 0, false, 0));

        // External dock (e.g. SysDock forwarded inset 124 px) with Atlas bars OFF:
        // overlaps widgetBottomMargin rather than stacking 124 + 150 = 274 px.
        assertEquals(0, SystemUiBarsController.resolveDesktopBottomInset(124, false, false, 0, 0, false, 150));
        assertEquals(0, SystemUiBarsController.resolveDesktopBottomInset(124, false, true, 120, 0, false, 150));
        assertEquals(74, SystemUiBarsController.resolveDesktopBottomInset(124, false, false, 0, 0, false, 50));
        assertEquals(124, SystemUiBarsController.resolveDesktopBottomInset(124, false, false, 0, 0, false, 0));
        assertEquals(124, SystemUiBarsController.resolveDesktopBottomInset(124, false, true, 120, 0, false, 0));

        // Atlas custom bars active with AUTO_INSET: keeps full dock inset steady across swipes.
        assertEquals(120, SystemUiBarsController.resolveDesktopBottomInset(120, false, true, 120, 120, true, 150));
        assertEquals(120, SystemUiBarsController.resolveDesktopBottomInset(0, false, true, 120, 120, true, 150));
        assertEquals(120, SystemUiBarsController.resolveDesktopBottomInset(0, false, true, 120, 0, true, 150));

        // Manually bind-mounted Atlas bars (state UNKNOWN, matched previously via bottom == dock).
        assertEquals(120, SystemUiBarsController.resolveDesktopBottomInset(120, false, true, 120, 0, false, 150));
        assertEquals(120, SystemUiBarsController.resolveDesktopBottomInset(0, false, true, 120, 120, false, 150));
    }
}
