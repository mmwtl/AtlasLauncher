package com.mmwtl.atlaslauncher;

import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure-SDK search index and ranked multi-word matcher for {@link SettingsActivity}.
 * Walks the built tab View hierarchies automatically so newly added controls become searchable
 * without maintaining a parallel duplicate list, and accepts extra entries for lazy dialogs.
 */
final class SettingsSearch {
    static final class Expander {
        final String title;
        final View header;
        final Runnable open;

        Expander(String title, View header, Runnable open) {
            this.title = title;
            this.header = header;
            this.open = open;
        }
    }

    static final class Entry {
        final int tabIndex;
        final String title;
        final String path;
        final String keywords;
        final boolean leaf;
        final View target;
        final List<Runnable> expanders;
        final Runnable onOpen;

        final String normTitle;
        final String normPath;
        final String normAll;

        Entry(int tabIndex, String title, String path, String keywords, boolean leaf,
              View target, List<Runnable> expanders, Runnable onOpen) {
            this.tabIndex = tabIndex;
            this.title = title == null ? "" : title.trim();
            this.path = path == null ? "" : path.trim();
            this.keywords = keywords == null ? "" : keywords.trim();
            this.leaf = leaf;
            this.target = target;
            this.expanders = expanders == null ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(expanders));
            this.onOpen = onOpen;
            this.normTitle = normalize(this.title);
            this.normPath = normalize(this.path);
            this.normAll = normalize(this.title + " " + this.path + " " + this.keywords);
        }
    }

    private SettingsSearch() {
    }

    static String normalize(String text) {
        if (text == null || text.isEmpty()) return "";
        String lower = text.toLowerCase(Locale.ROOT).replace('ё', 'е');
        StringBuilder out = new StringBuilder(lower.length());
        boolean prevSpace = true;
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '%' || c == '+' || c == '-') {
                out.append(c);
                prevSpace = false;
            } else if (!prevSpace) {
                out.append(' ');
                prevSpace = true;
            }
        }
        int len = out.length();
        if (len > 0 && out.charAt(len - 1) == ' ') out.setLength(len - 1);
        return out.toString();
    }

    static List<Entry> filter(List<Entry> entries, String rawQuery) {
        String query = normalize(rawQuery);
        if (query.isEmpty() || entries == null || entries.isEmpty()) return Collections.emptyList();
        String[] tokens = query.split(" ");
        List<Scored> matches = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            int score = score(entry, query, tokens);
            if (score > 0) matches.add(new Scored(entry, score, i));
        }
        Collections.sort(matches, (a, b) -> {
            int cmp = Integer.compare(b.score, a.score);
            return cmp != 0 ? cmp : Integer.compare(a.order, b.order);
        });
        List<Entry> result = new ArrayList<>(matches.size());
        for (Scored s : matches) result.add(s.entry);
        return result;
    }

    private static final String[] RU_SUFFIXES = {
            "ами", "ями", "ого", "его", "ому", "ему", "ими", "ыми",
            "ой", "ей", "ий", "ый", "ая", "яя", "ое", "ее", "ие", "ые",
            "ов", "ев", "ом", "ем", "ам", "ям", "ах", "ях", "ек", "ок",
            "ка", "ки", "ку", "ке",
            "а", "я", "ы", "и", "у", "ю", "е", "о", "ь"
    };

    static String stemRu(String token) {
        if (token == null || token.length() < 5) return token;
        char first = token.charAt(0);
        if (first < 'а' || first > 'я') return token;
        for (String suffix : RU_SUFFIXES) {
            if (token.endsWith(suffix) && token.length() - suffix.length() >= 4) {
                return token.substring(0, token.length() - suffix.length());
            }
        }
        return token;
    }

    static int score(Entry entry, String normQuery, String[] tokens) {
        if (entry == null || normQuery.isEmpty() || tokens.length == 0) return 0;
        int exactTokenHits = 0;
        for (String token : tokens) {
            if (token.isEmpty()) continue;
            if (entry.normAll.contains(token)) {
                exactTokenHits++;
            } else {
                String stem = stemRu(token);
                if (stem.equals(token) || !entry.normAll.contains(stem)) return 0;
            }
        }
        int score = 10 + exactTokenHits * 6;
        if (entry.normTitle.equals(normQuery)) {
            score += 120;
        } else if (entry.normTitle.startsWith(normQuery)) {
            score += 90;
        } else if (entry.normTitle.contains(normQuery)) {
            score += 65;
        }

        int titleHits = 0;
        int wordStartHits = 0;
        for (String token : tokens) {
            if (token.isEmpty()) continue;
            String needle = entry.normAll.contains(token) ? token : stemRu(token);
            if (entry.normTitle.contains(needle)) {
                titleHits++;
                if (hasWordPrefix(entry.normTitle, needle)) wordStartHits++;
            } else if (hasWordPrefix(entry.normPath, needle) || hasWordPrefix(entry.normAll, needle)) {
                wordStartHits++;
            }
        }
        if (titleHits == tokens.length) score += 40;
        else if (titleHits > 0) score += 20;
        score += wordStartHits * 8;
        if (entry.leaf) score += 5;
        return score;
    }

    private static boolean hasWordPrefix(String haystack, String token) {
        if (haystack.startsWith(token)) return true;
        int idx = haystack.indexOf(' ' + token);
        return idx >= 0;
    }

    private static final class Scored {
        final Entry entry;
        final int score;
        final int order;

        Scored(Entry entry, int score, int order) {
            this.entry = entry;
            this.score = score;
            this.order = order;
        }
    }

    static List<Entry> collectFromTabs(List<ViewGroup> tabPanels, String[] tabNames,
                                       Map<View, String> cardTitles, Map<View, Expander> expanders,
                                       Set<View> skippedSubtrees, List<Entry> extraEntries) {
        List<Entry> entries = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Set<View> expanderHeaders = new HashSet<>();
        if (expanders != null) {
            for (Expander exp : expanders.values()) {
                if (exp.header != null) expanderHeaders.add(exp.header);
            }
        }
        if (tabPanels != null && tabNames != null) {
            int count = Math.min(tabPanels.size(), tabNames.length);
            for (int tab = 0; tab < count; tab++) {
                ViewGroup panel = tabPanels.get(tab);
                if (panel == null) continue;
                List<String> crumb = new ArrayList<>();
                crumb.add(tabNames[tab]);
                walk(tab, panel, crumb, Collections.emptyList(), cardTitles, expanders,
                        expanderHeaders, skippedSubtrees, entries, seen);
            }
        }
        if (extraEntries != null) {
            for (Entry extra : extraEntries) {
                addUnique(entries, seen, extra);
            }
        }
        return entries;
    }

    private static void walk(int tab, ViewGroup parent, List<String> crumb, List<Runnable> activeExpanders,
                             Map<View, String> cardTitles, Map<View, Expander> expanders,
                             Set<View> expanderHeaders, Set<View> skippedSubtrees,
                             List<Entry> out, Set<String> seen) {
        int count = parent.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = parent.getChildAt(i);
            if (skippedSubtrees != null && skippedSubtrees.contains(child)) continue;
            if (expanderHeaders.contains(child)) continue;

            Expander expander = expanders == null ? null : expanders.get(child);
            // Collapsed sections can be opened by a result. Conditional controls cannot.
            if (expander == null && child.getVisibility() != View.VISIBLE) continue;
            if (expander != null) {
                List<Runnable> nextExpanders = new ArrayList<>(activeExpanders);
                nextExpanders.add(expander.open);
                String path = joinPath(crumb);
                String sectionKeywords = collectChildHints(child);
                addUnique(out, seen, new Entry(tab, expander.title, path, sectionKeywords, false,
                        expander.header != null ? expander.header : child, nextExpanders, null));
                List<String> nextCrumb = new ArrayList<>(crumb);
                if (nextCrumb.isEmpty() || !expander.title.equals(nextCrumb.get(nextCrumb.size() - 1))) {
                    nextCrumb.add(expander.title);
                }
                if (child instanceof ViewGroup) {
                    walk(tab, (ViewGroup) child, nextCrumb, nextExpanders, cardTitles, expanders,
                            expanderHeaders, skippedSubtrees, out, seen);
                }
                continue;
            }

            String cardTitle = cardTitles == null ? null : cardTitles.get(child);
            if (cardTitle != null && child instanceof ViewGroup) {
                boolean hasOwnSectionExpander = false;
                ViewGroup cardGroup = (ViewGroup) child;
                for (int j = 0; j < cardGroup.getChildCount(); j++) {
                    if (expanders != null && expanders.containsKey(cardGroup.getChildAt(j))) {
                        hasOwnSectionExpander = true;
                        break;
                    }
                }
                String path = joinPath(crumb);
                if (!hasOwnSectionExpander) {
                    addUnique(out, seen, new Entry(tab, cardTitle, path, collectDirectHints(cardGroup),
                            false, child, activeExpanders, null));
                }
                List<String> nextCrumb = new ArrayList<>(crumb);
                if (!hasOwnSectionExpander) nextCrumb.add(cardTitle);
                walk(tab, cardGroup, nextCrumb, activeExpanders, cardTitles, expanders,
                        expanderHeaders, skippedSubtrees, out, seen);
                continue;
            }

            if (child instanceof Switch) {
                String label = cleanControlTitle(((Switch) child).getText());
                if (!label.isEmpty()) {
                    addUnique(out, seen, new Entry(tab, label, joinPath(crumb),
                            adjacentHint(parent, i), true, child, activeExpanders, null));
                }
                continue;
            }

            if (child instanceof Button) {
                String label = cleanControlTitle(((Button) child).getText());
                if (label.length() > 1) {
                    addUnique(out, seen, new Entry(tab, label, joinPath(crumb),
                            adjacentHint(parent, i), true, child, activeExpanders, null));
                }
                continue;
            }

            if (child instanceof SeekBar) {
                CharSequence desc = child.getContentDescription();
                String label = cleanControlTitle(desc);
                if (!label.isEmpty()) {
                    addUnique(out, seen, new Entry(tab, label, joinPath(crumb),
                            adjacentHint(parent, i), true, child, activeExpanders, null));
                }
                continue;
            }

            if (child instanceof TextView) {
                TextView tv = (TextView) child;
                String text = cleanControlTitle(tv.getText());
                if (text.length() >= 3 && !text.equals(lastCrumb(crumb)) && isChoiceHeading(parent, i, tv)) {
                    String options = collectSegmentOptions(parent, i + 1);
                    addUnique(out, seen, new Entry(tab, text, joinPath(crumb), options,
                            true, tv, activeExpanders, null));
                }
                continue;
            }

            if (child instanceof ViewGroup) {
                walk(tab, (ViewGroup) child, crumb, activeExpanders, cardTitles, expanders,
                        expanderHeaders, skippedSubtrees, out, seen);
            }
        }
    }

    private static boolean isChoiceHeading(ViewGroup parent, int index, TextView tv) {
        if (index + 1 >= parent.getChildCount()) return false;
        View next = parent.getChildAt(index + 1);
        if (!(next instanceof ViewGroup) || next.getVisibility() != View.VISIBLE) return false;
        ViewGroup row = (ViewGroup) next;
        int clickableTexts = 0;
        for (int i = 0; i < row.getChildCount(); i++) {
            View v = row.getChildAt(i);
            if (v.getVisibility() == View.VISIBLE && v instanceof TextView && !(v instanceof Button) && v.isClickable()) clickableTexts++;
        }
        return clickableTexts >= 2 && !tv.isClickable();
    }

    private static String collectSegmentOptions(ViewGroup parent, int rowIndex) {
        if (rowIndex >= parent.getChildCount()) return "";
        View v = parent.getChildAt(rowIndex);
        if (!(v instanceof ViewGroup)) return "";
        ViewGroup row = (ViewGroup) v;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < row.getChildCount(); i++) {
            View c = row.getChildAt(i);
            if (c.getVisibility() == View.VISIBLE && c instanceof TextView) {
                CharSequence t = ((TextView) c).getText();
                if (t != null && t.length() > 0) {
                    if (sb.length() > 0) sb.append(' ');
                    sb.append(t);
                }
            }
        }
        return sb.toString();
    }

    private static String adjacentHint(ViewGroup parent, int index) {
        if (index + 1 >= parent.getChildCount()) return "";
        View next = parent.getChildAt(index + 1);
        if (next.getVisibility() == View.VISIBLE && next instanceof TextView && !(next instanceof Button) && !(next instanceof Switch)
                && !next.isClickable()) {
            CharSequence t = ((TextView) next).getText();
            return t == null ? "" : t.toString();
        }
        return "";
    }

    private static String collectDirectHints(ViewGroup group) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < group.getChildCount(); i++) {
            View c = group.getChildAt(i);
            if (c.getVisibility() == View.VISIBLE && c instanceof TextView && !(c instanceof Button) && !(c instanceof Switch) && !c.isClickable()) {
                CharSequence t = ((TextView) c).getText();
                if (t != null && t.length() > 0) {
                    if (sb.length() > 0) sb.append(' ');
                    sb.append(t);
                }
            }
        }
        return sb.toString();
    }

    private static String collectChildHints(View view) {
        return view instanceof ViewGroup ? collectDirectHints((ViewGroup) view) : "";
    }

    static String cleanControlTitle(CharSequence raw) {
        if (raw == null) return "";
        String s = raw.toString().trim();
        while (s.endsWith("↗") || s.endsWith("▾") || s.endsWith("▴") || s.endsWith("›")) {
            s = s.substring(0, s.length() - 1).trim();
        }
        return s;
    }

    private static String lastCrumb(List<String> crumb) {
        return crumb.isEmpty() ? "" : crumb.get(crumb.size() - 1);
    }

    private static String joinPath(List<String> crumb) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < crumb.size(); i++) {
            String part = crumb.get(i);
            if (part == null || part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" → ");
            sb.append(part);
        }
        return sb.toString();
    }

    private static void addUnique(List<Entry> out, Set<String> seen, Entry entry) {
        if (entry == null || entry.title.isEmpty()) return;
        String key = entry.tabIndex + "|" + entry.normPath + "|" + entry.normTitle;
        if (seen.add(key)) out.add(entry);
    }
}
