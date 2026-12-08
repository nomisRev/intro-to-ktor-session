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

<DrawnAnnotation text="createRouteScopedPlugin(" label="A plugin that can be installed on a per-`Route` basis" :geometry="{ label: { x: 0.7891, y: 0.4351, width: 0.3771 }, connector: { type: 'quadratic', start: { x: 0.5763, y: 0.4202 }, control: { x: 0.6080, y: 0.4617 }, end: { x: 0.6743, y: 0.4505 } } }" />

```kotlin
import io.ktor.http.ContentType
import io.ktor.serialization.ContentConverter
import io.ktor.server.application.createRouteScopedPlugin

class ContentNegotiationConfig {
  fun register(contentType: ContentType, converter: ContentConverter) {}
}

val ContentNegotiation = createRouteScopedPlugin(
  "ContentNegotiation",
  ::ContentNegotiationConfig
) { // [!this RouteScopedPluginBuilder<ContentNegotiationConfig>]
  
}
```

---
magic-move
---

# A plugin can transform the response

<DrawnAnnotation text="json()" />
<DrawnAnnotation text="contentType" label="`ContentType.Application.Json`"  :geometry="{ label: { x: 0.2684, y: 0.5225 } }"/>
<DrawnAnnotation text="converter" label="`KotlinxSerializationConverter(DefaultJson)`"  :geometry="{ label: { x: 0.7347, y: 0.5242 }, connector: { type: 'quadratic', start: { x: 0.5790, y: 0.4643 }, control: { x: 0.5799, y: 0.4785 }, end: { x: 0.5825, y: 0.5004 } } }"/>
<DrawnAnnotation
  selector='[data-code-inlay="this: RouteScopedPluginBuilder<ContentNegotiationConfig>"]'
  label="Knows `ContentType -> Converter` mapping"
  on="1"
/>

```kotlin
import io.ktor.http.ContentType
import io.ktor.serialization.ContentConverter
import io.ktor.server.application.createRouteScopedPlugin

fun Routing.example() {
  install(ContentNegotiation) { json() } // [!this ContentNegotiationConfig]  
}

class ContentNegotiationConfig {
  fun register(contentType: ContentType, converter: ContentConverter) {}
}

val ContentNegotiation = createRouteScopedPlugin(
  "ContentNegotiation",
  ::ContentNegotiationConfig
) { // [!this RouteScopedPluginBuilder<ContentNegotiationConfig>]

}
```

---

# A plugin can transform the response

<DrawnAnnotation text="onCallRespond" label="Runs for every `call.respond`, after the handler" :geometry="{ label: { x: 0.5052, y: 0.4716, width: 0.4507 } }" />

```kotlin
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.server.application.createRoutePlugin
import kotlinx.serialization.json.Json

val ContentNegotiation = createRouteScopedPlugin(
  "ContentNegotiation",
  ::ContentNegotiationConfig
) { // [!this RouteScopedPluginBuilder<ContentNegotiationConfig>]
  onCallRespond { call -> // [!this OnCallRespondContext<ContentNegotiationConfig>]
    
  }
}
```

---

# A plugin can transform the response

```kotlin
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.server.application.createRoutePlugin
import kotlinx.serialization.json.Json

val ContentNegotiation = createRouteScopedPlugin(
  "ContentNegotiation",
  ::ContentNegotiationConfig
) { // [!this RouteScopedPluginBuilder<ContentNegotiationConfig>]
  onCallRespond { call -> // [!this OnCallRespondContext<ContentNegotiationConfig>]
    transformBody { body: Any ->
      
    }
  }
}
```

---

# A plugin can transform the response

<DrawnAnnotation text="findAcceptHeaders" label="Discover _acceptable_ response `ContentType`" on="0" :geometry="{ label: { x: 0.8051, y: 0.4547, width: 0.3695 }, connector: { type: 'quadratic', start: { x: 0.5840, y: 0.5064 }, control: { x: 0.6415, y: 0.5055 }, end: { x: 0.6973, y: 0.4546 } } }"/>
<DrawnAnnotation text="pluginConfig.findConvertor(acceptHeader)" label="Find possible converter (by quality)" on="1" :geometry="{ label: { x: 0.7595, y: 0.6172 } }"/>
<DrawnAnnotation text="converter.serialize" label="Serialize and return" on="2" :geometry="{ label: { x: 0.8305, y: 0.6835 }, connector: { type: 'quadratic', start: { x: 0.4865, y: 0.6435 }, control: { x: 0.6269, y: 0.6213 }, end: { x: 0.7293, y: 0.6780 } } }"/>

```kotlin
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.server.application.createRoutePlugin
import kotlinx.serialization.json.Json

val ContentNegotiation = createRouteScopedPlugin(
  "ContentNegotiation",
  ::ContentNegotiationConfig
) { // [!this RouteScopedPluginBuilder<ContentNegotiationConfig>]
  onCallRespond { call -> // [!this OnCallRespondContext<ContentNegotiationConfig>]
    transformBody { body: Any ->
      val acceptHeader = call.findAcceptHeaders()
      val convertor = pluginConfig.findConvertor(acceptHeader)
      
      val result = converter.serialize(
        contentType = acceptHeader.toContentType(),
        charset = acceptCharSetHeader(),
        typeInfo = responseType,
        value = subject.takeIf { it != NullBody }
      )
    }
  }
}
```

---

# A plugin can transform the response

```kotlin
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.server.application.createRoutePlugin
import kotlinx.serialization.json.Json

val ContentNegotiation = createRouteScopedPlugin(
  "ContentNegotiation",
  ::ContentNegotiationConfig
) { // [!this RouteScopedPluginBuilder<ContentNegotiationConfig>]
  convertResponseBody()
  convertRequestBody()
}
```

---

# Plug-ins refine the _pipeline_

<KtorPipeline plugin="ContentNegotiation" expand-plugin incoming="convertRequestBody" outgoing="convertResponseBody" style="position: absolute; top: 55%; left: 0; right: 0; margin: 0 auto; transform: translateY(-50%);" />

---

# The handler responds with the object

<DrawnAnnotation text="call.receive()" on="0" label="Goes through `ContentNegotiation`'s `convertRequestBody`" :geometry="{ label: { x: 0.7167, y: 0.4058, width: 0.3713 } }" />
<DrawnAnnotation text="call.respond(result)" on="1" label="No `Json`, no content type: the handler returns a value" :geometry="{ label: { x: 0.5117, y: 0.5622, width: 0.5090 }, connector: { type: 'quadratic', start: { x: 0.3494, y: 0.5539 }, control: { x: 0.3624, y: 0.5592 }, end: { x: 0.3754, y: 0.5539 } } }" />

```kotlin
import io.ktor.http.HttpStatusCode.Companion.NotFound
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.util.getValue

fun Application.module(products: ProductService) {
  install(ContentNegotiation) { json() } // [!this ContentNegotiationConfig]
  
  routing {
    post("/products/") {
      val product: CreateProduct = call.receive()
      val result: NewProduct = products.insert(product)
      call.respond(result)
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
