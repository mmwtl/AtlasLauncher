package com.mmwtl.atlaslauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class SettingsSearchTest {
    @Test
    public void normalizesRussianYoAndPunctuation() {
        assertEquals("скругление подложек", SettingsSearch.normalize("  Скругление   подложек! "));
        assertEquals("свое приложение 1", SettingsSearch.normalize("Своё приложение 1"));
        assertEquals("обогрев стекол", SettingsSearch.normalize("Обогрев стёкол"));
        assertEquals("", SettingsSearch.normalize("   "));
        assertEquals("", SettingsSearch.normalize(null));
    }

    @Test
    public void cleansControlSuffixArrows() {
        assertEquals("Настройки устройства", SettingsSearch.cleanControlTitle("Настройки устройства  ↗"));
        assertEquals("Сворачивание", SettingsSearch.cleanControlTitle("Сворачивание  ▾"));
        assertEquals("Оформление", SettingsSearch.cleanControlTitle("Оформление ▴"));
        assertEquals("Громкость", SettingsSearch.cleanControlTitle("Громкость ›"));
    }

    @Test
    public void ranksExactAndTitleMatchesAbovePathAndKeywordMatches() {
        SettingsSearch.Entry exact = entry(2, "Подложка", "Бары → Верхний бар", "", true);
        SettingsSearch.Entry startsWith = entry(2, "Подложка подключений", "Бары → Верхний бар → Wi-Fi", "", true);
        SettingsSearch.Entry contains = entry(2, "Скругление подложек", "Бары → Верхний бар → Оформление", "", true);
        SettingsSearch.Entry keywordOnly = entry(2, "Топливо", "Бары → Верхний бар", "только остаток подложка", true);
        SettingsSearch.Entry unrelated = entry(4, "Резервная копия", "Система", "json", false);

        List<SettingsSearch.Entry> list = Arrays.asList(unrelated, keywordOnly, contains, startsWith, exact);
        List<SettingsSearch.Entry> result = SettingsSearch.filter(list, "подложка");

        assertEquals(4, result.size());
        assertEquals("Подложка", result.get(0).title);
        assertEquals("Подложка подключений", result.get(1).title);
        assertEquals("Скругление подложек", result.get(2).title);
        assertEquals("Топливо", result.get(3).title);
    }

    @Test
    public void matchesRussianInflectionsViaStemming() {
        SettingsSearch.Entry rounding = entry(2, "Скругление подложек", "Бары → Верхний бар → Оформление", "", true);
        SettingsSearch.Entry monoIcons = entry(2, "Монохромные иконки ярлыков", "Бары → Нижний бар → Оформление", "", true);
        SettingsSearch.Entry gestureMap = entry(3, "Назначение жестов", "Жесты", "", false);
        List<SettingsSearch.Entry> all = Arrays.asList(rounding, monoIcons, gestureMap);

        assertEquals(1, SettingsSearch.filter(all, "подложка").size());
        assertEquals(1, SettingsSearch.filter(all, "иконка").size());
        assertEquals(1, SettingsSearch.filter(all, "жесты").size());
    }

    @Test
    public void matchesMultiWordQueriesAcrossTitlePathAndKeywordsWithYo() {
        SettingsSearch.Entry heating = entry(2, "Обогревы · схема автомобиля", "Бары → Верхний бар",
                "обогрев стёкол руль сиденья", true);
        SettingsSearch.Entry icon = entry(2, "Иконка · Домой", "Бары → Нижний бар → Домой",
                "своя иконка импорт png webp", true);
        SettingsSearch.Entry customApp = entry(2, "Своё приложение 1", "Бары → Нижний бар", "", true);

        List<SettingsSearch.Entry> all = Arrays.asList(heating, icon, customApp);

        List<SettingsSearch.Entry> heatHits = SettingsSearch.filter(all, "обогрев стекол");
        assertEquals(1, heatHits.size());
        assertEquals(heating, heatHits.get(0));

        List<SettingsSearch.Entry> iconHits = SettingsSearch.filter(all, "png домой");
        assertEquals(1, iconHits.size());
        assertEquals(icon, iconHits.get(0));

        List<SettingsSearch.Entry> yoHits = SettingsSearch.filter(all, "свое приложение");
        assertEquals(1, yoHits.size());
        assertEquals(customApp, yoHits.get(0));

        assertTrue(SettingsSearch.filter(all, "несуществующее слово").isEmpty());
        assertTrue(SettingsSearch.filter(all, "   ").isEmpty());
    }

    private static SettingsSearch.Entry entry(int tab, String title, String path, String keywords, boolean leaf) {
        return new SettingsSearch.Entry(tab, title, path, keywords, leaf, null, Collections.emptyList(), null);
    }
}
