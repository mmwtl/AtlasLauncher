plugins {
    id("com.android.application")
}

val appVersionCode = 422
val appVersionName = "3.0.1"
val branchName = providers.exec {
    commandLine("git", "branch", "--show-current")
}.standardOutput.asText.get().trim()
val safeBranchName = branchName.replace(Regex("[^A-Za-z0-9._-]+"), "-")
    .trim('.', '-').ifEmpty { "detached" }
val effectiveVersionName = if (branchName == "main") appVersionName else "$appVersionName-$safeBranchName"
val secureSigningFile = providers.gradleProperty("secure.signing").orNull?.let { rootProject.file(it) }

base {
    archivesName.set("$effectiveVersionName[${appVersionCode}]AtlasLauncher")
}

android {
    sourceSets.getByName("main").java.srcDir(rootProject.file("shared/java"))
    namespace = "com.mmwtl.atlaslauncher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.geely.atlaslauncher"
        minSdk = 26
        targetSdk = 28
        versionCode = appVersionCode
        versionName = effectiveVersionName
    }

    buildTypes {
        release {
            // R8 runs in full mode (the AGP 8 default).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        getByName("main") {
            assets.srcDir(layout.buildDirectory.dir("generated/systemuiplugin-assets"))
        }
    }
}

val syncSystemUiPluginAsset = tasks.register<Sync>("syncSystemUiPluginAsset") {
    dependsOn(":systemuiplugin:assembleRelease")
    from(project(":systemuiplugin").layout.buildDirectory.file("outputs/apk/release/systemuiplugin-release.apk")) {
        rename { "atlas_systemui_plugin.apk" }
    }
    into(layout.buildDirectory.dir("generated/systemuiplugin-assets"))
}

tasks.matching {
    (it.name.startsWith("merge") || it.name.startsWith("generate")) && it.name.endsWith("Assets")
}.configureEach {
    dependsOn(syncSystemUiPluginAsset)
}

if (secureSigningFile != null && secureSigningFile.isFile) {
    apply(from = secureSigningFile)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
