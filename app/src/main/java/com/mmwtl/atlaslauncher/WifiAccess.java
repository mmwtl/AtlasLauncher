package com.mmwtl.atlaslauncher;

import android.net.Network;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.CompletableFuture;
import java.util.function.ToIntFunction;

enum WifiAccess {
    UNKNOWN, FULL, LIMITED, OFFLINE;

    private static final String GOOGLE = "https://www.google.com/generate_204";

    static CompletableFuture<WifiAccess> check(ToIntFunction<String> request) {
        CompletableFuture<Boolean> local = CompletableFuture.supplyAsync(() ->
                reachable(request.applyAsInt("https://ya.ru/")));
        CompletableFuture<Boolean> external = CompletableFuture.supplyAsync(() ->
                request.applyAsInt(GOOGLE) == 204 || reachable(request.applyAsInt("https://github.com/")));
        return external.thenCombine(local, (full, limited) -> full ? FULL : limited ? LIMITED : OFFLINE);
    }

    private static boolean reachable(int code) {
        return code >= 200 && code < 400;
    }

    static int response(Network network, String url) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) network.openConnection(new URL(url));
            connection.setRequestMethod(GOOGLE.equals(url) ? "GET" : "HEAD");
            connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(3000);
            connection.setReadTimeout(3000);
            return connection.getResponseCode();
        } catch (IOException | RuntimeException ignored) {
            return -1;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
