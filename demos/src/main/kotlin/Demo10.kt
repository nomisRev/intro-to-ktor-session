import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.AuthenticationRole
import io.ktor.server.auth.authenticateWith
import io.ktor.server.auth.authenticateWithOptional
import io.ktor.server.auth.bearer
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.principal
import io.ktor.server.auth.principalOrNull
import io.ktor.server.auth.withRoles
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication

enum class Role : AuthenticationRole { Reader, Admin }

data class User(val name: String, val roles: Set<Role>)

val usersByToken = mapOf(
  "ada-token" to User("Ada", setOf(Role.Reader, Role.Admin)),
  "linus-token" to User("Linus", setOf(Role.Reader)),
)

val bearerAuth = bearer<User>("catalogue") {
  validate { credential -> usersByToken[credential.token] }
}
val bearerRoles = bearerAuth.withRoles { user -> user.roles }

private val algorithm = Algorithm.HMAC256("demo-secret")
val jwtAuth = jwt<User>("catalogue-jwt") {
  verifier(JWT.require(algorithm).withIssuer("catalogue").build())
  validate { credential ->
    val name = credential.payload.getClaim("name").asString()
    val roles = credential.payload.getClaim("roles").asList(String::class.java).orEmpty()
    if (name == null) null else User(name, roles.map(Role::valueOf).toSet())
  }
}
val jwtRoles = jwtAuth.withRoles { user -> user.roles }

fun token(name: String, vararg roles: Role): String =
  JWT.create().withIssuer("catalogue").withClaim("name", name)
    .withClaim("roles", roles.map { it.name }).sign(algorithm)

fun main() = testApplication {
  routing {
    authenticateWith(bearerAuth) {
      get("/me") { call.respondText("Hello, ${call.principal.name}") }
    }
    authenticateWithOptional(bearerAuth) {
      get("/greeting") { call.respondText("Hello, ${call.principalOrNull?.name ?: "guest"}") }
    }
    authenticateWith(bearerRoles, roles = setOf(Role.Admin)) {
      post("/products") { call.respondText("created by ${call.principal.name}", status = HttpStatusCode.Created) }
    }
    authenticateWith(jwtRoles, roles = setOf(Role.Admin)) {
      post("/jwt/products") { call.respondText("created by ${call.principal.name}", status = HttpStatusCode.Created) }
    }
  }
  println("== 10a. authenticateWith: none, invalid, valid")
  client.get("/me").show("WWW-Authenticate")
  client.get("/me") { bearerAuth("nobody") }.show("WWW-Authenticate")
  client.get("/me") { bearerAuth("linus-token") }.show()
  println("== 10b. authenticateWithOptional: none, invalid, valid")
  client.get("/greeting").show()
  client.get("/greeting") { bearerAuth("nobody") }.show()
  client.get("/greeting") { bearerAuth("linus-token") }.show()
  println("== 10c. roles: none, a reader, an administrator")
  client.post("/products").show()
  client.post("/products") { bearerAuth("linus-token") }.show()
  client.post("/products") { bearerAuth("ada-token") }.show()
  println("== 10d. the same route behind a JWT scheme: forged, a reader, an administrator")
  client.post("/jwt/products") { bearerAuth(token("Ada", Role.Admin).dropLast(2) + "xx") }.show()
  client.post("/jwt/products") { bearerAuth(token("Linus", Role.Reader)) }.show()
  client.post("/jwt/products") { bearerAuth(token("Ada", Role.Reader, Role.Admin)) }.show()
}
