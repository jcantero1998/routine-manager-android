plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

tasks.register("testAll") {
    group = "verification"
    description = "Runs JVM unit tests across :wear-protocol, :wear, and :app."
    dependsOn(":wear-protocol:test", ":wear:testDebugUnitTest", ":app:testDebugUnitTest")
}

tasks.register("verifyAll") {
    group = "verification"
    description = "Runs all JVM unit tests, Android Lint, and debug builds across all modules."
    dependsOn(
        "testAll",
        ":wear:lintDebug",
        ":app:lintDebug",
        ":wear:assembleDebug",
        ":app:assembleDebug",
    )
}
