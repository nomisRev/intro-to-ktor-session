---
layout: intro
class: section-slide
kodee: wave
---

<!-- @formatter:off -->

<div class="lesson-number">Part 7</div>

# Conditional requests

## `ETag`, `304`, `412`

---

# The handler names the validator and the policy

<DrawnAnnotation text="call.response.etag(product.etag())" label="The row version, quoted: it changes when the product does" :geometry="{ label: { x: 0.6701, y: 0.4909, width: 0.5625 } }" />
<DrawnAnnotation text="CacheControl.MaxAge(maxAgeSeconds = 60)" label="Who may keep it, and for how long" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.7847, y: 0.5537, width: 0.3333 } }" />

```kotlin
import io.ktor.http.CacheControl
import io.ktor.http.HttpStatusCode.Companion.NotFound
import io.ktor.server.response.cacheControl
import io.ktor.server.response.etag
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.util.getValue

fun Route.productRoutes(products: ProductService) {
  get("/products/{id}") {
    val id: Long by call.pathParameters
    val product = products.find(id) ?: return@get call.respond(NotFound)
    call.response.etag(product.etag())
    call.response.cacheControl(CacheControl.MaxAge(maxAgeSeconds = 60))
    call.respond(product)
  }
}
```
```console
GET /products/1  ->  200 OK
  ETag: "v1"
  Cache-Control: max-age=60
  {"id":1,"name":"Keyboard","version":1}
```

<!--
Two different headers with two different jobs. `Cache-Control` is the
storage policy. The `ETag` is a validator: a name for this version of
the representation. The `version` column has been on `Product` since the
first slide for this.
-->

---

# `ConditionalHeaders` answers `If-None-Match`

<DrawnAnnotation text="install(ConditionalHeaders)" label="Compares request preconditions with the response's validators" :geometry="{ label: { x: 0.6514, y: 0.3552, width: 0.6 } }" />
<DrawnAnnotation text="304 Not Modified" label="`If-None-Match: &quot;v1&quot;`: no body is sent" :geometry="{ label: { x: 0.6704, y: 0.6243, width: 0.3701 } }" />

```kotlin
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.conditionalheaders.ConditionalHeaders
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation

fun Application.module(products: ProductService) {
  install(ContentNegotiation) { json() }
  install(ConditionalHeaders)
  routes(products)
}
```
```console
GET /products/1  ->  200 OK
  ETag: "v1"
  {"id":1,"name":"Keyboard","version":1}
GET /products/1  ->  304 Not Modified
  ETag: "v1"
```

<!--
Run of `Demo5Kt`. The handler did not change: it still calls `respond`
with a product. The plugin registers `on(ResponseBodyReadyForSend)`,
reads the `ETag` the handler set, and replaces the body with a `304`
when the client already has that version.
-->

---

# `version { }` sees bytes, not the entity

<DrawnAnnotation text="version { _, content ->" label="The plugin's own place to compute validators" :geometry="{ label: { x: 0.5895, y: 0.3966, width: 0.4299 } }" />
<DrawnAnnotation text="TextContent" label="Already JSON text: the `Product` and its version are gone" color="red" :geometry="{ label: { x: 0.5181, y: 0.7379, width: 0.534 } }" />

```kotlin
import io.ktor.http.content.Version
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.conditionalheaders.ConditionalHeaders

fun Application.module(products: ProductService) {
  install(ConditionalHeaders) { // [!this ConditionalHeadersConfig]
    version { _, content ->
      println("version { } sees: ${content::class.simpleName}")
      emptyList<Version>()
    }
  }
  routes(products)
}
```
```console
version { } sees: TextContent
```

<!--
Run of `Demo5Kt`. The hook runs after `ContentNegotiation`, as the trace
in part 3 predicts. A validator derived here would have to hash the
bytes; the handler has the row version for free, which is why the
handler sets the header.
-->

---

# A `304` saves the body, not the query

<DrawnAnnotation text="products.find(id)" label="Runs on every request: the validator comes from the row" color="red" :geometry="{ label: { x: 0.683, y: 0.4433, width: 0.5368 } }" />
<DrawnAnnotation text="repository queries so far: 2" label="One `200`, one `304`, two queries" :geometry="{ label: { x: 0.2018, y: 0.7867, width: 0.3042 } }" />

