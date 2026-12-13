package com.mmwtl.atlaslauncher;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;

public class WifiAccessTest {
    @Test public void googleSuccessSkipsGithubEvenWithoutYandex() {
        assertAccess(WifiAccess.FULL, -1, 204, -1);
        assertAccess(WifiAccess.FULL, 200, 204, -1);
    }

    @Test public void githubCanConfirmAccessWhenGoogleFailsOrReturnsAPage() {
        assertAccess(WifiAccess.FULL, -1, -1, 200);
        assertAccess(WifiAccess.FULL, 200, 200, 200);
    }

    @Test public void onlyYandexMeansLimitedAndNoResponsesMeanOffline() {
        assertAccess(WifiAccess.LIMITED, 200, -1, -1);
        assertAccess(WifiAccess.LIMITED, 302, 200, 503);
        assertAccess(WifiAccess.OFFLINE, -1, -1, -1);
        assertAccess(WifiAccess.OFFLINE, 500, 302, 403);
    }

    private static void assertAccess(WifiAccess expected, int yandex, int google, int github) {
        AtomicInteger fallbackCalls = new AtomicInteger();
        WifiAccess result = WifiAccess.check(url -> {
            switch (url) {
                case "https://ya.ru/": return yandex;
                case "https://www.google.com/generate_204": return google;
                case "https://github.com/":
                    fallbackCalls.incrementAndGet();
                    return github;
                default: throw new AssertionError(url);
            }
        }).join();
        assertEquals(expected, result);
        assertEquals(google == 204 ? 0 : 1, fallbackCalls.get());
    }
}
