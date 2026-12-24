package com.ecarx.systemui.plugin;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MediaSourceIconTest {
    private BarIcons.Kind icon(String label, String owner) {
        return new MediaSessionTracker.Snapshot(true, true, "Track", "", label, owner, true, 0).sourceIcon();
    }

    @Test public void usesWidgetLogosOnlyForKnownPlayers() {
        assertEquals("ic_player_aimp", MediaCover.playerLogo("com.aimp.player"));
        assertEquals("ic_player_yandexmusic", MediaCover.playerLogo("ru.yandex.music"));
        assertEquals("ic_player_vkmusic", MediaCover.playerLogo("com.uma.musicvk"));
        assertEquals("ic_player_vk", MediaCover.playerLogo("com.vkontakte.android"));
        assertEquals(null, MediaCover.playerLogo("unknown.player"));
    }

    @Test public void matchesWidgetSourceLabels() {
        assertEquals(BarIcons.Kind.SOURCE_BT, icon("Bluetooth", ""));
        assertEquals(BarIcons.Kind.SOURCE_RADIO, icon("FM", ""));
        assertEquals(BarIcons.Kind.SOURCE_RADIO, icon("AM", ""));
        assertEquals(BarIcons.Kind.SOURCE_USB, icon("USB", ""));
        assertEquals(BarIcons.Kind.SOURCE_ONLINE, icon("Онлайн", ""));
        assertEquals(BarIcons.Kind.SOURCE_ONLINE, icon("Yunting", ""));
        assertEquals(BarIcons.Kind.SOURCE_ONLINE, icon("AIMP", "com.aimp.player"));
        assertEquals(BarIcons.Kind.SOURCE_PROJECTION, icon("CarPlay / Android Auto", ""));
        assertEquals(BarIcons.Kind.SOURCE_PROJECTION, icon("Open Headunit", "com.geely.headunitrevived"));
        assertEquals(BarIcons.Kind.MUSIC, icon("Другое", ""));
        assertEquals(BarIcons.Kind.MUSIC, icon("", ""));
    }
}