```kotlin
import io.ktor.http.HttpStatusCode.Companion.NotFound
import io.ktor.server.response.etag
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.util.getValue

fun Route.productRoutes(products: ProductService) {
  get("/products/{id}") {
    val id: Long by call.pathParameters
    val product = products.find(id) ?: return@get call.respond(NotFound)
    call.response.etag(product.etag())
    call.respond(product)
  }
}
```
```console
GET /products/1  ->  200 OK
GET /products/1  ->  304 Not Modified
repository queries so far: 2
```

<!--
Say this plainly: the saving is response bytes and client work. The
handler ran, the repository ran, serialization ran. Skipping the query
needs a cache in front of the application or a cheaper version lookup,
and neither is on this slide.
-->

---

# `If-Match` after the write is too late

<DrawnAnnotation text="products.rename(id, new.name)" label="Committed" color="red" :geometry="{ label: { x: 0.656, y: 0.3967, width: 0.1174 } }" />
<DrawnAnnotation text="call.response.etag(updated.etag())" label="The natural thing: report the new validator" :geometry="{ label: { x: 0.6975, y: 0.4577, width: 0.4021 } }" />
<DrawnAnnotation text="412 Precondition Failed" label="Sent with the current `If-Match: &quot;v1&quot;`" color="red" :geometry="{ label: { x: 0.7476, y: 0.5613, width: 0.3701 } }" />
<DrawnAnnotation text="version=2" label="And the row changed anyway" color="red" :geometry="{ label: { x: 0.8097, y: 0.3294, width: 0.2833 } }" />

```kotlin
import io.ktor.server.request.receive
import io.ktor.server.response.etag
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.put
import io.ktor.server.util.getValue

interface Catalogue {
  suspend fun rename(id: Long, name: String): Product
}

// Example
fun Route.renameProduct(products: Catalogue) {
  put("/products/{id}") {
    val id: Long by call.pathParameters
    val new = call.receive<NewProduct>()
    val updated = products.rename(id, new.name)
    call.response.etag(updated.etag())
    call.respond(updated)
  }
}
```
```console
PUT /products/1  ->  412 Precondition Failed
  ETag: "v2"
row is now: Product(id=1, name=Mechanical keyboard, version=2)
```

<!--
Run of `Demo5Kt`. `ConditionalHeaders` runs when the response is ready,
compares `If-Match: "v1"` with the new `"v2"`, and reports a failed
precondition for a write that has already been committed. A response
plugin cannot guard a write. The precondition has to be part of the
write.
-->

---

# The precondition belongs in the `UPDATE`

<DrawnAnnotation text="Products.version eq expected" label="Compare and write in one statement" :geometry="{ label: { x: 0.776, y: 0.4014, width: 0.3507 } }" />
<DrawnAnnotation text="AND (products.version = ?)" />
<DrawnAnnotation text="rows == 1" label="Zero rows: somebody else was first" :geometry="{ label: { x: 0.6663, y: 0.6409, width: 0.3396 } }" />
<DrawnAnnotation text="UpdateProduct.VersionMismatch" label="An expected outcome, so a value" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.6894, y: 0.5091, width: 0.3187 } }" />

```kotlin jdbc
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update

fun rename(db: Database, id: Long, name: String, expected: Int) =
  transaction<UpdateProduct>(db) {
    val rows = Products.update(
      { (Products.id eq id) and (Products.version eq expected) },
    ) {
      it[Products.name] = name
      it[Products.version] = expected + 1
    }
    if (rows == 1) UpdateProduct.Updated(Product(id, name, expected + 1))
    else UpdateProduct.VersionMismatch
  }
```

```sql
UPDATE products SET "name" = ?, version = ?
WHERE (products.id = ?) AND (products.version = ?)
```

<!--
This is the HTTP form of JPA's `@Version`: the same compare-and-set, with
the version travelling to the client as an `ETag` and back as
`If-Match`. In the repository it is wrapped in `withContext(dbContext)`
like every other operation. A concurrent writer gets zero rows, not an
overwritten product.
-->

---
zoom: 0.8
---

# A version mismatch is a `412`

