---
layout: intro
class: section-slide
kodee: wave
---

<!-- @formatter:off -->

<div class="lesson-number">Part 3</div>

# Plugins

## Hooks around the handler

---

# A call passes hooks in a fixed order

<HookPipeline />

---

# Decoded input can still be invalid

<DrawnAnnotation text="install(RequestValidation)" on="0" label="Runs after `ContentNegotiation` built the object" :geometry="{ label: { x: 0.6959, y: 0.2945, width: 0.4590 }, connector: { type: 'quadratic', start: { x: 0.3715, y: 0.2693 }, control: { x: 0.4428, y: 0.2773 }, end: { x: 0.4672, y: 0.2960 } } }" />
<DrawnAnnotation text="validate<NewProduct>" on="1" label="One rule per body type, for every route that receives it" :geometry="{ label: { x: 0.3323, y: 0.4597, width: 0.5167 }, connector: { type: 'quadratic', start: { x: 0.1502, y: 0.3245 }, control: { x: 0.1528, y: 0.3698 }, end: { x: 0.1943, y: 0.4411 } } }" />

```kotlin
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.requestvalidation.RequestValidation
import io.ktor.server.plugins.requestvalidation.ValidationResult

fun Application.module(products: ProductService) {
  install(RequestValidation) { // [!this RequestValidationConfig]
    validate<NewProduct> { new ->
      if (new.name.isBlank()) ValidationResult.Invalid("name is blank")
      else ValidationResult.Valid
    }
  }
  routes(products)
}
```

<!--
The answer to the blank name. The plugin registers
`on(RequestBodyTransformed)`: after the bytes became a `NewProduct`,
before `call.receive` returns it. A handler that gets a `NewProduct` gets
a valid one. The plugin throws; it does not decide the response.
-->

---
magic-move
---

# A failure becomes a response in one place

<DrawnAnnotation text="install(StatusPages)" label="The `@ControllerAdvice` of this application" :geometry="{ label: { x: 0.5223, y: 0.4704, width: 0.4111 } }" />
<DrawnAnnotation text="exception<RequestValidationException>" />
<DrawnAnnotation text="HttpStatusCode.UnprocessableEntity" label="The status is your choice, made once" :geometry="{ label: { x: 0.4963, y: 0.7129, width: 0.5381 } }" />

```kotlin
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.requestvalidation.RequestValidation
import io.ktor.server.plugins.requestvalidation.RequestValidationException
import io.ktor.server.plugins.requestvalidation.ValidationResult
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond

fun Application.module(products: ProductService) {
  install(RequestValidation) { // [!this RequestValidationConfig]
    validate<NewProduct> { new ->
      if (new.name.isBlank()) ValidationResult.Invalid("name is blank")
      else ValidationResult.Valid
    }
  }
  install(StatusPages) { // [!this StatusPagesConfig]
    exception<RequestValidationException> { call, cause ->
      call.respond(HttpStatusCode.UnprocessableEntity, cause.reasons)
    }
  }
  routes(products)
}
```

<!--
`StatusPages` registers `on(CallFailed)`. Without this handler the
validation failure is an ordinary `500`: the exception is an
`IllegalArgumentException`. With it, the shape of the error is decided
once for every route. `cause.reasons` is a list, so the
response is a JSON array through the same `ContentNegotiation`.
-->

---

# Serializing and encoding are two stages

<DrawnAnnotation text="minimumSize(200)" label="Default: skip compression for bodies smaller than 200 bytes" :geometry="{ label: { x: 0.5665, y: 0.4550, width: 0.5903 }, connector: { type: 'quadratic', start: { x: 0.3200, y: 0.3702 }, control: { x: 0.3221, y: 0.3980 }, end: { x: 0.3200, y: 0.4341 } } }" />

```kotlin
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.compression.Compression
import io.ktor.server.plugins.compression.gzip
import io.ktor.server.plugins.compression.minimumSize
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation

fun Application.module(products: ProductService) {
  install(ContentNegotiation) { json() }
  install(Compression) { // [!this CompressionConfig]
    gzip { minimumSize(200) }
  }
  routes(products)
}
```
```console
# Client accepts gzip; response body is at least 200 bytes
POST /products  ->  201 Created
  Content-Type: application/json
  Content-Encoding: gzip
```

