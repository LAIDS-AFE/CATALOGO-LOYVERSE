package com.catalogo.loyverse.core

import java.math.BigDecimal
import java.math.MathContext
import java.util.Locale
import kotlin.math.ceil

/**
 * Cálculos del Excel original (hoja IMPLEMENTOS y macros VBA), reproducidos 1:1.
 *
 *  COSTO + GN%  (col. R / H3) = ROUNDUP( unit*GN% + unit + PONDERACIÓN , 0 ),  unit = COSTO X MAYOR / CANTIDAD
 *  COSTO + IVA  (col. S / H4) = ROUNDUP( R*0.16 + R , 0 )
 *  DEFINICIÓN   (col. X)      = TIPO + disciplina(después del 1.er espacio) + MARCA + MODELO + "[T:" TALLA "]"
 *  DEF. COMPLETA(col. Y)      = TIPO MARCA MODELO (DISCIPLINA salvo "NP") MATERIAL
 *  REFERENCIA   (M1)          = NÚMERO & CodificarNumero(costo unitario) & CÓDIGO INTERNO
 */
object Calc {

    /** ROUNDUP(x;0) de Excel para valores positivos, tolerando el ruido de coma flotante (Excel trabaja a 15 dígitos). */
    fun roundUp(x: Double): Double = ceil(x - 1e-9)

    fun unit(p: Product): Double? {
        val c = p.cant
        val k = p.costo
        return if (c != null && c > 0.0 && k != null) k / c else null
    }

    fun precioGN(p: Product, gn: Double): Double? = unit(p)?.let { u -> roundUp(u * gn / 100.0 + u + p.pond) }

    fun precioIVA(p: Product, gn: Double, iva: Double): Double? =
        precioGN(p, gn)?.let { g -> roundUp(g * iva / 100.0 + g) }

    fun discCorta(d: String): String {
        val t = d.trim()
        val i = t.indexOf(' ')
        return if (i >= 0) t.substring(i + 1) else t
    }

    fun defX(p: Product): String =
        listOf(p.tipo, discCorta(p.disc), p.marca, p.modelo, "[T:${p.talla}]")
            .map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")

    fun defY(p: Product): String =
        listOf(p.tipo, p.marca, p.modelo, if (p.disc.uppercase(Locale.ROOT).contains("NP")) "" else p.disc, p.mat)
            .map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")

    fun nombreCorto(p: Product): String =
        listOf(p.tipo, discCorta(p.disc), p.marca).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")

    /** "TEXTO EN MAYÚSCULAS. OTRA FRASE" → "Texto en mayúsculas. Otra frase" (para leer las descripciones SIN). */
    fun oracion(t: String): String {
        val low = t.trim().lowercase(Locale.ROOT)
        val sb = StringBuilder(low.length)
        var mayus = true
        for (ch in low) {
            if (mayus && ch.isLetter()) { sb.append(ch.uppercaseChar()); mayus = false } else sb.append(ch)
            if (ch == '.' || ch == '\n' || ch == '?' || ch == '!') mayus = true
        }
        return sb.toString()
    }

    /** Partes que se pueden recuperar del nombre de Loyverse (DEFINICIÓN = tipo disc marca modelo [T:talla]). */
    class NombreLyv(val tipo: String, val disc: String, val marca: String, val modelo: String, val talla: String)

    fun leerNombre(nombre: String, opcion: String, disciplinas: List<String>): NombreLyv {
        val tallaRx = Regex("""\[T:([^\]]*)]""")
        var talla = tallaRx.find(opcion)?.groupValues?.get(1)?.trim() ?: ""
        var resto = nombre.trim()
        tallaRx.find(resto)?.let { m ->
            if (talla.isEmpty()) talla = m.groupValues[1].trim()
            resto = resto.replace(m.value, " ").trim()
        }
        val w = resto.split(Regex("\\s+")).filter { it.isNotEmpty() }.toMutableList()
        if (w.isEmpty()) return NombreLyv("", "", "", "", talla)
        val tipo = w.removeAt(0)
        var disc = ""
        for (d in disciplinas.sortedByDescending { discCorta(it).length }) {
            val dw = discCorta(d).split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (dw.isNotEmpty() && w.size > dw.size && w.subList(0, dw.size).map { it.uppercase(Locale.ROOT) } == dw.map { it.uppercase(Locale.ROOT) }) {
                disc = d
                repeat(dw.size) { w.removeAt(0) }
                break
            }
        }
        val marca = if (w.isNotEmpty()) w.removeAt(0) else ""
        return NombreLyv(tipo, disc, marca, w.joinToString(" "), talla)
    }

