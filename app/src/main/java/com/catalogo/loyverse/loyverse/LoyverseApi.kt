package com.catalogo.loyverse.loyverse

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class LoyverseException(message: String) : Exception(message)

/** Producto + variante de Loyverse encontrados por código de barras. */
class Found(val item: JSONObject, val variant: JSONObject)

/** Datos de una variante a crear/actualizar (lo que el Excel leía de las columnas AA, S, P y X). */
class LyvVariant(val code: String, val precio: Double, val costo: Double, val opcion: String)

class AddResult(
    val agregando: Boolean, val nombre: String, val nuevas: Int, val existentes: Int,
    val codigosNuevos: List<String>, val imagen: Boolean?, val yaExistian: Boolean
)

class InventoryInfo(val found: Found, val stock: Double, val minimo: Double)

/** Existencia y mínimo de una variante en la tienda configurada. */
class StockInfo(val stock: Double, val minimo: Double)

/**
 * Cliente de la API de Loyverse v1.0 que reproduce las macros del Excel (módulos ConexionLoyverse y BotonesLoyverse).
 * Todas las funciones son bloqueantes: llamarlas desde un hilo de fondo (Dispatchers.IO).
 */
class LoyverseApi(private val token: String, private val storeId: String) {

    companion object {
        const val BASE = "https://api.loyverse.com/v1.0"

        /** Al cambiar de conexión o tienda: olvidar el índice guardado. */
        fun olvidarIndice() {
            Shared.map = null
        }
    }

    private var index: Map<String, Found>? = null

    /**
     * Copia del índice compartida entre consultas (5 minutos), para no volver a leer todo el catálogo de Loyverse
     * en cada botón. Cualquier cambio (añadir, actualizar, borrar) la invalida.
     */
    private object Shared {
        const val VIGENCIA_MS = 5 * 60 * 1000L
        @Volatile var map: Map<String, Found>? = null
        @Volatile var at = 0L
        @Volatile var key = ""
    }

    private fun invalidate() {
        Shared.map = null
    }

    private fun cached(): Map<String, Found>? {
        val m = Shared.map ?: return null
        return if (Shared.key == "$token|$storeId" && System.currentTimeMillis() - Shared.at < Shared.VIGENCIA_MS) m else null
    }

    /** LYVS_LimpiarCache */
    fun clearCache() {
        index = null
        invalidate()
    }

    // ------------------------------------------------------------------ HTTP
    private fun readAll(c: HttpURLConnection, ok: Boolean): String {
        val s = (if (ok) c.inputStream else c.errorStream) ?: return ""
        return s.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    /** LYVS_Request: GET/POST/DELETE con el token. Lanza LoyverseException si la respuesta no es 2xx. */
    fun request(method: String, path: String, body: String? = null): String {
        if (token.isBlank()) throw LoyverseException("Falta el token de Loyverse. Escríbelo en Configuración → Conexión Loyverse.")
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 20000
            c.readTimeout = 45000
            c.setRequestProperty("Authorization", "Bearer $token")
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", "application/json")
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val ok = code in 200..299
            val text = readAll(c, ok)
            if (!ok) {
                val msg = c.responseMessage ?: ""
                throw LoyverseException("HTTP $code $msg — ${text.ifBlank { "(sin cuerpo de respuesta)" }.take(600)}")
            }
            return text
        } catch (e: LoyverseException) {
            throw e
        } catch (e: Exception) {
            throw LoyverseException("No se pudo conectar (${e.javaClass.simpleName}: ${e.message ?: ""})")
        } finally {
            c.disconnect()
        }
    }

    private fun obj(s: String): JSONObject = if (s.isBlank()) JSONObject() else JSONObject(s)

    private fun str(o: JSONObject?, k: String, def: String = ""): String {
        if (o == null || !o.has(k) || o.isNull(k)) return def
        val v = o.opt(k)?.toString() ?: return def
        return v.ifEmpty { def }
    }

    // ------------------------------------------------------------------ conexión
    /** LYVS_ProbarConexion: lista de tiendas (nombre, id). */
    fun stores(): List<Pair<String, String>> {
        val j = obj(request("GET", "/stores"))
        val a = j.optJSONArray("stores") ?: JSONArray()
        return (0 until a.length()).map { i ->
            val s = a.getJSONObject(i)
            str(s, "name") to str(s, "id")
        }
    }

