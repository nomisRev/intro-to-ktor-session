// Compiles the Kotlin fences of the deck. `npm run snippets` (slidev-kotlin-snippets,
// shipped by slidev-theme-kotlin) writes one file per fence under
// src/main/kotlin/presentation/snippets/; src/main/kotlin/presentation/support/ is the
// hand-written context those fences use without defining.
plugins {
  id("org.jetbrains.kotlin.jvm") version "2.4.20"
  id("org.jetbrains.kotlin.plugin.serialization") version "2.4.20"
}

// Pinned for the session: the behaviour on the slides was observed on these versions
// (see demos/, which pins the same ones).
val ktorVersion = "3.6.0"
val exposedVersion = "1.5.0"

repositories {
  mavenCentral()
}

dependencies {
  for (module in listOf(
    "core", "netty", "content-negotiation", "status-pages", "request-validation",
    "default-headers", "compression", "conditional-headers", "caching-headers", "cors",
    "call-id", "call-logging", "auth", "auth-jwt", "auth-oidc", "test-host",
  )) implementation("io.ktor:ktor-server-$module:$ktorVersion")
  implementation("io.ktor:ktor-serialization-kotlinx-json:$ktorVersion")
  implementation("io.ktor:ktor-client-content-negotiation:$ktorVersion")

  implementation("org.jetbrains.exposed:exposed-core:$exposedVersion")
  implementation("org.jetbrains.exposed:exposed-jdbc:$exposedVersion")
  implementation("org.jetbrains.exposed:exposed-r2dbc:$exposedVersion")
  implementation("com.zaxxer:HikariCP:6.3.0")
  implementation("com.h2database:h2:2.3.232")
  // The integration-test slides of part 1 start a PostgreSQL container.
  implementation("org.testcontainers:postgresql:1.21.4")

  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
  implementation("com.auth0:java-jwt:4.6.0")
  implementation("ch.qos.logback:logback-classic:1.6.3")
  // The test slides are fences like any other, so the test API is on the main classpath.
  implementation(kotlin("test-junit5"))
}

kotlin {
  jvmToolchain(21)
  compilerOptions.freeCompilerArgs.addAll(
    // The typed authentication API is experimental in Ktor 3.6.0.
    "-opt-in=io.ktor.utils.io.ExperimentalKtorApi",
  )
}

// Generation is explicit: check must fail if the checked-in snippets lag the deck.
val snippetsCheck = tasks.register<Exec>("snippetsCheck") {
  commandLine("npm", "run", "snippets:check")
}

tasks.check { dependsOn(snippetsCheck) }
