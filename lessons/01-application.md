---
layout: intro
class: section-slide
kodee: wave
---

<!-- @formatter:off -->

<div class="lesson-number">Part 1</div>

# A running application

## `main`, a module, a route, a test

---
class: table-slide
---

# One catalogue, five endpoints

| Endpoint | Carries |
| --- | --- |
| `GET /products/{id}` | Parameters, JSON, `404`, persistence, conditional `GET` |
| `POST /products` | Deserialization, validation, persistence, admin access |
| `PUT /products/{id}` | Authenticated update, version precondition |
| `GET /me` | Typed principal, a response that must not be stored |
| `GET /public/info` | Content negotiation, `CORS` on one subtree |

<!--
The same small API for two hours. It starts with an in-memory repository
and ends persisted, authenticated, and cacheable. A `Product` has a
`version` from the first slide; part 6 needs it. Every change has a
request in the prepared `.http` file, so each one has an observable result.
-->

---

# `main` starts the server

<DrawnAnnotation text="Netty, port = 8080" label="Engine and port are arguments: nothing is scanned or discovered"  :geometry="{ label: { x: 0.6363, y: 0.3516, width: 0.6438 } }"/>

```kotlin
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty

fun main() {
  embeddedServer(Netty, port = 8080) { // [!this Application]

  }.start(wait = true)
}
```

---

# The engine is a dependency

<DrawnAnnotation text="ktor-server-netty" label="A library on the classpath\nExplicitly imported and configured" :geometry="{ label: { x: 0.7756, y: 0.1032, width: 0.5424 }, connector: { type: 'quadratic', start: { x: 0.5384, y: 0.2675 }, control: { x: 0.6696, y: 0.2790 }, end: { x: 0.6976, y: 0.1509 } } }" />
<DrawnAnnotation text="ktor-server-test-host" label="The same application, in-process, for tests" :geometry="{ label: { x: 0.5971, y: 0.5380, width: 0.5342 }, connector: { type: 'quadratic', start: { x: 0.5281, y: 0.4159 }, control: { x: 0.5288, y: 0.4554 }, end: { x: 0.5280, y: 0.5009 } } }" />

```kotlin gradle
dependencies {
  implementation("io.ktor:ktor-server-netty:3.6.0")
  implementation("io.ktor:ktor-server-content-negotiation:3.6.0")
  implementation("io.ktor:ktor-serialization-kotlinx-json:3.6.0")
  testImplementation("io.ktor:ktor-server-test-host:3.6.0")
}
```

<!--
No starter, no auto-configuration: an artifact per capability, and nothing
is active until the code installs it. Netty is the engine chosen here; CIO,
Jetty, and Tomcat are other artifacts behind the same `embeddedServer`.
-->

---

# Application in a lambda

```kotlin
import io.ktor.server.routing.routing
import io.ktor.server.routing.get
import io.ktor.server.response.respondText
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty

fun main() {
  embeddedServer(Netty, port = 8080) { // [!this Application]
    routing { // [!this Routing]
      get("/") { // [!this RoutingContext]
        call.respondText("Hello world!")
      }
    }
  }.start(wait = true)
}
```

<!--
Start-up is a function you can read top to bottom and put a breakpoint in.
Spring's `SpringApplication.run` and the application context are this
lambda: whatever is not called here does not exist in the application.
-->

---
magic-move
---

# A module is a function `main` calls

<DrawnAnnotation text="Application.module" label="An extension of `Application`: one piece of it, apart from `main`" :geometry="{ label: { x: 0.6266, y: 0.4162, width: 0.5931 }, connector: { type: 'quadratic', start: { x: 0.3047, y: 0.5034 }, control: { x: 0.3273, y: 0.4946 }, end: { x: 0.3287, y: 0.4385 } } }" />

