plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    ndkVersion = "30.0.16248370"
    namespace = "com.kuva.vpn"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.kuva.vpn"
        minSdk = 26
        targetSdk = 36
        versionCode = 6028
        versionName = "1.4.4"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
        ndk {
            // ABIs shipped in core-engine/libs. x86 is NOT shipped: the
            // Aether core has no x86 build upstream, so Swift/Psiphon could
            // never work there (Xray-only half-broken APK is worse than none).
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    splits {
        abi {
            // Per-ABI release APKs + one universal APK (GitHub Releases / sideload).
            // Splits apply ONLY to release/bundle tasks: a plain debug Run then
            // packages ONE apk instead of five (packaging 5 APKs was the single
            // biggest slow-down of every build since ABI splits were added).
            // Splits must ONLY be on for assembleRelease (GitHub APKs).
            // bundleRelease must build with splits OFF: the AAB bundle task
            // crashes with "Sequence contains more than one matching element"
            // when multiple split outputs exist (AGP 8.9.x bug).
            isEnable = gradle.startParameter.taskNames.any {
                it.contains("assembleRelease", true)
            }
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    signingConfigs {
        create("release") {
            // Supply securely via ~/.gradle/gradle.properties or env vars Ã¢â‚¬â€ never commit secrets.
            val ks = System.getenv("KUVA_KEYSTORE") ?: project.findProperty("KUVA_KEYSTORE") as String?
            val ksp = System.getenv("KUVA_KEYSTORE_PASSWORD") ?: project.findProperty("KUVA_KEYSTORE_PASSWORD") as String?
            val ka = System.getenv("KUVA_KEY_ALIAS") ?: project.findProperty("KUVA_KEY_ALIAS") as String?
            val kap = System.getenv("KUVA_KEY_PASSWORD") ?: project.findProperty("KUVA_KEY_PASSWORD") as String?
            if (ks != null) {
                storeFile = file(ks)
                storePassword = ksp
                keyAlias = ka
                keyPassword = kap
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")

            // Clean output names: KUVAVpn-v1.0.0-arm64-v8a.apk etc.
            // (per-ABI versionCode is set in androidComponents below)
            applicationVariants.all {
                outputs.all {
                    val out = (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl)
                        .outputFile.name  // e.g. "app-arm64-v8a-release.apk", "app-universal-release.apk"
                    val abi = out.substringBefore("-release.apk").substringAfter("app-", "")
                    (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl)
                        // name follows versionName automatically on every bump
                        .outputFileName = "KUVAVpn-v" + defaultConfig.versionName + "-" + abi + ".apk"
                }
            }
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }



    // lintVital downloads lint-gradle from dl.google.com which is unreachable
    // from Iran without a VPN Ã¢â‚¬â€ skip lint for release builds entirely (AGP 8.x).
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        // The bundled configless core is an ELF EXECUTABLE (not a loadable
        // library): with the default modern packaging it stays compressed
        // inside the APK and never lands in nativeLibraryDir, so it cannot be
        // exec'd. Legacy packaging extracts it uncompressed + executable.
        jniLibs {
            useLegacyPackaging = true
        }
        resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/AL2.0", "META-INF/LGPL2.1")
    }

    sourceSets {
        getByName("main") {
            jniLibs.srcDir("../core-engine/libs")
            jniLibs.srcDir("../core-engine/swift")
            assets.srcDir("../core-engine/assets")
        }

        getByName("test") {
            assets.srcDir("$projectDir/src/test/assets")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
        )
    }
}

// Per-ABI versionCode: universal < v7a < arm64 < x86_64 (AGP 8 variant API).
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters.firstOrNull {
                it.filterType == com.android.build.api.variant.FilterConfiguration.FilterType.ABI
            }?.identifier ?: "universal"
            val code = when (abi) {
                // 6-series: the bundle (AAB) inherits the SINGLE output's code,
                // so universal APK and the Play AAB share it. The old 1-series
                // (10xx) is burned by the earlier Play uploads; 6xxx keeps
                // both strictly above them (patch 374).
                "universal" -> 6
                "armeabi-v7a" -> 2
                "arm64-v8a" -> 3
                // stays 5 (was x86<5): x86_64 users must keep their upgrade path
                // Ã¢â‚¬â€ a lower code would be a downgrade and block installing over v1.2.0
                "x86_64" -> 5
                else -> 1
            }
            // +5 v1.1.0, +6 v1.1.1, +7 v1.2.0, +8 v1.2.1, +9 v1.2.2, +10 v1.2.3, +11 v1.2.4, +12 v1.2.5, +13 v1.2.7-play (1012 burned by the SDK-35 draft), +14 v1.2.7-play-r2 (1014 burned Ã¢â‚¬â€ superseded before upload), +15 v1.2.7-play-r3 (patch 283 Ã¢â‚¬â€ persistent dashboard update banner opens the Play page; in-app update UI removed from Settings) +19 v1.3.0 (patches 355-363: WireGuard/Gool transports, faster pings, geo refresh, tab drag, crash evidence, organic nav bar, header memory) Ã¢â‚¬â€ +21 v1.3.1 (patch 369-d: mode-aware content bottom padding - 110dp button nav / 62dp gesture) installs over all older ones
            // release 1.4.0: offset bumped 21 -> 22 (every release moves the
            // whole scheme +1 so per-ABI codes never collide between versions)
            output.versionCode.set(code * 1000 + 28)
        }
    }
}

dependencies {
    // --- Core engine bindings (AndroidLibXrayLite AAR built from ./core-engine/libv2ray via gomobile) ---
    implementation(fileTree(mapOf("dir" to "../core-engine", "include" to listOf("*.aar", "*.jar"))))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.security.crypto)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.zxing.core)
    implementation(libs.androidx.work)
    implementation("com.journeyapps:zxing-android-embedded:4.3.0") { isTransitive = false }
    implementation("com.google.zxing:core:3.5.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("app.cash.turbine:turbine:1.1.0")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation(libs.androidx.compose.ui.tooling)
}

