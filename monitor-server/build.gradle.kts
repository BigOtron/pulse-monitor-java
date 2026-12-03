plugins { application }

dependencies {
    implementation(project(":monitor-common"))
    implementation(libs.hikari)
    implementation(libs.flyway.core)
    runtimeOnly(libs.flyway.postgresql)
    runtimeOnly(libs.postgresql)
    runtimeOnly(libs.logback)
    testImplementation(libs.testcontainers.postgresql)
}

application { mainClass = "com.pulsemonitor.server.ServerMain" }
