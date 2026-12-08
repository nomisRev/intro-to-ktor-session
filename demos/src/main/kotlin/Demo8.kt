import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.get
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlin.coroutines.CoroutineContext
import kotlin.time.measureTimedValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

/** A slow report: one second inside the database. */
class Reports(private val db: Database, private val dbContext: CoroutineContext) {
  fun blocking(): String = transaction(db) {
    exec("CALL SLEEP(1000)")
    Thread.currentThread().name
  }

  suspend fun suspending(): String = suspendTransaction(db) {
    exec("CALL SLEEP(1000)")
    Thread.currentThread().name
  }

  suspend fun offloaded(): String = withContext(dbContext) { blocking() }
}

fun main() = runBlocking {
  val db = Database.connect("jdbc:h2:mem:demo8;DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
  transaction(db) { exec("""CREATE ALIAS SLEEP FOR "java.lang.Thread.sleep(long)"""") }
  val poolSize = 10
  val reports = Reports(db, Dispatchers.IO.limitedParallelism(poolSize))

  val server = embeddedServer(Netty, configure = {
    connector { port = 0 }
    callGroupSize = 2 // two threads run handlers: small on purpose, the default is the core count
  }) {
    routing {
      get("/health") { call.respondText("UP") }
      get("/report/blocking") { call.respondText(reports.blocking()) }
      get("/report/suspending") { call.respondText(reports.suspending()) }
      get("/report/offloaded") { call.respondText(reports.offloaded()) }
    }
  }.start(wait = false)
  val base = "http://localhost:${server.engine.resolvedConnectors().first().port}"

  HttpClient(CIO).use { client ->
    for (variant in listOf("blocking", "suspending", "offloaded")) coroutineScope {
      println("== two slow /report/$variant requests in flight")
      repeat(2) { launch { client.get("$base/report/$variant").show() } }
      delay(100)
      val (response, took) = measureTimedValue { client.get("$base/health") }
      println("GET /health  ->  ${response.status.value} after ${took.inWholeMilliseconds} ms")
    }
  }
  server.stop(0, 0)
}
