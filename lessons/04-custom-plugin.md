---
layout: intro
class: section-slide
kodee: wave
---

<!-- @formatter:off -->

<div class="lesson-number">Part 4</div>

# A plugin of your own

## `Server-Timing`, on one route

---

# Start with the behaviour in a handler

<DrawnAnnotation text="TimeSource.Monotonic.markNow()" label="State that belongs to this one request" :geometry="{ label: { x: 0.7302, y: 0.3011, width: 0.2437 } }" />
<DrawnAnnotation text="call.response.headers.append(" label="`Server-Timing`: browsers show it in the network tab" :geometry="{ label: { x: 0.6911, y: 0.4979, width: 0.5014 } }" />

```kotlin
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlin.time.TimeSource

fun Route.publicInfo() {
  get("/public/info") {
    val started = TimeSource.Monotonic.markNow()
    val info = Info("catalogue")
    val elapsed = started.elapsedNow().inWholeMilliseconds
    call.response.headers.append("Server-Timing", "app;dur=$elapsed")
    call.respond(info)
  }
}
```

<!--
The behaviour first, where it is easiest to write and hardest to reuse.
A static header would not be worth a plugin: it has no per-call state,
and `DefaultHeaders` installed on a route already does it. A duration
needs a value per request.
-->

---

# `createRouteScopedPlugin` extracts it

<DrawnAnnotation text="createRouteScopedPlugin(&quot;ServerTiming&quot;)" label="Installable on the application or on one route" :geometry="{ label: { x: 0.7389, y: 0.3056, width: 0.425 } }" />
<DrawnAnnotation text="AttributeKey<TimeMark>" label="A typed key, created once" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.6231, y: 0.447, width: 0.2542 } }" />
<DrawnAnnotation text="call.attributes.put(" label="The value: one per call, gone with the call" :geometry="{ label: { x: 0.2933, y: 0.5634, width: 0.3944 } }" />

```kotlin
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.util.AttributeKey
import kotlin.time.TimeMark
import kotlin.time.TimeSource

val ServerTiming = createRouteScopedPlugin("ServerTiming") {
  val started = AttributeKey<TimeMark>("ServerTimingStarted")

  onCall { call ->
    call.attributes.put(started, TimeSource.Monotonic.markNow())
  }
}
```

<!--
Live-coded. `call.attributes` is the per-call store every plugin uses:
`CallId` keeps its id there, authentication keeps the principal there. A
`var` in the plugin body would be shared by all requests at once.
-->

---
magic-move
---

# `onCallRespond` reads the state back

<DrawnAnnotation text="call.attributes[started]" label="The mark this request stored at `onCall`" :geometry="{ label: { x: 0.7322, y: 0.47, width: 0.3799 } }" />
<DrawnAnnotation text="&quot;Server-Timing&quot;" label="Still a header; the handler no longer knows" :geometry="{ label: { x: 0.7486, y: 0.6394, width: 0.4056 } }" />

```kotlin
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.util.AttributeKey
import kotlin.time.TimeMark
import kotlin.time.TimeSource

val ServerTiming = createRouteScopedPlugin("ServerTiming") {
  val started = AttributeKey<TimeMark>("ServerTimingStarted")

  onCall { call ->
    call.attributes.put(started, TimeSource.Monotonic.markNow())
  }
  onCallRespond { call, _ ->
    val elapsed = call.attributes[started].elapsedNow().inWholeMilliseconds
    call.response.headers.append("Server-Timing", "app;dur=$elapsed")
  }
}
```

<!--
Two hooks, one piece of state between them. This is the shape of most
real plugins: note something on the way in, act on it on the way out.
-->

---
magic-move
---

# Configuration is read once, at installation

<DrawnAnnotation text="class ServerTimingConfig" label="A plain class: the receiver of the `install` block" :geometry="{ label: { x: 0.6111, y: 0.25, width: 0.4528 } }" />
<DrawnAnnotation text="val metric = pluginConfig.metric" label="Shared: one value for the lifetime of the route" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.6696, y: 0.5603, width: 0.434 } }" />
<DrawnAnnotation text="call.attributes[started]" label="Per call" :geometry="{ label: { x: 0.9055, y: 0.7548, width: 0.0799 } }" />

