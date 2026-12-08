import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

object CatalogueTable : Table("catalogue") {
  val id = long("id").autoIncrement()
  val name = varchar("name", 100).uniqueIndex()
  override val primaryKey = PrimaryKey(id)
}

sealed interface CreateProduct {
  data class Created(val product: Product) : CreateProduct
  data class NameTaken(val name: String) : CreateProduct
}

@Serializable
data class Problem(val title: String, val detail: String)

private const val UNIQUE_VIOLATION = "23505" // SQL standard: the same on PostgreSQL and H2

class ProductService(private val db: Database) {
  fun create(new: NewProduct): CreateProduct =
    try {
      val id = transaction(db) { CatalogueTable.insert { it[name] = new.name }[CatalogueTable.id] }
      CreateProduct.Created(Product(id, new.name))
    } catch (e: ExposedSQLException) {
      if (e.sqlState == UNIQUE_VIOLATION) CreateProduct.NameTaken(new.name) else throw e
    }
}

fun main() = testApplication {
  val db = Database.connect("jdbc:h2:mem:demo7;DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
  transaction(db) { SchemaUtils.create(CatalogueTable) }
  val products = ProductService(db)
  application {
    install(ContentNegotiation) { json() }
    routing {
      post("/products") {
        when (val result = products.create(call.receive<NewProduct>())) {
          is CreateProduct.Created -> call.respond(HttpStatusCode.Created, result.product)
          is CreateProduct.NameTaken ->
            call.respond(HttpStatusCode.Conflict, Problem("Product name taken", "'${result.name}' already exists"))
        }
      }
    }
  }
  repeat(2) {
    client.post("/products") {
      contentType(ContentType.Application.Json)
      setBody("""{"name":"Keyboard"}""")
    }.show()
  }
}
