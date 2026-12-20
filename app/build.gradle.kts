import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

val releaseSigningPropertiesPath = providers.environmentVariable("ONETHING_SIGNING_PROPERTIES")
    .orElse("${System.getProperty("user.home")}/.onething-signing/keystore.properties")
    .get()
val releaseSigningPropertiesFile = file(releaseSigningPropertiesPath)
val releaseSigningProperties = Properties().apply {
    if (releaseSigningPropertiesFile.isFile) {
        releaseSigningPropertiesFile.inputStream().use(::load)
    }
}

fun releaseSigningValue(environmentName: String, propertyName: String): String? =
    providers.environmentVariable(environmentName).orNull
        ?.takeIf(String::isNotBlank)
        ?: releaseSigningProperties.getProperty(propertyName)?.takeIf(String::isNotBlank)

val releaseKeystorePath = releaseSigningValue("ONETHING_KEYSTORE_FILE", "storeFile")
val releaseStorePassword = releaseSigningValue("ONETHING_STORE_PASSWORD", "storePassword")
val releaseKeyAlias = releaseSigningValue("ONETHING_KEY_ALIAS", "keyAlias")
val releaseKeyPassword = releaseSigningValue("ONETHING_KEY_PASSWORD", "keyPassword")
val releaseSigningValues = listOf(
    releaseKeystorePath,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
)
val hasAnyReleaseSigningValue = releaseSigningValues.any { it != null }
val hasCompleteReleaseSigning = releaseSigningValues.all { it != null }

if (hasAnyReleaseSigningValue && !hasCompleteReleaseSigning) {
    throw GradleException(
        "OneThing Release signing is incomplete. Provide storeFile, storePassword, " +
            "keyAlias and keyPassword together.",
    )
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Only the production variant can include the SDK. No private OpenAPI credentials belong here.
val enableUmeng = providers.gradleProperty("onethingUmeng").orNull == "true"
val umengAppKey = if (enableUmeng) providers.environmentVariable("ONETHING_UMENG_APP_KEY").orNull.orEmpty() else ""
require(!enableUmeng || Regex("[a-zA-Z0-9]{24}").matches(umengAppKey)) {
    "Set ONETHING_UMENG_APP_KEY to the Android application AppKey for an analytics release."
}

android {
    namespace = "com.boxsmall.onething"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.boxsmall.onething"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "1.3.0"
        buildConfigField("boolean", "ANALYTICS_AVAILABLE", "false")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
    }

    signingConfigs {
        if (hasCompleteReleaseSigning) {
            create("release") {
                storeFile = file(requireNotNull(releaseKeystorePath))
                storePassword = requireNotNull(releaseStorePassword)
                keyAlias = requireNotNull(releaseKeyAlias)
                keyPassword = requireNotNull(releaseKeyPassword)
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = true
            }
        }
    }

    buildTypes {
        debug {
            val isolatedAudit = providers.gradleProperty("onethingAudit").orNull == "true"
            applicationIdSuffix = if (isolatedAudit) ".audit" else ".debug"
            versionNameSuffix = "-debug"
            resValue("string", "app_name", if (isolatedAudit) "一件 验收" else "一件 Debug")
        }
        release {
            buildConfigField("boolean", "ANALYTICS_AVAILABLE", enableUmeng.toString())
            if (enableUmeng) buildConfigField("String", "UMENG_APP_KEY", "\"$umengAppKey\"")
            if (hasCompleteReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        create("releaseAudit") {
            initWith(getByName("release"))
            buildConfigField("boolean", "ANALYTICS_AVAILABLE", "false")
            buildConfigField("String", "UMENG_APP_KEY", "\"\"")
            applicationIdSuffix = ".releaseaudit"
            resValue("string", "app_name", "一件 发布验收")
            matchingFallbacks += listOf("release")
        }
    }

    sourceSets {
        getByName("debug").kotlin.directories.add("src/noAnalytics/java")
        getByName("releaseAudit").kotlin.directories.add("src/noAnalytics/java")
        getByName("release").apply {
            if (enableUmeng) {
                kotlin.directories.add("src/withAnalytics/java")
                manifest.srcFile("src/withAnalytics/AndroidManifest.xml")
            } else {
                kotlin.directories.add("src/noAnalytics/java")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        freeCompilerArgs.add("-Xannotation-default-target=param-property")
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

// Host tests are pure JVM tests. Do not inherit a Windows PATH containing embedded
// quotes as java.library.path: it can split the test worker's Java command line.
tasks.withType<Test>().configureEach {
    systemProperty("java.library.path", layout.projectDirectory.dir("src/test/jniLibs").asFile.absolutePath)
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.glance.widget)
    if (enableUmeng) {
        add("releaseImplementation", libs.umeng.common)
        add("releaseImplementation", libs.umeng.asms)
    }
    implementation(libs.lottie.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.kotlinx.coroutines.android)
    ksp(libs.androidx.room.compiler)

    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(libs.junit)
    androidTestImplementation(composeBom)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.room.testing)
}
