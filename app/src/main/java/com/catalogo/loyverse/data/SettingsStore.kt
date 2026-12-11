package com.catalogo.loyverse.data

import android.content.Context
import com.catalogo.loyverse.core.Category
import com.catalogo.loyverse.core.Conexion
import com.catalogo.loyverse.core.Tienda
import com.catalogo.loyverse.core.GN_MINIMO
import com.catalogo.loyverse.core.Defaults
import com.catalogo.loyverse.core.LabelDesign
import com.catalogo.loyverse.core.LabelElement
import com.catalogo.loyverse.core.PrintParams
import com.catalogo.loyverse.core.Settings
import com.catalogo.loyverse.core.SinCode
import com.catalogo.loyverse.core.Medida
import com.catalogo.loyverse.core.Visibility
import org.json.JSONArray
import org.json.JSONObject

/** Guarda la configuración como JSON en las preferencias privadas de la app (no se respalda en la nube). */
class SettingsStore(private val context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("config", Context.MODE_PRIVATE)

    fun load(): Settings {
        val raw = prefs.getString("settings", null)
        val base = defaults()
        if (raw.isNullOrEmpty()) return base
        return try {
            sinDatosDeFabrica(fromJson(JSONObject(raw), base))
        } catch (e: Exception) {
            base
        }
    }

    fun save(s: Settings) {
        prefs.edit().putString("settings", toJson(s).toString()).apply()
    }

    /** GN y ponderación propios de la cotización (no cambian los precios del catálogo). */
    fun quoteOpts(def: Double): Pair<Double, Boolean> =
        Pair(prefs.getFloat("q_gn", def.toFloat()).toDouble().coerceAtLeast(GN_MINIMO), prefs.getBoolean("q_pond", true))

    fun saveQuoteOpts(gn: Double, pond: Boolean) {
        prefs.edit().putFloat("q_gn", gn.toFloat()).putBoolean("q_pond", pond).apply()
    }

    /** Cliente y fecha de la cotización en curso. */
    fun quoteMeta(): Pair<String, String> = Pair(prefs.getString("q_cliente", "") ?: "", prefs.getString("q_fecha", "") ?: "")

    fun saveQuoteMeta(cliente: String, fecha: String) {
        prefs.edit().putString("q_cliente", cliente).putString("q_fecha", fecha).apply()
    }

    /**
     * Valores iniciales: sin unidades ni códigos SIN. Se cargan desde Configuración → Listas con
     * «Códigos_Unidades_Medida.xlsx» y «Códigos_Productos_SIN.xlsx».
     */
    fun defaults(): Settings = Settings()

    // Huellas (String.hashCode) de las listas que antes venían de fábrica: si siguen intactas y
    // nunca se importó un archivo, se borran para que solo queden los datos importados.
    private val SIN_DE_FABRICA = -242230249
    private val UNIDADES_DE_FABRICA = -1852693726
    private val MEDIDAS_DE_FABRICA = 242948718

    private fun sinDatosDeFabrica(s: Settings): Settings {
        var r = s
        if (r.sinFecha.isEmpty() && r.sin.joinToString("\n") { it.desc }.hashCode() == SIN_DE_FABRICA) r = r.copy(sin = emptyList())
        if (r.medidasFecha.isEmpty() && r.medidas.joinToString("\n") { it.code + "=" + it.desc }.hashCode() == MEDIDAS_DE_FABRICA) r = r.copy(medidas = emptyList())
        if (r.medidasFecha.isEmpty() && r.unidades.joinToString("\n").hashCode() == UNIDADES_DE_FABRICA) r = r.copy(unidades = emptyList())
        // las unidades de la ficha son las de la tabla de unidades (con su código del SIN)
        if (r.medidas.isNotEmpty()) r = r.copy(unidades = r.medidas.map { it.desc })
        return r
    }

    private fun medidasFromJson(a: JSONArray): List<Medida> = (0 until a.length()).map { i ->
        val x = a.getJSONObject(i)
        Medida(x.optString("code"), x.optString("desc"))
    }

    private fun strList(a: JSONArray): List<String> = (0 until a.length()).map { a.optString(it) }
    private fun dblList(a: JSONArray): List<Double> = (0 until a.length()).map { a.optDouble(it, 0.0) }

    private fun toJson(s: Settings): JSONObject = JSONObject().apply {
        put("gn", s.gn); put("iva", s.iva)
        put("gns", JSONArray(s.gns)); put("ponds", JSONArray(s.ponds))
        put("cats", catsToJson(s.cats))
        put("conexiones", JSONArray().apply {
            s.conexiones.forEach { cx ->
                put(JSONObject().put("id", cx.id).put("nombre", cx.nombre).put("token", cx.token).put("tiendas", JSONArray().apply {
                    cx.tiendas.forEach { t -> put(JSONObject().put("id", t.id).put("nombre", t.nombre).put("storeId", t.storeId).put("cats", catsToJson(t.cats))) }
                }))
            }
        })
        put("conActiva", s.conActiva); put("tiendaActiva", s.tiendaActiva)
        put("tallas", JSONArray(s.tallas)); put("disc", JSONArray(s.disc)); put("unidades", JSONArray(s.unidades))
        put("sin", JSONArray().apply { s.sin.forEach { put(JSONObject().put("desc", it.desc).put("sin", it.sin).put("caeb", it.caeb)) } })
        put("medidas", JSONArray().apply { s.medidas.forEach { put(JSONObject().put("code", it.code).put("desc", it.desc)) } })
        put("uiScale", s.uiScale)
        put("sinFecha", s.sinFecha); put("medidasFecha", s.medidasFecha)
        put("label", labelToJson(s.label))
        put("empresaNombre", s.empresaNombre); put("empresaDir", s.empresaDir); put("logoPath", s.logoPath)
        put("empresaPago", s.empresaPago); put("empresaValidez", s.empresaValidez); put("empresaFactura", s.empresaFactura)
        put("fontScale2", s.fontScale)
        put("token", s.token); put("storeId", s.storeId)
        put("dark", s.dark); put("font", s.font); put("csvSep", s.csvSep)
        put("print", printToJson(s.print))
    }

    private fun fromJson(o: JSONObject, d: Settings): Settings = Settings(
        gn = o.optDouble("gn", d.gn).let { if (it.isNaN()) d.gn else it.coerceAtLeast(GN_MINIMO) },
        iva = o.optDouble("iva", d.iva),
        gns = (o.optJSONArray("gns")?.let { dblList(it) } ?: d.gns).filter { it >= GN_MINIMO }.ifEmpty { d.gns },
        ponds = o.optJSONArray("ponds")?.let { dblList(it) } ?: d.ponds,
        cats = o.optJSONArray("cats")?.let { catsFromJson(it) } ?: d.cats,
        tallas = o.optJSONArray("tallas")?.let { strList(it) } ?: d.tallas,
        disc = o.optJSONArray("disc")?.let { strList(it) } ?: d.disc,
        unidades = o.optJSONArray("unidades")?.let { strList(it) } ?: d.unidades,
        sin = o.optJSONArray("sin")?.let { a ->
            (0 until a.length()).map { i ->
                val x = a.getJSONObject(i)
                SinCode(x.optString("desc"), x.optString("sin"), x.optString("caeb"))
            }
        } ?: d.sin,
        medidas = o.optJSONArray("medidas")?.let { medidasFromJson(it) } ?: d.medidas,
        sinFecha = o.optString("sinFecha", ""),
        medidasFecha = o.optString("medidasFecha", ""),
        uiScale = o.optDouble("uiScale", d.uiScale).let { if (it.isNaN() || it < 0.7 || it > 1.3) d.uiScale else it },
        label = o.optJSONObject("label")?.let { labelFromJson(it) } ?: d.label,
        empresaNombre = o.optString("empresaNombre", d.empresaNombre),
        empresaDir = o.optString("empresaDir", d.empresaDir),
        logoPath = o.optString("logoPath", d.logoPath),
        empresaPago = o.optString("empresaPago", d.empresaPago),
        empresaValidez = o.optString("empresaValidez", d.empresaValidez),
        empresaFactura = o.optString("empresaFactura", d.empresaFactura),
        fontScale = o.optDouble("fontScale2", d.fontScale).let { if (it.isNaN() || it < 0.7 || it > 1.3) d.fontScale else it },
        token = o.optString("token", d.token),
        storeId = o.optString("storeId", d.storeId),
        dark = o.optBoolean("dark", d.dark),
        font = o.optString("font", d.font),
        csvSep = o.optString("csvSep", d.csvSep),
        print = o.optJSONObject("print")?.let { printFromJson(it) } ?: d.print,
        conexiones = o.optJSONArray("conexiones")?.let { a ->
            (0 until a.length()).mapNotNull { i ->
                val x = a.optJSONObject(i) ?: return@mapNotNull null
                val ts = x.optJSONArray("tiendas") ?: JSONArray()
                Conexion(x.optString("id"), x.optString("nombre"), x.optString("token"), (0 until ts.length()).mapNotNull { k ->
                    val t = ts.optJSONObject(k) ?: return@mapNotNull null
                    Tienda(t.optString("id"), t.optString("nombre"), t.optString("storeId"), t.optJSONArray("cats")?.let { catsFromJson(it) } ?: d.cats)
                })
            }
        } ?: emptyList(),
        conActiva = o.optString("conActiva", ""),
        tiendaActiva = o.optString("tiendaActiva", "")
    )

    companion object {
        fun catsToJson(cats: List<Category>): JSONArray = JSONArray().apply {
            cats.forEach { put(JSONObject().put("name", it.name).put("desde", it.desde).put("hasta", it.hasta).put("uuid", it.uuid)) }
        }

        fun catsFromJson(a: JSONArray): List<Category> = (0 until a.length()).map { i ->
            val x = a.getJSONObject(i)
            // versiones anteriores guardaban un "dígito": d → rango d000–d999
            val dig = x.optString("digit").toIntOrNull()
            val desde = if (x.has("desde")) x.optInt("desde") else (dig ?: 9) * 1000
            val hasta = if (x.has("hasta")) x.optInt("hasta") else desde + 999
            Category(x.optString("name"), desde.coerceIn(0, 9999), hasta.coerceIn(0, 9999), x.optString("uuid"))
        }

        fun printToJson(p: PrintParams): JSONObject = JSONObject().apply {
            put("metodo", p.metodo); put("papelMm", p.papelMm); put("imprimibleMm", p.imprimibleMm); put("puntosMm", p.puntosMm)
            put("etqAnchoMm", p.etqAnchoMm); put("etqAltoMm", p.etqAltoMm); put("columnas", p.columnas); put("filas", p.filas)
            put("sepHMm", p.sepHMm); put("sepVMm", p.sepVMm); put("margenMm", p.margenMm); put("girarAlternas", p.girarAlternas)
            put("recorteMm", p.recorteMm); put("ajustarAncho", p.ajustarAncho); put("avanceMm", p.avanceMm); put("copias", p.copias)
            put("bridgePaquete", p.bridgePaquete); put("bridgeServicio", p.bridgeServicio)
        }

        fun printFromJson(o: JSONObject): PrintParams {
            val d = PrintParams()
            fun num(k: String, def: Double, min: Double, max: Double): Double {
                val v = o.optDouble(k, def)
                return if (v.isNaN()) def else v.coerceIn(min, max)
            }
            return PrintParams(
                metodo = o.optString("metodo", d.metodo).ifEmpty { d.metodo },
                papelMm = num("papelMm", d.papelMm, 20.0, 220.0),
                imprimibleMm = num("imprimibleMm", d.imprimibleMm, 10.0, 216.0),
                puntosMm = num("puntosMm", d.puntosMm, 4.0, 24.0),
                etqAnchoMm = num("etqAnchoMm", d.etqAnchoMm, 5.0, 200.0),
                etqAltoMm = num("etqAltoMm", d.etqAltoMm, 5.0, 300.0),
                columnas = o.optInt("columnas", d.columnas).coerceIn(1, 8),
                filas = o.optInt("filas", d.filas).coerceIn(1, 20),
                sepHMm = num("sepHMm", d.sepHMm, 0.0, 50.0),
                sepVMm = num("sepVMm", d.sepVMm, 0.0, 50.0),
                margenMm = num("margenMm", d.margenMm, 0.0, 50.0),
                girarAlternas = o.optBoolean("girarAlternas", d.girarAlternas),
                recorteMm = num("recorteMm", d.recorteMm, 0.0, 20.0),
                ajustarAncho = o.optBoolean("ajustarAncho", d.ajustarAncho),
                avanceMm = num("avanceMm", d.avanceMm, 0.0, 50.0),
                copias = o.optInt("copias", d.copias).coerceIn(1, 99),
                bridgePaquete = o.optString("bridgePaquete", d.bridgePaquete).ifEmpty { d.bridgePaquete },
                bridgeServicio = o.optString("bridgeServicio", d.bridgeServicio).ifEmpty { d.bridgeServicio }
            )
        }

        fun labelToJson(l: LabelDesign): JSONObject = JSONObject().apply {
            put("shape", l.shape); put("border", l.border)
            put("elements", JSONArray().apply {
                l.elements.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id).put("name", e.name).put("type", e.type)
                            .put("x", e.x).put("y", e.y).put("w", e.w).put("h", e.h).put("rot", e.rot)
                            .put("tpl", e.tpl).put("size", e.size).put("weight", e.weight).put("align", e.align)
                            .put("font", e.font).put("upper", e.upper).put("dash", e.dash).put("wrap", e.wrap)
                            .put("fmt", e.fmt)
                            .put("vis", JSONObject().put("mode", e.vis.mode).put("field", e.vis.field).put("value", e.vis.value))
                    )
                }
            })
        }

        fun labelFromJson(o: JSONObject): LabelDesign {
            val a = o.optJSONArray("elements") ?: JSONArray()
            val els = (0 until a.length()).map { i ->
                val x = a.getJSONObject(i)
                val v = x.optJSONObject("vis")
                LabelElement(
                    id = x.optString("id", "e$i"), name = x.optString("name"), type = x.optString("type", "text"),
                    x = x.optDouble("x", 10.0), y = x.optDouble("y", 10.0), w = x.optDouble("w", 40.0), h = x.optDouble("h", 10.0),
                    rot = x.optInt("rot", 0), tpl = x.optString("tpl"), size = x.optDouble("size", 6.0),
                    weight = x.optInt("weight", 600), align = x.optString("align", "center"), font = x.optString("font", "cond"),
                    upper = x.optBoolean("upper", true), dash = x.optBoolean("dash", false), wrap = x.optBoolean("wrap", false),
                    fmt = x.optString("fmt", "CODE128"),
                    vis = if (v == null) Visibility() else Visibility(v.optString("mode", "always"), v.optString("field", "code"), v.optString("value"))
                )
            }
            return LabelDesign(o.optString("shape", "circle"), o.optString("border", "dotted"), if (els.isEmpty()) Defaults.label().elements else els)
        }
    }
}