    /** Modelo y talla para la lista de compras: "MODELO · T. TALLA". */
    fun modeloT(p: Product): String =
        listOf(p.modelo.trim(), if (p.talla.isNotBlank()) "T. " + p.talla.trim() else "").filter { it.isNotEmpty() }.joinToString(" · ")

    /** Nombre en la cotización: tipo, marca y modelo, más la talla. */
    fun nombreCot(p: Product): String =
        listOf(p.tipo, p.marca, p.modelo).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ") +
            if (p.talla.isNotBlank()) " – Talla " + p.talla.trim() else ""

    /** Importe con 2 decimales y separadores bolivianos: 1.234,50 */
    fun money(v: Double?): String {
        if (v == null || v.isNaN()) return "—"
        val sym = java.text.DecimalFormatSymbols(Locale.ROOT).apply { decimalSeparator = ','; groupingSeparator = '.' }
        return java.text.DecimalFormat("#,##0.00", sym).format(v)
    }

    /** Valor de variante para Loyverse: última palabra de la DEFINICIÓN, máximo 20 caracteres (LYVS_OpcionDe). */
    fun opcionDe(p: Product): String {
        val t = defX(p).trim()
        val i = t.lastIndexOf(' ')
        val r = if (i >= 0) t.substring(i + 1) else t
        return r.take(20)
    }

    /** Nombre del producto en Loyverse: DEFINICIÓN; con varias variantes se le quita la última palabra (LYVS_NombreBase). */
    fun nombreBase(p: Product, multi: Boolean): String {
        val t = defX(p).trim()
        if (!multi) return t
        val i = t.lastIndexOf(' ')
        return if (i > 0) t.substring(0, i).trim() else t
    }

    /** Equivalente de CStr() de VBA para un Double: hasta 15 cifras significativas, sin ceros sobrantes. */
    fun vbStr(x: Double): String {
        if (x.isNaN() || x.isInfinite()) return ""
        if (x == 0.0) return "0"
        val bd = BigDecimal(x).round(MathContext(15)).stripTrailingZeros()
        return bd.toPlainString()
    }

    private val MAPA = mapOf(
        '0' to "N", '1' to "I", '2' to "S", '3' to "D", '4' to "F",
        '5' to "G", '6' to "H", '7' to "J", '8' to "K", '9' to "L"
    )

    /**
     * CodificarNumero (Módulo8): cada dígito se cambia por una letra y las repeticiones se comprimen ("2N" = "00").
     * Corrección respecto al Excel: allí el 5 estaba mal escrito como "V" y desaparecía del código.
     */
    fun codificar(x: Double?): String {
        if (x == null) return ""
        val t = vbStr(x)
        if (t.isEmpty()) return ""
        val sb = StringBuilder()
        var prev: Char? = null
        var n = 0
        fun flush() {
            val c = prev ?: return
            if (n > 1) sb.append(n)
            sb.append(MAPA[c] ?: "")
        }
        for (c in t) {
            if (c == prev) {
                n++
            } else {
                flush()
                prev = c
                n = 1
            }
        }
        flush()
        return sb.toString()
    }

    /** Referencia de la etiqueta: costo unitario codificado + SKU (ya no usa el número de fila). */
    fun refLabel(p: Product): String = "${codificar(unit(p))}${p.code}"

    fun catDe(cat: String, cats: List<Category>): Category? = cats.firstOrNull { it.name.equals(cat.trim(), ignoreCase = true) }

