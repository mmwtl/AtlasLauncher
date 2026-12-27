package com.mmwtl.atlaslauncher;

import static org.junit.Assert.*;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class PinnedBarsRecoveryTest {
    private static final String APK = "/system/priv-app/oneOS_SystemUIPlugin/oneOS_SystemUIPlugin.apk";
    private static final String HOST = "echo package:com.android.systemui";
    private static final String PIN = "oat\000183\000/data/local/tmp/atlas_dalvik_stage.apk\000";
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private void runRecovery(String header, String packages, String process, boolean removed,
                             boolean restarted) throws Exception {
        File dex = temp.newFile("plugin.dex");
        File vdex = temp.newFile("plugin.vdex");
        File cmdline = temp.newFile("cmdline");
        Files.write(dex.toPath(), header.getBytes(StandardCharsets.UTF_8));
        Files.write(cmdline.toPath(), (process + "\000").getBytes(StandardCharsets.UTF_8));
        String command = PinnedBarsRecovery.cleanupCommand(APK, 12345)
                .replace(PinnedBarFiles.dalvikCacheDexPath(APK), dex.getAbsolutePath())
                .replace(PinnedBarFiles.dalvikCacheVdexPath(APK), vdex.getAbsolutePath())
                .replace("/proc/12345/cmdline", cmdline.getAbsolutePath())
                .replace("kill 12345", "echo restart")
                .replace("sh -c '", "sh -c 'pm() { " + packages + "; }; sync() { :; }; settings() { :; }; ");
        assertFalse(command.contains("kill "));
        assertFalse(command.contains("/data/dalvik-cache/"));
        Process shell = new ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start();
        String output = new String(shell.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int status = shell.waitFor();
        if (restarted) assertEquals(output, 0, status);
        assertEquals(output, removed, !dex.exists());
        assertEquals(output, removed, !vdex.exists());
        assertEquals(output, restarted, output.contains("restart"));
    }

    @Test public void disabledOrRemovedLauncherRestoresStock() throws Exception {
        runRecovery(PIN, HOST, "com.android.systemui", true, true);
    }

    @Test public void reenabledOrUpdatedLauncherKeepsPin() throws Exception {
        runRecovery(PIN, HOST + "; echo package:com.geely.atlaslauncher", "com.android.systemui", false, false);
    }

    @Test public void stockFilesAreNeverRemoved() throws Exception {
        runRecovery("stock", HOST, "com.android.systemui", false, false);
    }

    @Test public void failedPackageQueryKeepsPin() throws Exception {
        runRecovery(PIN, HOST + "; return 1", "com.android.systemui", false, false);
    }

    @Test public void emptyPackageListKeepsPin() throws Exception {
        runRecovery(PIN, ":", "com.android.systemui", false, false);
    }

    @Test public void reusedPidIsNotRestarted() throws Exception {
        runRecovery(PIN, HOST, "another.process", true, false);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectShellCharactersInApkPath() {
        PinnedBarsRecovery.cleanupCommand("/system/plugin;echo.apk", 12345);
    }
}
