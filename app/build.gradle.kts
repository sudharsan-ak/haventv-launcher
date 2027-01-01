import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.aktvhome.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aktvhome.launcher"
        minSdk = 31
        targetSdk = 35
        versionCode = 6
        versionName = "1.1"
    }

    signingConfigs {
        create("release") {
            if (keystoreProps.isNotEmpty()) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // Shrinking keeps only the handful of Material icons Haven uses out of the full set.
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // Render a QR code for the temporary, local-only wallpaper upload page.
    implementation("com.google.zxing:core:3.5.3")
    // Optional Shizuku task probe, explicitly user-authorized.
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation(project(":haven-core"))
    testImplementation("junit:junit:4.13.2")
}

// haven-core's own tests run with the app's, so `./gradlew testDebugUnitTest` still covers everything.
tasks.matching { it.name == "testDebugUnitTest" }.configureEach {
    dependsOn(":haven-core:test")
}

 // Generate the release metadata alongside the signed APK.
val releaseVersionName = requireNotNull(android.defaultConfig.versionName)
val releaseVersionCode = requireNotNull(android.defaultConfig.versionCode)
val updateMetadata = layout.buildDirectory.file("outputs/apk/release/update.json")
val generateUpdateMetadata = tasks.register("generateUpdateMetadata") {
    inputs.property("versionName", releaseVersionName)
    inputs.property("versionCode", releaseVersionCode)
    outputs.file(updateMetadata)
    doLast {
        val file = updateMetadata.get().asFile
        file.parentFile.mkdirs()
        file.writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(mapOf(
            "versionName" to releaseVersionName,
            "versionCode" to releaseVersionCode,
            "apk" to "haven-$releaseVersionName.apk"
        ))) + "\n")
    }
}
tasks.matching { it.name == "assembleRelease" }.configureEach {
    finalizedBy(generateUpdateMetadata)
}
