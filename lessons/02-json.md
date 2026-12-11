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
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.util.getValue
import kotlinx.serialization.json.Json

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

<DrawnAnnotation text="Json.encodeToString(product), ContentType.Application.Json" :line="7" color="red" />
<DrawnAnnotation text="Json.encodeToString(product), ContentType.Application.Json" :line="14" label="The same two decisions,\nwritten again in every handler" color="red" :connect="false" :geometry="{ label: { x: 0.7300, y: 0.5900, width: 0.4200 } }" />

```kotlin
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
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
    else call.respondText(
      Json.encodeToString(product), ContentType.Application.Json, // [!smartcast product]
    )
  }
  get("/products/featured") {
    val product = products.find(FEATURED)
    if (product == null) call.respond(HttpStatusCode.NotFound)
    else call.respondText(
      Json.encodeToString(product), ContentType.Application.Json, // [!smartcast product]
    )
  }
}
```

<!--
Two routes, the same line twice. In Spring this line never appears: an
`HttpMessageConverter` runs after the controller returns. The next slide
installs the plugin that plays that role here; the slides after it open
the plugin up.
-->

---
magic-move
---

# Install `ContentNegotiation`

```kotlin
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.util.getValue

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

<!--
Both handlers are back to `call.respond(product)`. The conversion did not
disappear: it moved into something that runs for every route below the
`install`. What that something is made of is the next question.
-->

---

# Plugins refine the _pipeline_

<KtorPipeline style="position: absolute; top: 50%; left: 0; right: 0; margin: 0 auto; transform: translateY(-50%);" />

---

# A plugin is a name, a configuration and a body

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

# A plugin is a name, a configuration and a body

<DrawnAnnotation text="json()" />
<DrawnAnnotation text="contentType" label="`ContentType.Application.Json`"  :geometry="{ label: { x: 0.2684, y: 0.5225 } }"/>
<DrawnAnnotation text="converter" label="`KotlinxSerializationConverter(DefaultJson)`"  :geometry="{ label: { x: 0.7347, y: 0.5242 }, connector: { type: 'quadratic', start: { x: 0.5790, y: 0.4643 }, control: { x: 0.5799, y: 0.4785 }, end: { x: 0.5825, y: 0.5004 } } }"/>
<DrawnAnnotation
  selector='[data-code-inlay="this: RouteScopedPluginBuilder<ContentNegotiationConfig>"]'
  label="Knows `ContentType -> Converter` mapping"
  on="1"
/>

```kotlin no-compile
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
magic-move
---

# A plugin can transform the response

<DrawnAnnotation text="onCallRespond" label="Runs for every `call.respond`, after the handler" :geometry="{ label: { x: 0.5052, y: 0.4716, width: 0.4507 } }" />

```kotlin no-compile
import io.ktor.server.application.createRouteScopedPlugin

val ContentNegotiation = createRouteScopedPlugin(
  "ContentNegotiation",
  ::ContentNegotiationConfig
) { // [!this RouteScopedPluginBuilder<ContentNegotiationConfig>]
  onCallRespond { call -> // [!this OnCallRespondContext<ContentNegotiationConfig>]
    
  }
}
```

---
magic-move
---

# A plugin can transform the response

```kotlin no-compile
import io.ktor.server.application.createRouteScopedPlugin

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
magic-move
---

# A plugin can transform the response

<DrawnAnnotation text="findAcceptHeaders" label="Discover _acceptable_ response `ContentType`" on="0" :geometry="{ label: { x: 0.8051, y: 0.4547, width: 0.3695 }, connector: { type: 'quadratic', start: { x: 0.5840, y: 0.5064 }, control: { x: 0.6415, y: 0.5055 }, end: { x: 0.6973, y: 0.4546 } } }"/>
<DrawnAnnotation text="pluginConfig.findConverter(acceptHeader)" label="Find possible converter (by quality)" on="1" :geometry="{ label: { x: 0.7595, y: 0.6172 } }"/>
<DrawnAnnotation text="converter.serialize" label="Serialize and return" on="2" :geometry="{ label: { x: 0.7265, y: 0.6154 }, connector: { type: 'quadratic', start: { x: 0.3411, y: 0.6497 }, control: { x: 0.3918, y: 0.6025 }, end: { x: 0.6237, y: 0.6127 } } }"/>

```kotlin no-compile
import io.ktor.server.application.createRouteScopedPlugin

