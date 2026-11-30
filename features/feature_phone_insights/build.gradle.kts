import com.example.util.simpletimetracker.Base
import com.example.util.simpletimetracker.applyAndroidLibrary

plugins {
    alias(libs.plugins.gradleLibrary)
    alias(libs.plugins.kotlin)
    alias(libs.plugins.ksp)
}

applyAndroidLibrary()

android {
    namespace = "${Base.namespace}.feature_phone_insights"

    // Same flavors as the app, so the Play build can use Play Services activity recognition.
    flavorDimensions += "version"
    productFlavors {
        create("base") { dimension = "version" }
        create("play") { dimension = "version" }
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.room)
    implementation(libs.ktx.room)
    ksp(libs.kapt.room)
    implementation(libs.androidx.work)
    implementation(libs.androidx.swipeRefresh)
    "playImplementation"(libs.google.playLocation)

    testImplementation(libs.test.junit)
}
