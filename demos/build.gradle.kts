plugins {
  id("org.jetbrains.kotlin.jvm") version "2.4.20"
  id("org.jetbrains.kotlin.plugin.serialization") version "2.4.20"
}
val ktorVersion = "3.6.0"
repositories { mavenCentral() }
dependencies {
  for (m in listOf("core", "netty", "content-negotiation", "status-pages", "request-validation",
    "default-headers", "compression", "conditional-headers", "caching-headers", "cors", "test-host",
    "auth", "auth-jwt"))
    implementation("io.ktor:ktor-server-$m:$ktorVersion")
  implementation("io.ktor:ktor-serialization-kotlinx-json:$ktorVersion")
  implementation("io.ktor:ktor-client-cio:$ktorVersion")
  implementation("org.jetbrains.exposed:exposed-core:1.5.0")
  implementation("org.jetbrains.exposed:exposed-jdbc:1.5.0")
  implementation("com.h2database:h2:2.3.232")
  implementation("org.jetbrains.exposed:exposed-r2dbc:1.5.0")
  implementation("io.r2dbc:r2dbc-h2:1.0.0.RELEASE")
  implementation("com.auth0:java-jwt:4.6.0")
  implementation("org.slf4j:slf4j-nop:2.0.17")
}
kotlin {
  // The typed authentication API is experimental in Ktor 3.6.0.
  compilerOptions.freeCompilerArgs.add("-opt-in=io.ktor.utils.io.ExperimentalKtorApi")
}
tasks.register<JavaExec>("demo") {
  classpath = sourceSets["main"].runtimeClasspath
  mainClass = providers.gradleProperty("main")
}