<!--
Two transformations of the response and they are not peers: one turns a
Kotlin object into content, the other encodes content for the wire.
`Compression` hooks the content-encoding phase of the send pipeline, so
swapping the two `install` lines changes nothing. The trace proves that
in a few slides. A single product is far below 200 bytes and is sent
uncompressed; the trace lowers the threshold to make the stage visible.
-->

---

# A header on every response, no route changed

<DrawnAnnotation text="install(DefaultHeaders)" label="`Date` and `Server` headers come with the plugin"  :geometry="{ label: { x: 0.4593, y: 0.4299 }, connector: { type: 'quadratic', start: { x: 0.2653, y: 0.2757 }, control: { x: 0.2800, y: 0.3404 }, end: { x: 0.2980, y: 0.4092 } } }"/>

```kotlin
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.defaultheaders.DefaultHeaders

fun Application.module(products: ProductService) {
  install(DefaultHeaders)
  routes(products)
}
```

<!--
Installed without a block, the plugin adds `Date` and `Server` to every
response. No route changed: inspect the actual response headers in the
`.http` run.
-->

---
magic-move
---

# A header on every response, no route changed

<DrawnAnnotation text="header(&quot;X-Content-Type-Options&quot;, &quot;nosniff&quot;)" label="Custom headers appended in `onCallRespond`"  :geometry="{ label: { x: 0.7085, y: 0.4123 }, connector: { type: 'quadratic', start: { x: 0.4046, y: 0.3368 }, control: { x: 0.4323, y: 0.3889 }, end: { x: 0.4833, y: 0.4113 } } }"/>

```kotlin
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.defaultheaders.DefaultHeaders

fun Application.module(products: ProductService) {
  install(DefaultHeaders) { // [!this DefaultHeadersConfig]
    header("X-Content-Type-Options", "nosniff")
  }
  routes(products)
}
```

<!--
Cross-cutting behaviour that leaves route code untouched: inspect the
actual response headers in the `.http` run. Spring Security would add
this particular header for you; here it is one visible line.
-->

---

# `CORS` answers the preflight itself

<DrawnAnnotation text="allowHost(&quot;shop.example&quot;, schemes = listOf(&quot;https&quot;))" />
<DrawnAnnotation text="allowMethod(HttpMethod.Put)" label="Adds PUT in addition to default GET, HEAD & POST" :geometry="{ label: { x: 0.6438, y: 0.3983 }, connector: { type: 'quadratic', start: { x: 0.2592, y: 0.3702 }, control: { x: 0.3113, y: 0.4095 }, end: { x: 0.3962, y: 0.3983 } } }"/>
<DrawnAnnotation text="OPTIONS /public/info" label="No `OPTIONS` handler anywhere: the plugin responds" :geometry="{ label: { x: 0.6979, y: 0.5638, width: 0.4882 }, connector: { type: 'quadratic', start: { x: 0.2835, y: 0.5896 }, control: { x: 0.5132, y: 0.6101 }, end: { x: 0.5836, y: 0.5664 } } }" />

```kotlin
import io.ktor.http.HttpMethod
import io.ktor.server.application.install
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route

fun Route.catalogue() = route("/public") { // [!this Route]
  install(CORS) { // [!this CORSConfig]
    allowHost("shop.example", schemes = listOf("https"))
    allowMethod(HttpMethod.Put)
  }
  get("/info") { call.respondText("public") }
}
```

```console
OPTIONS /public/info  ->  200 OK
  Access-Control-Allow-Origin: https://shop.example
  Access-Control-Allow-Methods: GET, HEAD, POST, PUT
GET /public/info  ->  200 OK
  public
```

<!--
Run of `Demo3Kt`: a preflight from `https://shop.example`, then a plain
`GET` without an `Origin` header. The second one succeeds, which is the
point: CORS is a browser access policy, not authentication. The same
preflight outside `/public` is a `405`. Import the plugin from
`io.ktor.server.plugins.cors.routing`.
-->

---

# `CallId` and `CallLogging` share per-call state

