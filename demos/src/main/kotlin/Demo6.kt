import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.get
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

object ProductsTable : Table("products") {
  val id = long("id").autoIncrement()
  val name = varchar("name", 100).uniqueIndex()
  override val primaryKey = PrimaryKey(id)
}

fun main() = runBlocking {
  val db = Database.connect("jdbc:h2:mem:demo;DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
  transaction(db) { SchemaUtils.create(ProductsTable) }

  val server = embeddedServer(Netty, port = 0) {
    routing {
      get("/blocking") {
        val thread = transaction(db) { Thread.currentThread().name }
        call.respondText("transaction ran on: $thread")
      }
      get("/io") {
        val thread = withContext(Dispatchers.IO) { transaction(db) { Thread.currentThread().name } }
        call.respondText("transaction ran on: $thread")
      }
      get("/duplicate") {
        val outcome = try {
          transaction(db) {
            ProductsTable.insert { it[name] = "Keyboard" }
            ProductsTable.insert { it[name] = "Keyboard" }
          }
          "inserted twice"
        } catch (e: ExposedSQLException) {
          "${e::class.simpleName} sqlState=${e.sqlState} cause=${e.cause?.let { it::class.simpleName }}"
        }
        call.respondText(outcome)
      }
    }
  }.start(wait = false)
  val port = server.engine.resolvedConnectors().first().port
  HttpClient(CIO).use { client ->
    for (path in listOf("/blocking", "/io", "/duplicate")) client.get("http://localhost:$port$path").show()
  }
  server.stop(0, 0)
}
