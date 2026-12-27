package com.mmwtl.atlaslauncher;

final class PinnedBarFiles {
    static final String DALVIK_CACHE_ARM64_DIR = "/data/dalvik-cache/arm64";
    static final String STAGED_DEX2OAT_APK_NAME = "atlas_dalvik_stage.apk";

    static String dalvikCacheDexPath(String targetApkPath) {
        return DALVIK_CACHE_ARM64_DIR + "/" + flattenPath(targetApkPath) + "@classes.dex";
    }

    static String dalvikCacheVdexPath(String targetApkPath) {
        return DALVIK_CACHE_ARM64_DIR + "/" + flattenPath(targetApkPath) + "@classes.vdex";
    }

    private static String flattenPath(String path) {
        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("Пустой путь APK");
        }
        String trimmed = path.startsWith("/") ? path.substring(1) : path;
        return trimmed.replace('/', '@');
    }
}