    // ------------------------------------------------------------------ búsqueda por código
    /** Recorre todas las páginas de /items y arma un índice código→(producto, variante). Omite los borrados. */
    fun buildIndex(): Map<String, Found> {
        val map = LinkedHashMap<String, Found>()
        var cursor = ""
        var pages = 0
        do {
            pages++
            if (pages > 400) throw LoyverseException("Se revisaron demasiadas páginas de productos.")
            var path = "/items?limit=250"
            if (cursor.isNotEmpty()) path += "&cursor=" + URLEncoder.encode(cursor, "UTF-8")
            val j = obj(request("GET", path))
            val items = j.optJSONArray("items") ?: JSONArray()
            for (i in 0 until items.length()) {
                val it = items.optJSONObject(i) ?: continue
                if (str(it, "deleted_at").isNotEmpty()) continue
                val vs = it.optJSONArray("variants") ?: continue
                for (k in 0 until vs.length()) {
                    val v = vs.optJSONObject(k) ?: continue
                    if (str(v, "deleted_at").isNotEmpty()) continue
                    val cb = str(v, "barcode").trim()
                    if (cb.isNotEmpty() && !map.containsKey(cb)) map[cb] = Found(it, v)
                }
            }
            val prev = cursor
            cursor = str(j, "cursor")
            if (cursor == prev) cursor = ""
        } while (cursor.isNotEmpty())
        index = map
        Shared.map = map
        Shared.at = System.currentTimeMillis()
        Shared.key = "$token|$storeId"
        return map
    }

    /** Índice reciente (si hay uno de menos de 5 minutos) o uno nuevo. */
    fun indexReciente(): Map<String, Found> = index ?: cached()?.also { index = it } ?: buildIndex()

    /** LYVS_Buscar / LYVS_BuscarPorCodigoBarras */
    fun find(code: String): Found? {
        val c = code.trim()
        if (c.isEmpty()) return null
        return indexReciente()[c]
    }

    // ------------------------------------------------------------------ auxiliares de variantes
    /** LYVS_CopiarVariante: copia limpia (solo campos editables). */
    private fun copyVariant(v: JSONObject): JSONObject {
        val d = JSONObject()
        for (k in listOf("variant_id", "item_id", "sku", "barcode", "option1_value", "default_pricing_type", "default_price", "cost")) {
            if (v.has(k) && !v.isNull(k)) {
                val x = v.get(k)
                if (x.toString().isNotEmpty()) d.put(k, x)
            }
        }
        val lt = JSONArray()
        val stores = v.optJSONArray("stores")
        if (stores != null) {
            for (i in 0 until stores.length()) {
                val s = stores.optJSONObject(i) ?: continue
                val ds = JSONObject()
                for (k in listOf("store_id", "pricing_type", "price", "available_for_sale", "low_stock")) {
                    if (s.has(k) && !s.isNull(k)) ds.put(k, s.get(k))
                }
                lt.put(ds)
            }
        }
        d.put("stores", lt)
        return d
    }

    /** LYVS_FijarTienda: cambia un campo de la tienda configurada dentro de una variante copiada. */
    private fun setStore(d: JSONObject, key: String, value: Any) {
        val lt = d.optJSONArray("stores") ?: JSONArray().also { d.put("stores", it) }
        for (i in 0 until lt.length()) {
            val s = lt.optJSONObject(i) ?: continue
            if (str(s, "store_id") == storeId) {
                s.put(key, value)
                return
            }
        }
        lt.put(JSONObject().put("store_id", storeId).put(key, value))
    }

    /** LYVS_AjustarLowStock: si el producto no controla inventario, Loyverse rechaza low_stock. */
    private fun adjustLowStock(item: JSONObject, list: List<JSONObject>) {
        val controla = item.has("track_stock") && !item.isNull("track_stock") && item.optBoolean("track_stock", false)
        if (controla) return
        for (v in list) {
            val st = v.optJSONArray("stores") ?: continue
            for (i in 0 until st.length()) st.optJSONObject(i)?.remove("low_stock")
        }
    }

    private fun jsonArray(list: List<JSONObject>): JSONArray = JSONArray().apply { list.forEach { put(it) } }

