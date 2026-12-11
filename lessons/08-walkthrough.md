---
layout: intro
class: section-slide
kodee: wave
---

<!-- @formatter:off -->

<div class="lesson-number">Part 7</div>

# The whole application

## One module, read top to bottom

---
zoom: 0.88
---

# The module lists everything that is active

<DrawnAnnotation text="plugins()" label="Our plugins for every route" :geometry="{ label: { x: 0.4307, y: 0.2745, width: 0.2368 }, connector: { type: 'quadratic', start: { x: 0.1798, y: 0.2497 }, control: { x: 0.2190, y: 0.2896 }, end: { x: 0.3069, y: 0.2736 } } }" />
<DrawnAnnotation text="authenticateWith(roleAuth, roles = setOf(Role.Admin))" label="Writes need an `Admin`" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.6633, y: 0.4522, width: 0.1938 }, connector: { type: 'quadratic', start: { x: 0.5027, y: 0.4058 }, control: { x: 0.5208, y: 0.4663 }, end: { x: 0.5612, y: 0.4547 } } }" />
<DrawnAnnotation text="publicRoutes()" label="One plugin for one subtree" :geometry="{ label: { x: 0.3425, y: 0.7431, width: 0.2299 }, connector: { type: 'quadratic', start: { x: 0.1861, y: 0.6949 }, control: { x: 0.1867, y: 0.7414 }, end: { x: 0.2236, y: 0.7424 } } }" />

```kotlin
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.authenticateWith
import io.ktor.server.auth.principal
import io.ktor.server.plugins.conditionalheaders.ConditionalHeaders
import io.ktor.server.plugins.cors.routing.CORS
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

fun Route.adminProductRoutes(products: ProductService) {}

fun Route.publicRoutes() {
  route("/public") {
    install(CORS) { allowHost("shop.example", schemes = listOf("https")) }
    get("/info") { call.respond(Info("catalogue")) }
  }
}

fun Application.plugins() {
  install(ContentNegotiation) { json() }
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
  install(ConditionalHeaders)
}

// Example
fun Application.module(products: ProductService) {
  plugins() // ContentNegotiation, RequestValidation, StatusPages, ConditionalHeaders, etc
  routing {
    productRoutes(products)
    authenticateWith(roleAuth, roles = setOf(Role.Admin)) {
      adminProductRoutes(products)
    }
    authenticateWith(bearerAuth) {
      get("/me") { call.respond(Me(call.principal.name)) }
    }
    publicRoutes() // route("/public") { install(CORS) }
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
| Bearer token | `authenticateWith`, roles | `401`Unauthorized , `403` Forbidden |
| JSON body | `ContentNegotiation` | `400` BadRequest, `415` Unsupported Media Type |
| Blank name | `RequestValidation`, `StatusPages` | `422` Unprocessable Entity |
| Missing `If-Match` | The handler's own policy | `428` Precondition Required |
| Stale `If-Match` | `UPDATE … WHERE version = ?`, a sealed result | `412` Precondition Failed |
| Anything unplanned | `StatusPages`, or Ktor's default | `500` Internal Server Error |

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
PostgreSQL. The repository test from part 4 runs against the real
database in CI for exactly that reason.
-->

---

# `main` owns the resources

- `HikariDataSource` → created in `main`, closed on `ApplicationStopped`
- `Dispatchers.IO` → who waits on the database
- `module(dependencies)` → dependencies are arguments
- `install(…)` → everything active is a visible call

> **The application is the code you can read.**
>
> Request, hook, handler, transaction, response: each has a line.
