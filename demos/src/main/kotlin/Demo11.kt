import io.ktor.client.request.get
import io.ktor.http.CacheControl
import io.ktor.http.content.CachingOptions
import io.ktor.server.application.install
import io.ktor.server.plugins.cachingheaders.CachingHeaders
import io.ktor.server.plugins.cachingheaders.caching
import io.ktor.server.response.cacheControl
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication

fun main() = testApplication {
  routing {
    // `call.caching` is read by CachingHeaders: without the plugin nothing reads it.
    get("/property/me") {
      call.caching = CachingOptions(CacheControl.NoStore(null))
      call.respondText("Ada")
    }
    route("/installed") {
      install(CachingHeaders)
      get("/me") {
        call.caching = CachingOptions(CacheControl.NoStore(null))
        call.respondText("Ada")
      }
    }
    route("/options") {
      install(CachingHeaders) {
        options { _, _ -> CachingOptions(CacheControl.NoStore(null)) }
      }
      get("/me") { call.respondText("Ada") }
    }
    get("/direct/me") {
      call.response.cacheControl(CacheControl.NoStore(null))
      call.respondText("Ada")
    }
    get("/products/1") {
      call.response.cacheControl(CacheControl.MaxAge(maxAgeSeconds = 60))
      call.respondText("Keyboard")
    }
  }
  println("== 11a. call.caching without CachingHeaders installed")
  client.get("/property/me").show("Cache-Control")
  println("== 11b. call.caching with CachingHeaders installed on the route")
  client.get("/installed/me").show("Cache-Control")
  println("== 11c. CachingHeaders { options { } } on the route, handler unchanged")
  client.get("/options/me").show("Cache-Control")
  println("== 11d. the header written directly on the response")
  client.get("/direct/me").show("Cache-Control")
  client.get("/products/1").show("Cache-Control")
}
