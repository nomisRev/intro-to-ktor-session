---
layout: intro
class: section-slide
kodee: wave
---

<!-- @formatter:off -->

<div class="lesson-number">Part 4</div>

# Exposed

## Query, transaction, constraint

---

# A table is a Kotlin object

```kotlin
import org.jetbrains.exposed.v1.core.Table

object Products : Table("products") {
  val id = long("id").autoIncrement()
  override val primaryKey = PrimaryKey(id)
  
  val name = varchar("name", 100)
}
```

```sql
CREATE TABLE IF NOT EXISTS products (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL
);
```

<!--
One object describes the table. No entity lifecycle or attached object.
Start with the two columns we need to identify and name a product.
-->

---
magic-move
---

# `LongIdTable` supplies the id and primary key

```kotlin
import org.jetbrains.exposed.v1.core.dao.id.LongIdTable

object Products : LongIdTable("products") {
  val name = varchar("name", 100)
}
```

```sql
CREATE TABLE IF NOT EXISTS products (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL
);
```

<!--
Same database shape, less Kotlin boilerplate. LongIdTable supplies the
auto-incrementing id and primary key. It works with the SQL DSL too;
using it does not require adopting DAO entities.
-->

---
magic-move
---

# Columns carry Kotlin types

```kotlin
import org.jetbrains.exposed.v1.core.Column
import org.jetbrains.exposed.v1.core.dao.id.LongIdTable

object Products : LongIdTable("products") {
  val name: Column<String> = varchar("name", 100)
}
```

```sql
CREATE TABLE IF NOT EXISTS products (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL
);
```

<!--
The explicit types are normally inferred. Read a Column<Long> from a row
and get a Long; a nullable column would give a nullable Kotlin type.
-->

---
magic-move
---

# Constraints belong to the database

```kotlin
import org.jetbrains.exposed.v1.core.Column
import org.jetbrains.exposed.v1.core.dao.id.LongIdTable

object Products : LongIdTable("products") {
  val name: Column<String> = varchar("name", 100).uniqueIndex()
  val version: Column<Int> = integer("version").default(1)
}
```

```sql
CREATE TABLE IF NOT EXISTS products (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  version INT DEFAULT 1 NOT NULL
);
ALTER TABLE products ADD CONSTRAINT products_name_unique UNIQUE (name);
```

<!--
SQL shown here uses H2, as in the runnable demos.
The version has been on Product since part 1. The schema describes its
default and the name constraint; production migrations deploy them.
-->

---

# A query is built, not yet executed

```kotlin jdbc
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Query
import org.jetbrains.exposed.v1.jdbc.selectAll

fun query(id: Long): Query =
  Products.selectAll()
    .where { Products.id eq id }
```

```sql
SELECT id, name, version
FROM products
WHERE products.id = ?
```

<!--
This constructs a query. It does not read rows yet. Next we consume it;
then we make the required transaction boundary explicit.
-->

---
magic-move
---

# A query is built, not yet executed

```kotlin jdbc
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.like
import org.jetbrains.exposed.v1.jdbc.Query
import org.jetbrains.exposed.v1.jdbc.andWhere
import org.jetbrains.exposed.v1.jdbc.selectAll

fun query(id: Long): Query =
  Products.selectAll()
    .where { Products.id eq id }
    .andWhere { Products.name like "Key%" }
```

```sql
SELECT id, name, version
FROM products
WHERE products.id = ?
  AND products.name LIKE ?
```

<!--
Conditions compose: each `andWhere` adds to the predicate of the same
value. Still nothing has been sent to the database.
-->

---
magic-move
---

# Read a row as a `Product`

<DrawnAnnotation text="singleOrNull" label="_Terminal operator_: runs the `Query` and reads its `ResultRow`s"  :geometry="{ label: { x: 0.7167, y: 0.2965, width: 0.7280 }, connector: { type: 'quadratic', start: { x: 0.2467, y: 0.3629 }, control: { x: 0.3736, y: 0.3784 }, end: { x: 0.5056, y: 0.3015 } } }"/>

```kotlin jdbc
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll

fun findProduct(id: Long): Product? =
  Products.selectAll()
    .where { Products.id eq id }
    .singleOrNull()
    ?.let { row ->
      Product(row[Products.id].value, row[Products.name], row[Products.version])
    }
```

```sql
SELECT id, name, version
FROM products
WHERE products.id = ?
```

