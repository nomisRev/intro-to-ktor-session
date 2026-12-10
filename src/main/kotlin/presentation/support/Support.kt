// Hand-written context for the generated snippets in ../snippets/.
//
// The slides use these DTOs, repositories, and schemes without defining them on
// every slide; each generated file star-imports this package. A snippet that
// defines its own `Product` or `module` shadows the one here, because a
// declaration in the file's own package wins over a star import.
package presentation.support

import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.server.application.Application
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.application.install
import io.ktor.server.auth.AuthenticationRole
import io.ktor.server.auth.bearer
import io.ktor.server.auth.withRoles
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.util.getValue
import io.ktor.util.AttributeKey
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.v1.core.dao.id.LongIdTable
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.SchemaUtils
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update

// ---------------------------------------------------------------------------
// The catalogue's DTOs. `Product` carries its `version` from the first slide:
// the conditional requests of part 7 depend on it.

@Serializable
data class Product(val id: Long, val name: String, val version: Int = 1)

@Serializable
data class NewProduct(val name: String)

@Serializable
data class Info(val service: String)

@Serializable
data class Me(val name: String)

@Serializable
data class Problem(val title: String, val detail: String)

// ---------------------------------------------------------------------------
// Configuration (part 1), read from `application.yaml` and used again when the
// connection pool is built.

@Serializable
data class DataSource(val jdbcUrl: String, val username: String, val password: String)

@Serializable
data class Config(val host: String, val port: Int, val dataSource: DataSource)

/** The product `GET /products/featured` returns in part 2. */
const val FEATURED: Long = 1

/** The validator of a product: its row version, quoted as an entity tag. */
fun Product.etag(): String = "\"v$version\""

/** `"v3"` back to `3`; `null` for anything that is not one of our tags. */
fun String.toVersion(): Int? = removeSurrounding("\"").removePrefix("v").toIntOrNull()

// ---------------------------------------------------------------------------
// Expected outcomes as values (parts 5 and 7)

sealed interface CreateProduct {
  data class Created(val product: Product) : CreateProduct
  data class NameTaken(val name: String) : CreateProduct
}

sealed interface UpdateProduct {
  data class Updated(val product: Product) : UpdateProduct
  data object VersionMismatch : UpdateProduct
}

// ---------------------------------------------------------------------------
// The repository the routes depend on, and its two implementations

interface ProductService {
  suspend fun find(id: Long): Product?
  suspend fun create(new: NewProduct): CreateProduct
  suspend fun rename(id: Long, name: String, expected: Int): UpdateProduct
}

class InMemoryProducts : ProductService {
  private val rows = ConcurrentHashMap<Long, Product>()
  private val ids = AtomicLong()

  override suspend fun find(id: Long): Product? = rows[id]

  override suspend fun create(new: NewProduct): CreateProduct =
    if (rows.values.any { it.name == new.name }) {
      CreateProduct.NameTaken(new.name)
    } else {
      val product = Product(ids.incrementAndGet(), new.name)
      rows[product.id] = product
      CreateProduct.Created(product)
    }

  override suspend fun rename(id: Long, name: String, expected: Int): UpdateProduct {
    val current = rows[id]
    return if (current == null || current.version != expected) {
      UpdateProduct.VersionMismatch
    } else {
      val updated = current.copy(name = name, version = expected + 1)
      rows[id] = updated
      UpdateProduct.Updated(updated)
    }
  }
}

object Products : LongIdTable("products") {
  val name = varchar("name", 100).uniqueIndex()
  val version = integer("version").default(1)
}

/** SQL standard: the same on PostgreSQL and H2. */
const val UNIQUE_VIOLATION = "23505"

class ExposedProducts(
  private val db: Database,
  private val dbContext: CoroutineContext,
) : ProductService {
  override suspend fun find(id: Long): Product? = withContext(dbContext) {
    transaction(db) {
      Products.selectAll().where { Products.id eq id }
        .map { row -> Product(row[Products.id].value, row[Products.name], row[Products.version]) }
        .singleOrNull()
    }
  }

  override suspend fun create(new: NewProduct): CreateProduct = withContext(dbContext) {
    try {
      val id = transaction(db) { Products.insert { it[name] = new.name }[Products.id].value }
      CreateProduct.Created(Product(id, new.name))
    } catch (e: ExposedSQLException) {
      if (e.sqlState == UNIQUE_VIOLATION) CreateProduct.NameTaken(new.name) else throw e
    }
  }

  override suspend fun rename(id: Long, name: String, expected: Int): UpdateProduct =
    withContext(dbContext) {
      transaction(db) {
        val rows = Products.update({ (Products.id eq id) and (Products.version eq expected) }) {
          it[Products.name] = name
          it[Products.version] = expected + 1
        }
        if (rows == 1) UpdateProduct.Updated(Product(id, name, expected + 1))
        else UpdateProduct.VersionMismatch
      }
    }
}

