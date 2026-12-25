plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// The release keeps the old app's id, so Android installs it over the old app and the library stays.
// Its version code must stay above every published build (2.1.0 is 23).
val appVersionCode = providers.gradleProperty("appVersionCode").orElse("31").get().toInt()
val appVersionName = providers.gradleProperty("appVersionName").orElse("2.2.6").get()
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
        if (canSignRelease) create("automation") {
            storeFile = file(checkNotNull(releaseStoreFile))
            keyAlias = checkNotNull(releaseKeyAlias)
            storePassword = checkNotNull(releaseStorePassword)
            keyPassword = checkNotNull(releaseKeyPassword)
        }
    }
    defaultConfig {
        applicationId = "com.peterish8.rosit"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
    }
    buildTypes {
        // A test build sits beside the real app under its own id, so it can never touch the real library.
        debug {
            applicationIdSuffix = ".v2test"
            versionNameSuffix = "-test"
            resValue("string", "app_label", "Rosit v2 test")
            buildConfigField("String", "SHARED_CONVEX_URL", "\"https://giant-gopher-153.convex.cloud\"")
            buildConfigField("String", "SHARED_WORKER_URL", "\"https://rosit-private-media-dev.fitsync-ojt.workers.dev\"")
        }
        release {
            resValue("string", "app_label", "Rosit")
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
    buildFeatures { compose = true; buildConfig = true; resValues = true }
    androidResources { noCompress += "mp4" }
    sourceSets["test"].assets.srcDir("schemas")
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "2g"
            it.maxParallelForks = 3
            it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
            it.systemProperty("rosit.shots", rootProject.layout.buildDirectory.dir("shots").get().asFile.path)
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            // Pictures to use in the screen tests; without them plain colours stand in.
            providers.gradleProperty("rosit.models").orNull?.let { models -> it.systemProperty("rosit.models", models) }
            providers.gradleProperty("rosit.photos").orNull?.let { photos -> it.systemProperty("rosit.photos", photos) }
        }
    }
    // A release is three files: one for new phones, one for old phones, and one for every phone, to share and for 2.1.1 and older.
    splits { abi { isEnable = providers.gradleProperty("perPhone").isPresent; reset(); include("arm64-v8a", "armeabi-v7a"); isUniversalApk = true } }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // The search engine is large. Packed, the update stays small enough to download.
        jniLibs.useLegacyPackaging = true
        // Only emulators have this processor, and words still work there.
        jniLibs.excludes += "lib/x86/libonnxruntime*.so"
    }
}

// Phones only. The other two kinds are for emulators, which run these as well, and were a third of the download.
// The last three are processors no supported phone has; a library (JNA, under Convex) still ships them.
androidComponents { onVariants(selector().withBuildType("release")) { it.packaging.jniLibs.excludes.addAll("lib/x86/**", "lib/x86_64/**", "lib/armeabi/**", "lib/mips/**", "lib/mips64/**") } }

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
room { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation("dev.convex:android-convexmobile:0.8.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    // Google sign-in for the shared buckets that already exist.
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.process)
    implementation(libs.lifecycle.viewmodel.compose)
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
    implementation(libs.mlkit.labels)
    implementation(libs.mlkit.prompt)
    implementation(libs.mlkit.speech)
    // Runs the search models on the phone. The models themselves are downloaded only when asked for.
    implementation(libs.onnxruntime.android)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.work.testing)
    testImplementation(libs.room.testing)
    // Only where the models are at hand: the same engine on this computer, to compare it with what was measured.
    if (providers.gradleProperty("rosit.models").isPresent) testImplementation(libs.onnxruntime.jvm)
    debugImplementation(libs.compose.ui.test.manifest)
}


