plugins {
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidLibrary) apply false
    alias(libs.plugins.kotlinAndroid) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
}

tasks.register("testAll") {
    group = "verification"
    description = "Runs all JVM tests."
    dependsOn(":engine:jvmTest", ":core:showcase-api:jvmTest")
}
