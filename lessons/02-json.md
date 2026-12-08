---
layout: intro
class: section-slide
kodee: wave
---

<!-- @formatter:off -->

<div class="lesson-number">Part 2</div>

# ContentNegotiation

## From `respondText` to `ContentNegotiation`

---

# JSON is text with a content type

<DrawnAnnotation text="Json.encodeToString(product)" label="kotlinx.serialization:\na `Product` becomes a `String`" :geometry="{ label: { x: 0.6818, y: 0.5715, width: 0.4819 }, connector: { type: 'quadratic', start: { x: 0.4365, y: 0.6004 }, control: { x: 0.4963, y: 0.5551 }, end: { x: 0.5728, y: 0.5594 } } }" />
<DrawnAnnotation text="ContentType.Application.Json" label="The handler names the representation itself" :geometry="{ label: { x: 0.6516, y: 0.7327, width: 0.4181 }, connector: { type: 'quadratic', start: { x: 0.4366, y: 0.6461 }, control: { x: 0.4498, y: 0.7127 }, end: { x: 0.5444, y: 0.7386 } } }" />

```kotlin
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.util.getValue

fun Application.module(products: ProductService) = routing { // [!this Routing]
  get("/products/{id}") { // [!this RoutingContext]
    val id: Long by call.pathParameters

    val product = products.find(id)

    if (product == null) call.respond(HttpStatusCode.NotFound)
    else call.respondText(
      Json.encodeToString(product), // [!smartcast product]
      ContentType.Application.Json
    )
  }
}
```

<!--
Nothing is installed. The handler converts the object and states the
content type, both by hand. `Product` is `@Serializable`, so the compiler
plug-in generated its serializer; no reflection at runtime.
-->

---
magic-move
---

# The second route repeats it

<DrawnAnnotation text="call.respondText(Json.encodeToString(product), ContentType.Application." :line="6" color="red" />
<DrawnAnnotation text="call.respondText(Json.encodeToString(product), ContentType.Application" :line="11" label="The same two decisions, written again in every handler" color="red" :geometry="{ label: { x: 0.4152, y: 0.8669, width: 0.5188 } }" />

```kotlin
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode.Companion.NotFound
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.util.getValue
import kotlinx.serialization.json.Json

fun Route.productRoutes(products: ProductService) {
  get("/products/{id}") {
    val id: Long by call.pathParameters
    val product = products.find(id)
    if (product == null) call.respond(HttpStatusCode.NotFound)
    else call.respondText(Json.encodeToString(product), ContentType.Application.Json) // [!smartcast product]
  }
  get("/products/featured") {
    val product = products.find(FEATURED)
    if (product == null) call.respond(HttpStatusCode.NotFound)
    else call.respondText(Json.encodeToString(product), ContentType.Application.Json) // [!smartcast product]
  }
}
```

<!--
Two routes, the same line twice. In Spring this line never appears: an
`HttpMessageConverter` runs after the controller returns. The next slide
builds the smallest thing that plays that role here.
-->

---
magic-move
---

# Install ContentNegotiation


```kotlin
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode.Companion.NotFound
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.util.getValue
import kotlinx.serialization.json.Json

fun Route.productRoutes(products: ProductService) {
  install(ContentNegotiation) { json() } // [!this ContentNegotiationConfig]
  
  get("/products/{id}") {
    val id: Long by call.pathParameters
    val product = products.find(id)
    if (product == null) call.respond(HttpStatusCode.NotFound)
    else call.respond(product) // [!smartcast product]
  }
  get("/products/featured") {
    val product = products.find(FEATURED)
    if (product == null) call.respond(HttpStatusCode.NotFound)
    else call.respond(product) // [!smartcast product]
  }
}
```

---

# Plug-ins refine the _pipeline_

<KtorPipeline style="position: absolute; top: 50%; left: 0; right: 0; margin: 0 auto; transform: translateY(-50%);" />

---

# A plugin can transform the response

> Deliberately limited: one known type, outgoing JSON only

