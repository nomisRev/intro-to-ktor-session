---
layout: intro
class: section-slide
kodee: wave
---

<!-- @formatter:off -->

<div class="lesson-number">Part 5</div>

# Exposed

## Query, transaction, constraint

---
zoom: 0.88
---

# The table is a Kotlin object

> Exposed 1.5.0, SQL DSL, JDBC driver

<DrawnAnnotation text="uniqueIndex()" label="The constraint lives in the database" :geometry="{ label: { x: 0.7489, y: 0.3774, width: 0.3014 } }" />
<DrawnAnnotation text="UNIQUE (&quot;name&quot;)" />
<DrawnAnnotation text="integer(&quot;version&quot;).default(1)" label="The `version` every `Product` has carried so far" :geometry="{ label: { x: 0.7569, y: 0.4804, width: 0.3889 } }" />

```kotlin
import org.jetbrains.exposed.v1.core.Table

object Products : Table("products") {
  val id = long("id").autoIncrement()
  val name = varchar("name", 100).uniqueIndex()
  val version = integer("version").default(1)
  override val primaryKey = PrimaryKey(id)
}
```

```sql
CREATE TABLE IF NOT EXISTS products (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  "name" VARCHAR(100) NOT NULL,
  version INT DEFAULT 1 NOT NULL
);
ALTER TABLE products ADD CONSTRAINT products_name_unique UNIQUE ("name");
```

<!--
The question for this part: where are the query, the transaction, and the
database constraints expressed? The table definition describes the
schema; it does not own it. In production a migration tool applies the
DDL, and `SchemaUtils` is for tests and for generating statements. The
DAO API sits on top of the same tables; this session stays with the DSL.
The SQL is what Exposed printed for H2.
-->

---

# A query is a call inside a transaction

<DrawnAnnotation text="transaction(db)" label="The boundary: commit at the closing brace, rollback on an exception" :geometry="{ label: { x: 0.6288, y: 0.3996, width: 0.6451 } }" />
<DrawnAnnotation text="where { Products.id eq id }" />
<DrawnAnnotation text="WHERE products.id = ?" />
<DrawnAnnotation text="row[Products.version]" label="A `Column<Int>` reads as an `Int`: nullable columns read as nullable types" :geometry="{ label: { x: 0.6104, y: 0.7447, width: 0.6819 } }" />

```kotlin jdbc
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

fun find(db: Database, id: Long): Product? = transaction(db) {
  Products.selectAll().where { Products.id eq id }
    .map { row ->
      Product(row[Products.id], row[Products.name], row[Products.version])
    }
    .singleOrNull()
}
```

```sql
SELECT products.id, products."name", products.version
FROM products
WHERE products.id = ?
```

<!--
Where does a query execute? Where it is consumed, inside the block: the
statement runs when `map` iterates. What defines the transaction
boundary? The braces, not an annotation on a class; there is no proxy
and no self-invocation trap. No entity is attached to anything: the
function returns a plain `Product`.
-->

---

# An insert returns the generated key

<DrawnAnnotation text="it[name] = new.name" label="A typed setter: `Column<String>` takes a `String`" :geometry="{ label: { x: 0.7212, y: 0.3105, width: 0.4604 } }" />
<DrawnAnnotation text="[Products.id]" label="The generated id, as a `Long`" :geometry="{ label: { x: 0.7452, y: 0.5009, width: 0.2722 } }" />

```kotlin jdbc
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

fun create(db: Database, new: NewProduct): Product = transaction(db) {
  val id = Products.insert { it[name] = new.name }[Products.id]
  Product(id, new.name)
}
```

```sql
INSERT INTO products ("name") VALUES (?)
```

<!--
Lookup and insertion are the two operations the routes need today. The
`version` is not set: the column default applies, and the DTO's default
of `1` mirrors it.
-->

---
zoom: 0.86
---

# A JDBC transaction blocks the thread it runs on

<DrawnAnnotation text="eventLoopGroupProxy-4-1" label="A Netty call-group thread: one per core" color="red" :geometry="{ label: { x: 0.7358, y: 0.6905, width: 0.3236 } }" />
<DrawnAnnotation text="DefaultDispatcher-worker-9" label="A thread that is allowed to wait" :geometry="{ label: { x: 0.7736, y: 0.6333, width: 0.2618 } }" />

```kotlin jdbc
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

fun Route.threads(db: Database) {
  get("/blocking") {
    val thread = transaction(db) { Thread.currentThread().name }
    call.respondText("transaction ran on: $thread")
  }
  get("/io") {
    val thread = withContext(Dispatchers.IO) {
      transaction(db) { Thread.currentThread().name }
    }
    call.respondText("transaction ran on: $thread")
  }
}
```
```console
GET /blocking  ->  200 OK
  transaction ran on: eventLoopGroupProxy-4-1
GET /io  ->  200 OK
  transaction ran on: DefaultDispatcher-worker-9
```

