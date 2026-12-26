plugins {
    alias(libs.plugins.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.worknai.aibus"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.worknai.aibus"
        minSdk = 26
        targetSdk = 37
        versionCode = 11
        versionName = "1.0.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            val usb = providers.gradleProperty("AIBUS_USB_UAT").orNull == "true"
            val sdkTest = providers.gradleProperty("AIBUS_TEST_NATIVE_CHECKOUT").orNull?.let { it == "true" } ?: true
            buildConfigField("boolean", "NATIVE_CHECKOUT", sdkTest.toString())
            applicationIdSuffix = if (usb) ".uat" else ".debug"
            val endpoint = if (usb) {
                "http://127.0.0.1:4187/api/v1/"
            } else {
                providers.gradleProperty("AIBUS_API")
                    .orElse("https://api.aibus.store/api/v1/")
                    .get()
            }
            buildConfigField("String", "API", "\"$endpoint\"")
            buildConfigField("String", "CASHFREE_ENV", "\"sandbox\"")
        }
        release {
            buildConfigField("boolean", "NATIVE_CHECKOUT", "true")
            val url = providers.gradleProperty("AIBUS_API")
                .orElse("https://api.aibus.store/api/v1/")
                .get()
            require(url.matches(Regex("https://[a-zA-Z0-9.-]+(:[0-9]+)?/api/v1/")))
            buildConfigField("String", "API", "\"$url\"")
            buildConfigField("String", "CASHFREE_ENV", "\"production\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.navigation)
    implementation(libs.icons)
    implementation(libs.vm)
    implementation(libs.lifecycle)
    implementation(libs.retrofit)
    implementation(libs.converter)
    implementation(libs.json)
    implementation(libs.cashfree)
    implementation(libs.browser)
    implementation(libs.hilt)
    ksp(libs.daggerCompiler)
    implementation(libs.room)
    ksp(libs.roomCompiler)
    implementation(libs.preferences)
    implementation(libs.playServicesAuth)
    implementation(libs.playServicesAuthPhone)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    testImplementation(libs.coroutinesTest)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

// Hilt's annotation processors must read metadata emitted by the app compiler.
val metadataVersion = libs.versions.kotlin.get()
configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin" && requested.name == "kotlin-metadata-jvm") {
            useVersion(metadataVersion)
        }
    }
}
