plugins { application }

dependencies {
    implementation(project(":monitor-common"))
    implementation(libs.oshi)
    runtimeOnly(libs.logback)
}

// Burns CPU for the demo: ./gradlew :monitor-agent:loadGenerator --args="--seconds 60"
tasks.register<JavaExec>("loadGenerator") {
    group = "application"
    description = "Keeps the CPU busy to show a spike and an alert."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass = "com.pulsemonitor.agent.tools.LoadGenerator"
}

application { mainClass = "com.pulsemonitor.agent.AgentMain" }
