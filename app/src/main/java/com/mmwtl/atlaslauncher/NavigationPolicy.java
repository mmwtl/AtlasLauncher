package com.mmwtl.atlaslauncher;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** OneOS uses the last immersive.full or immersive.navigation rule for navigation. */
final class NavigationPolicy {
    private static final String NAV = "immersive.navigation=";

    static String update(String current, String previous, String selected) throws IOException {
        String base = current;
        if (!previous.isEmpty()) {
            int separator = current.lastIndexOf(':');
            base = separator < 0 ? "" : current.substring(0, separator);
            if (!append(base, previous).equals(current)) {
                if (selected.isEmpty() && !current.contains(NAV)) return current;
                throw new IOException("Правила policy_control изменены извне. Проверьте их через ADB.");
            }
        }
        return selected.isEmpty() ? base : append(base, selected);
    }

    private static String append(String base, String selected) throws IOException {
        String filter = "";
        for (String rule : base.split(":")) {
            if (rule.startsWith(NAV) || rule.startsWith("immersive.full=")) {
                filter = rule.substring(rule.indexOf('=') + 1);
            }
        }
        List<String> packages = Arrays.asList(selected.split(","));
        List<String> tokens = new ArrayList<>();
        for (String raw : filter.split(",")) {
            String token = raw.trim();
            if (token.equals("-apps")) throw new IOException("Правило -apps запрещает этот режим");
            if (token.startsWith("-") && packages.contains(token.substring(1))) continue;
            if (!token.isEmpty() && !packages.contains(token)) tokens.add(token);
        }
        tokens.addAll(packages);
        return (base.isEmpty() ? "" : base + ":") + NAV + String.join(",", tokens);
    }
}
