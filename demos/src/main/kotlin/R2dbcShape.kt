import org.jetbrains.exposed.v1.r2dbc.R2dbcDatabase
import org.jetbrains.exposed.v1.r2dbc.insert
import org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction

class R2dbcProductService(private val db: R2dbcDatabase) {
  suspend fun create(new: NewProduct): Long =
    suspendTransaction(db) { CatalogueTable.insert { it[name] = new.name }[CatalogueTable.id] }
}