<DrawnAnnotation on="0" text="header(HttpHeaders.XRequestId)" label="Reuse the caller's id, and echo it back" :geometry="{ label: { x: 0.6993, y: 0.3025, width: 0.4641 }, connector: { type: 'quadratic', start: { x: 0.4373, y: 0.3144 }, control: { x: 0.4737, y: 0.3207 }, end: { x: 0.5095, y: 0.3046 } } }" />
<DrawnAnnotation on="0" text="generate(length = 12)" label="Otherwise generate a new one" :geometry="{ label: { x: 0.5542, y: 0.3777, width: 0.4052 }, connector: { type: 'quadratic', start: { x: 0.3380, y: 0.3666 }, control: { x: 0.3637, y: 0.3834 }, end: { x: 0.4017, y: 0.3786 } } }" />
<DrawnAnnotation text="mdc(&quot;call-id&quot;) { it.callId }" label="Lift the call id into the `MDC`" :geometry="{ label: { x: 0.5726, y: 0.5351, width: 0.3542 }, connector: { type: 'quadratic', start: { x: 0.3821, y: 0.5196 }, control: { x: 0.4085, y: 0.5447 }, end: { x: 0.4383, y: 0.5364 } } }" />

```kotlin
import io.ktor.http.HttpHeaders
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.callid.CallId
import io.ktor.server.plugins.callid.callId
import io.ktor.server.plugins.callid.generate
import io.ktor.server.plugins.calllogging.CallLogging

fun Application.module(products: ProductService) {
  install(CallId) { // [!this CallIdConfig]
    header(HttpHeaders.XRequestId)
    generate(length = 12)
  }
  install(CallLogging) { // [!this CallLoggingConfig]
    mdc("call-id") { it.callId }
  }
  routes(products)
}
```
```console
INFO  [k7d2m9x1q4z8] Application - 200 OK: GET - /products/1 in 3ms
INFO  [k7d2m9x1q4z8] Application - 404 Not Found: GET - /products/42 in 1ms
```

<!--
Observation instead of transformation: neither plugin changes a body.
The configuration is shared, the id belongs to one call and lives in the
call's attributes, where the logging plugin finds it. `%X{call-id}` in
`logback.xml` prints it. Spring's equivalent is a filter filling the MDC.
-->

---

# A ten-line plugin prints every hook

<DrawnAnnotation on="0" text="body::class.simpleName" :line="5" label="What the body is, at this stage" :geometry="{ label: { x: 0.8031, y: 0.3282, width: 0.2965 } }" />
<DrawnAnnotation on="1" text="on(ResponseBodyReadyForSend)" label="`on(Hook)`:\nevery other hook" :geometry="{ label: { x: 0.8452, y: 0.5296, width: 0.2481 }, connector: { type: 'quadratic', start: { x: 0.3937, y: 0.5038 }, control: { x: 0.7871, y: 0.4954 }, end: { x: 0.7935, y: 0.5232 } } }" />

```kotlin
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.hooks.CallFailed
import io.ktor.server.application.hooks.ResponseBodyReadyForSend
import io.ktor.server.application.hooks.ResponseSent

fun trace(name: String) = createApplicationPlugin(name) {
  fun log(hook: String, value: Any? = "") = println("$name $hook $value")

  onCall { _ -> log("onCall") }
  onCallReceive { _, body -> log("onCallReceive", body::class.simpleName) }
  onCallRespond { _, body -> log("onCallRespond", body::class.simpleName) }
  on(ResponseBodyReadyForSend) { _, content ->
    log("ResponseBodyReadyForSend", content::class.simpleName)
  }
  on(CallFailed) { _, cause -> log("CallFailed", cause::class.simpleName) }
  on(ResponseSent) { call -> log("ResponseSent", call.response.status()) }
}
```

<!--
The pipeline diagram, made real. `onCall`, `onCallReceive`, and
`onCallRespond` are the convenient three; everything else is `on(Hook)`.
Of the plugins so far only `ContentNegotiation` and `DefaultHeaders` use
the three handlers. The function takes a name so the plugin can be
installed twice.
-->

---

# Install it twice, around the others

