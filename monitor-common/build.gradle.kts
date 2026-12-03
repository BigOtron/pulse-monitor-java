plugins { `java-library` }

dependencies {
    api(libs.jackson.databind)
    implementation(libs.jackson.jsr310)
    testRuntimeOnly(libs.logback)
}
