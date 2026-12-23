plugins {
    id("com.android.application")
}

android {
    sourceSets.getByName("main").java.srcDir(rootProject.file("shared/java"))
    namespace = "com.ecarx.systemui.plugin"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ecarx.systemui.plugin"
        minSdk = 26
        targetSdk = 35
        versionCode = 786
        versionName = "1.0-atlas"
    }

    buildTypes {
        release {
            // Keep reflection entry points intact without extra ProGuard complexity; sign with debug key
            // so the bind-mounted plugin APK is always valid ZIP-signed without requiring release secrets.
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

val compileSamplingStub = tasks.register<JavaCompile>("compileSamplingStub") {
    source = fileTree(project.file("stubs"))
    classpath = files(android.bootClasspath)
    destinationDirectory.set(layout.buildDirectory.dir("generated/stubs/classes"))
    sourceCompatibility = "17"
    targetCompatibility = "17"
}

val jarSamplingStub = tasks.register<Jar>("jarSamplingStub") {
    dependsOn(compileSamplingStub)
    from(compileSamplingStub.map { it.destinationDirectory })
    archiveFileName.set("sampling-stubs.jar")
    destinationDirectory.set(layout.buildDirectory.dir("generated/stubs"))
}

dependencies {
    compileOnly(files(jarSamplingStub))
    testImplementation("junit:junit:4.13.2")
}