    /** LYVS_GuardarVariantes (además conserva la categoría para no perderla al guardar). */
    private fun saveVariants(item: JSONObject, list: List<JSONObject>, nombre: String = "") {
        val d = JSONObject()
        d.put("id", str(item, "id"))
        d.put("item_name", nombre.ifEmpty { str(item, "item_name") })
        if (str(item, "category_id").isNotEmpty()) d.put("category_id", str(item, "category_id"))
        if (item.has("option1_name") && !item.isNull("option1_name")) d.put("option1_name", item.get("option1_name"))
        if (item.has("track_stock") && !item.isNull("track_stock")) d.put("track_stock", item.get("track_stock"))
        adjustLowStock(item, list)
        d.put("variants", jsonArray(list))
        request("POST", "/items", d.toString())
    }

    // ------------------------------------------------------------------ categorías e imagen
    /** UUID configurado para la categoría; si no hay, LYVS_ObtenerOCrearCategoria (busca por nombre o la crea). */
    fun categoryId(nombre: String, uuidConfigurado: String): String {
        if (uuidConfigurado.isNotBlank()) return uuidConfigurado.trim()
        if (nombre.isBlank()) return ""
        var cursor = ""
        do {
            var path = "/categories?limit=250"
            if (cursor.isNotEmpty()) path += "&cursor=" + URLEncoder.encode(cursor, "UTF-8")
            val j = obj(request("GET", path))
            val cats = j.optJSONArray("categories") ?: JSONArray()
            for (i in 0 until cats.length()) {
                val c = cats.optJSONObject(i) ?: continue
                if (str(c, "name").trim().equals(nombre.trim(), ignoreCase = true)) return str(c, "id")
            }
            val prev = cursor
            cursor = str(j, "cursor")
            if (cursor == prev) cursor = ""
        } while (cursor.isNotEmpty())
        val r = obj(request("POST", "/categories", JSONObject().put("name", nombre).toString()))
        return str(r, "id")
    }

    fun categoryName(id: String): String {
        if (id.isBlank()) return "Sin categoría"
        return try {
            str(obj(request("GET", "/categories/" + URLEncoder.encode(id, "UTF-8"))), "name", "Sin categoría")
        } catch (e: Exception) {
            "N/D"
        }
    }

    /** Descarga la imagen: devuelve bytes y tipo MIME, o null si falla. */
    private fun download(url: String): Pair<ByteArray, String>? {
        val d = URL(url).openConnection() as HttpURLConnection
        try {
            d.connectTimeout = 20000
            d.readTimeout = 45000
            d.instanceFollowRedirects = true
            if (d.responseCode != 200) return null
            val ct = (d.getHeaderField("Content-Type") ?: "").lowercase()
            val bos = ByteArrayOutputStream()
            d.inputStream.use { it.copyTo(bos) }
            val tipo = when {
                ct.contains("png") -> "image/png"
                ct.contains("jp") -> "image/jpeg"
                url.lowercase().endsWith(".png") -> "image/png"
                else -> "image/jpeg"
            }
            return Pair(bos.toByteArray(), tipo)
        } finally {
            d.disconnect()
        }
    }

    /** LYVS_SubirImagenDesdeURL */
    fun uploadImage(itemId: String, url: String): Boolean {
        if (url.isBlank() || itemId.isBlank()) return false
        try {
            val img = download(url) ?: return false
            val u = URL("$BASE/items/$itemId/image").openConnection() as HttpURLConnection
            try {
                u.requestMethod = "POST"
                u.connectTimeout = 20000
                u.readTimeout = 60000
                u.doOutput = true
                u.setRequestProperty("Authorization", "Bearer $token")
                u.setRequestProperty("Content-Type", img.second)
                u.outputStream.use { it.write(img.first) }
                return u.responseCode in 200..299
            } finally {
                u.disconnect()
            }
        } catch (e: Exception) {
            return false
        }
    }