<!--
The query executes when `singleOrNull` iterates. This function needs an active
transaction when called; its signature does not tell us that yet.
-->

---
magic-move
---

# Execute inside a transaction

<DrawnAnnotation text="transaction" label="Owns the boundary, commit on success, rollback on failure" :geometry="{ label: { x: 0.6772, y: 0.3461, width: 0.5613 }, connector: { type: 'quadratic', start: { x: 0.2051, y: 0.2665 }, control: { x: 0.4401, y: 0.2701 }, end: { x: 0.5297, y: 0.3311 } } }"/>

```kotlin jdbc
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

fun findProduct(db: Database, id: Long): Product? =
  transaction(db) { // [!this Transaction]
    Products.selectAll()
      .where { Products.id eq id }
      .singleOrNull()
      ?.let { row ->
        Product(row[Products.id].value, row[Products.name], row[Products.version])
      }
  }
```

```sql
SELECT id, name, version
FROM products
WHERE products.id = ?
```

<!--
The query is consumed inside the transaction. No proxy or annotation is
needed. But each call now owns its boundary. Extract the query again,
this time making its requirement part of the signature.
-->

---
magic-move
---

# Require a transaction in the signature

<DrawnAnnotation text="context(_: Transaction)" label="The caller must already be inside a transaction"  :geometry="{ label: { x: 0.6481, y: 0.2097, width: 0.3020 }, connector: { type: 'quadratic', start: { x: 0.3149, y: 0.2228 }, control: { x: 0.3877, y: 0.2304 }, end: { x: 0.4956, y: 0.1905 } } }"/>
<InlineCompilerError :line="9" text="findProduct" message="No context argument for '_: Transaction' found">

```kotlin jdbc
import org.jetbrains.exposed.v1.core.Transaction
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.selectAll

context(_: Transaction)
fun findProduct(id: Long): Product? =
  Products.selectAll().where { Products.id eq id }
    .singleOrNull()
    ?.let { row ->
      Product(row[Products.id].value, row[Products.name], row[Products.version])
    }

fun example() = findProduct(42)
```
</InlineCompilerError>

```sql
SELECT id, name, version
FROM products
WHERE products.id = ?
```


<!--
The underscore means required context with no local name. This is a
contract we add to our function, not a requirement on Exposed's raw DSL.
The compiler checks for a Transaction in scope, not its active lifetime.
-->

---

# The caller owns the transaction

```kotlin jdbc
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

fun lookup(db: Database) = transaction(db) { // [!this Transaction]
  val first = findProduct(42)
  val second = findProduct(43)
  first to second
}
```

```sql
SELECT id, name, version
FROM products
WHERE products.id = ?; -- 42

SELECT id, name, version
FROM products
WHERE products.id = ?; -- 43
```

<!--
Both queries share this transaction boundary. The helper requires a
transaction without opening one. Keep the receiver inside its active
block; a context parameter is not a resource-lifetime guarantee.
-->

---

# An insert returns the generated key

<DrawnAnnotation on="0" text="insert[name] = new.name" label="A typed setter:\n`Column<String>` takes a `String`" :geometry="{ label: { x: 0.6208, y: 0.3682, width: 0.4604 }, connector: { type: 'quadratic', start: { x: 0.3634, y: 0.3561 }, control: { x: 0.4543, y: 0.3407 }, end: { x: 0.5350, y: 0.3465 } } }" />
<DrawnAnnotation on="1" text="[Products.id].value" label="The generated id, as a `Long`" :geometry="{ label: { x: 0.6015, y: 0.5600, width: 0.2722 }, connector: { type: 'quadratic', start: { x: 0.3657, y: 0.5187 }, control: { x: 0.4001, y: 0.5705 }, end: { x: 0.4576, y: 0.5553 } } }" />

```kotlin jdbc
import org.jetbrains.exposed.v1.core.Transaction
import org.jetbrains.exposed.v1.jdbc.insert

context(_: Transaction)
fun create(new: NewProduct): Product {
  val row = Products.insert { insert -> // [!this Products]
    insert[name] = new.name
  }
  return Product(
    id = row[Products.id].value,
    name = new.name,
  )
}
```

```sql
INSERT INTO products (name)
VALUES (?)
```

<!--
Lookup and insertion are the two operations the routes need today. The
`version` is not set: the column default applies, and the DTO's default
of `1` mirrors it.
-->

---

# `insertReturning` reads the inserted row