```kotlin
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.util.AttributeKey
import kotlin.time.TimeMark
import kotlin.time.TimeSource

class ServerTimingConfig {
  var metric: String = "app"
}

val ServerTiming = createRouteScopedPlugin(
  "ServerTiming",
  ::ServerTimingConfig,
) {
  val metric = pluginConfig.metric
  val started = AttributeKey<TimeMark>("ServerTimingStarted")

  onCall { it.attributes.put(started, TimeSource.Monotonic.markNow()) }
  onCallRespond { call, _ ->
    val elapsed = call.attributes[started].elapsedNow().inWholeMilliseconds
    call.response.headers.append("Server-Timing", "$metric;dur=$elapsed")
  }
}
```

<!--
The two kinds of state, side by side. The metric name is read when the
plugin is installed and is the same for every request below that route.
The start mark is created per call. Mixing them up is the classic plugin
bug.
-->

---
zoom: 0.85
---

# Installed on a route, it runs below that route

<DrawnAnnotation text="install(ServerTiming) { metric = &quot;handler&quot; }" label="The block's receiver is `ServerTimingConfig`" :geometry="{ label: { x: 0.7522, y: 0.3234, width: 0.2403 } }" />
<DrawnAnnotation text="handler;dur=121" label="Two calls, two durations" :geometry="{ label: { x: 0.5301, y: 0.7962, width: 0.2035 } }" />
<DrawnAnnotation text="Server-Timing: null" label="Outside the subtree the hooks do not run" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.471, y: 0.5926, width: 0.3361 } }" />

```kotlin
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.coroutines.delay

fun Application.module() {
  routing {
    route("/public") {
      install(ServerTiming) { metric = "handler" }
      get("/info") { call.respondText("fast") }
      get("/slow") { delay(120); call.respondText("slow") }
    }
    get("/products") { call.respondText("outside the subtree") }
  }
}
```
```console
GET /public/info  ->  200 OK
  Server-Timing: handler;dur=0
GET /public/slow  ->  200 OK
  Server-Timing: handler;dur=121
GET /products  ->  200 OK
  Server-Timing: null
```

<!--
Run of `Demo1Kt`. Three requests show the three properties of the plugin:
the configured name, the per-call duration, and the scope.
-->

---

# The test asserts scope and per-call state

<DrawnAnnotation text="assertTrue(slow > fast)" label="Two requests, two values: the state is per call" :geometry="{ label: { x: 0.5922, y: 0.5575, width: 0.4375 } }" />
<DrawnAnnotation text="assertNull(" label="No header outside `/public`: the scope" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.4267, y: 0.6852, width: 0.3708 } }" />

```kotlin
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay

fun Application.module() {
  routing {
    route("/public") {
      install(ServerTiming) { metric = "handler" }
      get("/info") { call.respondText("fast") }
      get("/slow") { delay(120); call.respondText("slow") }
    }
    get("/products") { call.respondText("outside the subtree") }
  }
}

fun HttpResponse.serverTiming(): Long =
  headers["Server-Timing"]!!.substringAfter("dur=").toLong()

// Example
class ServerTimingTest {
  @Test
  fun `timing is per call and per route`() = testApplication {
    application { module() }

    val fast = client.get("/public/info").serverTiming()
    val slow = client.get("/public/slow").serverTiming()

    assertTrue(slow > fast)
    assertNull(client.get("/products").headers["Server-Timing"])
  }
}
```

<!--
The module is the one from the previous slide. A plugin is tested through
HTTP, like the application it changes; there is nothing to mock.
-->

---
class: table-slide
---

# A plugin, or just a function

| Use | When |
| --- | --- |
| `createApplicationPlugin` | The behaviour holds for the whole application |
| `createRouteScopedPlugin` | It may differ per route subtree |
| An ordinary function | Nothing has to run around the handler |

<!--
The JSON transformation of part 2 left responsibilities out on purpose
and used a single hook. This one has configuration, per-call state, and
scope, and is complete. Not everything needs it: a helper called from
three handlers is a function, not a plugin.

Five-minute break.
-->