    // ------------------------------------------------------------------ AÑADIR
    /**
     * Botón AÑADIR. "grupo" = todas las variantes del grupo (o solo el producto). Las validaciones previas
     * (códigos vacíos, repetidos, dígito de categoría, precios) las hace la app antes de llamar a esta función.
     */
    fun add(
        grupo: List<LyvVariant>, multi: Boolean, nombre: String, categoria: String, categoriaUuid: String, imagenUrl: String
    ): AddResult {
        clearCache()
        var base: JSONObject? = null
        var existentes = 0
        val nuevas = ArrayList<JSONObject>()
        val codigosNuevos = ArrayList<String>()
        val opcionDeCodigo = grupo.associate { it.code to it.opcion }

        for (g in grupo) {
            val f = find(g.code)
            if (f != null) {
                val b = base
                if (b == null) {
                    base = f.item
                } else if (str(f.item, "id") != str(b, "id")) {
                    throw LoyverseException(
                        "Los códigos de este grupo están repartidos en productos distintos de Loyverse:\n\n" +
                            "- ${str(b, "item_name")}\n- ${str(f.item, "item_name")}\n\nNo se subió nada. Revísalo con VERIFICAR."
                    )
                }
                existentes++
            } else {
                val dv = JSONObject()
                dv.put("sku", g.code)
                dv.put("barcode", g.code)
                dv.put("default_pricing_type", "FIXED")
                dv.put("default_price", g.precio)
                dv.put("cost", g.costo)
                dv.put("purchase_cost", g.costo)
                if (multi) {
                    if (g.opcion.isBlank()) throw LoyverseException("El valor de variante del código ${g.code} está vacío.")
                    dv.put("option1_value", g.opcion)
                }
                val dt = JSONObject()
                dt.put("store_id", storeId)
                dt.put("pricing_type", "FIXED")
                dt.put("price", g.precio)
                dt.put("available_for_sale", true)
                dt.put("low_stock", 6)
                dv.put("stores", JSONArray().put(dt))
                nuevas.add(dv)
                codigosNuevos.add(g.code)
            }
        }

        val b0 = base
        if (nuevas.isEmpty()) {
            return AddResult(b0 != null, str(b0, "item_name"), 0, existentes, emptyList(), null, true)
        }

        // Valores de variante repetidos
        val usados = HashSet<String>()
        if (b0 != null) {
            val vs = b0.optJSONArray("variants") ?: JSONArray()
            for (k in 0 until vs.length()) usados.add(str(vs.optJSONObject(k), "option1_value").uppercase())
        }
        if (multi) {
            for (vn in nuevas) {
                val op = vn.optString("option1_value").uppercase()
                if (!usados.add(op)) {
                    throw LoyverseException("El valor de variante \"${vn.optString("option1_value")}\" está repetido.\nCada variante necesita un valor distinto.")
                }
            }
        }

        val datos = JSONObject()
        val agregando = b0 != null
        if (b0 == null) {
            val categoriaId = categoryId(categoria, categoriaUuid)
            datos.put("item_name", nombre)
            if (categoriaId.isNotEmpty()) datos.put("category_id", categoriaId)
            datos.put("sold_by", "EACH")
            datos.put("track_stock", true)
            if (multi) datos.put("option1_name", "Variante")
            datos.put("variants", jsonArray(nuevas))
        } else {
            val total = ArrayList<JSONObject>()
            val vs = b0.optJSONArray("variants") ?: JSONArray()
            for (k in 0 until vs.length()) {
                val v = vs.optJSONObject(k) ?: continue
                val d = copyVariant(v)
                if (!d.has("option1_value")) {
                    val op = opcionDeCodigo[str(v, "barcode")]
                    if (op != null) d.put("option1_value", op)
                }
                total.add(d)
            }
            total.addAll(nuevas)
            datos.put("id", str(b0, "id"))
            datos.put("item_name", str(b0, "item_name"))
            if (str(b0, "category_id").isNotEmpty()) datos.put("category_id", str(b0, "category_id"))
            datos.put("option1_name", str(b0, "option1_name").ifEmpty { "Variante" })
            if (b0.has("track_stock") && !b0.isNull("track_stock")) datos.put("track_stock", b0.get("track_stock"))
            adjustLowStock(b0, total)
            datos.put("variants", jsonArray(total))
        }

        val creado = obj(request("POST", "/items", datos.toString()))
        var itemId = str(creado, "id")
        val niveles = JSONArray()
        val cv = creado.optJSONArray("variants") ?: JSONArray()
        for (k in 0 until cv.length()) {
            val v = cv.optJSONObject(k) ?: continue
            if (itemId.isEmpty()) itemId = str(v, "item_id")
            if (str(v, "barcode").trim() in codigosNuevos) {
                niveles.put(JSONObject().put("variant_id", str(v, "variant_id")).put("store_id", storeId).put("stock_after", 0))
            }
        }
        if (niveles.length() > 0) {
            try {
                request("POST", "/inventory", JSONObject().put("inventory_levels", niveles).toString())
            } catch (e: Exception) {
                // El Excel tampoco detenía el proceso si fallaba el inventario inicial.
            }
        }
        var imagen: Boolean? = null
        if (!agregando && imagenUrl.isNotBlank() && itemId.isNotEmpty()) imagen = uploadImage(itemId, imagenUrl)
        clearCache()
        return AddResult(agregando, if (agregando) str(b0, "item_name") else nombre, nuevas.size, existentes, codigosNuevos, imagen, false)
    }

