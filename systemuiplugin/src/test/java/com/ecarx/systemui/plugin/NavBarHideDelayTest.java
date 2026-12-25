package com.ecarx.systemui.plugin;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class NavBarHideDelayTest {
    @Test
    public void detectsCustomClimateAndAllAppsTargetVisibility() {
        String target = "app:com.atlasclimatefix/com.atlasclimatefix.MainActivity";
        assertFalse(SystemActions.isTargetVisible(null, ""));
        assertFalse(SystemActions.isTargetVisible(null, "app:invalid"));

        WindowState climate = new WindowState(0, 0, "com.atlasclimatefix", "Main", 0);
        WindowState home = new WindowState(0, 0, "com.geely.atlaslauncher", "Home", 0);
        assertTrue(SystemActions.isTargetVisible(climate, target));
        assertFalse(SystemActions.isTargetVisible(home, target));
        assertFalse(SystemActions.isTargetVisible(null, target));
    }

    @Test
    public void activityTargetsOnlyToggleTheRequestedScreen() {
        WindowState current = new WindowState(0, 0, "com.example", "com.example/.Settings", 0);
        assertFalse(SystemActions.isTargetVisible(current, "activity:com.example/.Climate"));
        assertTrue(SystemActions.isTargetVisible(current, "activity:com.example/com.example.Settings"));
        assertTrue(SystemActions.isTargetVisible(current, "app:com.example/.Main"));
        WindowState full = new WindowState(0, 0, "com.example", "com.example.Settings", 0);
        assertTrue(SystemActions.isTargetVisible(full, "activity:com.example/.Settings"));
    }

    @Test
    public void immediateModeCollapsesOnWindowChangeOrNonAutoHide() {
        assertTrue(NavBarController.shouldKeepRevealed(true, true, false, false, 0L, false));
        assertFalse(NavBarController.shouldKeepRevealed(true, true, false, true, 0L, false));
        assertFalse(NavBarController.shouldKeepRevealed(true, false, false, false, 0L, false));
        assertFalse(NavBarController.shouldKeepRevealed(false, true, false, false, 0L, false));
    }

    @Test
    public void delayedModeSurvivesWindowAndFocusChangesUntilWindowExpires() {
        // Window or transient focus change inside delay window keeps bar revealed.
        assertTrue(NavBarController.shouldKeepRevealed(true, true, false, true, 5_000L, true));
        assertTrue(NavBarController.shouldKeepRevealed(true, false, false, true, 5_000L, true));
        // Once delay window expires, bar collapses.
        assertFalse(NavBarController.shouldKeepRevealed(true, true, false, false, 5_000L, false));
        // Returning to Home or AtlasLauncher always clears temporary reveal state.
        assertFalse(NavBarController.shouldKeepRevealed(true, false, true, true, 5_000L, true));
    }

    @Test
    public void neverModeKeepsBarRevealedUntilManualCollapseOrReturningHome() {
        assertTrue(NavBarController.shouldKeepRevealed(true, true, false, false, -1L, false));
        assertTrue(NavBarController.shouldKeepRevealed(true, true, false, true, -1L, false));
        assertTrue(NavBarController.shouldKeepRevealed(true, false, false, true, -1L, false));
        // Swiping up on Home when climate panel is hidden stays revealed until hidden manually.
        assertTrue(NavBarController.shouldKeepRevealed(true, true, true, false, -1L, false));
        // Returning to Home clears temporary reveal state.
        assertFalse(NavBarController.shouldKeepRevealed(true, false, true, true, -1L, false));
        assertFalse(NavBarController.shouldKeepRevealed(true, true, true, true, -1L, false));
        assertFalse(NavBarController.shouldKeepRevealed(false, true, false, false, -1L, false));
    }

    @Test
    public void detectsVolumeOverlayHorizontalOverlapWithPadding() {
        assertTrue(StatusBarView.overlapsHorizontally(400, 520, 500, 760, 4));
        assertTrue(StatusBarView.overlapsHorizontally(762, 840, 500, 760, 4));
        assertFalse(StatusBarView.overlapsHorizontally(300, 496, 500, 760, 4));
        assertFalse(StatusBarView.overlapsHorizontally(764, 900, 500, 760, 4));
    }
}
