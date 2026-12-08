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

<!--
The conceptual trace first: a request comes in, a handler runs, a response
goes out. The actual extension points sit on that line. A plugin does not
have a position of its own; it registers behaviour at one or more of
these hooks. The rest of this part places real plugins on this picture,
and then prints it.
-->

---

# The plugin body runs once, its handlers per call

<DrawnAnnotation text="println(&quot;installed&quot;)" label="Installation: once, when the module runs" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.5117, y: 0.4749, width: 0.3868 } }" />
<DrawnAnnotation text="onCall" label="Execution: every request, long after `install` returned" :geometry="{ label: { x: 0.3321, y: 0.6034, width: 0.516 } }" />

```kotlin
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.request.uri

val Installed = createApplicationPlugin("Installed") { // [!this PluginBuilder<Unit>]
  println("installed")
  onCall { call -> println("onCall ${call.request.uri}") }
}
```
```console
installed
onCall /products/1
onCall /public/info
```

<!--
Three moments: the plugin is declared as a value, installed when the
module runs, and executed per request. Configuration registers behaviour;
handlers execute later. Anything computed in the body is shared by every
call, which matters again when the custom plugin keeps state.
-->

---

# Decoded input can still be invalid

<DrawnAnnotation text="install(RequestValidation)" label="Runs after `ContentNegotiation` built the object" :geometry="{ label: { x: 0.6701, y: 0.4043, width: 0.459 } }" />
<DrawnAnnotation text="validate<NewProduct>" label="One rule per body type, for every route that receives it" :geometry="{ label: { x: 0.5983, y: 0.4684, width: 0.5167 } }" />
<DrawnAnnotation text="ValidationResult.Invalid(&quot;name is blank&quot;)" />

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
<DrawnAnnotation text="HttpStatusCode.UnprocessableEntity" label="The status is your choice, made once" :geometry="{ label: { x: 0.774, y: 0.6878, width: 0.3549 } }" />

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

<DrawnAnnotation text="install(ContentNegotiation) { json() }" label="A `Product` becomes JSON text" :geometry="{ label: { x: 0.7291, y: 0.2533, width: 0.3 } }" />
<DrawnAnnotation text="install(Compression)" label="JSON text becomes gzip bytes, at a later hook" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.5926, y: 0.3559, width: 0.4382 } }" />
<DrawnAnnotation text="minimumSize(1)" label="For the demo: bodies under 200 bytes are left alone by default" :geometry="{ label: { x: 0.6455, y: 0.4171, width: 0.5903 } }" />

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
    gzip { minimumSize(1) }
  }
  routes(products)
}
```
```console
POST /products  ->  201 Created
  Content-Type: application/json
  Content-Encoding: gzip
```

<!--
Two transformations of the response and they are not peers: one turns a
Kotlin object into content, the other encodes content for the wire.
`Compression` hooks the content-encoding phase of the send pipeline, so
swapping the two `install` lines changes nothing. The trace proves that
in a few slides.
-->

---

# A header on every response, no route changed

<DrawnAnnotation text="install(DefaultHeaders)" label="`Date` and `Server` come with the plugin" :geometry="{ label: { x: 0.5408, y: 0.362, width: 0.3778 } }" />
<DrawnAnnotation text="header(&quot;X-Content-Type-Options&quot;, &quot;nosniff&quot;)" label="Yours: appended at `onCallRespond`" :geometry="{ label: { x: 0.7681, y: 0.302, width: 0.3403 } }" />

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

<DrawnAnnotation text="route(&quot;/public&quot;)" label="Installed on a subtree: only requests below it" :geometry="{ label: { x: 0.6706, y: 0.2546, width: 0.4278 } }" />
<DrawnAnnotation text="allowHost(&quot;shop.example&quot;, schemes = listOf(&quot;https&quot;))" />
<DrawnAnnotation text="get(&quot;/info&quot;)" label="No `OPTIONS` handler anywhere: the plugin responds" :geometry="{ label: { x: 0.3378, y: 0.7092, width: 0.4882 } }" />

```kotlin
import io.ktor.http.HttpMethod
import io.ktor.server.application.install
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route

fun Route.catalogue() {
  route("/public") {
    install(CORS) { // [!this CORSConfig]
      allowHost("shop.example", schemes = listOf("https"))
      allowMethod(HttpMethod.Put)
    }
    get("/info") { call.respondText("public") }
  }
  get("/products") { call.respondText("products") }
}
```

<!--
A plugin can answer without a handler. Import
`io.ktor.server.plugins.cors.routing.CORS`: the older application-level
declaration is deprecated as an error. If your teams do not own CORS,
skip to the next slide but one.
-->

---

# CORS is a browser policy, not authentication

<DrawnAnnotation text="200 OK" :line="1" label="Preflight from `https://shop.example`, inside the subtree" :geometry="{ label: { x: 0.6792, y: 0.3973, width: 0.5444 } }" />
<DrawnAnnotation text="405 Method Not Allowed" label="The same preflight outside it: no plugin, no handler" :geometry="{ label: { x: 0.5484, y: 0.5109, width: 0.4826 } }" />
<DrawnAnnotation text="200 OK" :line="5" label="No `Origin` header at all: `curl`, another service" color="red" :geometry="{ label: { x: 0.5197, y: 0.5747, width: 0.4493 } }" />

