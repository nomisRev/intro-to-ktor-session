import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import kotlinx.serialization.Serializable

@Serializable
data class Product(val id: Long, val name: String, val version: Int = 1)

@Serializable
data class NewProduct(val name: String)

/** Prints a response the way an IntelliJ `.http` run shows it. */
suspend fun HttpResponse.show(vararg headers: String) {
  println("${request.method.value} ${request.url.encodedPath}  ->  ${status.value} ${status.description}")
  for (name in headers) println("  $name: ${this.headers[name]}")
  val body = if (this.headers["Content-Encoding"] == null) bodyAsText() else "<compressed>"
  if (body.isNotEmpty()) println("  $body")
}