    /**
     * SKU de 4 dígitos dentro del rango de la categoría. Se recorre el rango con una permutación fija
     * (desde + (701·i + 137) mod N, como el Excel con N = 1000), saltando los SKU que ya existen.
     */
    fun generarCodigo(desde: Int, hasta: Int, usados: Set<String>): String? {
        if (desde < 0 || hasta > 9999 || hasta < desde) return null
        val n = hasta - desde + 1
        val perm = n % 701 != 0
        for (i in 0 until n) {
            val v = desde + if (perm) ((701L * i + 137) % n).toInt() else i
            val c = v.toString().padStart(4, '0')
            if (c !in usados) return c
        }
        return null
    }

    /** ¿Se cruzan los rangos de dos categorías? Devuelve el primer conflicto o null. */
    fun cruceRangos(cats: List<Category>): String? {
        for (a in cats.indices) for (b in a + 1 until cats.size) {
            val x = cats[a]; val y = cats[b]
            if (x.desde <= y.hasta && y.desde <= x.hasta) return "${x.name} (${x.rangoTxt()}) y ${y.name} (${y.rangoTxt()})"
        }
        return null
    }

    /** Precio con IVA usando un GN y una ponderación elegidos (para la cotización, sin tocar el catálogo). */
    fun precioCon(p: Product, gn: Double, iva: Double, conPond: Boolean): Double? =
        precioIVA(if (conPond) p else p.copy(pond = 0.0), gn, iva)

    /** Extrae la URL de un BBCode de Imgur: [img]https://...[/img] (evento Worksheet_Change de la hoja). */
    fun limpiarImg(s: String): String {
        val a = s.indexOf("[img]", ignoreCase = true)
        val b = s.indexOf("[/img]", ignoreCase = true)
        return if (a >= 0 && b > a + 5) s.substring(a + 5, b).trim() else s.trim()
    }

    // ---------------- búsqueda ----------------
    enum class TipoBusqueda(val etiqueta: String) { INTERNO("código interno"), BARRAS("código de barras"), NOMBRE("nombre") }

    fun tipoBusqueda(q: String): TipoBusqueda {
        val t = q.trim()
        return when {
            t.length == 4 && t.all { it.isDigit() } -> TipoBusqueda.INTERNO
            t.length >= 5 && t.all { it.isDigit() } -> TipoBusqueda.BARRAS
            else -> TipoBusqueda.NOMBRE
        }
    }

    fun buscar(list: List<Product>, q: String): List<Product> {
        val t = q.trim()
        if (t.isEmpty()) return emptyList()
        val up = t.uppercase(Locale.ROOT)
        return when (tipoBusqueda(t)) {
            TipoBusqueda.INTERNO -> list.filter { it.code == t }
            TipoBusqueda.BARRAS -> list.filter { it.barras == t }
            TipoBusqueda.NOMBRE -> list.filter {
                defY(it).uppercase(Locale.ROOT).contains(up) || defX(it).uppercase(Locale.ROOT).contains(up)
            }
        }.sortedBy { it.pos }
    }

    // ---------------- variantes (por grupo, nunca por fila) ----------------
    fun grupoDe(p: Product, all: List<Product>): List<Product> {
        val g = p.grupo ?: return listOf(p)
        val m = all.filter { it.grupo == g }
        return if (m.size > 1) m.sortedBy { it.pos } else listOf(p)
    }

    // ---------------- formato ----------------
    fun fmt(v: Double?, dec: Int = 2): String {
        if (v == null || v.isNaN()) return "—"
        val r = Math.round(v * 100.0) / 100.0
        return if (r == Math.floor(r)) String.format(Locale.US, "%.0f", r)
        else String.format(Locale.US, "%.${dec}f", r).trimEnd('0').trimEnd('.')
    }

    fun parseNum(s: String?): Double? {
        if (s == null) return null
        var t = s.trim().replace(" ", "").replace("Bs.", "").replace("Bs", "")
        if (t.isEmpty()) return null
        t = if (t.contains(',') && !t.contains('.')) t.replace(',', '.') else t.replace(",", "")
        return t.toDoubleOrNull()
    }
}
