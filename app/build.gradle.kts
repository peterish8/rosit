plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

val appVersionCode = providers.gradleProperty("appVersionCode").orElse("12").get().toInt()
val appVersionName = providers.gradleProperty("appVersionName").orElse("1.3.8").get()
val googleWebClientId = providers.gradleProperty("googleWebClientId").orElse(providers.environmentVariable("GOOGLE_WEB_CLIENT_ID")).orElse("860094116041-uofjhmji8vndnhdvv4s29rd2k0pq95sn.apps.googleusercontent.com").get()
val sharedConvexUrl = providers.gradleProperty("sharedConvexUrl").orElse(providers.environmentVariable("SHARED_CONVEX_URL")).orElse("").get()
val sharedWorkerUrl = providers.gradleProperty("sharedWorkerUrl").orElse(providers.environmentVariable("SHARED_WORKER_URL")).orElse("").get()
val releaseStoreFile = providers.gradleProperty("releaseStoreFile").orNull
val releaseKeyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
val releaseStorePassword = providers.environmentVariable("ANDROID_STORE_PASSWORD").orNull
val releaseKeyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull
val canSignRelease = releaseStoreFile != null && releaseKeyAlias != null && releaseStorePassword != null && releaseKeyPassword != null

android {
    namespace = "com.peterish8.rosit"
    compileSdk = 36

    signingConfigs {
        if (canSignRelease) {
            create("automation") {
                storeFile = file(checkNotNull(releaseStoreFile))
                keyAlias = checkNotNull(releaseKeyAlias)
                storePassword = checkNotNull(releaseStorePassword)
                keyPassword = checkNotNull(releaseKeyPassword)
            }
        }
    }

    defaultConfig {
        applicationId = "com.peterish8.rosit"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField("String", "SHARED_CONVEX_URL", "\"https://giant-gopher-153.convex.cloud\"")
            buildConfigField("String", "SHARED_WORKER_URL", "\"https://rosit-private-media-dev.fitsync-ojt.workers.dev\"")
        }
        // CI supplies the dedicated key. Local validation can assemble the unsigned release.
        release {
            buildConfigField("String", "SHARED_CONVEX_URL", "\"$sharedConvexUrl\"")
            buildConfigField("String", "SHARED_WORKER_URL", "\"$sharedWorkerUrl\"")
            if (canSignRelease) signingConfig = signingConfigs.getByName("automation")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Robolectric fetches Android runtime jars independently of Gradle repositories.
            it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
        }
        animationsDisabled = true
    }
    sourceSets {
        // Exported Room schemas feed MigrationTestHelper in instrumentation tests.
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)

    // room-testing needs serialization 1.8.x, and the test APK shares the app's resolved versions.
    constraints {
        implementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.8.1")
    }

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.process)
    implementation(libs.navigation.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.biometric)
    implementation(libs.coil.compose)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.work.runtime.ktx)
    implementation(libs.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)

    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.work.testing)
    androidTestImplementation(libs.coroutines.test)
}