    // ------------------------------------------------------------------ ACTUALIZAR
    class UpdateResult(val nombre: String, val multi: Boolean, val opcion: String, val imagen: Boolean?)

    fun update(
        code: String, precio: Double, costo: Double, nombreSimple: String, nombreMulti: String, opcion: String,
        categoria: String, categoriaUuid: String, imagenUrl: String
    ): UpdateResult {
        clearCache()
        val f = find(code) ?: throw LoyverseException("CÓDIGO: $code\n\nEste producto NO está registrado en Loyverse.\nUsa el botón AÑADIR para crearlo.")
        val itemId = str(f.item, "id")
        val varId = str(f.variant, "variant_id")
        if (itemId.isEmpty() || varId.isEmpty()) throw LoyverseException("No se pudieron obtener los identificadores del producto existente.")
        val vs = f.item.optJSONArray("variants") ?: JSONArray()
        val multi = vs.length() > 1
        val nombre = if (multi) nombreMulti else nombreSimple
        val lista = ArrayList<JSONObject>()
        for (k in 0 until vs.length()) {
            val v = vs.optJSONObject(k) ?: continue
            val d = copyVariant(v)
            if (str(v, "variant_id") == varId) {
                d.put("sku", code)
                d.put("barcode", code)
                d.put("default_pricing_type", "FIXED")
                d.put("default_price", precio)
                d.put("cost", costo)
                if (multi) d.put("option1_value", opcion)
                setStore(d, "pricing_type", "FIXED")
                setStore(d, "price", precio)
                setStore(d, "available_for_sale", true)
            }
            lista.add(d)
        }
        val categoriaId = categoryId(categoria, categoriaUuid)
        val datos = JSONObject()
        datos.put("id", itemId)
        datos.put("item_name", nombre.ifEmpty { str(f.item, "item_name") })
        if (categoriaId.isNotEmpty()) datos.put("category_id", categoriaId)
        if (f.item.has("option1_name") && !f.item.isNull("option1_name")) datos.put("option1_name", f.item.get("option1_name"))
        if (f.item.has("track_stock") && !f.item.isNull("track_stock")) datos.put("track_stock", f.item.get("track_stock"))
        adjustLowStock(f.item, lista)
        datos.put("variants", jsonArray(lista))
        request("POST", "/items", datos.toString())
        val img = if (imagenUrl.isNotBlank()) uploadImage(itemId, imagenUrl) else null
        clearCache()
        return UpdateResult(nombre, multi, opcion, img)
    }

    // ------------------------------------------------------------------ BORRAR
    fun lookup(code: String): Found? {
        clearCache()
        return find(code)
    }

    fun variantCount(f: Found): Int = f.item.optJSONArray("variants")?.length() ?: 0
    fun itemName(f: Found): String = str(f.item, "item_name")
    fun optionOf(f: Found): String = str(f.variant, "option1_value", "-")

    /** Borra solo la variante (cuando el producto tiene varias) y comprueba que ya no exista. */
    fun deleteVariant(f: Found, code: String) {
        val varId = str(f.variant, "variant_id")
        val vs = f.item.optJSONArray("variants") ?: JSONArray()
        val lista = ArrayList<JSONObject>()
        for (k in 0 until vs.length()) {
            val v = vs.optJSONObject(k) ?: continue
            if (str(v, "variant_id") != varId) lista.add(copyVariant(v))
        }
        saveVariants(f.item, lista)
        clearCache()
        if (find(code) != null) {
            throw LoyverseException("Loyverse respondió OK, pero la variante sigue existiendo.\nRevísalo en el panel de Loyverse.")
        }
        clearCache()
    }

    fun deleteItem(f: Found) {
        val id = str(f.item, "id")
        if (id.isEmpty()) throw LoyverseException("No se pudo obtener el ID del producto.")
        request("DELETE", "/items/" + URLEncoder.encode(id, "UTF-8"))
        clearCache()
    }