<DrawnAnnotation text="createApplicationPlugin(&quot;ProductJson&quot;)" label="A value, installed like any built-in plugin" :geometry="{ label: { x: 0.7628, y: 0.4119, width: 0.3771 } }" />
<DrawnAnnotation text="onCallRespond" label="Runs for every `call.respond`, after the handler" :geometry="{ label: { x: 0.4644, y: 0.5546, width: 0.4507 } }" />
<DrawnAnnotation text="transformBody" label="What the handler passed in, what goes on" :geometry="{ label: { x: 0.4628, y: 0.6162, width: 0.4007 } }" />

```kotlin
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.server.application.createRoutePlugin
import kotlinx.serialization.json.Json

class ContentNegotiationConfig {
  fun register(contentType: ContentType, converter: ContentConverter)
}

val ContentNegotiation = createRoutePlugin("ContentNegotiation") {
  onCallRespond { call -> // [!this OnCallRespondContext<Unit>]
    if (isFastPath()) return@onCallRespond
    transformBody { body ->
      val acceptHeader = call.findAcceptHeaders()
      val convertor = pluginConfig.findConvertor(acceptHeader)
      
      val result = registration.converter.serialize(
        contentType = contentType ?: registration.contentType,
        charset = acceptCharset ?: Charsets.UTF_8,
        typeInfo = responseType,
        value = subject.takeIf { it != NullBody }
      )
    }
  }
}
```

<!--
This is the mechanism, not a replacement for the built-in plugin: no
serializer discovery, no request bodies, no negotiation. `onCallRespond`
is one of the extension points Ktor's plugin machinery offers; the body
arrives as whatever the handler passed to `respond`.
-->

---

# The handler responds with the object

<DrawnAnnotation text="install(ProductJson)" label="Registered once; the hook runs on every response" :geometry="{ label: { x: 0.5551, y: 0.2546, width: 0.475 } }" />
<DrawnAnnotation text="call.respond(product)" label="No `Json`, no content type: the handler returns a value" :geometry="{ label: { x: 0.629, y: 0.4921, width: 0.509 } }" />

```kotlin
import io.ktor.http.HttpStatusCode.Companion.NotFound
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.util.getValue

fun Application.module(products: ProductService) {
  install(ProductJson)
  routing {
    get("/products/{id}") {
      val id: Long by call.pathParameters
      val product = products.find(id) ?: return@get call.respond(NotFound)
      call.respond(product)
    }
  }
}
```

<!--
The handler is back to business code. The conversion did not disappear,
it moved to a place that runs for every route. That move is what a
plugin is.
-->

---

# One type, one direction, one format

> Still missing: other types, request bodies, `Accept`, unsupported media types

<DrawnAnnotation text="406 Not Acceptable" label="An `Info` object: nothing knows how to send it" color="red" :geometry="{ label: { x: 0.7309, y: 0.7928, width: 0.441 } }" />

```kotlin
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing

fun Application.module() {
  install(ProductJson)
  routing {
    get("/products/1") { call.respond(Product(1, "Keyboard")) }
    get("/public/info") { call.respond(Info("catalogue")) }
  }
}
```
```console
GET /products/1  ->  200 OK
  Content-Type: application/json
  {"id":1,"name":"Keyboard"}
GET /public/info  ->  406 Not Acceptable
```

<!--
Run of `Demo9Kt`. The second type is already too much. The `version` is
missing from the first body as well: plain `Json` does not encode default
values, Ktor's `json()` does. Every gap on this slide is a responsibility
the built-in plugin takes over.
-->

---

# `ContentNegotiation` takes over the conversion

<DrawnAnnotation text="install(ContentNegotiation)" label="Connects converters to `receive` and `respond`" :geometry="{ label: { x: 0.6178, y: 0.3076, width: 0.4437 } }" />
<DrawnAnnotation text="json()" label="Registers kotlinx.serialization for `application/json`" :geometry="{ label: { x: 0.5221, y: 0.37, width: 0.4986 } }" />

