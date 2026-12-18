package com.mmwtl.atlaslauncher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.io.IOException;
import org.junit.Test;

public class NavigationPolicyTest {
    @Test
    public void addReplaceAndClear() throws IOException {
        String first = NavigationPolicy.update("", "", "map.one,map.two");
        assertEquals("immersive.navigation=map.one,map.two", first);
        String second = NavigationPolicy.update(first, "map.one,map.two", "map.two");
        assertEquals("immersive.navigation=map.two", second);
        assertEquals("", NavigationPolicy.update(second, "map.two", ""));
    }

    @Test
    public void preservesLastFilterAndRestoresExactOriginal() throws IOException {
        String base = "immersive.navigation=old:immersive.full=apps,-nav,-other:immersive.status=x";
        String result = NavigationPolicy.update(base, "", "nav");
        assertEquals(base + ":immersive.navigation=apps,-other,nav", result);
        assertEquals(base, NavigationPolicy.update(result, "nav", ""));
    }

    @Test
    public void keepsPreexistingSelectionAndOtherRules() throws IOException {
        String base = "immersive.status=*:immersive.navigation=nav,other";
        String result = NavigationPolicy.update(base, "", "nav");
        assertEquals(base, NavigationPolicy.update(result, "nav", ""));
    }

    @Test
    public void doesNotOverwriteExternalChangeOrGlobalDeny() {
        assertThrows(IOException.class, () -> NavigationPolicy.update("immersive.navigation=other", "nav", ""));
        assertThrows(IOException.class, () -> NavigationPolicy.update("immersive.full=-apps", "", "nav"));
    }
}
