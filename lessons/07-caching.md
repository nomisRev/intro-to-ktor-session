---
layout: intro
class: section-slide
kodee: wave
---

<!-- @formatter:off -->

<div class="lesson-number">Part 6</div>

# Conditional requests

## `ETag`, `304`, `412`

---

# The handler names the validator and the policy

<DrawnAnnotation text="call.response.etag(product.etag())" label="The row version, quoted: it changes when the product does" :geometry="{ label: { x: 0.6932, y: 0.4104, width: 0.3180 }, connector: { type: 'quadratic', start: { x: 0.4838, y: 0.5012 }, control: { x: 0.4869, y: 0.4313 }, end: { x: 0.5536, y: 0.3961 } } }" />
<DrawnAnnotation text="CacheControl.MaxAge(maxAgeSeconds = 60)" label="Who may keep it, and for how long" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.6479, y: 0.6110, width: 0.3333 } }" />

```kotlin
import io.ktor.http.CacheControl
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.cacheControl
import io.ktor.server.response.etag
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.util.getValue

fun Route.productRoutes(products: ProductService) = get("/products/{id}") {
  val id: Long by call.pathParameters
  val product = products.find(id)
  if (product == null) {
    call.respond(HttpStatusCode.NotFound)
  } else { 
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

<DrawnAnnotation text="install(ConditionalHeaders)" label="Compares request preconditions with the response's validators" :geometry="{ label: { x: 0.5803, y: 0.3709, width: 0.6000 }, connector: { type: 'quadratic', start: { x: 0.3087, y: 0.3227 }, control: { x: 0.3116, y: 0.3595 }, end: { x: 0.4230, y: 0.3713 } } }" />
<DrawnAnnotation text="304 Not Modified" label="`If-None-Match: &quot;v1&quot;`: no body is sent" :geometry="{ label: { x: 0.5371, y: 0.7374, width: 0.3701 } }" />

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

# A `304` saves the body, not the query

<DrawnAnnotation text="products.find(id)" label="Runs on every request: the validator comes from the row" color="red" :geometry="{ label: { x: 0.6609, y: 0.3413, width: 0.2977 }, connector: { type: 'quadratic', start: { x: 0.4051, y: 0.3202 }, control: { x: 0.4215, y: 0.3481 }, end: { x: 0.5217, y: 0.3339 } } }" />
<DrawnAnnotation text="repository queries so far: 2" label="One `200`, one `304`, two queries" :geometry="{ label: { x: 0.3175, y: 0.9277, width: 0.3042 } }" />

```kotlin
import io.ktor.http.CacheControl
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.cacheControl
import io.ktor.server.response.etag
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.util.getValue

fun Route.productRoutes(products: ProductService) = get("/products/{id}") {
  val id: Long by call.pathParameters
  val product = products.find(id)
  if (product == null) {
    call.respond(HttpStatusCode.NotFound)
  } else {
    call.response.etag(product.etag())
    call.response.cacheControl(CacheControl.MaxAge(maxAgeSeconds = 60))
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
<DrawnAnnotation text="call.response.etag(updated.etag())" label="The natural thing: report the new validator" :geometry="{ label: { x: 0.5510, y: 0.5160, width: 0.4021 }, connector: { type: 'quadratic', start: { x: 0.3735, y: 0.4648 }, control: { x: 0.3811, y: 0.4795 }, end: { x: 0.4580, y: 0.5167 } } }" />
<DrawnAnnotation text="412 Precondition Failed" label="Sent with the current `If-Match: &quot;v1&quot;`" color="red" :geometry="{ label: { x: 0.7401, y: 0.7114, width: 0.3701 }, connector: { type: 'quadratic', start: { x: 0.5007, y: 0.6931 }, control: { x: 0.5158, y: 0.7133 }, end: { x: 0.5511, y: 0.7087 } } }" />
<DrawnAnnotation text="version=2" label="And the row changed anyway" color="red" :geometry="{ label: { x: 0.5982, y: 0.8494, width: 0.2833 } }" />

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

<DrawnAnnotation text="Products.version eq expected" label="Compare and write in one statement" :geometry="{ label: { x: 0.7380, y: 0.4284, width: 0.3507 } }" />
<DrawnAnnotation text="AND (products.version = ?)" />
<DrawnAnnotation text="rows == 1" label="Zero rows: somebody else was first" :geometry="{ label: { x: 0.5080, y: 0.5275, width: 0.4081 }, connector: { type: 'quadratic', start: { x: 0.2464, y: 0.6052 }, control: { x: 0.2585, y: 0.5385 }, end: { x: 0.3260, y: 0.5257 } } }" />
<DrawnAnnotation text="UpdateProduct.VersionMismatch" label="An expected outcome, so a value" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.6351, y: 0.6832, width: 0.3187 }, connector: { type: 'quadratic', start: { x: 0.4329, y: 0.6554 }, control: { x: 0.4406, y: 0.6888 }, end: { x: 0.4675, y: 0.6811 } } }" />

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
UPDATE products SET name = ?, version = ?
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

# A version mismatch is a `412`

<DrawnAnnotation text="HttpHeaders.IfMatch" label="The version the client last saw" :geometry="{ label: { x: 0.7977, y: 0.3500, width: 0.3237 }, connector: { type: 'quadratic', start: { x: 0.5867, y: 0.3246 }, control: { x: 0.6037, y: 0.3611 }, end: { x: 0.6463, y: 0.3523 } } }" />
<DrawnAnnotation text="412 Precondition Failed" label="Stale `&quot;v1&quot;`: the row is untouched" :geometry="{ label: { x: 0.7473, y: 0.6490, width: 0.4051 }, connector: { type: 'quadratic', start: { x: 0.5506, y: 0.6805 }, control: { x: 0.5571, y: 0.6476 }, end: { x: 0.5799, y: 0.6492 } } }" />

```kotlin
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode.Companion.PreconditionFailed
import io.ktor.http.HttpStatusCode.Companion.PreconditionRequired
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.put
import io.ktor.server.util.getValue

fun Route.renameProduct(products: ProductService) = put("/products/{id}") {
  val id: Long by call.pathParameters
  val version = call.request.headers[HttpHeaders.IfMatch]?.toVersion() ?: return@put call.respond(PreconditionRequired)
  val new = call.receive<NewProduct>()
  when (val result = products.rename(id, new.name, version)) {
    is UpdateProduct.Updated -> call.respond(result.product)
    UpdateProduct.VersionMismatch -> call.respond(PreconditionFailed)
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

<DrawnAnnotation text="install(CachingHeaders)" label="On this route only" :geometry="{ label: { x: 0.5213, y: 0.2800, width: 0.1757 }, connector: { type: 'quadratic', start: { x: 0.3798, y: 0.3505 }, control: { x: 0.3866, y: 0.2866 }, end: { x: 0.4261, y: 0.2821 } } }" />
<DrawnAnnotation text="CacheControl.NoStore(null)" label="No browser, no proxy keeps this response" :geometry="{ label: { x: 0.8175, y: 0.4710, width: 0.2639 }, connector: { type: 'quadratic', start: { x: 0.6910, y: 0.4190 }, control: { x: 0.6891, y: 0.4538 }, end: { x: 0.7075, y: 0.4586 } } }" />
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

# Other production concerns have other homes

| Concern | Where it lives |
| --- | --- |
| HSTS, HTTPS redirect | `HSTS`, `HttpsRedirect`, or the ingress |
| Forwarded headers | `ForwardedHeaders`, `XForwardedHeaders` |
| Metrics | (Micrometer) `Metrics` |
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