    private fun stockOf(varId: String): Double? {
        return try {
            val j = obj(request("GET", "/inventory?store_ids=" + URLEncoder.encode(storeId, "UTF-8") + "&variant_ids=" + URLEncoder.encode(varId, "UTF-8")))
            val niveles = j.optJSONArray("inventory_levels")
            if (niveles != null && niveles.length() > 0) niveles.getJSONObject(0).optDouble("in_stock", 0.0) else null
        } catch (e: Exception) {
            null
        }
    }

    // ------------------------------------------------------------------ INVENTARIO
    fun inventory(code: String): InventoryInfo {
        clearCache()
        val f = find(code) ?: throw LoyverseException("CÓDIGO: $code\n\nEste producto NO está registrado en Loyverse.\nUsa el botón AÑADIR para crearlo.")
        val varId = str(f.variant, "variant_id")
        if (varId.isEmpty()) throw LoyverseException("No se pudo obtener el ID de la variante.")
        // Igual que el Excel: si no se puede leer, se muestra 0.
        val stock = stockOf(varId) ?: 0.0
        var minimo = 0.0
        val st = f.variant.optJSONArray("stores")
        if (st != null) {
            for (i in 0 until st.length()) {
                val s = st.optJSONObject(i) ?: continue
                if (str(s, "store_id") == storeId) {
                    minimo = s.optDouble("low_stock", 0.0)
                    if (minimo.isNaN()) minimo = 0.0
                    break
                }
            }
        }
        return InventoryInfo(f, stock, minimo)
    }

    /** LYVS_ActualizarCantidadExistente + LYVS_ActualizarMinimoVariante. Devuelve null o el aviso del mínimo. */
    fun setInventory(info: InventoryInfo, stock: Double, minimo: Double): String? {
        val varId = str(info.found.variant, "variant_id")
        val nivel = JSONObject().put("variant_id", varId).put("store_id", storeId).put("stock_after", stock)
        request("POST", "/inventory", JSONObject().put("inventory_levels", JSONArray().put(nivel)).toString())
        return try {
            val vs = info.found.item.optJSONArray("variants") ?: JSONArray()
            val lista = ArrayList<JSONObject>()
            for (k in 0 until vs.length()) {
                val v = vs.optJSONObject(k) ?: continue
                val d = copyVariant(v)
                if (str(v, "variant_id") == varId) setStore(d, "low_stock", minimo)
                lista.add(d)
            }
            saveVariants(info.found.item, lista)
            clearCache()
            null
        } catch (e: Exception) {
            "La cantidad existente se actualizó, pero no se pudo actualizar la cantidad mínima.\n\n${e.message}"
        }
    }

    /**
     * Existencias en la tienda configurada SOLO de los códigos pedidos (p. ej. los de una categoría):
     * usa el índice reciente y consulta el inventario por lotes de 100 variantes, para reducir las llamadas a la API.
     * Devuelve código → existencia; los códigos que no están en Loyverse no aparecen.
     */
    fun stockFor(codes: Collection<String>): Map<String, Double> {
        if (storeId.isEmpty()) throw LoyverseException("Falta el ID de la tienda en Configuración → Loyverse.")
        val idx = indexReciente()
        val porVariante = HashMap<String, String>()
        for (c in codes) {
            val f = idx[c] ?: continue
            val vid = str(f.variant, "variant_id")
            if (vid.isNotEmpty()) porVariante[vid] = c
        }
        val out = HashMap<String, Double>()
        for (c in porVariante.values) out[c] = 0.0
        for (lote in porVariante.keys.toList().chunked(100)) {
            var cursor = ""
            var pages = 0
            do {
                pages++
                if (pages > 50) break
                var path = "/inventory?limit=250&store_ids=" + URLEncoder.encode(storeId, "UTF-8") +
                    "&variant_ids=" + URLEncoder.encode(lote.joinToString(","), "UTF-8")
                if (cursor.isNotEmpty()) path += "&cursor=" + URLEncoder.encode(cursor, "UTF-8")
                val j = obj(request("GET", path))
                val niveles = j.optJSONArray("inventory_levels") ?: JSONArray()
                for (i in 0 until niveles.length()) {
                    val n = niveles.optJSONObject(i) ?: continue
                    if (str(n, "store_id").isNotEmpty() && str(n, "store_id") != storeId) continue
                    val code = porVariante[str(n, "variant_id")] ?: continue
                    val v = n.optDouble("in_stock", 0.0)
                    out[code] = if (v.isNaN()) 0.0 else v
                }
                val prev = cursor
                cursor = str(j, "cursor")
                if (cursor == prev) cursor = ""
            } while (cursor.isNotEmpty())
        }
        return out
    }

