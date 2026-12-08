import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.conditionalheaders.ConditionalHeaders
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.etag
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication

class Products {
  private var row = Product(1, "Keyboard", version = 1)
  var queries = 0
    private set

  fun find(): Product { queries++; return row }
  fun rename(name: String): Product { row = row.copy(name = name, version = row.version + 1); return row }
}

fun Product.etag() = "\"v$version\""

fun main() = testApplication {
  val products = Products()
  application {
    install(ContentNegotiation) { json() }
    install(ConditionalHeaders) {
      version { _, content ->
        println("  version { } sees: ${content::class.simpleName}")
        emptyList()
      }
    }
    routing {
      get("/products/1") {
        val product = products.find()
        call.response.etag(product.etag())
        call.respond(product)
      }
      // The natural handler: write, then report the new validator.
      put("/naive/products/1") {
        val updated = products.rename(call.receive<NewProduct>().name)
        call.response.etag(updated.etag())
        call.respond(updated)
      }
      // The precondition belongs before the write.
      put("/checked/products/1") {
        val expected = call.request.headers[HttpHeaders.IfMatch]
        val current = products.find()
        if (expected != null && expected != current.etag()) {
          call.respond(HttpStatusCode.PreconditionFailed)
        } else {
          call.respond(products.rename(call.receive<NewProduct>().name))
        }
      }
    }
  }
  println("== 5a. GET, then the same GET with If-None-Match")
  client.get("/products/1").show("ETag")
  client.get("/products/1") { header("If-None-Match", "\"v1\"") }.show("ETag")
  println("  repository queries so far: ${products.queries}")

  println("== 5b. PUT with the CURRENT validator, handler sets the new ETag")
  client.put("/naive/products/1") {
    header("If-Match", "\"v1\"")
    contentType(ContentType.Application.Json)
    setBody("""{"name":"Mechanical keyboard"}""")
  }.show("ETag")
  println("  row is now: ${products.find()}")

  println("== 5c. If-Match checked in the handler: stale, then current")
  client.put("/checked/products/1") {
    header("If-Match", "\"v1\"")
    contentType(ContentType.Application.Json)
    setBody("""{"name":"Lost update"}""")
  }.show()
  println("  row is still: ${products.find()}")
  client.put("/checked/products/1") {
    header("If-Match", "\"v2\"")
    contentType(ContentType.Application.Json)
    setBody("""{"name":"Split keyboard"}""")
  }.show()
}