<!--
Run of `Demo6Kt`. Spring MVC with JPA blocks its request thread too, but
Tomcat brings 200 of them by default. Netty's call group is sized to the
core count, so the same code has far fewer threads to spend.
-->

---

# Two slow queries stall `/health`

> Two handler threads on purpose: `callGroupSize = 2`

<DrawnAnnotation text="exec(&quot;CALL SLEEP(1000)&quot;)" label="One second inside the database" :geometry="{ label: { x: 0.5724, y: 0.4133, width: 0.3083 } }" />
<DrawnAnnotation text="200 after 1040 ms" label="`/health` touches no database: it waited for a thread" color="red" :geometry="{ label: { x: 0.7011, y: 0.7345, width: 0.4986 } }" />

```kotlin jdbc
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

class Reports(private val db: Database) {
  fun blocking(): String = transaction(db) {
    exec("CALL SLEEP(1000)")
    Thread.currentThread().name
  }
}
```
```console
GET /report/blocking  ->  200 OK
  eventLoopGroupProxy-4-1
GET /health  ->  200 after 1040 ms
GET /report/blocking  ->  200 OK
  eventLoopGroupProxy-4-2
```

<!--
Run of `Demo8Kt`: two slow reports in flight, then one request to
`/health`. Both handler threads are parked in JDBC, so an unrelated
request waits about a second. No throughput numbers: the point is who
waits behind whom.
-->

---
magic-move
---

# Suspending is not nonblocking

<DrawnAnnotation text="suspendTransaction(db)" label="Suspending calls are allowed inside; the JDBC call still blocks this thread" :geometry="{ label: { x: 0.7319, y: 0.3217, width: 0.4389 } }" />
<DrawnAnnotation text="200 after 914 ms" label="Nothing changed for `/health`" color="red" :geometry="{ label: { x: 0.5962, y: 0.6244, width: 0.2889 } }" />

```kotlin jdbc
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.suspendTransaction

class Reports(private val db: Database) {
  suspend fun suspending(): String = suspendTransaction(db) {
    exec("CALL SLEEP(1000)")
    Thread.currentThread().name
  }
}
```
```console
GET /report/suspending  ->  200 OK
  eventLoopGroupProxy-4-1
GET /health  ->  200 after 914 ms
GET /report/suspending  ->  200 OK
  eventLoopGroupProxy-4-2
```

<!--
The `suspend` keyword describes what a function may do, not what the
driver does. JDBC has no nonblocking mode; the thread is the same Netty
thread and it is just as stuck.
-->

---
magic-move
---

# A dispatcher sized to the pool takes the wait

<DrawnAnnotation text="withContext(dbContext)" label="The hop: every query pays it, the fast ones included" :geometry="{ label: { x: 0.7076, y: 0.3092, width: 0.4875 } }" />
<DrawnAnnotation text="200 after 9 ms" label="A slow query or an exhausted pool no longer stalls the rest" :geometry="{ label: { x: 0.6747, y: 0.5143, width: 0.5535 } }" />

```kotlin jdbc
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

class Reports(val db: Database, val dbContext: CoroutineContext) {
  suspend fun offloaded(): String = withContext(dbContext) {
    transaction(db) {
      exec("CALL SLEEP(1000)")
      Thread.currentThread().name
    }
  }
}
```
```console
GET /health  ->  200 after 9 ms
GET /report/offloaded  ->  200 OK
  DefaultDispatcher-worker-10
GET /report/offloaded  ->  200 OK
  DefaultDispatcher-worker-1
```

<!--
Say what it costs: a small penalty on every query so that the bad case
cannot take the server down. The golden path pays for the bad case. It
is a policy, not a judgement per query, which is why it does not belong
in the handlers.
-->

---

# The repository takes the dispatcher as a parameter

<DrawnAnnotation text="private val dbContext: CoroutineContext" label="Which threads wait on the database: decided by whoever constructs this" :geometry="{ label: { x: 0.6933, y: 0.3654, width: 0.3042 } }" />
<DrawnAnnotation text="withContext(dbContext)" label="Every operation, the same policy" :geometry="{ label: { x: 0.8455, y: 0.5424, width: 0.2118 } }" />

```kotlin jdbc
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

interface ProductService {
  suspend fun find(id: Long): Product?
}

// Example
class ExposedProducts(
  private val db: Database,
  private val dbContext: CoroutineContext,
) : ProductService {
  override suspend fun find(id: Long): Product? = withContext(dbContext) {
    transaction(db) {
      Products.selectAll().where { Products.id eq id }
        .map {
          Product(it[Products.id], it[Products.name], it[Products.version])
        }
        .singleOrNull()
    }
  }
}
```

