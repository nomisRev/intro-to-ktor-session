import io.ktor.client.request.accept
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.request.uri
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.v1.core.StdOutSqlLogger
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update

@Serializable
data class Info(val service: String)

@Serializable
data class NewProductDetails(val name: String, val description: String? = null, val stock: Int = 0)

// --- Section 2: the deliberately limited response transformation ------------
val ProductJson = createApplicationPlugin("ProductJson") {
  onCallRespond { _ ->
    transformBody { body ->
      if (body is Product) TextContent(Json.encodeToString(body), ContentType.Application.Json) else body
    }
  }
}

// --- Section 3: the plugin body runs at install, the handlers per call ------
val Installed = createApplicationPlugin("Installed") {
  println("  installed")
  onCall { call -> println("  onCall ${call.request.uri}") }
}

object VersionedProducts : Table("products") {
  val id = long("id").autoIncrement()
  val name = varchar("name", 100).uniqueIndex()
  val version = integer("version").default(1)
  override val primaryKey = PrimaryKey(id)
}

fun main() {
  testApplication {
    application {
      install(ProductJson)
      install(Installed)
      routing {
        get("/product") { call.respond(Product(1, "Keyboard")) }
        get("/info") { call.respond(Info("catalogue")) }
      }
    }
    println("== 9a. the naive plugin: the one type it knows, then any other type")
    client.get("/product").show("Content-Type")
    client.get("/info").show("Content-Type")
  }
  testApplication {
    application {
      install(ContentNegotiation) { json() }
      routing {
        get("/product") { call.respond(Product(1, "Keyboard")) }
        post("/products") {
          val new = call.receive<NewProductDetails>()
          call.respond(HttpStatusCode.Created, new)
        }
      }
    }
    suspend fun post(title: String, type: ContentType, body: String) {
      println("== $title")
      client.post("/products") { contentType(type); setBody(body) }.show()
    }
    println("== 9b. ContentNegotiation: Accept it cannot satisfy")
    client.get("/product") { accept(ContentType.Application.Xml) }.show("Content-Type")
    post("9c. required field only", ContentType.Application.Json, """{"name":"Keyboard"}""")
    post("9d. required field missing", ContentType.Application.Json, """{"stock":3}""")
    post("9e. a blank name is still a String", ContentType.Application.Json, """{"name":" "}""")
    post("9f. a body in a type nobody registered", ContentType.Text.Plain, "Keyboard")
  }

  println("== 9g. the SQL Exposed sends")
  val db = Database.connect("jdbc:h2:mem:demo9;DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
  transaction(db) {
    SchemaUtils.createStatements(VersionedProducts).forEach { println("  $it") }
    SchemaUtils.create(VersionedProducts)
    addLogger(StdOutSqlLogger)
    val id = VersionedProducts.insert { it[name] = "Keyboard" }[VersionedProducts.id]
    VersionedProducts.selectAll().where { VersionedProducts.id eq id }.toList()
    val stale = VersionedProducts.update({ (VersionedProducts.id eq id) and (VersionedProducts.version eq 7) }) {
      it[name] = "Lost update"
      it[version] = 8
    }
    val current = VersionedProducts.update({ (VersionedProducts.id eq id) and (VersionedProducts.version eq 1) }) {
      it[name] = "Split keyboard"
      it[version] = 2
    }
    println("  rows updated with a stale version: $stale, with the current version: $current")
  }
}