<DrawnAnnotation text="insertReturning" label="`RETURNING` every column by default;\npass a list of columns to narrow it" :geometry="{ label: { x: 0.7000, y: 0.3750, width: 0.4200 } }"/>

```kotlin jdbc
import org.jetbrains.exposed.v1.core.Transaction
import org.jetbrains.exposed.v1.jdbc.insertReturning

context(_: Transaction)
fun create(new: NewProduct): Product {
  val row = Products.insertReturning { insert -> // [!this Products]
    insert[name] = new.name
  }.single()
  return Product(
    id = row[Products.id].value,
    name = row[Products.name],
    version = row[Products.version],
  )
}
```

```sql
INSERT INTO products (name)
VALUES (?)
RETURNING id, name, version
```

<!--
insertReturning returns all columns by default. single() iterates the
result and executes the insert inside the transaction. Read the generated
id and database-default version from the returned row.
The SQL shown is PostgreSQL; RETURNING support depends on the dialect.
Reference: https://www.jetbrains.com/help/exposed/dsl-crud-operations.html
-->

---
zoom: 0.86
---

# A JDBC transaction blocks the thread it runs on

<DrawnAnnotation text="eventLoopGroupProxy-4-1" label="A Netty call-group thread: one per core" color="red" :geometry="{ label: { x: 0.7493, y: 0.8202, width: 0.3000 }, connector: { type: 'quadratic', start: { x: 0.5614, y: 0.8509 }, control: { x: 0.6100, y: 0.8282 }, end: { x: 0.6600, y: 0.8287 } } }" />
<DrawnAnnotation text="DefaultDispatcher-worker-9" label="A thread that is allowed to wait" :geometry="{ label: { x: 0.8100, y: 0.9200, width: 0.3000 }, connector: { type: 'quadratic', start: { x: 0.5946, y: 0.9476 }, control: { x: 0.6387, y: 0.9252 }, end: { x: 0.6834, y: 0.9255 } } }" />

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

<DrawnAnnotation text="exec(&quot;CALL SLEEP(1000)&quot;)" label="One second inside the database" :geometry="{ label: { x: 0.5776, y: 0.4134, width: 0.3083 }, connector: { type: 'quadratic', start: { x: 0.3708, y: 0.4237 }, control: { x: 0.3949, y: 0.4190 }, end: { x: 0.4189, y: 0.4084 } } }" />
<DrawnAnnotation text="200 after 1040 ms" label="`/health` touches no database: it waited for a thread" color="red" :geometry="{ label: { x: 0.7267, y: 0.7716, width: 0.4986 }, connector: { type: 'quadratic', start: { x: 0.4287, y: 0.7587 }, control: { x: 0.4457, y: 0.7634 }, end: { x: 0.4747, y: 0.7783 } } }" />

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

# A dispatcher sized to the pool takes the wait

<DrawnAnnotation text="withContext(dbContext)" label="The hop: every query pays it, the fast ones included" :geometry="{ label: { x: 0.7117, y: 0.3491, width: 0.4875 } }" />
<DrawnAnnotation text="200 after 9 ms" label="A slow query or an exhausted pool no longer stalls the rest" :geometry="{ label: { x: 0.6246, y: 0.6263, width: 0.5535 }, connector: { type: 'quadratic', start: { x: 0.4076, y: 0.6370 }, control: { x: 0.4221, y: 0.6511 }, end: { x: 0.4723, y: 0.6351 } } }" />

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

# Service takes the dispatcher as a parameter

<DrawnAnnotation text="private val dbContext: CoroutineContext" label="Which threads wait on the database: decided by whoever constructs this" :geometry="{ label: { x: 0.7172, y: 0.2456, width: 0.3042 }, connector: { type: 'quadratic', start: { x: 0.5170, y: 0.3166 }, control: { x: 0.5500, y: 0.3190 }, end: { x: 0.5933, y: 0.2671 } } }" />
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
      findProduct(id)
    }
  }
}
```

```sql
SELECT id, name, version
FROM products
WHERE products.id = ?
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

<DrawnAnnotation on="0" text="module(ExposedProducts(db, Dispatchers.IO))" label="The module did not change: `main`\nbuilds the dependencies and passes them" :geometry="{ label: { x: 0.7465, y: 0.5154, width: 0.4600 }, connector: { type: 'quadratic', start: { x: 0.5839, y: 0.6814 }, control: { x: 0.8157, y: 0.6754 }, end: { x: 0.8612, y: 0.5611 } } }" />
<DrawnAnnotation on="1" text="pool.close()" label="Closed once the server has stopped" :geometry="{ label: { x: 0.6995, y: 0.8007, width: 0.4600 } }" />

