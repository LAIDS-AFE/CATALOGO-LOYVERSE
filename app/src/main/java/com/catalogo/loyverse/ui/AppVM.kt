package com.catalogo.loyverse.ui

import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.catalogo.loyverse.core.Calc
import com.catalogo.loyverse.core.Csv
import com.catalogo.loyverse.core.Conexion
import com.catalogo.loyverse.core.GN_MINIMO
import com.catalogo.loyverse.core.Tienda
import com.catalogo.loyverse.core.ListItem
import com.catalogo.loyverse.core.PriceEntry
import com.catalogo.loyverse.core.UnidadesVenta
import com.catalogo.loyverse.core.ConfigImport
import com.catalogo.loyverse.data.Xlsx
import com.catalogo.loyverse.core.SinCode
import com.catalogo.loyverse.core.LyvState
import com.catalogo.loyverse.core.Product
import com.catalogo.loyverse.core.Settings
import com.catalogo.loyverse.data.Db
import com.catalogo.loyverse.data.SettingsStore
import com.catalogo.loyverse.loyverse.InventoryInfo
import com.catalogo.loyverse.loyverse.LoyverseApi
import com.catalogo.loyverse.loyverse.LoyverseException
import com.catalogo.loyverse.loyverse.LyvVariant
import com.catalogo.loyverse.print.BuyRow
import com.catalogo.loyverse.print.Documents
import com.catalogo.loyverse.print.Empresa
import com.catalogo.loyverse.print.LabelPrint
import com.catalogo.loyverse.print.LabelRenderer
import com.catalogo.loyverse.print.Metodo
import com.catalogo.loyverse.print.PrintBridge
import com.catalogo.loyverse.print.UsbEscPos
import com.catalogo.loyverse.print.QuoteRow
import com.catalogo.loyverse.print.SunmiPrinter
import com.catalogo.loyverse.print.SystemPrint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil

enum class Page(val title: String) {
    FICHA("Ficha"), CATALOGO("Catálogo"), COTIZACION("Cotización"), COMPRAS("Compras"), CONFIG("Configuración")
}

/** Contenido editable de la ficha (la cabecera del Excel: C2:C6, E2:E6, G2:G6, H5, H6). */
data class FormState(
    val cat: String = "", val tipo: String = "", val marca: String = "", val modelo: String = "", val mat: String = "",
    val barras: String = "", val color: String = "", val talla: String = "", val disc: String = "", val unidad: String = "",
    val cant: String = "", val costo: String = "", val pond: String = "0", val sin: String = "", val code: String = "",
    val img: String = "", val valid: Boolean = false
) {
    companion object {
        fun from(p: Product?): FormState {
            if (p == null) return FormState()
            return FormState(
                cat = p.cat, tipo = p.tipo, marca = p.marca, modelo = p.modelo, mat = p.mat, barras = p.barras,
                color = p.color, talla = p.talla, disc = p.disc, unidad = p.unidad,
                cant = p.cant?.let { Calc.vbStr(it) } ?: "", costo = p.costo?.let { Calc.vbStr(it) } ?: "",
                pond = Calc.vbStr(p.pond), sin = p.sin, code = p.code, img = p.img, valid = p.valid
            )
        }
    }
}

class DialogSpec(
    val title: String, val message: String, val yes: String? = "Aceptar", val no: String? = null,
    val danger: Boolean = false, val onResult: (Boolean) -> Unit
)

/** Envoltorio para distinguir "no encontrado" (v = null) de un error de red (resultado null). */
class Res<T>(val v: T)

/** Prefijo de los QR de ficha (para reconocerlos al escanear). */
const val QR_PREFIJO = "CLF1:"

class InvSpec(val title: String, val stock: Double, val minimo: Double, val onResult: (Pair<Double, Double>?) -> Unit)

/** Varias coincidencias de búsqueda: qué hacer con la elegida (depende de la pestaña). */
class ChooseSpec(
    val title: String, val hint: String, val items: List<Product>, val onPick: (Product) -> Unit,
    val allLabel: String = "", val onAll: (() -> Unit)? = null
)

class AppVM(app: Application) : AndroidViewModel(app) {

    private val db = Db(app)
    private val store = SettingsStore(app)

    var settings by mutableStateOf(store.load()); private set
    var products by mutableStateOf<List<Product>>(emptyList()); private set
    var page by mutableStateOf(Page.FICHA)
    /** Producto abierto en la ficha (null = ficha nueva sin guardar). Ya no se usan números de fila. */
    var curId by mutableStateOf<Long?>(null); private set
    /** Historial de precios del producto abierto. */
    var historial by mutableStateOf<List<PriceEntry>>(emptyList()); private set
    /** Menú superior abierto y sección de Configuración elegida desde él. */
    var menuOpen by mutableStateOf(false)
    var cfgSec by mutableStateOf("gn")
    /** Producto que se edita en línea dentro de la tabla del catálogo. */
    var editRow by mutableStateOf<Long?>(null)
    var form by mutableStateOf(FormState())
    var dialog by mutableStateOf<DialogSpec?>(null)
    var invDialog by mutableStateOf<InvSpec?>(null)
    var toast by mutableStateOf<String?>(null)
    var busy by mutableStateOf<String?>(null)
    val log = mutableStateListOf<String>()
    var hits by mutableStateOf<Set<Long>>(emptySet())
    var selected by mutableStateOf<Set<Long>>(emptySet())
    var selectMode by mutableStateOf(false)
    var scrollTopTick by mutableStateOf(0)
    var catScrollTo by mutableStateOf<Long?>(null)
    var choose by mutableStateOf<ChooseSpec?>(null)
    var printDialog by mutableStateOf(false)
    var minDialog by mutableStateOf(false)
    var showVariants by mutableStateOf(false)
    var query by mutableStateOf("")
    var logo by mutableStateOf<Bitmap?>(null); private set
    /** El logo es claro (p. ej. blanco): en modo claro y en papel se muestra en negro. */
    var logoClaro by mutableStateOf(false); private set
    /** Versión para papel (cotización, PDF, ticket): oscura si el logo original es claro. */
    var logoPapel by mutableStateOf<Bitmap?>(null); private set

    // compras y cotización (renglones por código interno)
    var compras by mutableStateOf<List<ListItem>>(emptyList()); private set
    var cotizacion by mutableStateOf<List<ListItem>>(emptyList()); private set
    var qCliente by mutableStateOf(""); private set
    var qFecha by mutableStateOf(""); private set
    var drawer by mutableStateOf(false)
    var qrDialog by mutableStateOf(false)
    var lyvStamp by mutableStateOf(""); private set

    // filtros del catálogo
    var fCat by mutableStateOf("")
    var fState by mutableStateOf("*")
    var fValid by mutableStateOf("*")
    var fText by mutableStateOf("")
    var fStock by mutableStateOf("*")      // * | con | sin | nd
    var fFecha by mutableStateOf("*")      // * | 1 | 7 | 30 | 90 | viejo
    var fVar by mutableStateOf("*")        // * | con | sin
    var fPrecioMin by mutableStateOf("")
    var fPrecioMax by mutableStateOf("")
    var orden by mutableStateOf("manual")  // manual | az | za | precio+ | precio- | mod- | mod+ | sku | stock+

    // cotización: GN y ponderación propios (no tocan el catálogo)
    var qGn by mutableStateOf(40.0); private set
    var qPond by mutableStateOf(true); private set

    init {
        products = db.all()
        reloadLists()
        val (cli, fec) = store.quoteMeta()
        qCliente = cli
        qFecha = fec.ifEmpty { today() }
        loadLogo()
        asegurarConexiones()
        val (g, pd) = store.quoteOpts(settings.gn)
        qGn = g
        qPond = pd
        show(products.firstOrNull()?.id)
        addLog("App lista: ${products.size} productos en la base de datos")
    }

    // ------------------------------------------------------------------ utilidades
    private fun reload() {
        val t0 = System.currentTimeMillis()
        products = db.all()
        DebugLog.log(DebugLog.Tipo.DB, "Catálogo leído: ${products.size} productos en ${System.currentTimeMillis() - t0} ms")
    }

    /** Lee compras y cotización; descarta renglones cuyo código ya no existe en el catálogo. */
    private fun reloadLists() {
        val codes = products.map { it.code }.filter { it.isNotEmpty() }.toSet()
        val c = db.items(Db.COMPRAS)
        val q = db.items(Db.COTIZACION)
        val huerfanos = (c + q).map { it.code }.filter { it !in codes }.toSet()
        if (huerfanos.isNotEmpty()) db.dropCodes(huerfanos)
        compras = c.filter { it.code in codes }
        cotizacion = q.filter { it.code in codes }
    }

    fun updateSettings(f: (Settings) -> Settings) {
        // GN nunca menor que el mínimo (15 %); token, tienda y categorías activos se copian a su conexión
        settings = sincronizarConexion(f(settings).let { it.copy(gn = it.gn.coerceAtLeast(GN_MINIMO), gns = it.gns.filter { g -> g >= GN_MINIMO }.ifEmpty { listOf(GN_MINIMO) }) })
        store.save(settings)
    }

    fun byId(id: Long?): Product? = if (id == null) null else products.firstOrNull { it.id == id }
    fun current(): Product? = byId(curId)
    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    fun ahora(): String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

    /** Nombre corto para mensajes (en lugar del número de fila). */
    private fun ref(p: Product): String = (if (p.code.isNotEmpty()) "SKU ${p.code} · " else "") + Calc.defX(p)

    fun addLog(s: String) {
        DebugLog.log(DebugLog.Tipo.UI, s)
        val t = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        log.add(0, "$t  $s")
        if (log.size > 60) log.removeAt(log.size - 1)
    }

    fun say(s: String) {
        DebugLog.log(DebugLog.Tipo.MSG, s)
        toast = s
    }

    suspend fun ask(title: String, msg: String, yes: String = "Sí", no: String = "No", danger: Boolean = false): Boolean {
        val d = CompletableDeferred<Boolean>()
        DebugLog.log(DebugLog.Tipo.UI, "Pregunta: $title")
        dialog = DialogSpec(title, msg, yes, no, danger) { d.complete(it) }
        val r = d.await()
        DebugLog.log(DebugLog.Tipo.UI, "Respuesta «$title»: " + if (r) yes else no)
        return r
    }

    suspend fun info(title: String, msg: String) {
        val d = CompletableDeferred<Boolean>()
        DebugLog.log(if (title.contains("Error", true) || title.startsWith("No se")) DebugLog.Tipo.ERR else DebugLog.Tipo.MSG, "$title: $msg")
        dialog = DialogSpec(title, msg, "Aceptar", null) { d.complete(it) }
        d.await()
    }

    fun infoNow(title: String, msg: String) {
        viewModelScope.launch { info(title, msg) }
    }

    fun gn() = settings.gn
    fun iva() = settings.iva

    // ------------------------------------------------------------------ ficha
    fun show(id: Long?) {
        curId = byId(id)?.id
        form = FormState.from(current())
        historial = curId?.let { db.prices(it) } ?: emptyList()
    }

    /** ¿La ficha tiene cambios sin guardar? */
    fun dirty(): Boolean = form != FormState.from(current())

    /** Cambia de ficha; si hay cambios sin guardar, pregunta si se descartan. */
    private suspend fun irA(id: Long?): Boolean {
        if (id == curId && id != null) return true
        if (dirty() && !ask("Cambios sin guardar", "La ficha actual tiene cambios que no guardaste.\n\n¿Descartarlos?", "Descartar", "Seguir editando", danger = true)) return false
        show(id)
        scrollTopTick++
        return true
    }

    fun openFicha(p: Product) = viewModelScope.launch {
        if (irA(p.id)) page = Page.FICHA
    }

