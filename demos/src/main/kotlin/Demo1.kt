import io.ktor.client.request.get
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.application.install
import io.ktor.server.plugins.defaultheaders.DefaultHeaders
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import io.ktor.util.AttributeKey
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

// --- The proposal's plugin: a configurable static header -------------------
class PublicHeaderConfig {
  var value: String = "catalogue"
}

val PublicHeader = createRouteScopedPlugin("PublicHeader", ::PublicHeaderConfig) {
  val value = pluginConfig.value // read once, at install: shared by every call
  onCallRespond { call, _ -> call.response.headers.append("X-Api", value) }
}

// --- The proposed replacement: per-call state ------------------------------
class ServerTimingConfig {
  var metric: String = "app"
}

val ServerTiming = createRouteScopedPlugin("ServerTiming", ::ServerTimingConfig) {
  val metric = pluginConfig.metric // shared: one value for the lifetime of the route
  val started = AttributeKey<TimeMark>("ServerTimingStarted")

  onCall { call -> // per call: every request gets its own mark
    call.attributes.put(started, TimeSource.Monotonic.markNow())
  }
  onCallRespond { call, _ ->
    val elapsed = call.attributes[started].elapsedNow()
    call.response.headers.append("Server-Timing", "$metric;dur=${elapsed.inWholeMilliseconds}")
  }
}

fun main() = testApplication {
  routing {
    route("/custom") {
      install(PublicHeader) { value = "catalogue" }
      get("/info") { call.respondText("custom") }
    }
    route("/builtin") {
      install(DefaultHeaders) { header("X-Api", "catalogue") }
      get("/info") { call.respondText("built-in") }
    }
    route("/public") {
      install(ServerTiming) { metric = "handler" }
      get("/info") { call.respondText("fast") }
      get("/slow") { delay(120); call.respondText("slow") }
    }
    get("/products") { call.respondText("outside the subtree") }
  }
  println("== 1a. the proposal's plugin and DefaultHeaders in a route")
  client.get("/custom/info").show("X-Api")
  client.get("/builtin/info").show("X-Api")
  println("== 1b. Server-Timing: shared config, per-call state, route scope")
  client.get("/public/info").show("Server-Timing")
  client.get("/public/slow").show("Server-Timing")
  client.get("/products").show("Server-Timing")
}