```kotlin
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.config.getAs
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import kotlinx.coroutines.Dispatchers
import org.jetbrains.exposed.v1.jdbc.Database

fun main() {
  val config = ApplicationConfig("application.yaml").getAs<Config>()
  val pool = HikariDataSource(HikariConfig().apply {
    jdbcUrl = config.dataSource.jdbcUrl
    username = config.dataSource.username
    password = config.dataSource.password
  })
  val db = Database.connect(pool)

  embeddedServer(Netty, host = config.host, port = config.port) {
    module(ExposedProducts(db, Dispatchers.IO))
    monitor.subscribe(ApplicationStopped) { pool.close() }
  }.start(wait = true)
}
```

<!--
The `Config` and the `main` of part 1, grown by a pool. Hikari's default
`maximumPoolSize` is 10, so at most ten threads wait on the database and
none of them is a call-group thread. The pool is the resource `main` owns:
created here, closed when the application has stopped.
-->

---

# A `Transactor` holds the database and the dispatcher

<DrawnAnnotation text="suspend fun <A> transaction" label="One entry point: the policy cannot\nbe forgotten in a repository" :geometry="{ label: { x: 0.6930, y: 0.3916, width: 0.4400 }, connector: { type: 'quadratic', start: { x: 0.3820, y: 0.3479 }, control: { x: 0.4590, y: 0.4148 }, end: { x: 0.5462, y: 0.4052 } } }" />

```kotlin jdbc
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext
import org.jetbrains.exposed.v1.core.Transaction
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

interface Transactor {
  suspend fun <A> transaction(block: Transaction.() -> A): A
}

fun Transactor(database: Database, dbContext: CoroutineContext) =
  object : Transactor {
    override suspend fun <A> transaction(block: Transaction.() -> A): A =
      withContext(dbContext) {
        transaction(database) { block() }
      }
  }
```

<!--
Optional step, for a codebase with more than one repository: instead of
every repository taking a `Database` and a dispatcher, they take one
`Transactor`. The catalogue keeps the two constructor parameters.
-->

---

# The same repository on R2DBC

<DrawnAnnotation text="org.jetbrains.exposed.v1.r2dbc" :line="1" color="#06b6d4" />
<DrawnAnnotation text="R2dbcDatabase" :line="5" label="A reactive driver: no thread waits, no dispatcher parameter" color="#06b6d4" :connect="false" :geometry="{ label: { x: 0.5591, y: 0.5879, width: 0.5576 } }" />
<DrawnAnnotation text="suspendTransaction(db)" color="#06b6d4" :geometry="{ label: { x: 0.8476, y: 0.5431, width: 0.2076 } }" />

```kotlin show-imports r2dbc
import org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import org.jetbrains.exposed.v1.r2dbc.insert
import org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction

class R2dbcProducts(private val db: R2dbcDatabase) {
  suspend fun create(new: NewProduct): Product = suspendTransaction(db) {
    val id = Products.insert { it[name] = new.name }[Products.id].value
    Product(id, new.name)
  }
}
```

```sql
INSERT INTO products (name)
VALUES (?)
```

<v-click at="+1">

> Non-blocking is not the same as faster: measure before switching drivers

</v-click>

<!--
One slide, not a demonstration. The wider trade-offs: driver maturity per
database, pooling through `r2dbc-pool`, tooling and tracing that assume
JDBC, and no blocking libraries inside the transaction. This repository
has been compiled, not yet run against the session's database.
-->

---

# A duplicate name is an exception

<DrawnAnnotation text="sqlState=23505" label="Unique violation: the same code on PostgreSQL and H2" :geometry="{ label: { x: 0.2253, y: 0.8177, width: 0.5194 } }" />
<DrawnAnnotation text="JdbcSQLIntegrityConstraintViolationException" label="The driver's class: different on every database" color="red" :geometry="{ label: { x: 0.6686, y: 0.7967, width: 0.4368 } }" />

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

<DrawnAnnotation text="sealed interface CreateProduct" label="Every outcome the caller has to handle" :geometry="{ label: { x: 0.7081, y: 0.1957, width: 0.3962 }, connector: { type: 'quadratic', start: { x: 0.3931, y: 0.2173 }, control: { x: 0.4577, y: 0.2265 }, end: { x: 0.5101, y: 0.1972 } } }" />
<DrawnAnnotation text="NameTaken" label="The constraint, as a value" :geometry="{ label: { x: 0.4584, y: 0.3756, width: 0.2472 } }" />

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