    /** Ficha anterior / siguiente en el orden del catálogo (deslizar a los lados). */
    fun vecina(delta: Int) = viewModelScope.launch {
        if (products.isEmpty()) return@launch
        val i = products.indexOfFirst { it.id == curId }
        val j = when {
            i < 0 -> if (delta < 0) products.size - 1 else -1
            else -> i + delta
        }
        if (j !in products.indices) {
            say(if (delta < 0) "Es la primera ficha" else "Es la última ficha")
            return@launch
        }
        irA(products[j].id)
    }

    fun nuevaFicha() = viewModelScope.launch {
        if (curId == null && !dirty()) { say("Ya estás en una ficha nueva"); return@launch }
        if (irA(null)) say("Ficha nueva")
    }

    /** Posición (1…n) de la ficha abierta, solo para mostrar «3 de 37». */
    fun posicion(): Pair<Int, Int> = Pair(products.indexOfFirst { it.id == curId } + 1, products.size)

    /** Producto tal como se ve ahora en la ficha (sin guardar), para precios y etiqueta en vivo. */
    fun draft(): Product {
        val base = current() ?: Product(pos = 0)
        val f = form
        return base.copy(
            cat = f.cat, tipo = f.tipo.trim(), marca = f.marca.trim(), modelo = f.modelo.trim(), mat = f.mat.trim(),
            barras = f.barras.trim(), color = f.color.trim(), talla = f.talla.trim(), disc = f.disc, unidad = f.unidad,
            cant = Calc.parseNum(f.cant), costo = Calc.parseNum(f.costo), pond = Calc.parseNum(f.pond) ?: 0.0,
            sin = f.sin, code = f.code.trim().ifEmpty { base.code }, img = Calc.limpiarImg(f.img), valid = f.valid
        )
    }

    fun clearForm() {
        form = FormState()
    }

    /** «Vaciar campos»: si hay algo escrito, pregunta antes de borrarlo. */
    fun vaciarCampos() = viewModelScope.launch {
        val f = form
        val escrito = listOf(f.cat, f.tipo, f.marca, f.modelo, f.mat, f.barras, f.color, f.talla, f.disc, f.unidad,
            f.cant, f.costo, f.sin, f.code, f.img).any { it.isNotBlank() } || (f.pond.isNotBlank() && f.pond != "0")
        if (escrito && !ask("Vaciar campos", "La ficha tiene datos escritos. ¿Borrar todos los campos?\n\n(Lo que ya está guardado en el catálogo no se borra.)", "Vaciar", danger = true)) return@launch
        clearForm()
    }

    /** Guarda un código SIN editado; los productos que usaban la descripción anterior pasan a la nueva. */
    fun guardarSin(i: Int, nuevo: SinCode) {
        val lista = settings.sin
        if (i !in lista.indices || nuevo.desc.isBlank()) return
        val viejo = lista[i].desc
        updateSettings { it.copy(sin = it.sin.mapIndexed { j, x -> if (j == i) nuevo else x }) }
        if (viejo != nuevo.desc) {
            val afectados = products.filter { it.sin == viejo }
            afectados.forEach { db.save(it.copy(sin = nuevo.desc)) }
            if (form.sin == viejo) edit { it.copy(sin = nuevo.desc) }
            reload()
            if (afectados.isNotEmpty()) addLog("Código SIN renombrado en ${afectados.size} productos")
        }
        say("Código SIN guardado")
    }

    /** Cambia un campo de la ficha partiendo SIEMPRE del estado más reciente. */
    fun edit(f: (FormState) -> FormState) {
        form = f(form)
    }

    /** Macro TODOS: valida, genera el SKU si falta (dentro del rango de la categoría), guarda y registra el precio. */
    fun guardar() = viewModelScope.launch {
        val f = form
        val s = settings
        val cat = f.cat.trim().uppercase(Locale.ROOT)
        val categoria = Calc.catDe(cat, s.cats)
        if (categoria == null) {
            info("Categoría no válida", "Elige una de estas categorías:\n" + s.cats.joinToString("\n") { it.name })
            return@launch
        }
        val req = listOf(
            "Categoría" to f.cat, "Tipo" to f.tipo, "Marca" to f.marca, "Modelo" to f.modelo, "Color" to f.color,
            "Talla / tamaño" to f.talla, "Cantidad presentación" to f.cant, "Costo por mayor" to f.costo,
            "Unidad" to f.unidad, "Descripción código SIN" to f.sin, "Imagen URL" to f.img
        ).filter { it.second.isBlank() }.map { it.first }
        if (req.isNotEmpty()) {
            info("Faltan datos", "Completa: " + req.joinToString(", ") + ".")
            return@launch
        }
        val cant = Calc.parseNum(f.cant)
        val costo = Calc.parseNum(f.costo)
        if (cant == null || cant <= 0.0) {
            info("Cantidad inválida", "La cantidad de presentación debe ser un número mayor que 0.")
            return@launch
        }
        if (costo == null || costo < 0.0) {
            info("Costo inválido", "El costo por mayor debe ser un número.")
            return@launch
        }
        val existente = current()
        var code = f.code.trim()
        val otros = products.filter { it.id != (existente?.id ?: -1L) }.map { it.code }.filter { it.isNotEmpty() }.toSet()
        if (code.isNotEmpty() && (code.length != 4 || !code.all { it.isDigit() })) {
            info("SKU no válido", "El SKU debe tener 4 dígitos (por ejemplo 0137 o 3539).")
            return@launch
        }
        if (code.isNotEmpty() && code in otros) {
            info("SKU repetido", "El SKU $code ya lo usa otro producto.")
            return@launch
        }
        if (code.isNotEmpty() && !categoria.contiene(code) &&
            !ask("SKU fuera de rango", "El SKU $code no está en el rango de ${categoria.name} (${categoria.rangoTxt()}).\n\n¿Guardarlo así?", "Guardar así")
        ) return@launch
        var generado = false
        if (code.isEmpty()) {
            code = Calc.generarCodigo(categoria.desde, categoria.hasta, otros) ?: run {
                info("Sin SKU libres", "El rango de ${categoria.name} (${categoria.rangoTxt()}) está lleno. Amplíalo en Configuración → Loyverse y categorías.")
                return@launch
            }
            generado = true
        }
        val momento = ahora()
        val unit = costo / cant
        val cambioCosto = existente == null || existente.costoAct != unit
        val p = draft().copy(
            cat = cat, code = code, cant = cant, costo = costo, costoAct = unit,
            costoAnt = if (existente != null && cambioCosto) existente.costoAct else existente?.costoAnt,
            fecha = momento, valid = f.valid, creado = existente?.creado?.takeIf { it.isNotEmpty() } ?: momento,
            pos = existente?.pos ?: db.nextPos()
        )
        val id = try {
            withContext(Dispatchers.IO) { db.save(p) }
        } catch (e: Exception) {
            info("No se pudo guardar", e.message ?: e.javaClass.simpleName)
            return@launch
        }
        // historial: producto nuevo o cambio de costo, presentación o ponderación
        if (existente == null || existente.costo != p.costo || existente.cant != p.cant || existente.pond != p.pond) {
            withContext(Dispatchers.IO) {
                db.addPrice(id, PriceEntry(momento, code, p.costo, p.cant, p.pond, s.gn, s.iva, Calc.precioIVA(p, s.gn, s.iva)))
            }
        }
        if (existente != null && existente.code.isNotEmpty() && existente.code != code) {
            withContext(Dispatchers.IO) { db.renameCode(existente.code, code) }
        }
        if (generado) addLog("SKU generado: $code (${categoria.name})")
        addLog("Guardado · ${ref(p)}")
        val cambioLyv = existente != null && LyvState.enLoyverse(existente.lyv) && difiereEnLoyverse(existente, p)
        if (cambioLyv) withContext(Dispatchers.IO) { db.setLyv(listOf(id), LyvState.PEND) }
        reload()
        reloadLists()
        show(id)
        say(if (existente == null) "Producto registrado · SKU $code" else "Cambios guardados")
        scrollTopTick++
        if (cambioLyv) {
            val guardado = byId(id) ?: return@launch
            if (ask(
                    "Subir cambios a Loyverse",
                    "Este producto ya estaba en Loyverse y cambiaste datos que se ven allá (nombre, precio, costo, categoría o imagen).\n\n¿Actualizar también en Loyverse ahora?",
                    "Actualizar en Loyverse", "Después"
                )
            ) actualizarProducto(guardado)
            else addLog("SKU $code: cambios pendientes de subir a Loyverse")
        }
    }

    /** Edición en línea desde la tabla del catálogo (pide confirmación antes de guardar). */
    fun guardarEdicion(orig: Product, nuevo: Product) = viewModelScope.launch {
        val s = settings
        if (nuevo.code.isNotEmpty() && (nuevo.code.length != 4 || !nuevo.code.all { it.isDigit() })) {
            info("SKU no válido", "El SKU debe tener 4 dígitos.")
            return@launch
        }
        if (nuevo.code.isNotEmpty() && products.any { it.id != orig.id && it.code == nuevo.code }) {
            info("SKU repetido", "El SKU ${nuevo.code} ya lo usa otro producto.")
            return@launch
        }
        val cambios = ArrayList<String>()
        fun dif(n: String, a: String, b: String) { if (a != b) cambios.add("$n: ${a.ifEmpty { "—" }} → ${b.ifEmpty { "—" }}") }
        fun num(v: Double?) = v?.let { Calc.fmt(it) } ?: ""
        dif("Categoría", orig.cat, nuevo.cat); dif("Tipo", orig.tipo, nuevo.tipo); dif("Marca", orig.marca, nuevo.marca)
        dif("Modelo", orig.modelo, nuevo.modelo); dif("Talla", orig.talla, nuevo.talla); dif("Color", orig.color, nuevo.color)
        dif("Barras", orig.barras, nuevo.barras); dif("SKU", orig.code, nuevo.code); dif("Cantidad", num(orig.cant), num(nuevo.cant))
        dif("Costo por mayor", num(orig.costo), num(nuevo.costo)); dif("Ponderación", num(orig.pond), num(nuevo.pond))
        if (cambios.isEmpty()) {
            editRow = null
            say("Sin cambios")
            return@launch
        }
        if (!ask("¿Guardar cambios?", ref(orig) + "\n\n" + cambios.joinToString("\n"), "Guardar")) return@launch
        val momento = ahora()
        val cant = nuevo.cant
        val costo = nuevo.costo
        val unit = if (cant != null && cant > 0 && costo != null) costo / cant else orig.costoAct
        var p = nuevo.copy(fecha = momento, costoAct = unit, costoAnt = if (unit != orig.costoAct) orig.costoAct else orig.costoAnt)
        if (LyvState.enLoyverse(orig.lyv) && difiereEnLoyverse(orig, p)) p = p.copy(lyv = LyvState.PEND)
        val guardado = p
        withContext(Dispatchers.IO) {
            db.save(guardado)
            if (orig.costo != guardado.costo || orig.cant != guardado.cant || orig.pond != guardado.pond) {
                db.addPrice(guardado.id, PriceEntry(momento, guardado.code, guardado.costo, guardado.cant, guardado.pond, s.gn, s.iva, Calc.precioIVA(guardado, s.gn, s.iva)))
            }
            if (orig.code.isNotEmpty() && orig.code != guardado.code) db.renameCode(orig.code, guardado.code)
        }
        reload()
        reloadLists()
        if (curId == guardado.id) show(guardado.id)
        editRow = null
        addLog("Editado en catálogo · ${ref(guardado)}")
        say("Cambios guardados")
    }

    /** Orden manual: mueve un producto a otra posición del catálogo (mantener pulsado y arrastrar). */
    fun mover(id: Long, index: Int) {
        db.move(id, index)
        reload()
    }

    private fun difiereEnLoyverse(a: Product, b: Product): Boolean {
        val s = settings
        return Calc.defX(a) != Calc.defX(b) || a.code != b.code || a.cat != b.cat || a.img != b.img ||
            Calc.precioIVA(a, s.gn, s.iva) != Calc.precioIVA(b, s.gn, s.iva) || a.costoAct != b.costoAct
    }

