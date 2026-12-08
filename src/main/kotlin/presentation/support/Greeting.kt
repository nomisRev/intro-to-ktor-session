package presentation.support

import io.ktor.server.application.Application
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing

// Context for early slides, before ProductService is introduced.
fun Application.module() {
  routing { get("/") { call.respondText("Hello world!") } }
}
