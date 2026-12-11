package com.catalogo.loyverse.data

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.math.BigDecimal
import java.util.zip.ZipInputStream

/**
 * Lector mínimo de libros de Excel (.xlsx / .xlsm): devuelve cada hoja como filas de texto.
 * Solo lee valores (no fórmulas): Excel guarda el último resultado calculado de cada celda.
 * Los números se devuelven sin notación científica (7909342696953, 70.5); las fechas quedan como número de serie.
 */
object Xlsx {

    class Hoja(val nombre: String, val filas: List<List<String>>)

    class FormatoNoSoportado(msg: String) : Exception(msg)

    fun leer(input: InputStream): List<Hoja> {
        val partes = HashMap<String, ByteArray>()
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val n = e.name.removePrefix("/")
                // solo el XML que hace falta (se ignoran imágenes, macros y estilos)
                if (n == "xl/workbook.xml" || n == "xl/_rels/workbook.xml.rels" || n == "xl/sharedStrings.xml" ||
                    (n.startsWith("xl/worksheets/") && n.endsWith(".xml"))
                ) partes[n] = zip.readBytes()
            }
        }
        val libro = partes["xl/workbook.xml"]
            ?: throw FormatoNoSoportado("No es un libro de Excel .xlsx / .xlsm. Si es un .xls antiguo, ábrelo en Excel y guárdalo como .xlsx.")
        val compartidos = partes["xl/sharedStrings.xml"]?.let { textosCompartidos(it) } ?: emptyList()
        val rels = partes["xl/_rels/workbook.xml.rels"]?.let { relaciones(it) } ?: emptyMap()
        val hojas = ArrayList<Hoja>()
        for ((i, h) in hojasDelLibro(libro).withIndex()) {
            val destino = rels[h.second]?.let { t -> if (t.startsWith("/")) t.removePrefix("/") else "xl/" + t.removePrefix("./") }
                ?: "xl/worksheets/sheet${i + 1}.xml"
            val datos = partes[destino] ?: continue
            hojas.add(Hoja(h.first, filas(datos, compartidos)))
        }
        return hojas
    }

    private fun parser(b: ByteArray): XmlPullParser {
        val f = XmlPullParserFactory.newInstance()
        f.isNamespaceAware = true
        return f.newPullParser().apply { setInput(ByteArrayInputStream(b), "UTF-8") }
    }

    private fun local(n: String): String = n.substringAfter(':')

    /** Espacios de nombres de la hoja de cálculo (normal y «strict»). */
    private val MAIN = setOf("http://schemas.openxmlformats.org/spreadsheetml/2006/main", "http://purl.oclc.org/ooxml/spreadsheetml/main")

    /**
     * Nombre del elemento solo si es de la hoja de cálculo: los dibujos y controles de formulario
     * traen sus propios <xdr:row>, <xdr:col>… que no son filas ni columnas de datos.
     */
    private fun nombre(p: XmlPullParser): String = if (p.namespace in MAIN || p.namespace.isNullOrEmpty()) p.name else ""

    private fun attr(p: XmlPullParser, nombre: String): String? {
        for (i in 0 until p.attributeCount) if (local(p.getAttributeName(i)) == nombre) return p.getAttributeValue(i)
        return null
    }

    /** (nombre de la hoja, id de relación) en el orden del libro. */
    private fun hojasDelLibro(b: ByteArray): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val p = parser(b)
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG && local(p.name) == "sheet") {
                out.add((attr(p, "name") ?: "Hoja") to (attr(p, "id") ?: ""))
            }
        }
        return out
    }

    private fun relaciones(b: ByteArray): Map<String, String> {
        val out = HashMap<String, String>()
        val p = parser(b)
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG && local(p.name) == "Relationship") {
                val id = attr(p, "Id"); val t = attr(p, "Target")
                if (id != null && t != null) out[id] = t
            }
        }
        return out
    }

    /** Cada <si> puede tener varios trozos <r><t>; la guía fonética <rPh> se ignora. */
    private fun textosCompartidos(b: ByteArray): List<String> {
        val out = ArrayList<String>()
        val p = parser(b)
        val sb = StringBuilder()
        var enSi = false
        var enFonetica = 0
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (nombre(p)) {
                    "si" -> { enSi = true; sb.setLength(0) }
                    "rPh" -> enFonetica++
                    "t" -> if (enSi && enFonetica == 0) sb.append(p.nextText())
                }
                XmlPullParser.END_TAG -> when (nombre(p)) {
                    "si" -> { out.add(sb.toString()); enSi = false }
                    "rPh" -> enFonetica--
                }
            }
        }
        return out
    }

    /** "C12" → índice de columna 2. */
    private fun columna(ref: String): Int {
        var n = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1) else if (ch in 'a'..'z') n = n * 26 + (ch - 'a' + 1) else break
        }
        return n - 1
    }

    fun numeroTexto(v: String): String = try {
        val d = BigDecimal(v.trim())
        // Excel guarda 17 cifras: 260.00000000000003 → 260
        val r = if (d.precision() > 15) d.round(java.math.MathContext(15)) else d
        r.stripTrailingZeros().toPlainString()
    } catch (e: Exception) {
        v
    }

    private fun filas(b: ByteArray, compartidos: List<String>): List<List<String>> {
        val out = ArrayList<List<String>>()
        val p = parser(b)
        var fila: MutableMap<Int, String>? = null
        var numFila = 0
        var col = 0
        var tipo = ""
        var valor: String? = null
        var siguienteCol = 0
        val sb = StringBuilder()
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (nombre(p)) {
                    "row" -> {
                        val r = attr(p, "r")?.toIntOrNull() ?: (numFila + 1)
                        // filas vacías intermedias: se conservan para no mover los números de fila
                        while (out.size < r - 1) out.add(emptyList())
                        numFila = r
                        fila = HashMap(); siguienteCol = 0
                    }
                    "c" -> {
                        col = attr(p, "r")?.let { columna(it) } ?: siguienteCol
                        siguienteCol = col + 1
                        tipo = attr(p, "t") ?: ""
                        valor = null
                    }
                    "v" -> valor = p.nextText()
                    "is" -> sb.setLength(0)
                    "t" -> if (tipo == "inlineStr") { sb.append(p.nextText()); valor = sb.toString() }
                }
                XmlPullParser.END_TAG -> when (nombre(p)) {
                    "c" -> {
                        val v = valor
                        if (v != null && fila != null) {
                            val texto = when (tipo) {
                                "s" -> v.trim().toIntOrNull()?.let { compartidos.getOrNull(it) } ?: ""
                                "b" -> if (v.trim() == "1") "VERDADERO" else "FALSO"
                                "e" -> ""                // #VALUE!, #N/A…
                                "str", "inlineStr" -> v
                                else -> numeroTexto(v)
                            }
                            if (texto.isNotEmpty()) fila[col] = texto
                        }
                    }
                    "row" -> {
                        val f = fila
                        if (f != null) {
                            val max = f.keys.maxOrNull() ?: -1
                            out.add((0..max).map { f[it] ?: "" })
                        }
                        fila = null
                    }
                }
            }
        }
        return out
    }
}