<!--
The interface the routes have used since part 1; `InMemoryProducts`
implements it too. The blocking question is answered in one constructor
parameter instead of in every handler.
-->

---
zoom: 0.9
---

# Set-up decides which threads wait on the database

<DrawnAnnotation text="maximumPoolSize = poolSize" label="Connections" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.4647, y: 0.38, width: 0.1181 } }" />
<DrawnAnnotation text="Dispatchers.IO.limitedParallelism(poolSize)" label="Threads that may wait for one: the same number" color="var(--fundamentals-blue)" :geometry="{ label: { x: 0.7438, y: 0.5801, width: 0.4153 } }" />
<DrawnAnnotation text="module(ExposedProducts(db, dbContext))" label="The routes and the `.http` file do not change" :geometry="{ label: { x: 0.7322, y: 0.6413, width: 0.3826 } }" />
<DrawnAnnotation text="pool.close()" />

```kotlin
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import kotlinx.coroutines.Dispatchers
import org.jetbrains.exposed.v1.jdbc.Database

fun main() {
  val poolSize = 10
  val pool = HikariDataSource(HikariConfig().apply {
    jdbcUrl = "jdbc:postgresql://localhost:5432/catalogue"
    maximumPoolSize = poolSize
  })
  val db = Database.connect(pool)
  val dbContext = Dispatchers.IO.limitedParallelism(poolSize)

  embeddedServer(Netty, port = 8080) {
    module(ExposedProducts(db, dbContext))
    monitor.subscribe(ApplicationStopped) { pool.close() }
  }.start(wait = true)
}
```

<!--
The pool is the resource-lifecycle example: constructed here, supplied to
the repository, closed when the application stops. The number of threads
that may wait on the database is visible next to the number of
connections. Run the existing requests: same routes, same answers, now
from PostgreSQL.
-->

---

# The same repository on R2DBC

> The table and the DSL are unchanged: the imports and the database type differ

<DrawnAnnotation text="org.jetbrains.exposed.v1.r2dbc" :line="1" color="#06b6d4" />
<DrawnAnnotation text="R2dbcDatabase" :line="5" label="A reactive driver: no thread waits, no dispatcher parameter" color="#06b6d4" :geometry="{ label: { x: 0.6726, y: 0.7157, width: 0.5576 } }" />
<DrawnAnnotation text="suspendTransaction(db)" label="Here it does suspend" color="#06b6d4" :geometry="{ label: { x: 0.8476, y: 0.5431, width: 0.2076 } }" />

```kotlin show-imports r2dbc
import org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import org.jetbrains.exposed.v1.r2dbc.insert
import org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction

class R2dbcProducts(private val db: R2dbcDatabase) {
  suspend fun create(new: NewProduct): Product = suspendTransaction(db) {
    val id = Products.insert { it[name] = new.name }[Products.id]
    Product(id, new.name)
  }
}
```

<!--
One slide, not a demonstration. The wider trade-offs: driver maturity per
database, pooling through `r2dbc-pool`, tooling and tracing that assume
JDBC, and no blocking libraries inside the transaction. This repository
has been compiled, not yet run against the session's database.
-->

---

# A duplicate name is an exception

<DrawnAnnotation text="sqlState=23505" label="Unique violation: the same code on PostgreSQL and H2" :geometry="{ label: { x: 0.3113, y: 0.7866, width: 0.5194 } }" />
<DrawnAnnotation text="JdbcSQLIntegrityConstraintViolationException" label="The driver's class: different on every database" color="red" :geometry="{ label: { x: 0.733, y: 0.5131, width: 0.4368 } }" />

```kotlin jdbc
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

fun duplicate(db: Database): String =
  try {
    transaction(db) {
      Products.insert { it[name] = "Keyboard" }
      Products.insert { it[name] = "Keyboard" }
    }
    "inserted twice"
  } catch (e: ExposedSQLException) {
    "sqlState=${e.sqlState} cause=${e.cause?.let { it::class.simpleName }}"
  }
```
```console
sqlState=23505 cause=JdbcSQLIntegrityConstraintViolationException
```

<!--
Run of `Demo6Kt` on H2. Where are constraints enforced? In the database,
and the application hears about it as an exception. A name that is taken
is not exceptional for a catalogue: a client will do this every day.
-->

---

# A known failure is a return type

<DrawnAnnotation text="sealed interface CreateProduct" label="Every outcome the caller has to handle" :geometry="{ label: { x: 0.5925, y: 0.3564, width: 0.3708 } }" />
<DrawnAnnotation text="NameTaken" label="The constraint, as a value" :geometry="{ label: { x: 0.5195, y: 0.4112, width: 0.2472 } }" />

