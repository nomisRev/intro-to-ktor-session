import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.options
import io.ktor.http.HttpMethod
import io.ktor.server.application.install
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication

fun main() = testApplication {
  routing {
    route("/public") {
      install(CORS) {
        allowHost("shop.example", schemes = listOf("https"))
        allowMethod(HttpMethod.Put)
      }
      get("/info") { call.respondText("public") }
    }
    get("/products") { call.respondText("products") }
  }
  val allow = "Access-Control-Allow-Origin"
  suspend fun preflight(path: String, origin: String) = client.options(path) {
    header("Origin", origin)
    header("Access-Control-Request-Method", "PUT")
  }.show(allow, "Access-Control-Allow-Methods")

  println("== preflight, allowed origin, inside the subtree");  preflight("/public/info", "https://shop.example")
  println("== preflight, other origin, inside the subtree");    preflight("/public/info", "https://evil.example")
  println("== preflight, allowed origin, outside the subtree"); preflight("/products", "https://shop.example")
  println("== plain GET with an other origin, inside the subtree")
  client.get("/public/info") { header("Origin", "https://evil.example") }.show(allow)
  println("== plain GET with no Origin at all (curl, another service)")
  client.get("/public/info").show(allow)
}
