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
| `GET /public/info` | Route-scoped custom plugin, a per-request header |

<!--
The same small API for two hours. It starts with an in-memory repository
and ends persisted, authenticated, and cacheable. A `Product` has a
`version` from the first slide; part 7 needs it. Every change has a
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

# A module is a function with parameters

<DrawnAnnotation text="Application.module" label="An extension of `Application`: one piece of it, apart from `main`" :geometry="{ label: { x: 0.6266, y: 0.4162, width: 0.5931 }, connector: { type: 'quadratic', start: { x: 0.3047, y: 0.5034 }, control: { x: 0.3273, y: 0.4946 }, end: { x: 0.3287, y: 0.4385 } } }" />

```kotlin
import io.ktor.server.application.Application
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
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
Dependency construction is ordinary code in application set-up. The module
does not look anything up: it receives a `ProductService`, today the
in-memory one, after the break the Exposed one, in a test whichever the
test passes.
-->

---

# The test runs the same module

<DrawnAnnotation text="testApplication" label="`ktor-server-test-host`: no port, no network" on="0"  :geometry="{ label: { x: 0.7111, y: 0.4225, width: 0.4058 }, connector: { type: 'quadratic', start: { x: 0.6072, y: 0.3215 }, control: { x: 0.6084, y: 0.3486 }, end: { x: 0.6077, y: 0.3813 } } }"/>
<DrawnAnnotation text="module()" label="The function `main` calls" on="1"  :geometry="{ label: { x: 0.6537, y: 0.4324, width: 0.5708 }, connector: { type: 'quadratic', start: { x: 0.5130, y: 0.3664 }, control: { x: 0.5161, y: 0.3961 }, end: { x: 0.5313, y: 0.4099 } } }"/>
<DrawnAnnotation text="client" on="2" label="Comes from ApplicationTestBuilder" :geometry="{ label: { x: 0.6436, y: 0.4764 }, connector: { type: 'quadratic', start: { x: 0.3162, y: 0.4625 }, control: { x: 0.3684, y: 0.4971 }, end: { x: 0.4663, y: 0.4807 } } }"/>

```kotlin
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogueTest {
  @Test
  fun `a missing product is a 404`() = testApplication { // [!this ApplicationTestBuilder]
    application { module() } // [!this Application]

    val response = client.get("/")

    assertEquals(HttpStatusCode.OK, response.status)
    assertEquals("Hello World!", response.bodyAsText())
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

# A route is a path and a handler

<DrawnAnnotation text="get(&quot;/products/{id}&quot;)" on="0" :geometry="{ label: { x: 0.7349, y: 0.3061, width: 0.3014 } }" />
<DrawnAnnotation text="Long by call.pathParameters" label="Typed by delegation:\n`/products/abc` is a `400`" on="0" :geometry="{ label: { x: 0.7924, y: 0.3183, width: 0.4368 }, connector: { type: 'quadratic', start: { x: 0.5173, y: 0.3578 }, control: { x: 0.5979, y: 0.3659 }, end: { x: 0.6797, y: 0.3315 } } }" />

<DrawnAnnotation text="products: ProductService" on="1" />
<DrawnAnnotation text="products.find(id)" label="Call into business logic" on="1" :geometry="{ label: { x: 0.6802, y: 0.4054 }, connector: { type: 'quadratic', start: { x: 0.4729, y: 0.4534 }, control: { x: 0.5223, y: 0.4583 }, end: { x: 0.5693, y: 0.4257 } } }"/>

<DrawnAnnotation text="call.respond(HttpStatusCode.NotFound)" on="2" />
<DrawnAnnotation text="call.respondText(product.name)" on="2" label="`respond` to the incoming `call`"  :geometry="{ label: { x: 0.4741, y: 0.6851 } }"/>

```kotlin
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.util.getValue

fun Application.module(products: ProductService) {
  routing { // [!this Routing]
    get("/products/{id}") { // [!this RoutingContext]
      val id: Long by call.pathParameters
      
      val product = products.find(id)
      
      if (product == null) call.respond(HttpStatusCode.NotFound)
      else call.respondText(product.name) // [!smartcast product]
    }
  }
}
```

<!--
The receiver changes with each brace: `Routing` offers `get` and `route`,
`RoutingContext` offers `call`. The handler is a suspending lambda and runs
when a request matches, not when `routing` runs. Plain text for now: JSON
is the next part, and the reason to look underneath the DSL.
-->