```kotlin
import io.ktor.server.application.Application
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.routing.get
import io.ktor.server.response.respondText
import io.ktor.server.routing.routing

fun main() {
  embeddedServer(Netty, port = 8080) { // [!this Application]
    module()
  }.start(wait = true)
}

fun Application.module() = routing { // [!this Routing]
  get("/") { // [!this RoutingContext]
    call.respondText("Hello world!")
  }
}
```

<!--
Start-up stays in `main`; what the application does moves into a function.
A module is an ordinary extension function: `main` calls it, and so can a
test.
-->

---

# The test runs the same module

<DrawnAnnotation text="testApplication" label="`ktor-server-test-host`: no port, no network" on="0"  :geometry="{ label: { x: 0.7111, y: 0.4225, width: 0.4058 }, connector: { type: 'quadratic', start: { x: 0.6072, y: 0.3215 }, control: { x: 0.6084, y: 0.3486 }, end: { x: 0.6077, y: 0.3813 } } }"/>
<DrawnAnnotation text="module()" label="The function `main` calls" on="1"  :geometry="{ label: { x: 0.6537, y: 0.4324, width: 0.5708 }, connector: { type: 'quadratic', start: { x: 0.5130, y: 0.3664 }, control: { x: 0.5161, y: 0.3961 }, end: { x: 0.5313, y: 0.4099 } } }"/>
<DrawnAnnotation text="client" on="2" label="Comes from `ApplicationTestBuilder`" :geometry="{ label: { x: 0.6436, y: 0.4764 }, connector: { type: 'quadratic', start: { x: 0.3162, y: 0.4625 }, control: { x: 0.3684, y: 0.4971 }, end: { x: 0.4663, y: 0.4807 } } }"/>

<DrawnAnnotation text="assertEquals" on="3" label="Expected, actual: plain `kotlin.test` assertions" :geometry="{ label: { x: 0.6014, y: 0.6562, width: 0.4200 }, connector: { type: 'quadratic', start: { x: 0.2116, y: 0.6056 }, control: { x: 0.2851, y: 0.6677 }, end: { x: 0.4067, y: 0.6667 } } }" />
<DrawnAnnotation text="assertEquals" :line="9" on="3" />

```kotlin
import io.ktor.client.statement.bodyAsText
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogueTest {
  @Test
  fun `the root returns a greeting`() = testApplication { // [!this ApplicationTestBuilder]
    application { module() } // [!this Application]

    val response = client.get("/")

    assertEquals(HttpStatusCode.OK, response.status)
    assertEquals("Hello world!", response.bodyAsText())
  }
}
```

<!--
The first test arrives with the first route. `testApplication` runs the
module on a test engine and hands out a client wired to it. It is an
in-process test: fast, and not a test of Netty, the database, or the
deployment. That distinction comes back in the last part.
-->


---

# See the values with power-assert

```kotlin no-compile
val response = client.get("/")
assertEquals("Hello World!", response.bodyAsText())
```

```console
assertEquals("Hello World!", response.bodyAsText())
                            |        |
                            |        Hello world!
                            HttpResponse[http://localhost/, 200 OK]

Expected <Hello World!>, actual <Hello world!>.
```

<!--
Deliberate failure: uppercase W in the expected value. Console excerpt is
illustrative; response formatting depends on the client engine.
Power-assert instruments assertion calls at compile time.
Source: https://kotlinlang.org/docs/power-assert.html
-->

---

# Add power-assert to Gradle

<DrawnAnnotation text="plugin.power-assert" />
<DrawnAnnotation text="functions" label="By default only `kotlin.assert`"  :geometry="{ label: { x: 0.4046, y: 0.7735 }, connector: { type: 'quadratic', start: { x: 0.1813, y: 0.7431 }, control: { x: 0.2201, y: 0.7453 }, end: { x: 0.2514, y: 0.7644 } } }"/>

```kotlin gradle
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi

plugins {
  kotlin("jvm") version "2.4.20"
  kotlin("plugin.power-assert") version "2.4.20"
}

dependencies {
  testImplementation(kotlin("test"))
}

@OptIn(ExperimentalKotlinGradlePluginApi::class)
powerAssert {
  functions = listOf("kotlin.test.assertEquals")
}
```

