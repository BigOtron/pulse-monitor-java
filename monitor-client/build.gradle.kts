plugins {
    application
    alias(libs.plugins.javafx)
}

javafx {
    version = "21.0.13"
    modules = listOf("javafx.controls", "javafx.fxml")
}

dependencies {
    implementation(project(":monitor-common"))
    runtimeOnly(libs.logback)
}

application { mainClass = "com.pulsemonitor.client.ClientMain" }