<DrawnAnnotation text="install(trace(&quot;first&quot;))" />
<DrawnAnnotation text="install(trace(&quot;last&quot;))" label="Same plugin, two positions: one request shows what order means" :geometry="{ label: { x: 0.6417, y: 0.5461, width: 0.6194 }, connector: { type: 'quadratic', start: { x: 0.3261, y: 0.5023 }, control: { x: 0.3289, y: 0.5335 }, end: { x: 0.4761, y: 0.5569 } } }" />

```kotlin
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.install
import io.ktor.server.plugins.compression.Compression
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.requestvalidation.RequestValidation
import io.ktor.server.plugins.statuspages.StatusPages

fun trace(name: String) = createApplicationPlugin(name) { }

// Example
fun Application.module(products: ProductService) {
  install(trace("first"))
  install(ContentNegotiation) { json() }
  install(Compression)
  install(RequestValidation)
  install(StatusPages)
  install(trace("last"))
  routes(products)
}
```

<!--
The four plugins are configured as on the previous slides; the blocks are
left out here. One difference in the run: `Compression` uses
`minimumSize(1)`, otherwise this small body would not be compressed at
all. Then one `POST /products` with valid JSON, one with a blank name,
one with malformed JSON.
-->

---

# Installation order decides within a hook, not across hooks

<DrawnAnnotation text="SourceByteReadChannel" on="0" label="`first` sees request bytes" :geometry="{ label: { x: 0.8134, y: 0.3939, width: 0.2535 }, connector: { type: 'quadratic', start: { x: 0.6530, y: 0.4348 }, control: { x: 0.6592, y: 0.3888 }, end: { x: 0.6835, y: 0.3962 } } }" />
<DrawnAnnotation text="NewProduct" on="0" :line="5" label="`last` sees the DTO: `ContentNegotiation` ran in between" :geometry="{ label: { x: 0.7267, y: 0.5082, width: 0.3528 }, connector: { type: 'quadratic', start: { x: 0.5256, y: 0.4902 }, control: { x: 0.5383, y: 0.5140 }, end: { x: 0.6200, y: 0.4942 } } }" />
<DrawnAnnotation text="Product" :occurrence="2" on="1" label="A `Product` going in" :geometry="{ label: { x: 0.7532, y: 0.5424, width: 0.4035 }, connector: { type: 'quadratic', start: { x: 0.4882, y: 0.5838 }, control: { x: 0.5722, y: 0.5877 }, end: { x: 0.6540, y: 0.5454 } } }" />
<DrawnAnnotation text="TextContent" on="1" label="JSON text coming out" :geometry="{ label: { x: 0.7577, y: 0.6120, width: 0.4035 }, connector: { type: 'quadratic', start: { x: 0.5370, y: 0.6336 }, control: { x: 0.5854, y: 0.6351 }, end: { x: 0.6452, y: 0.6110 } } }" />
<DrawnAnnotation on="2" text="CompressedReadChannelResponse" :line="9" label="Installed before `Compression`, and it still sees the compressed body"  :geometry="{ label: { x: 0.8204, y: 0.5558, width: 0.2854 }, connector: { type: 'quadratic', start: { x: 0.7412, y: 0.6768 }, control: { x: 0.7610, y: 0.6770 }, end: { x: 0.7818, y: 0.6333 } } }" />
<DrawnAnnotation on="2" text="CompressedReadChannelResponse" :line="10" />

```console
first  onCall
last   onCall
handler: receive
first  onCallReceive            SourceByteReadChannel
last   onCallReceive            NewProduct
handler: respond
first  onCallRespond            Product
last   onCallRespond            TextContent
first  ResponseBodyReadyForSend CompressedReadChannelResponse
last   ResponseBodyReadyForSend CompressedReadChannelResponse
last   ResponseSent             201 Created
first  ResponseSent             201 Created
```

<!--
Run of `Demo4Kt`, valid JSON. Within a hook the plugins run in the order
they were installed, so the two instances bracket `ContentNegotiation`:
bytes before, object after; object before, text after. Note the receive
hooks run when the handler calls `receive`, not before the handler.

Last click: `ResponseBodyReadyForSend` comes after the content-encoding
phase, whoever was installed first. Installation order alone is not a
sufficient model: find the hook a plugin registers, then ask about order.