<!--
Existing assertions keep working. The compiler adds the diagnostic values.
Source: https://kotlinlang.org/docs/power-assert.html
-->

---

# Configuration is a data class

```kotlin
import kotlinx.serialization.Serializable

@Serializable
data class Config(val host: String, val port: Int)
```

```yaml
# src/main/resources/application.yaml
host: "$HOST:0.0.0.0"
port: "$PORT:8080"
```

<!--
The Kotlin serialization compiler plugin uses the same version as Kotlin:
kotlin("plugin.serialization") version "2.4.20".
The YAML defaults allow local startup; environment variables override them.
-->

---

# Load it with `ApplicationConfig`

<DrawnAnnotation text="ApplicationConfig(&quot;application.yaml&quot;)" label="Read the file, and resolve variables" on="0"  :geometry="{ label: { x: 0.7782, y: 0.3961 }, connector: { type: 'quadratic', start: { x: 0.5254, y: 0.3737 }, control: { x: 0.5572, y: 0.3933 }, end: { x: 0.6010, y: 0.3980 } } }"/>
<DrawnAnnotation text="getAs<Config>" label="deserialize into `Config`" on="1"  :geometry="{ label: { x: 0.4763, y: 0.3928 }, connector: { type: 'quadratic', start: { x: 0.2368, y: 0.4092 }, control: { x: 0.2982, y: 0.4212 }, end: { x: 0.3596, y: 0.3984 } } }"/>
<DrawnAnnotation text="ktor-server-config-yaml" label="HOCON and Yaml support" on="2" />

```kotlin
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.getAs
import kotlinx.serialization.Serializable

@Serializable
data class Config(val host: String, val port: Int)

val config = ApplicationConfig("application.yaml")
  .getAs<Config>()
```

```kotlin gradle
dependencies {
  implementation("io.ktor:ktor-server-config-yaml:3.6.0")
}
```

<!--
Same pattern as ktor-fundamentals and opinionated-ktor-services, lesson 2.
Missing required fields or invalid types fail during loading.
-->

---

# Configure `embeddedServer`

```kotlin
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.getAs
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import kotlinx.serialization.Serializable

@Serializable
data class Config(val host: String, val port: Int)

fun main() {
  val config = ApplicationConfig("application.yaml").getAs<Config>()
  embeddedServer(Netty, host = config.host, port = config.port) {
    module()
  }.start(wait = true)
}
```

---
magic-move
---

# Pass `ProductService` to the module

```kotlin
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.getAs
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import kotlinx.serialization.Serializable

@Serializable
data class Config(val host: String, val port: Int, val dataSource: DataSource)

fun main() {
  val config = ApplicationConfig("application.yaml").getAs<Config>()
  val dependencies = dependencies(config.dataSource)
  embeddedServer(Netty, host = config.host, port = config.port) {
    module(dependencies.products)
  }.start(wait = true)
}
```

---
magic-move
---

# Pass `ProductService` to the module

```kotlin
import io.ktor.server.application.Application
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.getAs
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import kotlinx.serialization.Serializable

@Serializable
data class Config(val host: String, val port: Int, val dataSource: DataSource)

fun main() {
  val config = ApplicationConfig("application.yaml").getAs<Config>()
  val dependencies = dependencies(config.dataSource)
  embeddedServer(Netty, host = config.host, port = config.port) {
    module(dependencies.products)
  }.start(wait = true)
}

fun Application.module(products: ProductService) {
  productRoutes(products)
}
```

<!--
Dependency construction is ordinary code in application set-up. The module
does not look anything up: it receives a `ProductService`, today the
in-memory one, after the break the Exposed one, in a test whichever the
test passes.
-->

---

# A route is a path and a handler

