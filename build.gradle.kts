import java.time.Duration

plugins {
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
    application
}

group = "ru.kazantsev.nsmp"
version = "0.1.0"

repositories {
    mavenCentral()
    maven {
        url = uri("https://maven.pkg.github.com/exeki/*")
        credentials {
            username = System.getenv("GITHUB_USERNAME")
            password = System.getenv("GITHUB_TOKEN")
        }
    }
}

val mcpVersion = "0.16.0"
val ktorVersion = "3.5.2"

dependencies {
    runtimeOnly("org.slf4j:slf4j-simple:2.0.20")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    implementation("ru.kazantsev.nsmp:basic_api_connector:1.9.6")
    implementation("io.ktor:ktor-server-cio:$ktorVersion")
    implementation("io.ktor:ktor-server-status-pages:$ktorVersion")
    implementation("io.ktor:ktor-server-call-logging:$ktorVersion")
    testImplementation("io.ktor:ktor-client-cio:$ktorVersion")
    implementation("io.modelcontextprotocol:kotlin-sdk-server:${mcpVersion}")
    testImplementation("io.modelcontextprotocol:kotlin-sdk-client:${mcpVersion}")
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(21)
}

tasks.test {
    useJUnitPlatform { excludeTags("integration") }
}

application { mainClass.set("ru.kazantsev.nsmp.common_mcp_server.Application") }

tasks.register<Test>("integrationTest") {
    description = "Checks EXEKI1 (or NSMP_TEST_INSTALLATION_ID) through MCP using the local connector config"
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("integration") }
    environment("NSMP_TEST_INSTALLATION_ID", System.getenv("NSMP_TEST_INSTALLATION_ID") ?: "EXEKI1")
    outputs.upToDateWhen { false }
    timeout.set(Duration.ofMinutes(2))
}

tasks.register<JavaExec>("runDev") {
    description = "Runs the MCP server with application-dev.conf"
    group = "application"
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set(application.mainClass)
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(21))
    })
    args("-config=${layout.projectDirectory.file("src/main/resources/application-dev.conf").asFile.absolutePath}")
}