<DrawnAnnotation on="0" text="try {" label="Around the whole transaction:\nit has rolled back before `catch` runs" :geometry="{ label: { x: 0.6285, y: 0.2597, width: 0.3664 }, connector: { type: 'quadratic', start: { x: 0.1597, y: 0.2647 }, control: { x: 0.2671, y: 0.2237 }, end: { x: 0.4639, y: 0.2386 } } }" />
<DrawnAnnotation on="0" text="} catch (" />
<DrawnAnnotation on="1" text="e.sqlState == UNIQUE_VIOLATION" label="`23505`, not the driver's exception class" :geometry="{ label: { x: 0.6978, y: 0.6448, width: 0.4115 }, connector: { type: 'quadratic', start: { x: 0.4219, y: 0.6069 }, control: { x: 0.4572, y: 0.6401 }, end: { x: 0.4977, y: 0.6449 } } }" />
<DrawnAnnotation on="1" text="else throw e" label="Everything else stays an exception: `StatusPages` gets it" color="red" :geometry="{ label: { x: 0.3821, y: 0.7474, width: 0.3821 }, connector: { type: 'quadratic', start: { x: 0.1641, y: 0.6594 }, control: { x: 0.1761, y: 0.7429 }, end: { x: 0.2547, y: 0.7398 } } }" />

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
  suspend fun create(new: NewProduct) = withContext(dbContext) {
    try {
      val id = transaction(db) {
        val row = Products.insert { it[name] = new.name }
        row[Products.id].value
      }
      CreateProduct.Created(Product(id, new.name))
    } catch (e: ExposedSQLException) {
      if (e.sqlState == UNIQUE_VIOLATION) CreateProduct.NameTaken(new.name)
      else throw e
    }
  }
}
```

```sql
INSERT INTO products (name)
VALUES (?)
```

<!--
Catching inside the transaction block would hand back a value from a
transaction that is about to fail. With more than one unique constraint
the SQL state does not say which one was violated; that needs the
constraint name from the driver's message, and is not solved here.
-->

---

# The route handles every outcome

<DrawnAnnotation on="0" text="when (created)" label="No `else`: a new outcome is a compile error here" :geometry="{ label: { x: 0.7084, y: 0.2985, width: 0.4902 }, connector: { type: 'quadratic', start: { x: 0.2401, y: 0.3626 }, control: { x: 0.3623, y: 0.3775 }, end: { x: 0.4851, y: 0.3329 } } }" />
<DrawnAnnotation on="1" text="HttpStatusCode.Conflict" />
<DrawnAnnotation on="1" text="409 Conflict" label="The second `POST` of the same name" :geometry="{ label: { x: 0.7046, y: 0.7539, width: 0.3460 }, connector: { type: 'quadratic', start: { x: 0.4179, y: 0.8746 }, control: { x: 0.5277, y: 0.8761 }, end: { x: 0.5787, y: 0.7869 } } }" />

```kotlin
import io.ktor.http.HttpStatusCode
import presentation.support.CreateProduct.Created
import presentation.support.CreateProduct.NameTaken
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post

fun Route.createProduct(products: ProductService) = post("/products") {
  val new = call.receive<NewProduct>()
  val created = products.create(new)
  when (created) {
    is Created -> call.respond(HttpStatusCode.Created, created.product) // [!smartcast created]
    is NameTaken -> call.respond(
      HttpStatusCode.Conflict,
      Problem("Product name taken", "'${created.name}' already exists"), // [!smartcast created]
    )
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
<DrawnAnnotation text="CreateProduct.NameTaken(&quot;Keyboard&quot;)" label="The outcome is a value: `assertEquals` is enough" :geometry="{ label: { x: 0.6941, y: 0.6661, width: 0.4977 } }" />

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

- `object Products : LongIdTable` → the Kotlin schema; migrations deploy it
- `transaction(db) { }` → the boundary is a block
- `withContext(dbContext)` → who waits, decided in set-up
- `sealed interface CreateProduct` → the expected failure, in the signature

> **Suspending does not make JDBC nonblocking.**
>
> A dispatcher sized to the pool decides which threads wait.

> R2DBC removes the waiting thread. It is not automatically faster.