<DrawnAnnotation text="HttpHeaders.IfMatch" label="The version the client last saw" :geometry="{ label: { x: 0.833, y: 0.3705, width: 0.2368 } }" />
<DrawnAnnotation text="UpdateProduct.VersionMismatch ->" label="The same sealed mapping as `409` in part 5" :geometry="{ label: { x: 0.6579, y: 0.6135, width: 0.325 } }" />
<DrawnAnnotation text="412 Precondition Failed" label="Stale `&quot;v1&quot;`: the row is untouched" :geometry="{ label: { x: 0.6932, y: 0.687, width: 0.259 } }" />

```kotlin
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode.Companion.PreconditionFailed
import io.ktor.http.HttpStatusCode.Companion.PreconditionRequired
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.put
import io.ktor.server.util.getValue

fun Route.renameProduct(products: ProductService) {
  put("/products/{id}") {
    val id: Long by call.pathParameters
    val expected = call.request.headers[HttpHeaders.IfMatch]?.toVersion()
      ?: return@put call.respond(PreconditionRequired)
    val new = call.receive<NewProduct>()
    when (val result = products.rename(id, new.name, expected)) {
      is UpdateProduct.Updated -> call.respond(result.product) // [!smartcast result]
      UpdateProduct.VersionMismatch -> call.respond(PreconditionFailed)
    }
  }
}
```
```console
PUT /products/1  ->  412 Precondition Failed
row is still: Product(id=1, name=Mechanical keyboard, version=2)
PUT /products/1  ->  200 OK
  {"id":1,"name":"Split keyboard","version":3}
```

<!--
Run of `Demo5Kt`: a stale `"v1"`, then the current `"v2"`. The write
response carries no `ETag`: the new version is in the body, and setting
the header would let `ConditionalHeaders` reject the response again. A
missing `If-Match` is refused here with `428`; that is a policy choice.
-->

---

# Personal data is not stored

<DrawnAnnotation text="install(CachingHeaders)" label="On this route only" :geometry="{ label: { x: 0.5173, y: 0.2805, width: 0.1757 } }" />
<DrawnAnnotation text="CacheControl.NoStore(null)" label="No browser, no proxy keeps this response" :geometry="{ label: { x: 0.8194, y: 0.4631, width: 0.2639 } }" />
<DrawnAnnotation text="Cache-Control: no-store" />

```kotlin
import io.ktor.http.CacheControl
import io.ktor.http.content.CachingOptions
import io.ktor.server.application.install
import io.ktor.server.auth.authenticateWith
import io.ktor.server.auth.principal
import io.ktor.server.plugins.cachingheaders.CachingHeaders
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route

fun Route.me() {
  authenticateWith(bearerAuth) {
    route("/me") {
      install(CachingHeaders) { // [!this CachingHeadersConfig]
        options { _, _ -> CachingOptions(CacheControl.NoStore(null)) }
      }
      get { call.respond(Me(call.principal.name)) }
    }
  }
}
```
```console
GET /me  ->  200 OK
  Cache-Control: no-store
```

<!--
Run of `Demo11Kt`. The catalogue may be cached for a minute; who you are
may not be cached at all. One trap found while preparing: setting
`call.caching` in a handler does nothing unless `CachingHeaders` is
installed, because the plugin is what reads it.
-->

---

# Other production headers have other homes

| Concern | Where it lives |
| --- | --- |
| HSTS, HTTPS redirect | `HSTS`, `HttpsRedirect`, or the ingress |
| Forwarded headers | `ForwardedHeaders`, `XForwardedHeaders` |
| Metrics | `MicrometerMetrics` |
| Rate limiting | `RateLimit`, or the gateway |

<style>
.slidev-layout table { font-size: 1.45rem; }
</style>

<!--
Pointers, not a production recipe. Each is a plugin with the same
install-and-hooks shape as the ones opened today, and for each the first
question is whether the platform in front of the service already does
it.
-->

---

# A validator names a version, wherever it is checked

- `call.response.etag(…)` → the handler knows the version
- `ConditionalHeaders` → `304` for a `GET` the client already has
- `UPDATE … WHERE version = ?` → `412` for a write on a stale version
- `CachingHeaders` on a route → `no-store` for `/me`

> **A response plugin cannot guard a write.**
>
> The read precondition is HTTP's; the write precondition is the database's.
