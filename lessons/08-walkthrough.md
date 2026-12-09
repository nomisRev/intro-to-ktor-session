---
layout: intro
class: section-slide
kodee: wave
---

<!-- @formatter:off -->

<div class="lesson-number">Part 8</div>

# The whole application

## One module, read top to bottom

---
zoom: 0.88
---

# The module lists everything that is active

<DrawnAnnotation text="install(ConditionalHeaders)" label="Our plugins for every route" :geometry="{ label: { x: 0.5124, y: 0.3299, width: 0.2368 } }" />
<DrawnAnnotation text="authenticateWith(roleAuth, roles = setOf(Role.Admin))" label="Writes need an `Admin`" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.8150, y: 0.5211, width: 0.1938 }, connector: { type: 'quadratic', start: { x: 0.6001, y: 0.4938 }, control: { x: 0.6609, y: 0.5259 }, end: { x: 0.7153, y: 0.5245 } } }" />
<DrawnAnnotation text="publicRoutes()" label="One plugin for one subtree" :geometry="{ label: { x: 0.4093, y: 0.8735, width: 0.2299 }, connector: { type: 'quadratic', start: { x: 0.2307, y: 0.8352 }, control: { x: 0.2563, y: 0.8632 }, end: { x: 0.2893, y: 0.8729 } } }" />

```kotlin
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.application.install
import io.ktor.server.auth.authenticateWith
import io.ktor.server.auth.principal
import io.ktor.server.plugins.conditionalheaders.ConditionalHeaders
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.requestvalidation.RequestValidation
import io.ktor.server.plugins.requestvalidation.RequestValidationException
import io.ktor.server.plugins.requestvalidation.ValidationResult
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing

val ServerTiming = createRouteScopedPlugin("ServerTiming") { }

fun Route.createProduct(products: ProductService) {}
fun Route.renameProduct(products: ProductService) {}

fun Route.publicRoutes() {
  route("/public") {
    install(ServerTiming)
    get("/info") { call.respond(Info("catalogue")) }
  }
}

fun Application.plugins() {
  install(RequestValidation) {
    validate<NewProduct> { new ->
      if (new.name.isBlank()) ValidationResult.Invalid("name is blank")
      else ValidationResult.Valid
    }
  }
  install(StatusPages) {
    exception<RequestValidationException> { call, cause ->
      call.respond(HttpStatusCode.UnprocessableEntity, cause.reasons)
    }
  }
}

// Example
fun Application.module(products: ProductService) {
  install(ContentNegotiation) { json() }
  plugins() // RequestValidation, StatusPages
  install(ConditionalHeaders)
  routing {
    productRoutes(products)
    authenticateWith(roleAuth, roles = setOf(Role.Admin)) {
      createProduct(products)
      renameProduct(products)
    }
    authenticateWith(bearerAuth) {
      get("/me") { call.respond(Me(call.principal.name)) }
    }
    publicRoutes() // route("/public") { install(ServerTiming) }
  }
}
```

<!--
Every line was added during the session, and every line can be read
without knowing a convention. What is not called here is not running.
`main` constructs the pool, the dispatcher, and the repository, and
passes the repository in.
-->

---
class: "[&_table]:text-[1.4rem]"
---

# One write passes every mechanism

| `PUT /products/1` | Mechanism | Otherwise |
| --- | --- | --- |
| Bearer token | `authenticateWith`, roles | `401`, `403` |
| JSON body | `ContentNegotiation` | `400`, `415` |
| Blank name | `RequestValidation`, `StatusPages` | `422` |
| `If-Match` | `UPDATE … WHERE version = ?` | `412` |
| Name taken, stale version | A sealed result, an exhaustive `when` | `409`, `412` |
| Anything unplanned | `StatusPages`, or Ktor's default | `500` |

<!--
Trace one request aloud: authentication first, because the route sits
inside the block; the body becomes a DTO when the handler calls
`receive`; validation runs on the DTO; the repository decides the
precondition in the database; the result becomes JSON on the way out.
Each row is a place in the code, not a layer of the framework.
-->

---
class: table-slide
---

# Two kinds of tests, two kinds of proof

| Test | Proves | Does not prove |
| --- | --- | --- |
| `testApplication` | Routing, plugins, status codes, headers | Netty, the network, deployment |
| Repository on a database | SQL, constraints, transactions | The driver and version in production |

<!--
In-process tests are fast and cover the application as a function from
request to response. They are not a test of the engine or of
PostgreSQL. The repository test from part 5 runs against the real
database in CI for exactly that reason.
-->

---

# `main` owns the resources

- `HikariDataSource` → created in `main`, closed on `ApplicationStopped`
- `Dispatchers.IO.limitedParallelism(poolSize)` → who waits on the database
- `module(ExposedProducts(db, dbContext))` → dependencies are arguments
- `install(…)` → everything active is a visible call

> **The application is the code you can read.**
>
> Request, hook, handler, transaction, response: each has a line.
