import com.example.util.simpletimetracker.Base
import com.example.util.simpletimetracker.applyAndroidLibrary

plugins {
    alias(libs.plugins.gradleLibrary)
    alias(libs.plugins.kotlin)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

applyAndroidLibrary()

android {
    namespace = "${Base.namespace}.feature_task_sync"
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.work)
    implementation(libs.google.gson)
    implementation(libs.google.dagger)
    implementation(libs.okhttp)
    ksp(libs.kapt.dagger)

    testImplementation(libs.test.junit)
    testImplementation(libs.test.mockito)
    testImplementation(libs.test.mockitoKotlin)
    testImplementation(libs.test.mockWebServer)
}
