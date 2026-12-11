package com.catalogo.loyverse.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.catalogo.loyverse.core.ListItem
import com.catalogo.loyverse.core.PriceEntry
import com.catalogo.loyverse.core.Product

/**
 * Base de datos local (SQLite) del catálogo. Sin dependencias externas para que sea liviana y rápida.
 *
 *  productos  — un registro por producto; SKU único; "pos" es solo el orden manual del catálogo (no se muestra);
 *               "creado" (fecha de registro), "fecha" (última modificación) y "stock" (última existencia leída de Loyverse).
 *  precios    — historial de precios: cada cambio de costo, presentación o ponderación con su fecha, GN e IVA
 *               (clave foránea al producto, se borra con él).
 *  compras / cotizacion — renglones por SKU con cantidad (y unidad de venta en la cotización).
 *  documentos — copia con fecha de cada lista de compras o cotización impresa, copiada, compartida o guardada.
 * Las variantes se relacionan con la columna "grupo" de cada producto (no con números de fila).
 */
class Db(context: Context) : SQLiteOpenHelper(context.applicationContext, "catalogo.db", null, 4) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE productos(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                pos INTEGER NOT NULL,
                cat TEXT NOT NULL DEFAULT '', tipo TEXT NOT NULL DEFAULT '', marca TEXT NOT NULL DEFAULT '',
                modelo TEXT NOT NULL DEFAULT '', mat TEXT NOT NULL DEFAULT '', barras TEXT NOT NULL DEFAULT '',
                color TEXT NOT NULL DEFAULT '', talla TEXT NOT NULL DEFAULT '', disc TEXT NOT NULL DEFAULT '',
                unidad TEXT NOT NULL DEFAULT '', cant REAL, costo REAL, costo_ant REAL, costo_act REAL,
                pond REAL NOT NULL DEFAULT 0, sin TEXT NOT NULL DEFAULT '', code TEXT NOT NULL DEFAULT '',
                img TEXT NOT NULL DEFAULT '', fecha TEXT NOT NULL DEFAULT '', valid INTEGER NOT NULL DEFAULT 0,
                lyv TEXT, grupo TEXT, creado TEXT NOT NULL DEFAULT '', stock REAL
            )"""
        )
        db.execSQL("CREATE INDEX ix_pos ON productos(pos)")
        db.execSQL("CREATE UNIQUE INDEX ix_code ON productos(code) WHERE code <> ''")
        db.execSQL("CREATE INDEX ix_grupo ON productos(grupo)")
        createLists(db)
        createPrecios(db)
        createDocs(db)
    }

    private fun createDocs(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS documentos(
                id INTEGER PRIMARY KEY AUTOINCREMENT, tipo TEXT NOT NULL, fecha TEXT NOT NULL,
                accion TEXT NOT NULL DEFAULT '', titulo TEXT NOT NULL DEFAULT '', contenido TEXT NOT NULL, total REAL
            )"""
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS ix_docs ON documentos(tipo, fecha)")
    }

    /** Copia guardada de una lista de compras o de una cotización. */
    data class Documento(val id: Long, val tipo: String, val fecha: String, val accion: String, val titulo: String, val contenido: String, val total: Double?)

    fun addDoc(tipo: String, fecha: String, accion: String, titulo: String, contenido: String, total: Double?) {
        writableDatabase.insertOrThrow("documentos", null, ContentValues().apply {
            put("tipo", tipo); put("fecha", fecha); put("accion", accion); put("titulo", titulo); put("contenido", contenido)
            if (total == null) putNull("total") else put("total", total)
        })
    }

    /** Copias de un tipo entre dos fechas (yyyy-MM-dd, ambas incluidas; vacías = sin límite). */
    fun docs(tipo: String, desde: String = "", hasta: String = "", limit: Int = 1000): List<Documento> {
        val out = ArrayList<Documento>()
        readableDatabase.rawQuery(
            "SELECT id, tipo, fecha, accion, titulo, contenido, total FROM documentos WHERE tipo = ? AND substr(fecha, 1, 10) BETWEEN ? AND ? " +
                "ORDER BY fecha DESC, id DESC LIMIT $limit",
            arrayOf(tipo, desde.ifEmpty { "0000-00-00" }, hasta.ifEmpty { "9999-12-31" })
        ).use { c ->
            while (c.moveToNext()) out.add(Documento(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5), if (c.isNull(6)) null else c.getDouble(6)))
        }
        return out
    }

    fun deleteDoc(id: Long) {
        writableDatabase.delete("documentos", "id=?", arrayOf(id.toString()))
    }

    private fun createPrecios(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS precios(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                producto_id INTEGER NOT NULL REFERENCES productos(id) ON DELETE CASCADE,
                fecha TEXT NOT NULL, sku TEXT NOT NULL DEFAULT '',
                costo REAL, cant REAL, pond REAL NOT NULL DEFAULT 0, gn REAL, iva REAL, precio REAL
            )"""
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS ix_precios_prod ON precios(producto_id, fecha)")
    }

    /** Lista de compras y cotización: renglones por código interno. */
    private fun createLists(db: SQLiteDatabase) {
        for (t in LISTS) {
            db.execSQL("CREATE TABLE IF NOT EXISTS $t(code TEXT PRIMARY KEY, cant INTEGER NOT NULL DEFAULT 1, orden INTEGER NOT NULL DEFAULT 0, unidad TEXT NOT NULL DEFAULT 'PIEZA')")
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createLists(db)
        if (oldVersion == 3) createDocs(db)
        if (oldVersion < 3) {
            fun tryExec(sql: String) = try { db.execSQL(sql) } catch (e: Exception) { }
            tryExec("ALTER TABLE productos ADD COLUMN creado TEXT NOT NULL DEFAULT ''")
            tryExec("ALTER TABLE productos ADD COLUMN stock REAL")
            for (t in LISTS) tryExec("ALTER TABLE $t ADD COLUMN unidad TEXT NOT NULL DEFAULT 'PIEZA'")
            db.execSQL("UPDATE productos SET creado = fecha WHERE creado = ''")
            createPrecios(db)
            createDocs(db)
            // el historial arranca con el costo que ya tenía cada producto
            db.execSQL(
                "INSERT INTO precios(producto_id, fecha, sku, costo, cant, pond) " +
                    "SELECT id, CASE WHEN fecha <> '' THEN fecha ELSE date('now') END, code, costo, cant, pond FROM productos WHERE costo IS NOT NULL"
            )
        }
    }

    companion object {
        const val COMPRAS = "compras"
        const val COTIZACION = "cotizacion"
        private val LISTS = listOf(COMPRAS, COTIZACION)
        private fun check(t: String): String {
            require(t in LISTS) { "Lista desconocida: $t" }
            return t
        }
    }

    fun items(table: String): List<ListItem> {
        val out = ArrayList<ListItem>()
        readableDatabase.rawQuery("SELECT code, cant, unidad FROM ${check(table)} ORDER BY orden, rowid", null).use { c ->
            while (c.moveToNext()) out.add(ListItem(c.getString(0) ?: "", c.getInt(1), c.getString(2) ?: "PIEZA"))
        }
        return out
    }

    /** Añade o cambia la cantidad (si ya está, conserva su lugar en la lista). */
    fun setItem(table: String, code: String, cant: Int) {
        val t = check(table)
        val db = writableDatabase
        val cv = ContentValues().apply { put("cant", cant) }
        if (db.update(t, cv, "code=?", arrayOf(code)) == 0) {
            var orden = 0
            db.rawQuery("SELECT COALESCE(MAX(orden), 0) + 1 FROM $t", null).use { c -> if (c.moveToFirst()) orden = c.getInt(0) }
            cv.put("code", code); cv.put("orden", orden)
            db.insertOrThrow(t, null, cv)
        }
    }

    fun setUnidad(table: String, code: String, unidad: String) {
        writableDatabase.update(check(table), ContentValues().apply { put("unidad", unidad) }, "code=?", arrayOf(code))
    }

    fun removeItem(table: String, code: String) {
        writableDatabase.delete(check(table), "code=?", arrayOf(code))
    }

    fun clearItems(table: String) {
        writableDatabase.delete(check(table), null, null)
    }

    /** Si cambia el código interno de un producto, sus renglones lo siguen. */
    fun renameCode(old: String, new: String) {
        if (old.isEmpty() || old == new) return
        val db = writableDatabase
        for (t in LISTS) {
            db.delete(t, "code=?", arrayOf(new))
            db.update(t, ContentValues().apply { put("code", new) }, "code=?", arrayOf(old))
        }
    }

    /** Quita de las listas los códigos de productos eliminados. */
    fun dropCodes(codes: Collection<String>) {
        if (codes.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (t in LISTS) {
                for (c in codes) {
                    if (c.isNotEmpty()) db.delete(t, "code=?", arrayOf(c))
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun Cursor.str(c: String): String = getString(getColumnIndexOrThrow(c)) ?: ""
    private fun Cursor.dbl(c: String): Double? {
        val i = getColumnIndexOrThrow(c)
        return if (isNull(i)) null else getDouble(i)
    }
    private fun Cursor.strN(c: String): String? {
        val i = getColumnIndexOrThrow(c)
        return if (isNull(i)) null else getString(i)
    }

    private fun read(c: Cursor): Product = Product(
        id = c.getLong(c.getColumnIndexOrThrow("id")),
        pos = c.getInt(c.getColumnIndexOrThrow("pos")),
        cat = c.str("cat"), tipo = c.str("tipo"), marca = c.str("marca"), modelo = c.str("modelo"),
        mat = c.str("mat"), barras = c.str("barras"), color = c.str("color"), talla = c.str("talla"),
        disc = c.str("disc"), unidad = c.str("unidad"), cant = c.dbl("cant"), costo = c.dbl("costo"),
        costoAnt = c.dbl("costo_ant"), costoAct = c.dbl("costo_act"), pond = c.dbl("pond") ?: 0.0,
        sin = c.str("sin"), code = c.str("code"), img = c.str("img"), fecha = c.str("fecha"),
        valid = c.getInt(c.getColumnIndexOrThrow("valid")) == 1, lyv = c.strN("lyv"), grupo = c.strN("grupo"),
        creado = c.str("creado"), stock = c.dbl("stock")
    )

    private fun values(p: Product): ContentValues = ContentValues().apply {
        put("pos", p.pos); put("cat", p.cat); put("tipo", p.tipo); put("marca", p.marca); put("modelo", p.modelo)
        put("mat", p.mat); put("barras", p.barras); put("color", p.color); put("talla", p.talla); put("disc", p.disc)
        put("unidad", p.unidad)
        if (p.cant == null) putNull("cant") else put("cant", p.cant)
        if (p.costo == null) putNull("costo") else put("costo", p.costo)
        if (p.costoAnt == null) putNull("costo_ant") else put("costo_ant", p.costoAnt)
        if (p.costoAct == null) putNull("costo_act") else put("costo_act", p.costoAct)
        put("pond", p.pond); put("sin", p.sin); put("code", p.code); put("img", p.img); put("fecha", p.fecha)
        put("valid", if (p.valid) 1 else 0)
        if (p.lyv == null) putNull("lyv") else put("lyv", p.lyv)
        if (p.grupo == null) putNull("grupo") else put("grupo", p.grupo)
        put("creado", p.creado)
        if (p.stock == null) putNull("stock") else put("stock", p.stock)
    }

    fun all(): List<Product> {
        val out = ArrayList<Product>()
        readableDatabase.rawQuery("SELECT * FROM productos ORDER BY pos, id", null).use { c ->
            while (c.moveToNext()) out.add(read(c))
        }
        return out
    }

    /** Inserta o actualiza. Devuelve el id. */
    fun save(p: Product): Long {
        val db = writableDatabase
        return if (p.id == 0L) db.insertOrThrow("productos", null, values(p))
        else {
            db.update("productos", values(p), "id=?", arrayOf(p.id.toString()))
            p.id
        }
    }

    fun setLyv(ids: Collection<Long>, state: String?) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply { if (state == null) putNull("lyv") else put("lyv", state) }
            for (id in ids) db.update("productos", cv, "id=?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun setGrupo(ids: Collection<Long>, grupo: String?) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply { if (grupo == null) putNull("grupo") else put("grupo", grupo) }
            for (id in ids) db.update("productos", cv, "id=?", arrayOf(id.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun setValid(id: Long, valid: Boolean) {
        writableDatabase.update("productos", ContentValues().apply { put("valid", if (valid) 1 else 0) }, "id=?", arrayOf(id.toString()))
    }

    /** Orden manual del catálogo: mueve un producto a la posición "index" (0 = primero) y renumera. */
    fun move(id: Long, index: Int) {
        val db = writableDatabase
        val ids = ArrayList<Long>()
        db.rawQuery("SELECT id FROM productos ORDER BY pos, id", null).use { c -> while (c.moveToNext()) ids.add(c.getLong(0)) }
        if (!ids.remove(id)) return
        ids.add(index.coerceIn(0, ids.size), id)
        db.beginTransaction()
        try {
            ids.forEachIndexed { i, x -> db.execSQL("UPDATE productos SET pos = ? WHERE id = ?", arrayOf<Any>(i + 1, x)) }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun nextPos(): Int =
        readableDatabase.rawQuery("SELECT COALESCE(MAX(pos), 0) + 1 FROM productos", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 1 }

    /** Guarda las existencias leídas de Loyverse (SKU → existencia). */
    fun setStock(map: Map<String, Double>) {
        if (map.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            for ((code, v) in map) db.update("productos", ContentValues().apply { put("stock", v) }, "code=?", arrayOf(code))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ---------------------------------------------------------------- historial de precios
    fun addPrice(productId: Long, e: PriceEntry) {
        writableDatabase.insertOrThrow("precios", null, ContentValues().apply {
            put("producto_id", productId); put("fecha", e.fecha); put("sku", e.sku)
            if (e.costo == null) putNull("costo") else put("costo", e.costo)
            if (e.cant == null) putNull("cant") else put("cant", e.cant)
            put("pond", e.pond)
            if (e.gn == null) putNull("gn") else put("gn", e.gn)
            if (e.iva == null) putNull("iva") else put("iva", e.iva)
            if (e.precio == null) putNull("precio") else put("precio", e.precio)
        })
    }

    fun prices(productId: Long, limit: Int = 50): List<PriceEntry> {
        val out = ArrayList<PriceEntry>()
        readableDatabase.rawQuery(
            "SELECT fecha, sku, costo, cant, pond, gn, iva, precio FROM precios WHERE producto_id = ? ORDER BY fecha DESC, id DESC LIMIT $limit",
            arrayOf(productId.toString())
        ).use { c ->
            fun d(i: Int): Double? = if (c.isNull(i)) null else c.getDouble(i)
            while (c.moveToNext()) out.add(PriceEntry(c.getString(0) ?: "", c.getString(1) ?: "", d(2), d(3), d(4) ?: 0.0, d(5), d(6), d(7)))
        }
        return out
    }

    /**
     * Elimina productos y sube las filas siguientes (como borrar filas en Excel).
     * Si un grupo de variantes queda con un solo miembro, ese miembro deja de tener grupo.
     */
    fun delete(products: List<Product>) {
        if (products.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val grupos = products.mapNotNull { it.grupo }.toSet()
            for (p in products.sortedByDescending { it.pos }) {
                db.delete("productos", "id=?", arrayOf(p.id.toString()))
                if (p.code.isNotEmpty()) {
                    for (t in LISTS) db.delete(t, "code=?", arrayOf(p.code))
                }
                db.execSQL("UPDATE productos SET pos = pos - 1 WHERE pos > ?", arrayOf<Any>(p.pos))
            }
            for (g in grupos) {
                db.rawQuery("SELECT COUNT(*) FROM productos WHERE grupo=?", arrayOf(g)).use { c ->
                    if (c.moveToFirst() && c.getInt(0) < 2) {
                        db.execSQL("UPDATE productos SET grupo = NULL WHERE grupo = ?", arrayOf<Any>(g))
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun replaceAll(list: List<Product>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("productos", null, null)
            for (p in list) {
                val id = db.insertOrThrow("productos", null, values(p.copy(id = 0L)))
                if (p.costo != null) {
                    db.insertOrThrow("precios", null, ContentValues().apply {
                        put("producto_id", id); put("fecha", p.fecha.ifEmpty { p.creado }.ifEmpty { "importado" }); put("sku", p.code)
                        put("costo", p.costo); if (p.cant == null) putNull("cant") else put("cant", p.cant); put("pond", p.pond)
                    })
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clear() {
        val db = writableDatabase
        db.delete("productos", null, null) // el historial se borra en cascada
        for (t in LISTS) db.delete(t, null, null)
    }
}