    /** Completa los campos VACÍOS de la ficha con lo que hay en Loyverse para el código interno escrito. */
    fun completarDesdeLoyverse() = viewModelScope.launch {
        val code = form.code.trim().ifEmpty { current()?.code ?: "" }
        if (code.isEmpty()) {
            info("Traer de Loyverse", "Escribe el código interno en la ficha (campo «Código interno») para buscarlo en Loyverse.")
            return@launch
        }
        val d = net("Buscando $code en Loyverse…") { Res(api().itemData(code)) } ?: return@launch
        val item = d.v ?: run {
            info("Traer de Loyverse", "El código $code no está en Loyverse.")
            return@launch
        }
        val s = settings
        val partes = Calc.leerNombre(item.nombre, item.opcion, s.disc)
        val f = form
        val cambios = ArrayList<String>()
        var n = f
        fun llenar(nombre: String, actual: String, nuevo: String, set: (FormState, String) -> FormState) {
            if (actual.isBlank() && nuevo.isNotBlank()) { n = set(n, nuevo); cambios.add("$nombre: $nuevo") }
        }
        val catLocal = s.cats.firstOrNull { c -> (c.uuid.isNotBlank() && c.uuid == item.categoriaId) || c.name.equals(item.categoria, true) }?.name ?: ""
        llenar("Categoría", f.cat, catLocal) { x, v -> x.copy(cat = v) }
        llenar("Tipo", f.tipo, partes.tipo) { x, v -> x.copy(tipo = v) }
        llenar("Disciplina", f.disc, partes.disc) { x, v -> x.copy(disc = v) }
        llenar("Marca", f.marca, partes.marca) { x, v -> x.copy(marca = v) }
        llenar("Modelo", f.modelo, partes.modelo) { x, v -> x.copy(modelo = v) }
        llenar("Talla", f.talla, partes.talla) { x, v -> x.copy(talla = v) }
        llenar("Imagen URL", f.img, item.imagen) { x, v -> x.copy(img = v) }
        llenar("Código interno", f.code, code) { x, v -> x.copy(code = v) }
        if (f.costo.isBlank() && item.costo != null && item.costo > 0) {
            val cant = Calc.parseNum(f.cant) ?: 1.0
            n = n.copy(costo = Calc.vbStr(item.costo * cant), cant = if (f.cant.isBlank()) "1" else f.cant)
            cambios.add("Costo por mayor: ${Calc.fmt(item.costo * cant)} (costo unitario ${Calc.fmt(item.costo)} × ${Calc.fmt(cant)})")
        }
        if (cambios.isEmpty()) {
            info("Traer de Loyverse", "PRODUCTO: ${item.nombre}\n\nNo hay campos vacíos que completar: la ficha ya tiene todos esos datos.")
            return@launch
        }
        val extra = item.precio?.let { pr -> "\n\nPrecio en Loyverse: ${Calc.fmt(pr)} Bs. (el precio de la app se calcula con el costo y el GN)." } ?: ""
        if (!ask("Traer de Loyverse", "PRODUCTO: ${item.nombre}\n\nSe completarán estos campos vacíos:\n\n• " + cambios.joinToString("\n• ") + extra +
                "\n\nLos campos que ya tienen datos no se tocan. Revisa y pulsa «Guardar» para guardarlo.", "Completar")) return@launch
        form = n
        addLog("Datos traídos de Loyverse para $code (${cambios.size} campos)")
        say("Ficha completada: revisa y guarda")
    }

    fun setValid(v: Boolean) {
        form = form.copy(valid = v)
        current()?.let {
            db.setValid(it.id, v)
            reload()
        }
    }

    /** Eliminar ficha (pregunta si está seguro). Una ficha nueva sin guardar solo se descarta. */
    fun eliminarFicha() = viewModelScope.launch {
        val p = current()
        if (p == null) {
            if (dirty() && !ask("Descartar ficha", "Esta ficha nueva no está guardada. ¿Descartarla?", "Descartar", danger = true)) return@launch
            form = FormState()
            show(products.lastOrNull()?.id)
            return@launch
        }
        if (!ask("Eliminar ficha", "¿Estás seguro de eliminar este producto del catálogo de la app?\n\n${ref(p)}\n\nTambién se borra su historial de precios. No se borra de Loyverse.", "Eliminar", danger = true)) return@launch
        val i = products.indexOfFirst { it.id == p.id }
        withContext(Dispatchers.IO) { db.delete(listOf(p)) }
        reload()
        reloadLists()
        addLog("Eliminado · ${ref(p)}")
        say("Ficha eliminada")
        show(products.getOrNull(i)?.id ?: products.lastOrNull()?.id)
    }

    // ------------------------------------------------------------------ catálogo: filtros y orden
    fun filtrosActivos(): Int = listOf(fCat.isNotEmpty(), fState != "*", fValid != "*", fStock != "*", fFecha != "*", fVar != "*",
        fPrecioMin.isNotBlank(), fPrecioMax.isNotBlank(), fText.isNotBlank()).count { it }

    fun limpiarFiltros() {
        fCat = ""; fState = "*"; fValid = "*"; fStock = "*"; fFecha = "*"; fVar = "*"; fPrecioMin = ""; fPrecioMax = ""; fText = ""
    }