val ContentNegotiation = createRouteScopedPlugin(
  "ContentNegotiation",
  ::ContentNegotiationConfig
) { // [!this RouteScopedPluginBuilder<ContentNegotiationConfig>]
  onCallRespond { call -> // [!this OnCallRespondContext<ContentNegotiationConfig>]
    transformBody { body: Any ->
      val acceptHeader = call.findAcceptHeaders()
      val converter = pluginConfig.findConverter(acceptHeader)

      converter.serialize(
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
magic-move
---

# `ContentNegotiation` converts in both directions

```kotlin no-compile
import io.ktor.server.application.createRouteScopedPlugin

val ContentNegotiation = createRouteScopedPlugin(
  "ContentNegotiation",
  ::ContentNegotiationConfig
) { // [!this RouteScopedPluginBuilder<ContentNegotiationConfig>]
  convertResponseBody()
  convertRequestBody()
}
```

<!--
A sketch, simplified from the plugin's source: the names of the two
functions are the real ones. Receiving is the mirror image, registered
with `onCallReceive`, and selects the converter by `Content-Type` instead
of `Accept`.
-->

---

# Plugins refine the _pipeline_

<KtorPipeline plugin="ContentNegotiation" expand-plugin incoming="convertRequestBody" outgoing="convertResponseBody" style="position: absolute; top: 55%; left: 0; right: 0; margin: 0 auto; transform: translateY(-50%);" />

---

# The handler receives and responds with objects

<DrawnAnnotation text="call.receive()" on="0" label="Goes through `ContentNegotiation`'s `convertRequestBody`" :geometry="{ label: { x: 0.7437, y: 0.4058, width: 0.3713 }, connector: { type: 'quadratic', start: { x: 0.5288, y: 0.4550 }, control: { x: 0.5590, y: 0.4569 }, end: { x: 0.5894, y: 0.4154 } } }" />
<DrawnAnnotation text="call.respond(product)" on="1" label="No `Json`, no content type: the handler returns a value" :geometry="{ label: { x: 0.5539, y: 0.5642, width: 0.2694 }, connector: { type: 'quadratic', start: { x: 0.3606, y: 0.5557 }, control: { x: 0.3886, y: 0.5677 }, end: { x: 0.4165, y: 0.5557 } } }" />

```kotlin
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.routing.routing

interface Catalogue {
  suspend fun insert(new: NewProduct): Product
}

// Example
fun Application.module(products: Catalogue) {
  install(ContentNegotiation) { json() } // [!this ContentNegotiationConfig]

  routing {
    post("/products") {
      val new: NewProduct = call.receive()
      val product: Product = products.insert(new)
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

# An unsupported `Accept` returns 406

```kotlin
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable

@Serializable
data class Info(val service: String)

fun Application.module() {
  install(ContentNegotiation) { json() }
  routing {
    get("/public/info") { call.respond(Info("catalogue")) }
  }
}
```
```console
GET /public/info
Accept: application/xml
-> 406 Not Acceptable
```

---

# A missing serializer returns 500

```kotlin
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing

// Missing @Serializable
data class Info(val service: String)

fun Application.module() {
  install(ContentNegotiation) { json() }
  routing {
    get("/public/info") { call.respond(Info("catalogue")) }
  }
}
```
```console
GET /public/info
Accept: application/json
-> 500 Internal Server Error
```

<!--
Verified on Ktor 3.6.0 with no custom exception mapping. Negotiation finds
the JSON converter, but serialization fails because Info has no serializer.
Add @Serializable with the Kotlin serialization compiler plugin enabled.
-->

---

# An unsupported request content type returns 415

```kotlin
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable

@Serializable
data class NewProduct(val name: String)

fun Application.module() {
  install(ContentNegotiation) { json() }
  routing {
    post("/products") {
      call.respond(call.receive<NewProduct>())
    }
  }
}
```
```console
POST /products
Content-Type: text/plain
{"name":"Coffee"}
-> 415 Unsupported Media Type
```

<!--
The body looks like JSON, but the Content-Type selects the converter.
Only application/json is registered. Conversion to NewProduct fails before respond.
-->

---

# A missing required field returns 400

```kotlin
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable

@Serializable
data class NewProduct(val name: String)

fun Application.module() {
  install(ContentNegotiation) { json() }
  routing {
    post("/products") {
      call.respond(call.receive<NewProduct>())
    }
  }
}
```
```console
POST /products
Content-Type: application/json
{}
-> 400 Bad Request
```

<!--
The JSON converter is selected, but NewProduct requires name.
The failure occurs inside receive; the next line in the handler is not reached.
-->

---

# A required name

```kotlin
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

@Serializable
data class NewProduct(val name: String)

Json.decodeFromString<NewProduct>("""{}""")
// MissingFieldException

Json.decodeFromString<NewProduct>("""{"name":null}""")
// SerializationException

Json.decodeFromString<NewProduct>("""{"name":"Tea"}""")
// NewProduct(name=Tea)
```

The field must be present, and its value cannot be `null`.

<!--
Each conversion is independent; run throwing calls separately. Keep the same
three inputs in the same order while changing only the declaration of name.
Uses explicitNulls = true and coerceInputValues = false. Ktor maps decoding
failures to 400 Bad Request.
Source: https://github.com/Kotlin/kotlinx.serialization/blob/master/docs/basic-serialization.md
-->

---

# A nullable name

```kotlin
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

@Serializable
data class NewProduct(val name: String?)

Json.decodeFromString<NewProduct>("""{}""")
// MissingFieldException

Json.decodeFromString<NewProduct>("""{"name":null}""")
// NewProduct(name=null)

Json.decodeFromString<NewProduct>("""{"name":"Tea"}""")
// NewProduct(name=Tea)
```

`String?` accepts `null`, but the field must still be present.

<!--
Each conversion is independent; run throwing calls separately. Keep the same
three inputs in the same order while changing only the declaration of name.
Uses explicitNulls = true and coerceInputValues = false. Ktor maps decoding
failures to 400 Bad Request.
Source: https://github.com/Kotlin/kotlinx.serialization/blob/master/docs/basic-serialization.md
-->

---

# A default for an absent name

```kotlin
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

@Serializable
data class NewProduct(val name: String? = "Coffee")

Json.decodeFromString<NewProduct>("""{}""")
// NewProduct(name=Coffee)

Json.decodeFromString<NewProduct>("""{"name":null}""")
// NewProduct(name=null)

Json.decodeFromString<NewProduct>("""{"name":"Tea"}""")
// NewProduct(name=Tea)
```

An absent field uses the default. Explicit `null` remains `null`.

<!--
Each conversion is independent; run throwing calls separately. Keep the same
three inputs in the same order while changing only the declaration of name.
Uses explicitNulls = true and coerceInputValues = false. Ktor maps decoding
failures to 400 Bad Request.
Source: https://github.com/Kotlin/kotlinx.serialization/blob/master/docs/basic-serialization.md
-->

---

# A non-nullable name with a default

```kotlin
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

@Serializable
data class NewProduct(val name: String = "Coffee")

Json.decodeFromString<NewProduct>("""{}""")
// NewProduct(name=Coffee)

Json.decodeFromString<NewProduct>("""{"name":null}""")
// SerializationException

Json.decodeFromString<NewProduct>("""{"name":"Tea"}""")
// NewProduct(name=Tea)
```

Removing `?` rejects explicit `null`. The default still permits absence.

<!--
Each conversion is independent; run throwing calls separately. Keep the same
three inputs in the same order while changing only the declaration of name.
Uses explicitNulls = true and coerceInputValues = false. Ktor maps decoding
failures to 400 Bad Request.
Source: https://github.com/Kotlin/kotlinx.serialization/blob/master/docs/basic-serialization.md
-->

---

# A required field with a Kotlin default

```kotlin
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.Required

@Serializable
data class NewProduct(@Required val name: String = "Coffee")

Json.decodeFromString<NewProduct>("""{}""")
// MissingFieldException

Json.decodeFromString<NewProduct>("""{"name":null}""")
// SerializationException

Json.decodeFromString<NewProduct>("""{"name":"Tea"}""")
// NewProduct(name=Tea)
```

Kotlin allows `NewProduct()`. JSON callers must supply `name`.

<!--
Each conversion is independent; run throwing calls separately. Keep the same
three inputs in the same order while changing only the declaration of name.
Uses explicitNulls = true and coerceInputValues = false. Ktor maps decoding
failures to 400 Bad Request.
Source: https://github.com/Kotlin/kotlinx.serialization/blob/master/docs/basic-serialization.md
-->

---

# `@JsonIgnoreUnknownKeys` ignores extra fields

```kotlin
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonIgnoreUnknownKeys

@OptIn(ExperimentalSerializationApi::class)
// Example
@Serializable
@JsonIgnoreUnknownKeys
data class NewProduct(@Required val name: String = "Coffee")

Json.decodeFromString<NewProduct>("""{}""")
// MissingFieldException
Json.decodeFromString<NewProduct>("""{"name":null}""")
// SerializationException
Json.decodeFromString<NewProduct>("""{"name":"Tea"}""")
// NewProduct(name=Tea)
Json.decodeFromString<NewProduct>("""{"name":"Tea","extra":42}""")
// NewProduct(name=Tea), without the annotation: SerializationException
```

Extra fields are ignored for this class. Required fields and nullability still apply.

<!--
Continue the same schema and conversions; only the class annotation is new.
Run throwing conversions independently. The annotation applies to this class,
not automatically to nested types. The global ignoreUnknownKeys option instead
applies to all classes decoded by that Json instance. Keep the global default false.
Source: https://kotlinlang.org/api/kotlinx.serialization/kotlinx-serialization-json/kotlinx.serialization.json/-json-ignore-unknown-keys/
-->

---

# Ktor's JSON defaults

<DrawnAnnotation text="encodeDefaults" on="0" label="Properties at their default value are still written"  :geometry="{ label: { x: 0.6894, y: 0.3071 }, connector: { type: 'quadratic', start: { x: 0.2819, y: 0.3626 }, control: { x: 0.3825, y: 0.3747 }, end: { x: 0.4820, y: 0.3282 } } }"/>
<DrawnAnnotation text="explicitNulls" on="1" label="Explicitly send `null` in the json,\nif `false` nulls are omitted"  :geometry="{ label: { x: 0.6571, y: 0.3680, width: 0.5177 }, connector: { type: 'quadratic', start: { x: 0.2728, y: 0.4073 }, control: { x: 0.3347, y: 0.4102 }, end: { x: 0.5114, y: 0.3746 } } }"/>
<DrawnAnnotation text="ignoreUnknownKeys" on="2" label="An unknown key fails decoding; `true` ignores it"  :geometry="{ label: { x: 0.6750, y: 0.4657 }, connector: { type: 'quadratic', start: { x: 0.3167, y: 0.4610 }, control: { x: 0.3620, y: 0.4827 }, end: { x: 0.4391, y: 0.4670 } } }"/>
<DrawnAnnotation text="isLenient" on="3" label="Accepts unquoted keys and string values"  :geometry="{ label: { x: 0.3184, y: 0.6050 } }"/>

```kotlin
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import kotlinx.serialization.json.Json

fun Application.configureJson() {
  install(ContentNegotiation) {
    json(Json {
      encodeDefaults = true
      explicitNulls = true
      ignoreUnknownKeys = false
      isLenient = true
    })
  }
}
```

<!--
What `json()` uses when it is called without an argument. `encodeDefaults`
and `isLenient` are Ktor's choices and differ from a bare `Json`, which is
what the previous slides decoded with; `explicitNulls` and
`ignoreUnknownKeys` are the kotlinx.serialization defaults. Ktor's
`DefaultJson` also sets `allowSpecialFloatingPointValues` and
`allowStructuredMapKeys`. Passing your own `Json { }` replaces all of it.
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