    /** Existencias de TODOS los productos de la tienda (páginas de 250): SKU → existencia. */
    fun stockTodos(): Map<String, Double> {
        if (storeId.isEmpty()) return emptyMap()
        val idx = indexReciente()
        val porVariante = HashMap<String, String>()
        for ((c, f) in idx) str(f.variant, "variant_id").takeIf { it.isNotEmpty() }?.let { porVariante[it] = c }
        val out = HashMap<String, Double>()
        var cursor = ""
        var pages = 0
        do {
            pages++
            if (pages > 400) break
            var path = "/inventory?limit=250&store_ids=" + URLEncoder.encode(storeId, "UTF-8")
            if (cursor.isNotEmpty()) path += "&cursor=" + URLEncoder.encode(cursor, "UTF-8")
            val j = obj(request("GET", path))
            val niveles = j.optJSONArray("inventory_levels") ?: JSONArray()
            for (i in 0 until niveles.length()) {
                val n = niveles.optJSONObject(i) ?: continue
                val code = porVariante[str(n, "variant_id")] ?: continue
                val v = n.optDouble("in_stock", 0.0)
                out[code] = if (v.isNaN()) 0.0 else v
            }
            val prev = cursor
            cursor = str(j, "cursor")
            if (cursor == prev) cursor = ""
        } while (cursor.isNotEmpty())
        return out
    }

    /** Datos de Loyverse para completar la ficha (nombre, variante, categoría, costo, precio, imagen). */
    class ItemData(
        val nombre: String, val opcion: String, val categoria: String, val categoriaId: String,
        val costo: Double?, val precio: Double?, val imagen: String
    )

    fun itemData(code: String): ItemData? {
        val f = indexReciente()[code.trim()] ?: return null
        val catId = str(f.item, "category_id")
        val costo = f.variant.optDouble("cost", Double.NaN).let { if (it.isNaN()) null else it }
        val precio = f.variant.optDouble("default_price", Double.NaN).let { if (it.isNaN()) null else it }
        return ItemData(
            str(f.item, "item_name"), str(f.variant, "option1_value"),
            if (catId.isEmpty()) "" else categoryName(catId).let { if (it == "N/D" || it == "Sin categoría") "" else it },
            catId, costo, precio, str(f.item, "image_url")
        )
    }

    // ------------------------------------------------------------------ VERIFICAR
    fun verify(code: String): String? {
        clearCache()
        val f = find(code) ?: return null
        val v = f.variant
        val inv = stockOf(str(v, "variant_id"))?.let { if (it == Math.floor(it)) it.toLong().toString() else it.toString() } ?: "N/D"
        var bajo = "N/D"
        val st = v.optJSONArray("stores")
        if (st != null) for (i in 0 until st.length()) {
            val s = st.optJSONObject(i) ?: continue
            if (str(s, "store_id") == storeId) {
                bajo = str(s, "low_stock", "N/D")
                break
            }
        }
        val vendido = when (str(f.item, "sold_by").uppercase()) {
            "EACH" -> "Por unidad"
            "WEIGHT" -> "Por peso/volumen"
            else -> str(f.item, "sold_by", "N/D")
        }
        val vs = f.item.optJSONArray("variants") ?: JSONArray()
        val variantes = if (vs.length() > 1) {
            val sb = StringBuilder("VARIANTES EN LOYVERSE (${vs.length()}):\n")
            for (k in 0 until vs.length()) {
                val x = vs.optJSONObject(k) ?: continue
                sb.append("- ").append(str(x, "option1_value", "-")).append(" | ").append(str(x, "barcode", "sin código")).append('\n')
            }
            sb.toString().trimEnd()
        } else "VARIANTES EN LOYVERSE: ninguna (producto simple)"
        return "NOMBRE: ${str(f.item, "item_name")}\n" +
            "PRECIO: ${str(v, "default_price", "N/D")}\n" +
            "COSTE: ${str(v, "cost", "N/D")}\n" +
            "REF: ${str(v, "sku", "N/D")}\n" +
            "CÓDIGO DE BARRAS: ${str(v, "barcode", "N/D")}\n" +
            "CATEGORÍA: ${categoryName(str(f.item, "category_id"))}\n" +
            "VENDIDO POR: $vendido\n" +
            "EN INVENTARIO: $inv\n" +
            "INVENTARIO BAJO: $bajo\n\n" + variantes
    }
}