```kotlin
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation

fun Application.module(products: ProductService) {
  install(ContentNegotiation) { json() } // [!this ContentNegotiationConfig]
  routes(products)
}
```

<!--
Any `@Serializable` type, both directions, chosen by `Content-Type` and
`Accept`. The handlers of the previous slide do not change: they still
call `respond` with an object.
-->

---
class: table-slide
---

# Three components, three jobs

| Component | Job |
| --- | --- |
| kotlinx.serialization | Converts Kotlin values and JSON |
| `ContentNegotiation` | Connects converters to HTTP `receive` and `respond` |
| Ktor's plugin machinery | Provides the hooks where that processing happens |

<!--
Keep these apart for the rest of the session. A serialization problem, a
negotiation problem, and a hook-order problem look alike in a stack trace
and are fixed in three different places.
-->

---

# `receive` turns bytes into a DTO

<DrawnAnnotation text="val name: String" label="Required" :geometry="{ label: { x: 0.3651, y: 0.2742, width: 0.0951 } }" />
<DrawnAnnotation text="val description: String? = null" label="May be absent or `null`" :geometry="{ label: { x: 0.565, y: 0.3485, width: 0.2264 } }" />
<DrawnAnnotation text="val stock: Int = 0" label="Absent means the default" :geometry="{ label: { x: 0.4321, y: 0.411, width: 0.2514 } }" />
<DrawnAnnotation text="call.receive<NewProduct>()" label="`ContentNegotiation` again, on the way in" :geometry="{ label: { x: 0.7168, y: 0.605, width: 0.3958 } }" />

```kotlin
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import kotlinx.serialization.Serializable

@Serializable
data class NewProduct(
  val name: String,
  val description: String? = null,
  val stock: Int = 0,
)

fun Route.createProduct() {
  post("/products") {
    val new = call.receive<NewProduct>()
    call.respond(HttpStatusCode.Created, new)
  }
}
```

<!--
The constructor is the contract: no annotations beyond `@Serializable`,
nullability and defaults say what a client may leave out. The handler
echoes for now; persistence comes after the break.
-->

---

# Unsupported is an answer, not a stack trace

<DrawnAnnotation text="406 Not Acceptable" label="`Accept: application/xml`" :geometry="{ label: { x: 0.8172, y: 0.2481, width: 0.2611 } }" />
<DrawnAnnotation text="415 Unsupported Media Type" label="`Content-Type: text/plain`" :geometry="{ label: { x: 0.7888, y: 0.3491, width: 0.2715 } }" />
<DrawnAnnotation text="400 Bad Request" label="`{&quot;stock&quot;:3}`: the required `name` is missing" :geometry="{ label: { x: 0.4804, y: 0.4726, width: 0.4118 } }" />

```console
GET /products/1  ->  406 Not Acceptable
POST /products  ->  415 Unsupported Media Type
  Cannot transform this request's content to NewProduct
POST /products  ->  400 Bad Request
  Failed to convert request body to class NewProduct
```

<!--
Run of `Demo9Kt`, class name shortened. Three requests the handler never
sees: the plugin answers at the hook where the conversion fails. No
`@ExceptionHandler` was written for any of them.
-->

---

# A `String` is not a valid name

> The type was checked at compile time, the value never was

<DrawnAnnotation text="&quot;name&quot;:&quot; &quot;" label="Decoded successfully, and still wrong" color="red" :geometry="{ label: { x: 0.2655, y: 0.756, width: 0.3632 } }" />

```kotlin
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import kotlinx.serialization.Serializable

@Serializable
data class NewProduct(
  val name: String,
  val description: String? = null,
  val stock: Int = 0,
)

// Example
fun Route.createProduct() {
  post("/products") {
    val new = call.receive<NewProduct>()
    call.respond(HttpStatusCode.Created, new)
  }
}
```
```console
POST /products  ->  201 Created
  {"name":" ","description":null,"stock":0}
```

<!--
`String` says text arrived, not that a product may be called a single
space. Conversion and validation are two steps, and the next part puts
the second one where it belongs: after the body became a DTO, before the
handler gets it.
-->
