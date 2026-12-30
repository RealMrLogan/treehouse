import java.util.Properties

plugins {
    id("com.android.application")
}

// Release signing is optional: without keystore.properties the release build is unsigned.
val signing = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.isFile }?.inputStream()?.use(::load)
}

// Every commit on main becomes a release, so the number of commits is the version. This needs the whole Git history.
val commits = providers.exec {
    commandLine("git", "rev-list", "--count", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.map { it.trim().toIntOrNull() ?: 1 }

android {
    namespace = "io.github.realmrlogan.treehouse"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "io.github.realmrlogan.treehouse"
        // Both tablets run LineageOS 24, which is Android 17.
        minSdk = 37
        targetSdk = 37
        versionCode = commits.get()
        versionName = "0.1.${commits.get()}"
        // Another address is for testing updates against a server of your own, with a debug build.
        val releases = findProperty("releasesUrl") ?: "https://api.github.com/repos/RealMrLogan/treehouse/releases/latest"
        buildConfigField("String", "RELEASES_URL", "\"$releases\"")
    }

    signingConfigs {
        if (signing.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures.buildConfig = true

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        warningsAsErrors = true
        // Version updates should not break the build of an unchanged commit.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
}

// The app itself has no dependencies. JUnit is for tests only.
dependencies {
    testImplementation("junit:junit:4.13.2")
    // Android's own copy of this is only a stub in unit tests.
    testImplementation("org.json:json:20250517")
}