<DrawnAnnotation text="get(&quot;/products/{id}&quot;)" on="0" :geometry="{ label: { x: 0.7349, y: 0.3061, width: 0.3014 } }" />
<DrawnAnnotation text="Long by call.pathParameters" label="Typed by delegation:\n`/products/abc` is a `400`" on="0" :geometry="{ label: { x: 0.7924, y: 0.3183, width: 0.4368 }, connector: { type: 'quadratic', start: { x: 0.5173, y: 0.3578 }, control: { x: 0.5979, y: 0.3659 }, end: { x: 0.6797, y: 0.3315 } } }" />

<DrawnAnnotation text="products: ProductService" on="1" />
<DrawnAnnotation text="products.find(id)" label="Call into business logic" on="1" :geometry="{ label: { x: 0.6802, y: 0.4054 }, connector: { type: 'quadratic', start: { x: 0.4729, y: 0.4534 }, control: { x: 0.5223, y: 0.4583 }, end: { x: 0.5693, y: 0.4257 } } }"/>

<DrawnAnnotation text="call.respond(HttpStatusCode.NotFound)" on="2" />
<DrawnAnnotation text="call.respondText(product.name)" on="2" label="`respond` to the incoming `call`"  :geometry="{ label: { x: 0.4745, y: 0.6711 } }"/>

```kotlin
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.util.getValue

fun Application.productRoutes(products: ProductService) =
  routing { // [!this Routing]
    get("/products/{id}") { // [!this RoutingContext]
      val id: Long by call.pathParameters

      val product = products.find(id)

      if (product == null) call.respond(HttpStatusCode.NotFound)
      else call.respondText(product.name) // [!smartcast product]
    }
  }
```

---

# A stub tests the route without a database

```kotlin
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

class StubProductService : ProductService {
  override suspend fun find(id: Long) = Product(id, "Coffee")
  override suspend fun create(new: NewProduct) = error("Not used")
  override suspend fun rename(id: Long, name: String, expected: Int) =
    error("Not used")
}

class ProductRouteTest {
  @Test
  fun `a product is returned by id`() = testApplication {
    application { module(StubProductService()) }
    val actual = client.get("/products/42").bodyAsText()
    assertEquals("Coffee", actual)
  }
}
```

---

# An integration test uses a real database

```kotlin
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import org.jetbrains.exposed.v1.jdbc.Database
import org.testcontainers.containers.PostgreSQLContainer

val postgreSQL = PostgreSQLContainer("postgres:17-alpine").apply { start() }
val database = Database.connect(
  postgreSQL.jdbcUrl,
  user = postgreSQL.username,
  password = postgreSQL.password,
)

class ProductRouteTest {
  @Test
  fun `an unknown product is a 404`() = testApplication {
    application { module(ExposedProducts(database, Dispatchers.IO)) }
    val response = client.get("/products/42")
    assertEquals(HttpStatusCode.NotFound, response.status)
  }
}
```

<!--
Prepared, not live-coded. Exposed and the repository are part 4; the point
here is that the module runs with whichever service the test passes in.
-->

---

# A test builder keeps the set-up in one place

<DrawnAnnotation text="withProductCatalog" on="0" label="Common set-up lives in a test builder" :geometry="{ label: { x: 0.6200, y: 0.1970 } }" />
<DrawnAnnotation text="ApplicationTestBuilder" on="1" label="Ktor's own test DSL stays available" :geometry="{ label: { x: 0.7200, y: 0.2950 } }" />
<DrawnAnnotation text="context(TestProductCatalog)" on="2" label="Extended with the catalogue's own test utilities" :geometry="{ label: { x: 0.6600, y: 0.2950 } }" />
<DrawnAnnotation text="withProductCatalog" :line="10" on="3" label="The test holds only what it tests" :geometry="{ label: { x: 0.6600, y: 0.5480 } }" />