`ResponseSent` appears in reverse because that hook runs its handler after
`proceed()` returns: the interceptors nest, and the innermost finishes
first.
-->

---

# A handled failure stops at `StatusPages`

<DrawnAnnotation text="RequestValidationException" label="Only `last` hears about it: `first` was installed before `StatusPages`" :geometry="{ label: { x: 0.6241, y: 0.2625, width: 0.6361 }, connector: { type: 'quadratic', start: { x: 0.7092, y: 0.4466 }, control: { x: 0.7229, y: 0.3939 }, end: { x: 0.6965, y: 0.3028 } } }" />
<DrawnAnnotation text="ArrayList" label="The handler never responded: this is `cause.reasons`" :geometry="{ label: { x: 0.8177, y: 0.5073, width: 0.2642 }, connector: { type: 'quadratic', start: { x: 0.5189, y: 0.5072 }, control: { x: 0.6212, y: 0.5512 }, end: { x: 0.7235, y: 0.5072 } } }" />

```console
first  onCall
last   onCall
handler: receive
first  onCallReceive            SourceByteReadChannel
last   onCallReceive            NewProduct
last   CallFailed               RequestValidationException
first  onCallRespond            ArrayList
last   onCallRespond            TextContent
first  ResponseBodyReadyForSend CompressedReadChannelResponse
last   ResponseBodyReadyForSend CompressedReadChannelResponse
last   ResponseSent             422 Unprocessable Entity
first  ResponseSent             422 Unprocessable Entity
```

<!--
Blank name. The DTO was decoded, validation threw, `StatusPages` turned
the exception into a response, and that response went through the same
respond hooks as any other. A failure `StatusPages` handles reaches
`CallFailed` only in plugins installed after it.
-->

---

# An unhandled failure reaches every plugin

<DrawnAnnotation text="BadRequestException" :line="5" label="Malformed JSON: nothing registered for this type" color="red" :geometry="{ label: { x: 0.8025, y: 0.3972, width: 0.3076 }, connector: { type: 'quadratic', start: { x: 0.6281, y: 0.4093 }, control: { x: 0.6479, y: 0.4158 }, end: { x: 0.6806, y: 0.4027 } } }" />
<DrawnAnnotation text="BadRequestException" :line="6" color="red" />
<DrawnAnnotation text="400 Bad Request" :line="11" label="Ktor's default answer, plain text" :geometry="{ label: { x: 0.7770, y: 0.6806, width: 0.3069 }, connector: { type: 'quadratic', start: { x: 0.5844, y: 0.6901 }, control: { x: 0.6011, y: 0.6901 }, end: { x: 0.6150, y: 0.6798 } } }" />

```console
first  onCall
last   onCall
handler: receive
first  onCallReceive            SourceByteReadChannel
last   CallFailed               BadRequestException
first  CallFailed               BadRequestException
first  onCallRespond            String
last   onCallRespond            String
first  ResponseBodyReadyForSend CompressedReadChannelResponse
last   ResponseBodyReadyForSend CompressedReadChannelResponse
last   ResponseSent             400 Bad Request
first  ResponseSent             400 Bad Request
```

<!--
The failure happened while receiving input: `last` never saw a body.
Both instances get `CallFailed`. To give this a JSON error like the
validation failure, register `exception<BadRequestException>` in
`StatusPages`; then it looks like the previous slide.
-->

---

# Each plugin registers the hook it needs

| Plugin | Registers | Installs on |
| --- | --- | --- |
| `ContentNegotiation` | `onCallReceive`, `onCallRespond` | application, route |
| `RequestValidation` | `on(RequestBodyTransformed)` | application, route |
| `StatusPages` | `on(CallFailed)`, `on(ResponseBodyReadyForSend)` | application |
| `Compression` | `on(ContentEncoding)` | application, route |
| `DefaultHeaders` | `onCallRespond` | application, route |
| `CORS`, `CallId` | hooks before the handler | application, route |
| `CallLogging` | `on(CallSetup)`, `on(ResponseSent)` | application |

<style>
.slidev-layout table { font-size: 1.35rem; }
</style>

<!--
The table to keep: when two plugins seem to run in the wrong order, look
up the hook each one registers before looking at the `install` lines.

Five-minute break.
-->