```console
OPTIONS /public/info  ->  200 OK
  Access-Control-Allow-Origin: https://shop.example
  Access-Control-Allow-Methods: GET, HEAD, POST, PUT
OPTIONS /products  ->  405 Method Not Allowed
GET /public/info  ->  200 OK
  public
```

<!--
Run of `Demo3Kt`. The last request succeeds, and that is the point: CORS
tells a browser which origins may read a response. Anything that is not
a browser never asks. Protection is part 6.
-->

---

# `CallId` and `CallLogging` share per-call state

<DrawnAnnotation text="header(HttpHeaders.XRequestId)" label="Reuse the caller's id, and echo it back" :geometry="{ label: { x: 0.6323, y: 0.3015, width: 0.3604 } }" />
<DrawnAnnotation text="generate(length = 12)" label="Otherwise mint one" :geometry="{ label: { x: 0.4488, y: 0.3628, width: 0.1938 } }" />
<DrawnAnnotation text="callIdMdc(&quot;call-id&quot;)" label="One request, one id, on every log line" :geometry="{ label: { x: 0.517, y: 0.4909, width: 0.3542 } }" />

```kotlin
import io.ktor.http.HttpHeaders
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.callid.CallId
import io.ktor.server.plugins.callid.callIdMdc
import io.ktor.server.plugins.callid.generate
import io.ktor.server.plugins.calllogging.CallLogging

fun Application.module(products: ProductService) {
  install(CallId) { // [!this CallIdConfig]
    header(HttpHeaders.XRequestId)
    generate(length = 12)
  }
  install(CallLogging) { // [!this CallLoggingConfig]
    callIdMdc("call-id")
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

<DrawnAnnotation text="onCallReceive" label="The three handlers" :geometry="{ label: { x: 0.5106, y: 0.3265, width: 0.1847 } }" />
<DrawnAnnotation text="on(ResponseBodyReadyForSend)" label="`on(Hook)`: an equal part of the model" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.8493, y: 0.5304, width: 0.1688 } }" />
<DrawnAnnotation text="body::class.simpleName" :line="5" label="What the body is, at this stage" :geometry="{ label: { x: 0.8031, y: 0.3282, width: 0.2965 } }" />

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
<DrawnAnnotation text="install(trace(&quot;last&quot;))" label="Same plugin, two positions: one request shows what order means" :geometry="{ label: { x: 0.6417, y: 0.5461, width: 0.6194 } }" />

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
left out here. Then one `POST /products` with valid JSON, one with a
blank name, one with malformed JSON.
-->

---

# Installation order decides within one hook

<DrawnAnnotation text="SourceByteReadChannel" label="`first` sees request bytes" :geometry="{ label: { x: 0.7919, y: 0.347, width: 0.2535 } }" />
<DrawnAnnotation text="NewProduct" :line="5" label="`last` sees the DTO: `ContentNegotiation` ran in between" :geometry="{ label: { x: 0.7176, y: 0.425, width: 0.3528 } }" />
<DrawnAnnotation text="TextContent" label="A `Product` going in, JSON text coming out" :geometry="{ label: { x: 0.6084, y: 0.7967, width: 0.4035 } }" />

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
-->

---

# The hook decides across hooks

<DrawnAnnotation text="CompressedReadChannelResponse" :line="9" label="Installed before `Compression`, and it still sees the compressed body" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.8087, y: 0.4757, width: 0.2854 } }" />
<DrawnAnnotation text="CompressedReadChannelResponse" :line="10" color="var(--fundamentals-blue)" />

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
The same output. `ResponseBodyReadyForSend` comes after the
content-encoding phase, whoever was installed first. Installation order
alone is not a sufficient model: find the hook a plugin registers, then
ask about order.
-->

---

# A handled failure stops at `StatusPages`

<DrawnAnnotation text="RequestValidationException" label="Only `last` hears about it: `first` was installed before `StatusPages`" :geometry="{ label: { x: 0.6333, y: 0.2788, width: 0.6361 } }" />
<DrawnAnnotation text="ArrayList" label="The handler never responded: this is `cause.reasons`" :geometry="{ label: { x: 0.8337, y: 0.4783, width: 0.2257 } }" />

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

<DrawnAnnotation text="BadRequestException" :line="5" label="Malformed JSON: nothing registered for this type" color="red" :geometry="{ label: { x: 0.7968, y: 0.4247, width: 0.3076 } }" />
<DrawnAnnotation text="BadRequestException" :line="6" color="red" />
<DrawnAnnotation text="400 Bad Request" :line="11" label="Ktor's default answer, plain text" :geometry="{ label: { x: 0.7522, y: 0.68, width: 0.3069 } }" />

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
Read from the sources of Ktor 3.6. Two plugins install on the application
only, `StatusPages` and `CallLogging`; the rest also take a route. If
pacing allows, open `DefaultHeaders.kt`: a configuration class and one
`onCallRespond`, twenty lines.
-->

---

# Locate a plugin by its hook

- `install(Plugin) { }` → configuration, once
- `onCall`, `onCallReceive`, `onCallRespond`, `on(Hook)` → execution, per call
- `transformBody` → changes a body; `ResponseSent` → only observes
- `route { install(…) }` → the same hooks, for one subtree
- Shared configuration, per-call state in `call.attributes`

> **Installation order is not the model.**
>
> The hook is; order only matters within it.