```kotlin
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import org.jetbrains.exposed.v1.jdbc.Database
import org.testcontainers.containers.PostgreSQLContainer

val postgreSQL = PostgreSQLContainer("postgres:17-alpine").apply { start() }
val database = Database.connect(
  postgreSQL.jdbcUrl,
  user = postgreSQL.username,
  password = postgreSQL.password,
)

// Example
fun withProductCatalog(
  block: suspend context(TestProductCatalog) ApplicationTestBuilder.() -> Unit,
) = testApplication {
  application { module(ExposedProducts(database, Dispatchers.IO)) }
  context(TestProductCatalog(database)) { block() }
}

class ProductRouteTest {
  @Test
  fun `an unknown product is a 404`() = withProductCatalog {
    val response = client.get("/products/42")
    assertEquals(HttpStatusCode.NotFound, response.status)
  }
}
```

<!--
The container and the connection are the ones from the previous slide.
`TestProductCatalog` is whatever a catalogue test needs at hand: the
database to seed rows, later a token for an admin.
-->

---

# A route is a path and a handler
<DrawnAnnotation text="get(&quot;/products/{id}&quot;)" on="0" :geometry="{ label: { x: 0.7349, y: 0.3061, width: 0.3014 } }" />
<DrawnAnnotation text="Long by call.pathParameters" label="Typed by delegation:
`/products/abc` is a `400`" on="0" :geometry="{ label: { x: 0.7924, y: 0.3183, width: 0.4368 }, connector: { type: 'quadratic', start: { x: 0.5173, y: 0.3578 }, control: { x: 0.5979, y: 0.3659 }, end: { x: 0.6797, y: 0.3315 } } }" />

<DrawnAnnotation text="products: ProductService" on="1" />
<DrawnAnnotation text="products.find(id)" label="Call into business logic" on="1" :geometry="{ label: { x: 0.6802, y: 0.4054 }, connector: { type: 'quadratic', start: { x: 0.4729, y: 0.4534 }, control: { x: 0.5223, y: 0.4583 }, end: { x: 0.5693, y: 0.4257 } } }"/>

<DrawnAnnotation text="call.respond(HttpStatusCode.NotFound)" on="2" />
<DrawnAnnotation text="call.respondText(product.name)" on="2" label="`respond` to the incoming `call`"  :geometry="{ label: { x: 0.4745, y: 0.6711 } }"/>

```kotlin
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.util.getValue

fun Application.productRoutes(products: ProductService) =
  routing { // [!this Routing]
    get("/products/{id}") { // [!this RoutingContext]
      val id: Long by call.pathParameters

      val product = products.find(id)

      if (product == null) call.respond(HttpStatusCode.NotFound)
      else call.respondText(product.name) // [!smartcast product]
    }
  }
```

---
magic-move
---

# A route is a path and a handler

<DrawnAnnotation text="queryParameters" on="0" label="Typed delegation also exists for `queryParameters`" :geometry="{ label: { x: 0.7955, y: 0.3817, width: 0.2962 }, connector: { type: 'quadratic', start: { x: 0.5961, y: 0.4099 }, control: { x: 0.6202, y: 0.4211 }, end: { x: 0.6765, y: 0.3739 } } }"/>
<DrawnAnnotation text="Boolean" on="1" label="Primitives, enums and lists,\nnullable when the parameter is optional" :geometry="{ label: { x: 0.7622, y: 0.3967, width: 0.2839 }, connector: { type: 'quadratic', start: { x: 0.3107, y: 0.4188 }, control: { x: 0.4757, y: 0.4476 }, end: { x: 0.6406, y: 0.3973 } } }"/>

```kotlin
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.util.getValue

fun Application.productRoutes(products: ProductService) =
  routing { // [!this Routing]
    get("/products/{id}") { // [!this RoutingContext]
      val id: Long by call.pathParameters
      val full: Boolean? by call.queryParameters

      val product = products.find(id)

      if (product == null) call.respond(HttpStatusCode.NotFound)
      else if (full == true) call.respondText("$product") // [!smartcast product]
      else call.respondText(product.name) // [!smartcast product]
    }
  }
```