```kotlin
sealed interface CreateProduct {
  data class Created(val product: Product) : CreateProduct
  data class NameTaken(val name: String) : CreateProduct
}

interface ProductService {
  suspend fun find(id: Long): Product?
  suspend fun create(new: NewProduct): CreateProduct
}
```

<!--
The interface changes once: `create` no longer promises a `Product`.
Expected outcomes become types; unexpected failures stay exceptions.
-->

---

# The rollback happens before the value exists

<DrawnAnnotation text="try {" label="Around the whole transaction: it has rolled back before `catch` runs" :geometry="{ label: { x: 0.4889, y: 0.636, width: 0.6333 } }" />
<DrawnAnnotation text="e.sqlState == UNIQUE_VIOLATION" label="`23505`, not the driver's exception class" :geometry="{ label: { x: 0.7053, y: 0.7018, width: 0.3722 } }" />
<DrawnAnnotation text="else throw e" label="Everything else is still a failure" color="red" :geometry="{ label: { x: 0.7769, y: 0.4619, width: 0.2924 } }" />

```kotlin jdbc
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.exceptions.ExposedSQLException
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

class ExposedProducts(
  private val db: Database,
  private val dbContext: CoroutineContext,
) {
  // Example
  suspend fun create(new: NewProduct) = withContext<CreateProduct>(dbContext) {
    try {
      val id = transaction(db) {
        Products.insert { it[name] = new.name }[Products.id]
      }
      CreateProduct.Created(Product(id, new.name))
    } catch (e: ExposedSQLException) {
      if (e.sqlState == UNIQUE_VIOLATION) CreateProduct.NameTaken(new.name)
      else throw e
    }
  }
}
```

<!--
Catching inside the transaction block would hand back a value from a
transaction that is about to fail. With more than one unique constraint
the SQL state does not say which one was violated; that needs the
constraint name from the driver's message, and is not solved here.
-->

---
zoom: 0.85
---

# The route handles every outcome

<DrawnAnnotation text="when (val result = " label="No `else`: a new outcome is a compile error here" :geometry="{ label: { x: 0.5205, y: 0.5646, width: 0.3896 } }" />
<DrawnAnnotation text="HttpStatusCode.Conflict" />
<DrawnAnnotation text="409 Conflict" label="The second `POST` of the same name" :geometry="{ label: { x: 0.575, y: 0.6935, width: 0.2944 } }" />

```kotlin
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post

fun Route.createProduct(products: ProductService) {
  post("/products") {
    when (val result = products.create(call.receive<NewProduct>())) {
      is CreateProduct.Created ->
        call.respond(HttpStatusCode.Created, result.product) // [!smartcast result]
      is CreateProduct.NameTaken -> call.respond(
        HttpStatusCode.Conflict,
        Problem("Product name taken", "'${result.name}' already exists"), // [!smartcast result]
      )
    }
  }
}
```
```console
POST /products  ->  201 Created
  {"id":1,"name":"Keyboard","version":1}
POST /products  ->  409 Conflict
  {"title":"Product name taken","detail":"'Keyboard' already exists"}
```

<!--
Run of `Demo7Kt`. Compare with part 3: `StatusPages` keeps the failures
nobody planned for, and a database failure it does not recognise stays a
`500`. Do not map arbitrary database errors to client errors.
-->

---

# The repository is tested against a database

<DrawnAnnotation text="testDatabase()" label="A real schema with the real constraint" :geometry="{ label: { x: 0.7698, y: 0.4045, width: 0.3632 } }" />
<DrawnAnnotation text="CreateProduct.NameTaken(&quot;Keyboard&quot;)" label="The outcome is a value: `assertEquals` is enough" :geometry="{ label: { x: 0.7198, y: 0.6399, width: 0.4632 } }" />

```kotlin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest

class ExposedProductsTest {
  @Test
  fun `a taken name is a value`() = runTest {
    val products = ExposedProducts(testDatabase(), Dispatchers.IO)

    products.create(NewProduct("Keyboard"))
    val second = products.create(NewProduct("Keyboard"))

    assertEquals(CreateProduct.NameTaken("Keyboard"), second)
  }
}
```

<!--
Prepared, not live-coded. `testDatabase()` connects and creates the
schema; against the session's PostgreSQL the SQL state is the same and
the driver's exception class is not, which is exactly why the repository
matches on the state. Migrations and pool sizing belong to deployment,
not to this test.
-->

---

# Query, transaction, constraint: all in view

- `object Products : Table` → the schema, in Kotlin; migrations deploy it
- `transaction(db) { }` → the boundary is a block
- `withContext(dbContext)` → who waits, decided in set-up
- `sealed interface CreateProduct` → the expected failure, in the signature

> **Suspending does not make JDBC nonblocking.**
>
> A dispatcher sized to the pool decides which threads wait.
