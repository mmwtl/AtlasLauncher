package com.mmwtl.atlaslauncher;

import static org.junit.Assert.assertArrayEquals;

import com.mmwtl.atlaslauncher.HomeActivity.WidgetPlacement;

import org.junit.Test;

import java.util.Arrays;

public class WidgetRefreshTest {
    @Test
    public void includesInactiveStackMembersAndOtherPagesOnceWithoutBuiltIns() {
        WidgetPlacement first = new WidgetPlacement(17, 0, 0, 1, 1);
        WidgetPlacement other = new WidgetPlacement(42, 0, 0, 1, 1);
        other.page = 2;
        other.stack = "group";
        other.stackActive = false;
        assertArrayEquals(new int[]{17, 42}, WidgetPlacement.externalIds(Arrays.asList(
                new WidgetPlacement(-12, 0, 0, 1, 1), first, other, first,
                new WidgetPlacement(0, 0, 0, 1, 1))));
    }
}
