import io.ktor.client.request.accept
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.hooks.CallFailed
import io.ktor.server.application.hooks.ResponseBodyReadyForSend
import io.ktor.server.application.hooks.ResponseSent
import io.ktor.server.application.install
import io.ktor.server.plugins.compression.Compression
import io.ktor.server.plugins.compression.gzip
import io.ktor.server.plugins.compression.minimumSize
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.requestvalidation.RequestValidation
import io.ktor.server.plugins.requestvalidation.RequestValidationException
import io.ktor.server.plugins.requestvalidation.ValidationResult
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication

fun trace(name: String) = createApplicationPlugin(name) {
  onCall { _ -> println("  $name onCall") }
  onCallReceive { _, body -> println("  $name onCallReceive            ${body::class.simpleName}") }
  onCallRespond { _, body -> println("  $name onCallRespond            ${body::class.simpleName}") }
  on(ResponseBodyReadyForSend) { call, content ->
    println("  $name ResponseBodyReadyForSend ${content::class.simpleName} ${content.headers["Content-Encoding"] ?: ""}")
  }
  on(CallFailed) { _, cause -> println("  $name CallFailed               ${cause::class.simpleName}") }
  on(ResponseSent) { call -> println("  $name ResponseSent             ${call.response.status()}") }
}

fun main() = testApplication {
  application {
    install(trace("first "))
    install(ContentNegotiation) { json() }
    install(Compression) { gzip { minimumSize(1) } }
    install(RequestValidation) {
      validate<NewProduct> {
        if (it.name.isBlank()) ValidationResult.Invalid("name is blank") else ValidationResult.Valid
      }
    }
    install(StatusPages) {
      exception<RequestValidationException> { call, cause ->
        call.respond(HttpStatusCode.UnprocessableEntity, cause.reasons)
      }
    }
    install(trace("last  "))
    routing {
      post("/products") {
        println("  handler: receive")
        val new = call.receive<NewProduct>()
        println("  handler: respond")
        call.respond(HttpStatusCode.Created, Product(1, new.name))
      }
    }
  }
  suspend fun send(title: String, body: String) {
    println("== $title")
    client.post("/products") {
      contentType(ContentType.Application.Json)
      accept(ContentType.Application.Json)
      header("Accept-Encoding", "gzip")
      setBody(body)
    }.show("Content-Type", "Content-Encoding")
  }
  send("valid JSON", """{"name":"Keyboard"}""")
  send("valid JSON, invalid input", """{"name":" "}""")
  send("malformed JSON", """{"name":""")
}