    fun catalogo(): List<Product> {
        val s = settings
        val t = fText.trim().uppercase(Locale.ROOT)
        val pMin = Calc.parseNum(fPrecioMin)
        val pMax = Calc.parseNum(fPrecioMax)
        val corte = if (fFecha == "*") "" else {
            val dias = if (fFecha == "viejo") 90 else fFecha.toIntOrNull() ?: 0
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(System.currentTimeMillis() - dias * 86_400_000L))
        }
        val conteoGrupo = products.mapNotNull { it.grupo }.groupingBy { it }.eachCount()
        val list = products.filter { p ->
            val precio = Calc.precioIVA(p, s.gn, s.iva)
            val mod = p.fecha.take(10)
            val tieneVar = p.grupo != null && (conteoGrupo[p.grupo] ?: 0) > 1
            (fCat.isEmpty() || p.cat == fCat) &&
                (fState == "*" || (p.lyv ?: "none") == fState) &&
                (fValid == "*" || (fValid == "1") == p.valid) &&
                (fStock == "*" || (fStock == "con" && (p.stock ?: 0.0) > 0) || (fStock == "sin" && p.stock != null && p.stock <= 0) || (fStock == "nd" && p.stock == null)) &&
                (fFecha == "*" || (if (fFecha == "viejo") mod.isNotEmpty() && mod < corte else mod >= corte)) &&
                (fVar == "*" || (fVar == "con") == tieneVar) &&
                (pMin == null || (precio != null && precio >= pMin)) && (pMax == null || (precio != null && precio <= pMax)) &&
                (t.isEmpty() || (Calc.defY(p) + " " + p.barras + " " + p.code + " " + p.talla).uppercase(Locale.ROOT).contains(t))
        }
        return when (orden) {
            "az" -> list.sortedBy { Calc.defX(it).lowercase(Locale.ROOT) }
            "za" -> list.sortedByDescending { Calc.defX(it).lowercase(Locale.ROOT) }
            "precio+" -> list.sortedBy { Calc.precioIVA(it, s.gn, s.iva) ?: Double.MAX_VALUE }
            "precio-" -> list.sortedByDescending { Calc.precioIVA(it, s.gn, s.iva) ?: -1.0 }
            "mod-" -> list.sortedByDescending { it.fecha }
            "mod+" -> list.sortedBy { it.fecha.ifEmpty { "9999" } }
            "sku" -> list.sortedBy { it.code.ifEmpty { "99999" } }
            "stock+" -> list.sortedBy { it.stock ?: Double.MAX_VALUE }
            else -> list
        }
    }

    // ------------------------------------------------------------------ catálogo: borrado múltiple
    fun toggleSelect(id: Long) {
        selected = if (id in selected) selected - id else selected + id
    }

    fun deleteSelected() = viewModelScope.launch {
        val list = products.filter { it.id in selected }
        if (list.isEmpty()) {
            say("No hay productos seleccionados")
            return@launch
        }
        val nombres = list.take(6).joinToString("\n") { "• ${ref(it)}" } + if (list.size > 6) "\n… y ${list.size - 6} más" else ""
        val titulo = if (list.size == 1) "Eliminar 1 producto" else "Eliminar ${list.size} productos"
        if (!ask(titulo, "¿Estás de acuerdo en eliminar del catálogo?\n\n$nombres\n\nEsta acción no se puede deshacer (no borra nada en Loyverse).", "Eliminar", danger = true)) return@launch
        withContext(Dispatchers.IO) { db.delete(list) }
        reload()
        reloadLists()
        selected = emptySet()
        selectMode = false
        addLog("Eliminados ${list.size} productos del catálogo")
        say("Eliminados: ${list.size}")
        show(if (byId(curId) != null) curId else products.firstOrNull()?.id)
    }

    fun deleteOne(p: Product) {
        selected = setOf(p.id)
        deleteSelected()
    }

    // ------------------------------------------------------------------ búsqueda (cada pestaña hace lo suyo)
    /**
     * Ficha: 1 resultado → lo abre; 2 o más → lista para elegir.
     * Catálogo: marca lo encontrado (o lo elegido) en la tabla.
     * Cotización / Compras: añade lo encontrado (o lo elegido) a la lista.
     */
    fun buscar(q0: String = query) {
        val q = q0.trim()
        if (q.isEmpty()) {
            infoNow("Buscar", "Escribe un código interno, un código de barras o parte del nombre.")
            return
        }
        val tipo = Calc.tipoBusqueda(q)
        val res = Calc.buscar(products, q)
        if (res.isEmpty()) {
            infoNow("Sin resultados", "Ningún producto con ${tipo.etiqueta} «$q».")
            return
        }
        when (page) {
            Page.CATALOGO -> {
                if (res.size == 1) marcar(res, "Encontrado por ${tipo.etiqueta}: ${ref(res.first())}")
                else choose = ChooseSpec(
                    "Marcar en el catálogo", "Elige uno, o marca todos.", res, { p -> marcar(listOf(p), "Marcado: ${ref(p)}") },
                    "Marcar todos (${res.size})", { marcar(res, "${res.size} coincidencias marcadas") }
                )
            }
            Page.COTIZACION -> {
                if (res.size == 1) addToQuote(res.first())
                else choose = ChooseSpec("Añadir a la cotización", "Toca el producto que quieres añadir.", res, { p -> addToQuote(p) })
            }
            Page.COMPRAS -> {
                if (res.size == 1) addToCompras(res.first())
                else choose = ChooseSpec("Añadir a compras", "Toca el producto que quieres añadir.", res, { p -> addToCompras(p) })
            }
            else -> {
                if (res.size == 1) {
                    openFicha(res.first())
                    say("Encontrado por ${tipo.etiqueta}")
                } else choose = ChooseSpec("Abrir en la ficha", "Toca el producto que quieres abrir.", res, { p -> openFicha(p) })
            }
        }
    }

    private fun marcar(list: List<Product>, msg: String) {
        fCat = ""; fState = "*"; fValid = "*"; fText = ""
        hits = list.map { it.id }.toSet()
        catScrollTo = list.first().id
        say(msg)
    }

    /** Cámara: en el campo de código de barras de la ficha lo escribe; en el resto busca según la pestaña. */
    fun onScan(code: String, target: String) {
        val c = code.trim()
        if (c.isEmpty()) return
        DebugLog.log(DebugLog.Tipo.UI, "Cámara ($target): ${c.take(40)}")
        if (target == "qr" || c.startsWith(QR_PREFIJO)) {
            recibirQr(c)
        } else if (target == "ficha") {
            edit { it.copy(barras = c) }
            say("Código leído: $c")
        } else {
            query = c
            buscar(c)
        }
    }

    // ------------------------------------------------------------------ variantes (por grupo / código interno)
    fun grupoActual(): List<Product> = current()?.let { Calc.grupoDe(it, products) } ?: emptyList()

    /** Guarda el grupo: "members" son los productos que quedan unidos como variantes del actual. */
    fun saveVariants(members: List<Product>) = viewModelScope.launch {
        val p = current() ?: return@launch
        val ids = (members.map { it.id } + p.id).toSet()
        val fuera = products.filter { it.id in ids && it.grupo != null && it.grupo != p.grupo }
            .flatMap { m -> products.filter { it.grupo == m.grupo && it.id !in ids } }.distinctBy { it.id }
        if (fuera.isNotEmpty() && !ask(
                "Conflictos",
                "Estos productos pertenecen a otros grupos y saldrán de ellos:\n\n" +
                    fuera.joinToString("\n") { "• ${it.code.ifEmpty { "(sin código)" }}  ${Calc.defX(it)}" } + "\n\n¿Continuar?",
                "Continuar"
            )
        ) return@launch
        withContext(Dispatchers.IO) {
            val viejo = p.grupo
            if (viejo != null) {
                val salen = products.filter { it.grupo == viejo && it.id !in ids }.map { it.id }
                db.setGrupo(salen, null)
            }
            if (ids.size >= 2) db.setGrupo(ids, "g-" + UUID.randomUUID().toString().take(12)) else db.setGrupo(ids, null)
        }
        reload()
        cleanupGroups()
        val g = grupoActual()
        addLog(if (g.size > 1) "Grupo de variantes: " + g.joinToString(", ") { it.code } else "Sin variantes")
        say(if (g.size > 1) "Variantes guardadas (${g.size})" else "Sin variantes")
    }

    /** Un grupo con un solo miembro deja de ser grupo. */
    private fun cleanupGroups() {
        val counts = products.mapNotNull { it.grupo }.groupingBy { it }.eachCount()
        val solos = products.filter { it.grupo != null && (counts[it.grupo] ?: 0) < 2 }.map { it.id }
        if (solos.isNotEmpty()) {
            db.setGrupo(solos, null)
            reload()
        }
    }

    // ------------------------------------------------------------------ Loyverse
    private fun api() = LoyverseApi(settings.token.trim(), settings.storeId.trim())

    private fun setLyv(list: List<Product>, state: String?) {
        db.setLyv(list.map { it.id }, state)
        reload()
    }

    private suspend fun <T> net(label: String, block: () -> T): T? {
        busy = label
        val t0 = System.currentTimeMillis()
        DebugLog.log(DebugLog.Tipo.API, "→ $label")
        return try {
            withContext(Dispatchers.IO) { block() }.also { DebugLog.log(DebugLog.Tipo.API, "← listo en ${System.currentTimeMillis() - t0} ms") }
        } catch (e: LoyverseException) {
            busy = null
            DebugLog.log(DebugLog.Tipo.ERR, "Loyverse: ${e.message}")
            info("Loyverse", e.message ?: "Error")
            null
        } catch (e: Exception) {
            busy = null
            DebugLog.log(DebugLog.Tipo.ERR, "${e.javaClass.simpleName}: ${e.message}")
            info("Loyverse", "Error inesperado: ${e.message ?: e.javaClass.simpleName}")
            null
        } finally {
            busy = null
        }
    }

    private suspend fun needSaved(): Product? {
        val p = current()
        if (p == null) {
            info("Loyverse", "Esta ficha no está guardada. Guárdala primero.")
            return null
        }
        return p
    }

    fun probarConexion() = viewModelScope.launch {
        val r = net("Conectando con Loyverse…") { api().stores() } ?: return@launch
        val txt = if (r.isEmpty()) "Conexión correcta, pero no hay tiendas." else
            "¡Conexión exitosa!\n\nTus tiendas:\n\n" + r.joinToString("\n\n") { "• ${it.first}\n   ID: ${it.second}" } +
                "\n\nCopia el ID de la tienda que vas a usar en el campo «ID de tienda»."
        addLog("Prueba de conexión: ${r.size} tiendas")
        info("Conexión con Loyverse", txt)
    }

    /** "Actualizar datos web": revisa qué códigos existen en Loyverse y actualiza el estado de cada producto. */
    fun sincronizarEstados() = viewModelScope.launch {
        val idx = net("Leyendo productos de Loyverse…") { api().buildIndex() } ?: return@launch
        val enLyv = ArrayList<Product>()
        val fuera = ArrayList<Product>()
        for (p in products) {
            if (p.code.isEmpty()) continue
            val esta = idx.containsKey(p.code)
            if (esta && (p.lyv == null || p.lyv == LyvState.DELETED)) enLyv.add(p)
            if (!esta && (p.lyv == LyvState.ADDED || p.lyv == LyvState.SYNC || p.lyv == LyvState.INV)) fuera.add(p)
        }
        withContext(Dispatchers.IO) {
            db.setLyv(enLyv.map { it.id }, LyvState.SYNC)
            db.setLyv(fuera.map { it.id }, null)
        }
        val stock = if (settings.storeId.isNotEmpty()) net("Leyendo existencias…") { api().stockTodos() } else null
        if (stock != null) withContext(Dispatchers.IO) { db.setStock(stock) }
        reload()
        lyvStamp = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        addLog("Estados sincronizados: ${idx.size} SKU en Loyverse")
        info("Datos actualizados", "SKU en Loyverse: ${idx.size}\nMarcados como sincronizados: ${enLyv.size}\nMarcados como no subidos: ${fuera.size}" +
            (if (stock != null) "\nExistencias leídas: ${stock.size}" else "\n(Sin ID de tienda: no se leyeron existencias)"))
    }

    fun verificar() = viewModelScope.launch {
        val p = needSaved() ?: return@launch
        if (p.code.isEmpty()) {
            info("Verificar", "Esta ficha no tiene SKU.")
            return@launch
        }
        val grupo = Calc.grupoDe(p, products)
        val a = api()
        val res = net("Consultando Loyverse…") {
            val t = a.verify(p.code)
            val lineas = if (grupo.size > 1) grupo.joinToString("\n") { m ->
                val estado = when {
                    m.code.isEmpty() -> "SIN CÓDIGO"
                    a.find(m.code) != null -> "EN LOYVERSE"
                    else -> "NO SUBIDA"
                }
                "- ${Calc.opcionDe(m)} | ${m.code} | $estado" + if (m.id == p.id) " (actual)" else ""
            } else ""
            Pair(t, lineas)
        } ?: return@launch
        val extra = if (res.second.isNotEmpty()) "\n\nVARIANTES EN LA APP (${grupo.size}):\n${res.second}" else ""
        addLog("Verificado ${p.code}")
        if (res.first == null) info("Verificar", "CÓDIGO: ${p.code}\n\nEste producto NO está registrado en Loyverse.$extra")
        else info("LYVS · Verificar", res.first + extra)
    }

    /** Datos para dar de alta un producto (y su grupo de variantes) en Loyverse, o el motivo por el que no se puede. */
    private class Alta(val grupo: List<Product>, val variantes: List<LyvVariant>, val multi: Boolean, val nombre: String, val uuid: String, val fueraRango: List<String>)

    private fun prepararAlta(p: Product): Pair<Alta?, String?> {
        val s = settings
        val grupo = Calc.grupoDe(p, products)
        val multi = grupo.size > 1
        val nombre = Calc.nombreBase(p, multi)
        if (nombre.isBlank()) return Pair(null, "Falta el nombre (definición) del producto.")
        val categoria = Calc.catDe(p.cat, s.cats)
        val usados = HashSet<String>()
        val variantes = ArrayList<LyvVariant>()
        val fuera = ArrayList<String>()
        for (m in grupo) {
            if (m.code.isEmpty()) return Pair(null, "Falta el SKU de ${Calc.defX(m)}.")
            if (categoria != null && !categoria.contiene(m.code)) fuera.add(m.code)
            if (!usados.add(m.code)) return Pair(null, "El SKU ${m.code} está repetido dentro del grupo de variantes.")
            val precio = Calc.precioIVA(m, s.gn, s.iva)
            val costo = m.costoAct
            if (precio == null || costo == null) return Pair(null, "Revisa que PRECIO y COSTE de ${ref(m)} sean números.")
            if (multi && Calc.opcionDe(m).isBlank()) return Pair(null, "El valor de variante de ${ref(m)} está vacío.")
            variantes.add(LyvVariant(m.code, precio, costo, Calc.opcionDe(m)))
        }
        val uuid = categoria?.uuid ?: ""
        return Pair(Alta(grupo, variantes, multi, nombre, uuid, fuera), null)
    }

    fun anadir() = viewModelScope.launch {
        val p = needSaved() ?: return@launch
        val (alta, err) = prepararAlta(p)
        if (alta == null) {
            info("Añadir", err ?: "No se pudo preparar el producto.")
            return@launch
        }
        if (alta.fueraRango.isNotEmpty()) {
            val c = Calc.catDe(p.cat, settings.cats)
            if (!ask("Añadir", "El SKU ${alta.fueraRango.joinToString(", ")} no está en el rango de ${p.cat}${c?.let { " (" + it.rangoTxt() + ")" } ?: ""}.\n\n¿Continuar de todos modos?", "Continuar")) return@launch
        }
        val r = net("Añadiendo a Loyverse…") { api().add(alta.variantes, alta.multi, alta.nombre, p.cat, alta.uuid, p.img) } ?: return@launch
        if (r.yaExistian) {
            info(
                "Añadir",
                if (alta.multi) "Todas las variantes de este grupo YA están en Loyverse\n(producto: ${r.nombre}).\n\nNo hay nada que añadir."
                else "Este SKU YA está registrado en Loyverse.\n\nUsa ACTUALIZAR si quieres modificarlo."
            )
            return@launch
        }
        setLyv(alta.grupo.filter { it.code in r.codigosNuevos }, LyvState.ADDED)
        addLog("Añadido a Loyverse: ${r.codigosNuevos.joinToString(", ")}")
        val msg = if (r.agregando) {
            "Variantes añadidas a un producto que ya existía:\n\nPRODUCTO: ${r.nombre}\nAÑADIDAS: ${r.nuevas}\nYA EXISTÍAN: ${r.existentes}"
        } else {
            "Producto creado en Loyverse:\n\nNOMBRE: ${r.nombre}\n" +
                (if (alta.multi) "VARIANTES: ${r.nuevas}" else "SKU: ${p.code}") +
                when (r.imagen) {
                    true -> "\n\nImagen subida correctamente."
                    false -> "\n\nEl producto se creó, pero la imagen NO se pudo subir."
                    null -> ""
                }
        }
        info("Añadir a Loyverse", msg)
    }

    /** Catálogo → seleccionados → «Subir a Loyverse»: da de alta en lote los que no están enlazados. */
    fun anadirLote() = viewModelScope.launch {
        val sel = products.filter { it.id in selected }
        val pendientes = sel.filter { it.lyv == null || it.lyv == LyvState.DELETED }
        if (pendientes.isEmpty()) {
            info("Subir a Loyverse", "Ninguno de los ${sel.size} seleccionados está pendiente: todos figuran ya en Loyverse.")
            return@launch
        }
        // cada grupo de variantes se sube una sola vez
        val lotes = ArrayList<Product>()
        val vistos = HashSet<String>()
        for (p in pendientes) {
            val clave = p.grupo ?: "id:${p.id}"
            if (vistos.add(clave)) lotes.add(p)
        }
        if (!ask("Subir a Loyverse", "Se subirán ${pendientes.size} productos (${lotes.size} altas en Loyverse; las variantes van juntas).\n\n" +
                "Los ya enlazados se omiten. ¿Continuar?", "Subir")) return@launch
        val ok = ArrayList<String>()
        val fallos = ArrayList<String>()
        var hechos = 0
        for (p in lotes) {
            hechos++
            val (alta, err) = prepararAlta(p)
            if (alta == null) { fallos.add("${ref(p)}: $err"); continue }
            val r = try {
                busy = "Subiendo $hechos de ${lotes.size}…"
                withContext(Dispatchers.IO) { api().add(alta.variantes, alta.multi, alta.nombre, p.cat, alta.uuid, p.img) }
            } catch (e: Exception) {
                fallos.add("${ref(p)}: ${e.message ?: e.javaClass.simpleName}")
                null
            } finally {
                busy = null
            }
            if (r == null) continue
            if (r.yaExistian) {
                setLyv(alta.grupo, LyvState.SYNC)
                ok.add("${alta.nombre} (ya existía)")
            } else {
                setLyv(alta.grupo.filter { it.code in r.codigosNuevos }, LyvState.ADDED)
                ok.add(alta.nombre + if (alta.multi) " · ${r.nuevas} variantes" else "")
            }
        }
        selected = emptySet()
        selectMode = false
        addLog("Subida por lote: ${ok.size} correctos, ${fallos.size} con error")
        info(
            "Subida por lote",
            "Correctos: ${ok.size}\n" + ok.take(12).joinToString("\n") { "• $it" } + (if (ok.size > 12) "\n…" else "") +
                (if (fallos.isNotEmpty()) "\n\nCon error: ${fallos.size}\n" + fallos.take(12).joinToString("\n") { "• $it" } else "")
        )
    }

    fun actualizar() = viewModelScope.launch {
        if (!ask("Confirmar actualización", "¿Está seguro de que desea ACTUALIZAR?\n\nSe modificarán los datos de la variante seleccionada.", "Actualizar")) return@launch
        val p = needSaved() ?: return@launch
        actualizarProducto(p)
    }

    /** ACTUALIZAR: nombre, categoría, precio, costo, valor de variante e imagen del producto en Loyverse. */
    private suspend fun actualizarProducto(p: Product) {
        val s = settings
        val precio = Calc.precioIVA(p, s.gn, s.iva)
        val costo = p.costoAct
        if (precio == null || costo == null) {
            info("Actualizar", "Revisa que PRECIO y COSTE sean números.")
            return
        }
        if (p.code.isEmpty()) {
            info("Actualizar", "Falta el código interno.")
            return
        }
        val uuid = s.cats.firstOrNull { it.name.equals(p.cat, true) }?.uuid ?: ""
        val r = net("Actualizando en Loyverse…") {
            api().update(p.code, precio, costo, Calc.nombreBase(p, false), Calc.nombreBase(p, true), Calc.opcionDe(p), p.cat, uuid, p.img)
        } ?: return
        setLyv(listOf(p), LyvState.SYNC)
        addLog("Actualizado en Loyverse: ${p.code}")
        info(
            "LYVS · Actualizar",
            "Producto actualizado en Loyverse:\n\nNOMBRE: ${r.nombre}\nCÓDIGO: ${p.code}" +
                (if (r.multi) "\nVARIANTE: ${r.opcion}" else "") +
                when (r.imagen) {
                    true -> "\n\nImagen actualizada correctamente."
                    false -> "\n\nEl producto se actualizó, pero la imagen NO se pudo subir."
                    null -> ""
                }
        )
    }

    fun borrarLoyverse() = viewModelScope.launch {
        if (!ask("Confirmar eliminación", "¿Está seguro de que desea BORRAR?\n\nEsta acción no se puede deshacer.", "Borrar", danger = true)) return@launch
        val p = needSaved() ?: return@launch
        if (p.code.isEmpty()) {
            info("Borrar", "Falta el código interno.")
            return@launch
        }
        val a = api()
        val res = net("Consultando Loyverse…") { Res(a.lookup(p.code)) } ?: return@launch
        val f = res.v ?: run {
            info("Borrar", "CÓDIGO: ${p.code}\n\nEste producto NO está registrado en Loyverse.\nUsa el botón AÑADIR para crearlo.")
            return@launch
        }
        val n = a.variantCount(f)
        if (n > 1) {
            if (!ask("Borrar variante", "Se eliminará SOLO esta variante de Loyverse:\n\nPRODUCTO: ${a.itemName(f)}\nVARIANTE: ${a.optionOf(f)}\nCÓDIGO: ${p.code}\n\nLas demás variantes se mantienen. ¿Continuar?", "Eliminar variante", danger = true)) return@launch
            net("Eliminando variante…") { a.deleteVariant(f, p.code) } ?: return@launch
            setLyv(listOf(p), LyvState.DELETED)
            addLog("Variante eliminada de Loyverse: ${p.code}")
            info("Borrar", "Variante eliminada de Loyverse:\n\nPRODUCTO: ${a.itemName(f)}\nVARIANTE: ${a.optionOf(f)}")
        } else {
            if (!ask("Borrar producto", "Se eliminará permanentemente de Loyverse:\n\n${a.itemName(f)}\nCÓDIGO: ${p.code}", "Eliminar", danger = true)) return@launch
            net("Eliminando…") { a.deleteItem(f) } ?: return@launch
            setLyv(listOf(p), LyvState.DELETED)
            addLog("Producto eliminado de Loyverse: ${p.code}")
            info("Borrar", "Producto eliminado de Loyverse:\n\n${a.itemName(f)}")
        }
    }

    fun inventario() = viewModelScope.launch {
        val p = needSaved() ?: return@launch
        if (p.code.isEmpty()) {
            info("Inventario", "Esta ficha no tiene SKU.")
            return@launch
        }
        val a = api()
        val inf: InventoryInfo = net("Consultando inventario…") { a.inventory(p.code) } ?: return@launch
        val d = CompletableDeferred<Pair<Double, Double>?>()
        invDialog = InvSpec("${a.itemName(inf.found)}  ·  ${p.code}", inf.stock, inf.minimo) { d.complete(it) }
        val v = d.await() ?: return@launch
        val aviso = net("Actualizando inventario…") { a.setInventory(inf, v.first, v.second) ?: "" } ?: return@launch
        setLyv(listOf(p), LyvState.INV)
        addLog("Inventario ${p.code}: ${Calc.fmt(v.first)} (mín. ${Calc.fmt(v.second)})")
        if (aviso.isNotEmpty()) info("Aviso", aviso)
        else info("Inventario actualizado", "CÓDIGO: ${p.code}\nCANTIDAD EXISTENTE: ${Calc.fmt(v.first)}\nCANTIDAD MÍNIMA: ${Calc.fmt(v.second)}")
    }

    // ------------------------------------------------------------------ impresión
    /** Botón único «Imprimir etiqueta»: usa el método guardado o pregunta cuál usar. */
    fun imprimirEtiqueta(activity: Activity) {
        val p = draft()
        if (p.code.isEmpty()) {
            infoNow("Imprimir", "La fila no tiene código interno: guárdala primero.")
            return
        }
        val m = settings.print.metodo
        if (m == Metodo.ASK || !metodoDisponible(activity, m)) printDialog = true
        else imprimirCon(activity, m)
    }

    fun metodoDisponible(ctx: android.content.Context, m: String): Boolean = when (m) {
        Metodo.SUNMI -> SunmiPrinter.available()
        Metodo.USB -> UsbEscPos.disponible(ctx)
        Metodo.BRIDGE -> PrintBridge.instalada(ctx, settings.print.bridgePaquete)
        Metodo.ANDROID -> true
        else -> false
    }

    /** Vista previa exacta de lo que se manda a la impresora térmica. */
    fun tiraEtiquetas(ctx: android.content.Context): Bitmap {
        val s = settings
        return LabelPrint.compose(ctx, s.label, draft(), s.gn, s.iva, s.print)
    }

    fun imprimirCon(activity: Activity, metodo: String, recordar: Boolean = false) {
        if (recordar) updateSettings { it.copy(print = it.print.copy(metodo = metodo)) }
        val p = draft()
        val s = settings
        val pp = s.print
        val copias = pp.copias.coerceIn(1, 99)
        when (metodo) {
            Metodo.SUNMI -> viewModelScope.launch {
                val bmp = withContext(Dispatchers.Default) { LabelPrint.compose(activity, s.label, p, s.gn, s.iva, pp) }
                var ok = true
                repeat(copias) { if (ok) ok = SunmiPrinter.print(bmp, 0) }
                if (ok) { addLog("Etiqueta ${p.code}: Sunmi interna × $copias"); say("Etiqueta enviada a la impresora interna") }
                else info("Imprimir", "La impresora interna Sunmi no respondió. Elige otro método.")
            }
            Metodo.USB -> UsbEscPos.permiso(activity) { ok ->
                if (!ok) { infoNow("Impresora USB", "No hay impresora USB conectada o no se dio el permiso."); return@permiso }
                viewModelScope.launch {
                    busy = "Imprimiendo por USB…"
                    val err = try {
                        withContext(Dispatchers.IO) {
                            UsbEscPos.print(activity, LabelPrint.compose(activity, s.label, p, s.gn, s.iva, pp), copias)
                        }
                    } finally { busy = null }
                    if (err == null) { addLog("Etiqueta ${p.code}: USB × $copias"); say("Etiqueta enviada por USB") }
                    else info("Impresora USB", err)
                }
            }
            Metodo.BRIDGE -> viewModelScope.launch {
                val bmp = withContext(Dispatchers.Default) { LabelPrint.compose(activity, s.label, p, s.gn, s.iva, pp) }
                var err: String? = null
                for (k in 0 until copias) {
                    err = PrintBridge.enviar(activity, bmp, pp.bridgePaquete, pp.bridgeServicio)
                    if (err != null) break
                }
                if (err == null) { addLog("Etiqueta ${p.code}: Print Bridge × $copias"); say("Etiqueta enviada a la app puente") }
                else info("Print Bridge", err)
            }
            else -> {
                SystemPrint.printBitmap(activity, "Etiqueta ${p.code}", LabelPrint.compose(activity, s.label, p, s.gn, s.iva, pp.copy(ajustarAncho = false, recorteMm = 0.0, avanceMm = 0.0)))
                addLog("Etiqueta ${p.code}: impresión de Android")
            }
        }
    }

    fun exportCsv(uri: Uri) = viewModelScope.launch {
        try {
            val txt = Csv.export(products, settings)
            withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { it.write(txt.toByteArray(Charsets.UTF_8)) }
                    ?: throw IllegalStateException("No se pudo abrir el archivo")
            }
            addLog("Catálogo exportado: ${products.size} filas")
            say("CSV exportado (${products.size} filas)")
        } catch (e: Exception) {
            info("Exportar CSV", "No se pudo escribir el archivo: ${e.message}")
        }
    }

    fun importCsv(uri: Uri) = viewModelScope.launch {
        val txt = try {
            withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            }
        } catch (e: Exception) {
            info("Importar CSV", "No se pudo leer el archivo: ${e.message}")
            return@launch
        }
        importText(txt)
    }

    /** "medidas" o "sin": qué lista se está importando con el selector de archivos. */
    var importarListaTipo by mutableStateOf("medidas")
    /** Ventana «Exportar CSV»: completo o con formato SIN. */
    var elegirExport by mutableStateOf(false)

    /**
     * Importa UNA lista de Configuración desde Excel (.xlsx) o CSV:
     *  · "medidas": «Códigos_Unidades_Medida.xlsx» (Código Unidad de Medida · Descripción Unidad de Medida)
     *  · "sin":     «Códigos_Productos_SIN.xlsx» (Código Producto SIN · Código Actividad CAEB · Descripción Producto SIN)
     * Reemplaza la lista completa y guarda la fecha de la actualización.
     */
    fun importarLista(uri: Uri, tipo: String) = viewModelScope.launch {
        val titulo = if (tipo == "sin") "Códigos SIN" else "Unidades"
        val hojas: List<List<List<String>>> = try {
            busy = "Leyendo el archivo…"
            withContext(Dispatchers.IO) {
                val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                // .xlsx / .xlsm son ZIP ("PK"); si no, se lee como CSV
                if (bytes.size > 1 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte())
                    Xlsx.leer(bytes.inputStream()).map { it.filas }
                else listOf(Csv.parse(bytes.toString(Charsets.UTF_8)))
            }
        } catch (e: Xlsx.FormatoNoSoportado) {
            info(titulo, e.message ?: "Formato no soportado."); return@launch
        } catch (e: Exception) {
            info(titulo, "No se pudo leer el archivo: ${e.message ?: e.javaClass.simpleName}"); return@launch
        } finally {
            busy = null
        }
        val cfg = ConfigImport.detectar(hojas)
        if (tipo == "sin") {
            val lista = cfg.sin.orEmpty()
            if (lista.isEmpty()) {
                info(titulo, "El archivo no tiene las columnas «Código Producto SIN», «Código Actividad CAEB» y «Descripción Producto SIN».")
                return@launch
            }
            if (!ask(titulo, "Se reemplazarán los ${settings.sin.size} códigos SIN actuales por los ${lista.size} del archivo.\n\n¿Estás de acuerdo?", "Reemplazar")) return@launch
            updateSettings { it.copy(sin = lista, sinFecha = ahora()) }
            val st = settings
            val faltan = products.count { it.sin.isNotBlank() && Csv.sinDe(it, st.sin) == null }
            addLog("Códigos SIN importados: ${lista.size}")
            info(titulo, "Importados ${lista.size} códigos SIN." +
                if (faltan > 0) "\n\nAviso: $faltan productos tienen una descripción SIN que no está en la lista nueva; corrígela en su ficha." else "")
        } else {
            val lista = cfg.medidas.orEmpty()
            if (lista.isEmpty()) {
                info(titulo, "El archivo no tiene las columnas «Código Unidad de Medida» y «Descripción Unidad de Medida».")
                return@launch
            }
            if (!ask(titulo, "Se reemplazarán las ${settings.medidas.size} unidades actuales por las ${lista.size} del archivo.\n\n¿Estás de acuerdo?", "Reemplazar")) return@launch
            updateSettings { it.copy(medidas = lista, unidades = lista.map { m -> m.desc }, medidasFecha = ahora()) }
            val st = settings
            val sinCodigo = products.map { it.unidad }.filter { it.isNotBlank() }.distinct().filter { Csv.codigoMedida(it, st.medidas).isEmpty() }
            addLog("Unidades importadas: ${lista.size}")
            info(titulo, "Importadas ${lista.size} unidades." +
                if (sinCodigo.isNotEmpty()) "\n\nAviso: estas unidades del catálogo no están en la lista: ${sinCodigo.joinToString(", ")}." else "")
        }
    }

    /** CSV de prueba: la cabecera completa y dos productos de ejemplo (variantes entre sí), para ver el formato. */
    fun exportarPrueba(uri: Uri) = viewModelScope.launch {
        val hoy = today()
        val g = "g-prueba"
        val base = Product(
            pos = 1, cat = "IMPLEMENTOS", tipo = "GUANTE", marca = "PENALTY", modelo = "DELTA TRAINING", mat = "LÁTEX SINTÉTICO",
            barras = "7909342696953", color = "VARIADO", talla = "P", disc = "FÚTBOL", unidad = settings.unidades.firstOrNull() ?: "PIEZAS",
            cant = 1.0, costo = 210.0, costoAct = 210.0, pond = 0.0, sin = settings.sin.firstOrNull()?.desc ?: "",
            code = "3137", fecha = hoy, creado = hoy, grupo = g
        )
        val ejemplo = listOf(base, base.copy(pos = 2, talla = "M", barras = "7909342696946", code = "3838"))
        try {
            val txt = Csv.export(ejemplo, settings)
            withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { it.write(txt.toByteArray(Charsets.UTF_8)) }
                    ?: throw IllegalStateException("No se pudo abrir el archivo")
            }
            say("CSV de prueba exportado")
        } catch (e: Exception) {
            info("CSV de prueba", "No se pudo escribir el archivo: ${e.message}")
        }
    }

    /** Catálogo para el SIN (formato plantillaCatalogo.csv, sin cabecera). */
    fun exportarSin(uri: Uri) = viewModelScope.launch {
        val r = Csv.exportSin(products, settings)
        if (r.filas == 0) {
            info("Exportar para el SIN", "Ningún producto tiene todos los datos.\n\n" + r.omitidos.take(15).joinToString("\n"))
            return@launch
        }
        try {
            withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { it.write(r.texto.toByteArray(Charsets.UTF_8)) }
                    ?: throw IllegalStateException("No se pudo abrir el archivo")
            }
        } catch (e: Exception) {
            info("Exportar para el SIN", "No se pudo escribir el archivo: ${e.message}"); return@launch
        }
        addLog("Catálogo SIN exportado: ${r.filas} filas, ${r.omitidos.size} omitidos")
        if (r.omitidos.isEmpty()) say("Exportados ${r.filas} productos para el SIN")
        else info("Exportado para el SIN", "Exportados: ${r.filas}\nOmitidos por datos incompletos: ${r.omitidos.size}\n\n" +
            r.omitidos.take(25).joinToString("\n") + if (r.omitidos.size > 25) "\n…" else "")
    }

    private suspend fun importText(txt: String) {
        importResultado(Csv.importCsv(txt) { "g-" + UUID.randomUUID().toString().take(12) }, "Importar CSV")
    }

    private suspend fun importResultado(r: Csv.ImportResult, titulo: String) {
        if (r.products.isEmpty()) {
            info(titulo, r.errores.joinToString("\n").ifEmpty { "No se encontraron productos." })
            return
        }
        if (!ask(
                "Importar catálogo",
                "Se reemplazará el catálogo actual (${products.size} productos) por ${r.products.size} productos del archivo.\n\n¿Estás de acuerdo?",
                "Reemplazar", danger = true
            )
        ) return
        withContext(Dispatchers.IO) { db.replaceAll(r.products) }
        reload()
        reloadLists()
        show(products.firstOrNull()?.id)
        addLog("Catálogo importado: ${r.products.size} productos")
        if (r.errores.isNotEmpty()) info("Importado con avisos", r.errores.take(20).joinToString("\n"))
        else say("Importados ${r.products.size} productos")
    }

    fun borrarTodo() = viewModelScope.launch {
        if (!ask("Vaciar catálogo", "Se eliminarán los ${products.size} productos de la base de datos de la app.\n\n¿Estás de acuerdo? No se puede deshacer.", "Vaciar", danger = true)) return@launch
        withContext(Dispatchers.IO) { db.clear() }
        reload()
        reloadLists()
        show(null)
        addLog("Catálogo vaciado")
    }

    // ------------------------------------------------------------------ compras y cotización
    fun byCode(code: String): Product? = if (code.isEmpty()) null else products.firstOrNull { it.code == code }

    fun itemOf(table: String, code: String?): ListItem? =
        if (code.isNullOrEmpty()) null else (if (table == Db.COMPRAS) compras else cotizacion).firstOrNull { it.code == code }

    /** Panel lateral de la ficha: añade el producto actual (guardado) a compras o a la cotización. */
    fun addCurrentTo(table: String, cant: Int) = viewModelScope.launch {
        val p = current()
        if (p == null) {
            info("Comprar / cotizar", "Esta ficha no está guardada. Guárdala primero.")
            return@launch
        }
        if (p.code.isEmpty()) {
            info("Comprar / cotizar", "Esta ficha no tiene SKU. Guárdala para generarlo.")
            return@launch
        }
        val n = cant.coerceIn(1, 99999)
        val ya = itemOf(table, p.code) != null
        withContext(Dispatchers.IO) { db.setItem(table, p.code, n) }
        reloadLists()
        val donde = if (table == Db.COMPRAS) "compras" else "la cotización"
        addLog((if (table == Db.COMPRAS) "Compras" else "Cotización") + ": $n × ${p.code}")
        say(if (ya) "Actualizado en $donde" else "Añadido a $donde")
    }

    fun setCant(table: String, code: String, cant: Int) {
        db.setItem(table, code, cant.coerceIn(1, 99999))
        reloadLists()
    }

    fun removeItem(table: String, code: String) {
        db.removeItem(table, code)
        reloadLists()
    }

    fun clearCompras() = viewModelScope.launch {
        if (compras.isEmpty()) return@launch
        if (!ask("Vaciar compras", "¿Quitar los ${compras.size} productos de la lista de compras?", "Vaciar", danger = true)) return@launch
        db.clearItems(Db.COMPRAS)
        reloadLists()
    }

    fun clearCotizacion() = viewModelScope.launch {
        if (cotizacion.isEmpty() && qCliente.isEmpty()) return@launch
        if (!ask("Vaciar cotización", "¿Quitar todos los productos y el cliente?", "Vaciar", danger = true)) return@launch
        db.clearItems(Db.COTIZACION)
        setQuoteMeta("", today())
        reloadLists()
    }

    fun setQuoteMeta(cliente: String = qCliente, fecha: String = qFecha) {
        qCliente = cliente
        qFecha = fecha
        store.saveQuoteMeta(cliente, fecha)
    }

    /** Campo «Añadir por código» de la cotización: igual que el buscador en esa pestaña. */
    fun addQuoteByCode(q0: String) {
        if (q0.isBlank()) return
        val prev = page
        page = Page.COTIZACION
        buscar(q0)
        page = prev
    }

    /** Campo «Añadir» de la lista de compras: igual que el buscador en esa pestaña. */
    fun addComprasPorBusqueda(q0: String) {
        if (q0.isBlank()) return
        val prev = page
        page = Page.COMPRAS
        buscar(q0)
        page = prev
    }

    fun addToQuote(p: Product) {
        if (p.code.isEmpty()) {
            infoNow("Cotización", "${Calc.defX(p)} no tiene SKU. Guárdalo en la ficha para generarlo.")
            return
        }
        val c = itemOf(Db.COTIZACION, p.code)
        db.setItem(Db.COTIZACION, p.code, (c?.cant ?: 0) + 1)
        reloadLists()
        say((if (c != null) "Cantidad +1: " else "Añadido: ") + Calc.nombreCot(p))
    }

    fun addToCompras(p: Product) {
        if (p.code.isEmpty()) {
            infoNow("Compras", "${Calc.defX(p)} no tiene SKU. Guárdalo en la ficha para generarlo.")
            return
        }
        val c = itemOf(Db.COMPRAS, p.code)
        db.setItem(Db.COMPRAS, p.code, (c?.cant ?: 0) + 1)
        reloadLists()
        say((if (c != null) "Cantidad +1: " else "Añadido a compras: ") + Calc.nombreCorto(p))
    }

    /**
     * Renglones de la cotización: precio con el GN y la ponderación DE LA COTIZACIÓN (no los del catálogo),
     * multiplicado por las piezas de la unidad de venta (pieza, par, docena…).
     */
    fun quoteRows(): List<QuoteRow> = cotizacion.mapNotNull { it ->
        val p = byCode(it.code) ?: return@mapNotNull null
        val pieza = Calc.precioCon(p, qGn, settings.iva, qPond)
        val u = pieza?.let { v -> v * UnidadesVenta.factor(it.unidad) }
        QuoteRow(p.code, Calc.nombreCot(p), it.cant, u, u?.let { v -> v * it.cant }, it.unidad)
    }

    fun setQuoteOpts(gn: Double = qGn, pond: Boolean = qPond) {
        qGn = gn.coerceAtLeast(GN_MINIMO)
        qPond = pond
        store.saveQuoteOpts(qGn, qPond)
    }

    fun setUnidad(code: String, unidad: String) {
        db.setUnidad(Db.COTIZACION, code, unidad)
        reloadLists()
    }

    fun quoteTotal(rows: List<QuoteRow> = quoteRows()): Double = rows.sumOf { it.subtotal ?: 0.0 }

    fun buyRows(): List<BuyRow> = compras.mapNotNull { it ->
        val p = byCode(it.code) ?: return@mapNotNull null
        BuyRow(Calc.nombreCorto(p), Calc.modeloT(p), it.cant, p.barras, p.code)
    }

    fun listaTexto(): String =
        "Lista de compras — " + Documents.fechaDmy(today()) + "\n" + buyRows().joinToString("\n") { "• ${it.cant} × ${it.nombre} ${it.modelo}".trimEnd() + if (it.barras.isNotEmpty()) " [${it.barras}]" else "" }

    fun empresa(): Empresa = settings.let { Empresa(it.empresaNombre, it.empresaDir, logoPapel, it.empresaPago, it.empresaValidez, it.empresaFactura) }

    /**
     * Añade a compras los productos de UNA categoría cuya existencia en Loyverse es menor que "minimo".
     * Cantidad sugerida = "reponerHasta" − existencia. Solo se consultan las existencias de esa categoría.
     */
    fun sugerirBajoMinimo(categoria: String, minimo: Double, reponerHasta: Double) = viewModelScope.launch {
        val lista = products.filter { it.code.isNotEmpty() && it.cat.equals(categoria, true) }
        if (lista.isEmpty()) {
            info("Bajo el mínimo", "No hay productos con código interno en la categoría $categoria.")
            return@launch
        }
        val niveles = net("Leyendo existencias de $categoria (${lista.size} productos)…") { api().stockFor(lista.map { it.code }) } ?: return@launch
        var k = 0
        var actualizados = 0
        val fuera = lista.count { it.code !in niveles }
        withContext(Dispatchers.IO) {
            for (p in lista) {
                val st = niveles[p.code] ?: continue
                if (st >= minimo) continue
                val falta = ceil(reponerHasta - st).toInt()
                if (falta <= 0) continue
                if (compras.any { it.code == p.code }) actualizados++ else k++
                db.setItem(Db.COMPRAS, p.code, falta)
            }
        }
        reloadLists()
        addLog("Compras $categoria: $k añadidos, $actualizados actualizados (mínimo ${Calc.fmt(minimo)})")
        info(
            "Bajo el mínimo · $categoria",
            "Productos revisados: ${lista.size}\nAñadidos a compras: $k\nCantidad actualizada: $actualizados" +
                (if (fuera > 0) "\nNo están en Loyverse: $fuera" else "") +
                "\n\nRegla: existencia menor que ${Calc.fmt(minimo)} → pedir hasta completar ${Calc.fmt(reponerHasta)}."
        )
    }

    private suspend fun pdf(make: () -> java.io.File): java.io.File? = try {
        busy = "Generando PDF…"
        withContext(Dispatchers.Default) { make() }
    } catch (e: Exception) {
        info("PDF", "No se pudo generar el PDF: ${e.message ?: e.javaClass.simpleName}")
        null
    } finally {
        busy = null
    }

    private fun quotePdfFile(): java.io.File {
        val rows = quoteRows()
        return Documents.quotePdf(getApplication<Application>(), empresa(), qCliente, qFecha, rows, quoteTotal(rows)) { Calc.money(it) }
    }

    private fun comprasPdfFile(): java.io.File = Documents.comprasPdf(getApplication<Application>(), settings.empresaNombre, today(), buyRows())

    fun imprimirCotizacion(activity: Activity) = viewModelScope.launch {
        if (cotizacion.isEmpty()) { info("Cotización", "Añade al menos un producto."); return@launch }
        val f = pdf { quotePdfFile() } ?: return@launch
        Documents.printPdf(activity, f, "Cotización")
        registrarCopia(Db.COTIZACION, "impresa")
        addLog("Cotización enviada a imprimir")
    }

    fun compartirCotizacion(activity: Activity) = viewModelScope.launch {
        if (cotizacion.isEmpty()) { info("Cotización", "Añade al menos un producto."); return@launch }
        val f = pdf { quotePdfFile() } ?: return@launch
        Documents.sharePdf(activity, f, "Cotización " + qCliente.ifBlank { "" }.trim())
        registrarCopia(Db.COTIZACION, "compartida (PDF)")
    }

    /** Comparte el texto de la cotización (WhatsApp, correo…). */
    fun compartirCotizacionTexto(activity: Activity) {
        if (cotizacion.isEmpty()) { infoNow("Cotización", "Añade al menos un producto."); return }
        Documents.shareText(activity, cotizacionTexto(), "Cotización " + qCliente.trim())
        registrarCopia(Db.COTIZACION, "compartida (texto)")
    }

    fun ticketCotizacion() = viewModelScope.launch {
        if (cotizacion.isEmpty()) { info("Cotización", "Añade al menos un producto."); return@launch }
        val rows = quoteRows()
        val bmp = withContext(Dispatchers.Default) { Documents.quoteTicket(empresa(), qCliente, qFecha, rows, quoteTotal(rows)) { Calc.money(it) } }
        if (SunmiPrinter.print(bmp)) { addLog("Cotización impresa en la Sunmi"); registrarCopia(Db.COTIZACION, "ticket"); say("Ticket enviado a la impresora") }
        else info("Imprimir", "La impresora Sunmi no respondió.")
    }

    fun imprimirCompras(activity: Activity) = viewModelScope.launch {
        if (compras.isEmpty()) { info("Compras", "La lista está vacía."); return@launch }
        val f = pdf { comprasPdfFile() } ?: return@launch
        Documents.printPdf(activity, f, "Lista de compras")
        registrarCopia(Db.COMPRAS, "impresa")
        addLog("Lista de compras enviada a imprimir")
    }

    fun compartirCompras(activity: Activity, comoPdf: Boolean) = viewModelScope.launch {
        if (compras.isEmpty()) { info("Compras", "La lista está vacía."); return@launch }
        if (comoPdf) {
            val f = pdf { comprasPdfFile() } ?: return@launch
            Documents.sharePdf(activity, f, "Lista de compras")
        } else Documents.shareText(activity, listaTexto(), "Lista de compras")
        registrarCopia(Db.COMPRAS, if (comoPdf) "compartida (PDF)" else "compartida (texto)")
    }

    fun ticketCompras() = viewModelScope.launch {
        if (compras.isEmpty()) { info("Compras", "La lista está vacía."); return@launch }
        val bmp = withContext(Dispatchers.Default) { Documents.comprasTicket(settings.empresaNombre, today(), buyRows()) }
        if (SunmiPrinter.print(bmp)) { addLog("Lista de compras impresa en la Sunmi"); registrarCopia(Db.COMPRAS, "ticket"); say("Ticket enviado a la impresora") }
        else info("Imprimir", "La impresora Sunmi no respondió.")
    }

    // ------------------------------------------------------------------ versión
    val version: String = try {
        @Suppress("DEPRECATION")
        getApplication<Application>().let { a -> a.packageManager.getPackageInfo(a.packageName, 0).versionName } ?: "?"
    } catch (e: Exception) { "?" }

    // ------------------------------------------------------------------ conexiones Loyverse (cuentas y tiendas)
    /** Primera vez: crea la conexión «Principal» con el token, la tienda y las categorías que ya había. */
    private fun asegurarConexiones() {
        val s = settings
        if (s.conexiones.isNotEmpty() && s.conexiones.any { it.id == s.conActiva }) return
        val t = Tienda(nuevoId(), "Tienda principal", s.storeId, s.cats)
        val cx = Conexion(nuevoId(), "Principal", s.token, listOf(t))
        settings = s.copy(conexiones = listOf(cx), conActiva = cx.id, tiendaActiva = t.id)
        store.save(settings)
    }

    private fun nuevoId(): String = UUID.randomUUID().toString().take(8)

    fun conexionActiva(): Conexion? = settings.conexiones.firstOrNull { it.id == settings.conActiva }
    fun tiendaActiva(): Tienda? = conexionActiva()?.tiendas?.firstOrNull { it.id == settings.tiendaActiva }

    /** token, storeId y cats de Settings son la conexión/tienda activa: se copian a la lista al cambiar. */
    private fun sincronizarConexion(s: Settings): Settings {
        if (s.conexiones.isEmpty()) return s
        return s.copy(conexiones = s.conexiones.map { cx ->
            if (cx.id != s.conActiva) cx
            else cx.copy(token = s.token, tiendas = cx.tiendas.map { t -> if (t.id != s.tiendaActiva) t else t.copy(storeId = s.storeId, cats = s.cats) })
        })
    }

    fun activarTienda(conId: String, tiendaId: String) {
        val cx = settings.conexiones.firstOrNull { it.id == conId } ?: return
        val t = cx.tiendas.firstOrNull { it.id == tiendaId } ?: cx.tiendas.firstOrNull() ?: return
        updateSettings { it.copy(conActiva = cx.id, tiendaActiva = t.id, token = cx.token, storeId = t.storeId, cats = t.cats) }
        LoyverseApi.olvidarIndice()
        addLog("Conexión activa: ${cx.nombre} · ${t.nombre}")
        say("Usando ${cx.nombre} · ${t.nombre}")
    }

    fun agregarConexion(nombre: String) {
        val t = Tienda(nuevoId(), "Tienda principal", "", settings.cats)
        val cx = Conexion(nuevoId(), nombre.ifBlank { "Conexión ${settings.conexiones.size + 1}" }, "", listOf(t))
        updateSettings { it.copy(conexiones = it.conexiones + cx) }
        activarTienda(cx.id, t.id)
    }

    fun agregarTienda(nombre: String) {
        val cx = conexionActiva() ?: return
        val t = Tienda(nuevoId(), nombre.ifBlank { "Tienda ${cx.tiendas.size + 1}" }, "", settings.cats)
        updateSettings { st -> st.copy(conexiones = st.conexiones.map { if (it.id == cx.id) it.copy(tiendas = it.tiendas + t) else it }) }
        activarTienda(cx.id, t.id)
    }

    fun renombrarConexion(nombre: String) {
        val id = settings.conActiva
        updateSettings { st -> st.copy(conexiones = st.conexiones.map { if (it.id == id) it.copy(nombre = nombre) else it }) }
    }

    fun renombrarTienda(nombre: String) {
        val cid = settings.conActiva
        val tid = settings.tiendaActiva
        updateSettings { st -> st.copy(conexiones = st.conexiones.map { cx -> if (cx.id != cid) cx else cx.copy(tiendas = cx.tiendas.map { if (it.id == tid) it.copy(nombre = nombre) else it }) }) }
    }

    fun eliminarConexion(conId: String) = viewModelScope.launch {
        val cx = settings.conexiones.firstOrNull { it.id == conId } ?: return@launch
        if (settings.conexiones.size <= 1) { info("Conexiones", "Debe quedar al menos una conexión."); return@launch }
        if (!ask("Eliminar conexión", "¿Eliminar la conexión «${cx.nombre}» y sus tiendas de esta app? No se borra nada en Loyverse.", "Eliminar", danger = true)) return@launch
        val resto = settings.conexiones.filter { it.id != conId }
        updateSettings { it.copy(conexiones = resto) }
        if (settings.conActiva == conId) activarTienda(resto.first().id, resto.first().tiendas.firstOrNull()?.id ?: "")
    }

    fun eliminarTienda(tiendaId: String) = viewModelScope.launch {
        val cx = conexionActiva() ?: return@launch
        if (cx.tiendas.size <= 1) { info("Tiendas", "La conexión debe tener al menos una tienda."); return@launch }
        val t = cx.tiendas.firstOrNull { it.id == tiendaId } ?: return@launch
        if (!ask("Eliminar tienda", "¿Quitar la tienda «${t.nombre}» de esta conexión?", "Eliminar", danger = true)) return@launch
        updateSettings { st -> st.copy(conexiones = st.conexiones.map { if (it.id == cx.id) it.copy(tiendas = it.tiendas.filter { x -> x.id != tiendaId }) else it }) }
        if (settings.tiendaActiva == tiendaId) activarTienda(cx.id, cx.tiendas.first { it.id != tiendaId }.id)
    }

    // ------------------------------------------------------------------ compras: precio por mayor editable
    var verPreciosCompra by mutableStateOf(false)

    /** Cambia el precio por mayor (costo de la presentación) desde la lista de compras, con confirmación. */
    fun guardarPrecioMayor(code: String, nuevo: Double) = viewModelScope.launch {
        val p = byCode(code) ?: return@launch
        val s = settings
        if (p.costo != null && Math.abs(p.costo - nuevo) < 1e-9) return@launch
        if (!ask("Nuevo precio por mayor", "${ref(p)}\n\nPrecio por mayor: ${Calc.fmt(p.costo)} → ${Calc.fmt(nuevo)} Bs.\n\n¿Guardarlo como nuevo precio?" +
                if (LyvState.enLoyverse(p.lyv)) "\n\nQuedará pendiente de actualizar en Loyverse." else "", "Guardar")) {
            reload()
            return@launch
        }
        val cant = p.cant ?: 1.0
        val unit = nuevo / cant
        val momento = ahora()
        val q = p.copy(costo = nuevo, costoAnt = p.costoAct, costoAct = unit, fecha = momento,
            lyv = if (LyvState.enLoyverse(p.lyv)) LyvState.PEND else p.lyv)
        withContext(Dispatchers.IO) {
            db.save(q)
            db.addPrice(q.id, PriceEntry(momento, q.code, q.costo, q.cant, q.pond, s.gn, s.iva, Calc.precioIVA(q, s.gn, s.iva)))
        }
        DebugLog.log(DebugLog.Tipo.DB, "Precio por mayor ${q.code}: ${Calc.fmt(p.costo)} → ${Calc.fmt(nuevo)}")
        reload()
        if (curId == q.id) show(q.id)
        addLog("Precio por mayor actualizado · ${ref(q)}")
        say("Precio guardado" + if (LyvState.enLoyverse(p.lyv)) " · pendiente de subir" else "")
    }

    // ------------------------------------------------------------------ copias con fecha (compras y cotización)
    var docsVer by mutableStateOf<String?>(null)
    /** Cambia cada vez que se guarda o borra una copia: las listas de copias se vuelven a leer. */
    var docsRev by mutableStateOf(0)

    private fun copiaCompras(accion: String) {
        val texto = listaTexto()
        val total = compras.sumOf { it.cant.toDouble() }
        db.addDoc(Db.COMPRAS, ahora(), accion, "Lista de compras · ${compras.size} productos", texto, total)
        docsRev++
        DebugLog.log(DebugLog.Tipo.DB, "Copia de compras guardada ($accion)")
    }

    /** Texto de la cotización (para copiar y para la copia guardada). */
    fun cotizacionTexto(): String {
        val rows = quoteRows()
        return "COTIZACIÓN — ${qCliente.ifBlank { "sin cliente" }} — ${Documents.fechaDmy(qFecha)}\n" +
            rows.mapIndexed { i, r -> "${i + 1}. CÓDIGO ${r.code} · ${r.nombre} · ${r.cant} ${r.unidad.lowercase()} × ${Calc.money(r.unit)} = ${Calc.money(r.subtotal)}" }.joinToString("\n") +
            "\nTOTAL Bs. ${Calc.money(quoteTotal(rows))}"
    }

    private fun copiaCotizacion(accion: String) {
        val rows = quoteRows()
        val texto = cotizacionTexto() + "\n(GN ${Calc.fmt(qGn)} % · ponderación ${if (qPond) "sí" else "no"})"
        db.addDoc(Db.COTIZACION, ahora(), accion, "Cotización · ${qCliente.ifBlank { "sin cliente" }}", texto, quoteTotal(rows))
        docsRev++
        DebugLog.log(DebugLog.Tipo.DB, "Copia de cotización guardada ($accion)")
    }

    fun guardarCopia(tipo: String) {
        if (tipo == Db.COMPRAS) { if (compras.isEmpty()) return say("La lista está vacía"); copiaCompras("guardada") }
        else { if (cotizacion.isEmpty()) return say("La cotización está vacía"); copiaCotizacion("guardada") }
        say("Copia guardada con fecha")
    }

    fun registrarCopia(tipo: String, accion: String) {
        if (tipo == Db.COMPRAS) copiaCompras(accion) else copiaCotizacion(accion)
    }

    fun documentos(tipo: String, desde: String = "", hasta: String = ""): List<Db.Documento> = db.docs(tipo, desde, hasta)
    fun borrarDocumento(id: Long) { db.deleteDoc(id); docsRev++ }

    // ------------------------------------------------------------------ enviar la ficha por QR
    /**
     * Texto del QR: solo lo que se escribe en la ficha (sin GN, ponderación, estado de Loyverse ni historial).
     * Devuelve null si la ficha está vacía.
     */
    fun qrFicha(): String? {
        val f = form
        val o = org.json.JSONObject()
        fun put(k: String, v: String) { if (v.isNotBlank()) o.put(k, v.trim()) }
        put("cat", f.cat); put("tipo", f.tipo); put("marca", f.marca); put("modelo", f.modelo); put("mat", f.mat)
        put("barras", f.barras); put("color", f.color); put("talla", f.talla); put("disc", f.disc); put("unidad", f.unidad)
        put("cant", f.cant); put("costo", f.costo); put("sku", f.code); put("sin", f.sin); put("img", f.img)
        if (o.length() == 0) return null
        return QR_PREFIJO + o.toString()
    }

    /** Recibe una ficha leída por QR desde otro equipo: la abre como ficha NUEVA (no guarda nada solo). */
    fun recibirQr(texto: String) = viewModelScope.launch {
        if (!texto.startsWith(QR_PREFIJO)) {
            info("QR", "Ese código no es una ficha de esta app.")
            return@launch
        }
        val o = try { org.json.JSONObject(texto.removePrefix(QR_PREFIJO)) } catch (e: Exception) {
            info("QR", "El QR está dañado o incompleto.")
            return@launch
        }
        if (!irA(null)) return@launch
        fun g(k: String) = o.optString(k, "")
        var sku = g("sku")
        var aviso = ""
        if (sku.isNotEmpty() && products.any { it.code == sku }) {
            aviso = "\n\nEl SKU $sku ya existe en este equipo: se dejó vacío para generar uno nuevo."
            sku = ""
        }
        form = FormState(
            cat = g("cat"), tipo = g("tipo"), marca = g("marca"), modelo = g("modelo"), mat = g("mat"), barras = g("barras"),
            color = g("color"), talla = g("talla"), disc = g("disc"), unidad = g("unidad"), cant = g("cant"), costo = g("costo"),
            code = sku, sin = g("sin"), img = g("img")
        )
        page = Page.FICHA
        DebugLog.log(DebugLog.Tipo.UI, "Ficha recibida por QR (${o.length()} campos)")
        info("Ficha recibida", "Se cargaron ${o.length()} campos en una ficha nueva. Revisa y pulsa «Guardar».$aviso")
    }

    /**
     * «Icono en azul»: Android no deja que una app cambie su propio icono por una imagen cualquiera,
     * así que se crea un ACCESO DIRECTO en la pantalla de inicio con el logo en azul PlayStation (#0070D1).
     */
    fun crearAccesoLogo() {
        val ctx = getApplication<Application>()
        val l = logo ?: return say("Primero sube el logo")
        if (!androidx.core.content.pm.ShortcutManagerCompat.isRequestPinShortcutSupported(ctx)) {
            infoNow("Icono", "Este lanzador no permite crear accesos directos.")
            return
        }
        val n = 256
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val cv = android.graphics.Canvas(bmp)
        cv.drawCircle(n / 2f, n / 2f, n / 2f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
        val azul = tenir(l, android.graphics.Color.rgb(0, 112, 209))
        val lado = n * 0.62f
        val sc = lado / maxOf(azul.width, azul.height)
        val w = azul.width * sc
        val h = azul.height * sc
        cv.drawBitmap(azul, null, android.graphics.RectF((n - w) / 2, (n - h) / 2, (n + w) / 2, (n + h) / 2), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        val intent = android.content.Intent(ctx, com.catalogo.loyverse.MainActivity::class.java).setAction(android.content.Intent.ACTION_MAIN)
        val info = androidx.core.content.pm.ShortcutInfoCompat.Builder(ctx, "logo")
            .setShortLabel(settings.empresaNombre.ifBlank { "Catálogo" }.take(24))
            .setIcon(androidx.core.graphics.drawable.IconCompat.createWithBitmap(bmp))
            .setIntent(intent)
            .build()
        androidx.core.content.pm.ShortcutManagerCompat.requestPinShortcut(ctx, info, null)
        DebugLog.log(DebugLog.Tipo.UI, "Acceso directo con el logo solicitado")
        say("Confirma en la pantalla para añadir el icono")
    }

    // ------------------------------------------------------------------ logo
    private fun loadLogo() {
        val path = settings.logoPath
        val b = if (path.isNotEmpty() && File(path).exists()) BitmapFactory.decodeFile(path) else null
        logo = b
        logoClaro = b != null && esClaro(b)
        logoPapel = if (b != null && logoClaro) tenir(b, android.graphics.Color.BLACK) else b
    }

    /** ¿El logo es mayormente claro (blanco/gris claro)? Se miran solo los píxeles visibles. */
    private fun esClaro(b: Bitmap): Boolean {
        val paso = maxOf(1, maxOf(b.width, b.height) / 96)
        var suma = 0.0
        var n = 0
        var y = 0
        while (y < b.height) {
            var x = 0
            while (x < b.width) {
                val c = b.getPixel(x, y)
                if ((c ushr 24) > 64) {
                    suma += 0.299 * ((c shr 16) and 0xFF) + 0.587 * ((c shr 8) and 0xFF) + 0.114 * (c and 0xFF)
                    n++
                }
                x += paso
            }
            y += paso
        }
        return n > 0 && suma / n > 185
    }

    /** Copia del logo con todos los píxeles visibles de un solo color (conserva la transparencia). */
    private fun tenir(b: Bitmap, color: Int): Bitmap {
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN)
        }
        c.drawBitmap(b, 0f, 0f, paint)
        return out
    }

    fun setLogo(uri: Uri?) = viewModelScope.launch {
        if (uri == null) {
            updateSettings { it.copy(logoPath = "") }
            logo = null
            logoPapel = null
            logoClaro = false
            return@launch
        }
        try {
            val path = withContext(Dispatchers.IO) {
                val app = getApplication<Application>()
                val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("La imagen no se pudo leer")
                val mime = app.contentResolver.getType(uri) ?: ""
                val esSvg = mime.contains("svg") || (uri.lastPathSegment ?: "").lowercase(Locale.ROOT).endsWith(".svg") ||
                    String(bytes, 0, minOf(bytes.size, 400), Charsets.UTF_8).contains("<svg")
                val bmp = if (esSvg) svgToBitmap(bytes) else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: throw IllegalStateException("La imagen no se pudo leer")
                val max = 512
                val sc = minOf(1f, max.toFloat() / maxOf(bmp.width, bmp.height))
                val out = if (sc < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * sc).toInt(), (bmp.height * sc).toInt(), true) else bmp
                val f = File(app.filesDir, "logo.png")
                FileOutputStream(f).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
                f.absolutePath
            }
            updateSettings { it.copy(logoPath = path) }
            loadLogo()
            say("Logo actualizado")
        } catch (e: Exception) {
            info("Logo", "No se pudo usar la imagen: ${e.message}")
        }
    }

    /** Convierte el logo SVG en imagen (máx. 1024 px) para mostrarlo, imprimirlo y ponerlo en el PDF. */
    private fun svgToBitmap(bytes: ByteArray): Bitmap {
        val svg = com.caverock.androidsvg.SVG.getFromInputStream(bytes.inputStream())
        var w = svg.documentWidth
        var h = svg.documentHeight
        val vb = svg.documentViewBox
        if ((w <= 0f || h <= 0f) && vb != null) { w = vb.width(); h = vb.height() }
        if (w <= 0f || h <= 0f) { w = 512f; h = 512f }
        val sc = 1024f / maxOf(w, h)
        val bw = maxOf(1, (w * sc).toInt())
        val bh = maxOf(1, (h * sc).toInt())
        if (vb == null) svg.setDocumentViewBox(0f, 0f, w, h)
        svg.setDocumentWidth(bw.toFloat())
        svg.setDocumentHeight(bh.toFloat())
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        svg.renderToCanvas(android.graphics.Canvas(bmp))
        return bmp
    }
}