/** Everything `main` constructs and hands to the module. */
class Dependencies(val products: ProductService)

/** Part 1 starts in memory; the Exposed repository replaces it later. */
fun dependencies(dataSource: DataSource): Dependencies = Dependencies(InMemoryProducts())

/** What the test builder of part 1 puts in context for a test. */
class TestProductCatalog(val database: Database)

/** An empty in-memory database with the schema created, for the integration-test slide. */
fun testDatabase(): Database {
  val db = Database.connect("jdbc:h2:mem:test;DB_CLOSE_DELAY=-1", driver = "org.h2.Driver")
  transaction(db) { SchemaUtils.create(Products) }
  return db
}

/** The dispatcher the repositories on the slides wait on. */
val dbContext: CoroutineContext = Dispatchers.IO.limitedParallelism(10)

// ---------------------------------------------------------------------------
// Authentication fixtures (part 6): an application-owned `User`, prepared tokens

enum class Role : AuthenticationRole { Reader, Admin }

data class User(val name: String, val roles: Set<Role>)

/** The prepared bearer-token validator: a token is a key into this table. */
object Tokens {
  private val users = mapOf(
    "ada-token" to User("Ada", setOf(Role.Reader, Role.Admin)),
    "linus-token" to User("Linus", setOf(Role.Reader)),
  )

  fun find(token: String): User? = users[token]
}

val bearerAuth = bearer<User>("catalogue") {
  validate { credential -> Tokens.find(credential.token) }
}

val roleAuth = bearerAuth.withRoles { user -> user.roles }

/** The JWT fixtures: a shared secret and the issuer the tokens name. */
const val secret = "catalogue-secret"
const val issuer = "catalogue"

// ---------------------------------------------------------------------------
// The module and routes the configuration slides install plugins around

fun Route.productRoutes(products: ProductService) {
  get("/products/{id}") {
    val id: Long by call.pathParameters
    val product = products.find(id)
    if (product == null) call.respond(HttpStatusCode.NotFound) else call.respond(product)
  }
}

fun Application.productRoutes(products: ProductService) {
  routing { productRoutes(products) }
}

fun Application.routes(products: ProductService) {
  routing { productRoutes(products) }
}

fun Application.module(products: ProductService) {
  install(ContentNegotiation) { json() }
  routes(products)
}

// ---------------------------------------------------------------------------
// The two plugins the deck builds, for the slides that only install them

/** Part 2: the deliberately limited JSON plugin. */
val ProductJson = createApplicationPlugin("ProductJson") {
  onCallRespond { _ ->
    transformBody { body ->
      if (body is Product) TextContent(Json.encodeToString(body), ContentType.Application.Json)
      else body
    }
  }
}

class ServerTimingConfig {
  var metric: String = "app"
}

/** Part 4: the finished route-scoped plugin. */
val ServerTiming = createRouteScopedPlugin("ServerTiming", ::ServerTimingConfig) {
  val metric = pluginConfig.metric
  val started = AttributeKey<TimeMark>("ServerTimingStarted")

  onCall { call -> call.attributes.put(started, TimeSource.Monotonic.markNow()) }
  onCallRespond { call, _ ->
    val elapsed = call.attributes[started].elapsedNow().inWholeMilliseconds
    call.response.headers.append("Server-Timing", "$metric;dur=$elapsed")
  }
}

// Shared query for slides that demonstrate the caller's transaction boundary.
context(_: org.jetbrains.exposed.v1.core.Transaction)
fun findProduct(id: Long): Product? =
  Products.selectAll().where { Products.id eq id }
    .map { Product(it[Products.id].value, it[Products.name], it[Products.version]) }
    .singleOrNull()
