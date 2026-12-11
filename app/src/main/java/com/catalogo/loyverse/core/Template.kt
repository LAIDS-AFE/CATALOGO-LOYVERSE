package com.catalogo.loyverse.core

import java.util.Locale

/** Plantillas de texto de la etiqueta: texto libre + {campo} o {campo:decimales}. */
object Template {

    /** Campos disponibles: clave -> etiqueta visible. */
    val FIELDS: List<Pair<String, String>> = listOf(
        "code" to "SKU", "barras" to "Código barras fabricante",
        "cat" to "Categoría", "tipo" to "Tipo", "marca" to "Marca", "modelo" to "Modelo", "talla" to "Talla",
        "color" to "Color", "disc" to "Disciplina", "mat" to "Material", "unidad" to "Unidad",
        "precio" to "Precio + IVA", "precioGN" to "Precio + GN", "costo" to "Costo unitario",
        "costoCod" to "Costo codificado", "ref" to "Referencia (costo codificado + SKU)",
        "def" to "Definición completa", "fecha" to "Fecha modificación"
    )

    fun fieldLabel(k: String): String = FIELDS.firstOrNull { it.first == k }?.second ?: k

    private fun value(k: String, p: Product, gn: Double, iva: Double): Any? = when (k) {
        "n" -> "" // el número de fila ya no existe
        "code" -> p.code
        "barras" -> p.barras
        "cat" -> p.cat
        "tipo" -> p.tipo
        "marca" -> p.marca
        "modelo" -> p.modelo
        "talla" -> p.talla
        "color" -> p.color
        "disc" -> p.disc
        "mat" -> p.mat
        "unidad" -> p.unidad
        "precio" -> Calc.precioIVA(p, gn, iva)
        "precioGN" -> Calc.precioGN(p, gn)
        "costo" -> Calc.unit(p)
        "costoCod" -> Calc.codificar(Calc.unit(p))
        "ref" -> if (p.code.isNotEmpty()) Calc.refLabel(p) else ""
        "def" -> Calc.defX(p)
        "fecha" -> p.fecha
        else -> null
    }

    private val RX = Regex("""\{(\w+)(?::(\d))?\}""")

    fun fill(tpl: String, p: Product, gn: Double, iva: Double): String =
        RX.replace(tpl) { m ->
            val k = m.groupValues[1]
            val dec = m.groupValues[2]
            when (val v = value(k, p, gn, iva)) {
                null -> ""
                is Double -> if (dec.isNotEmpty()) String.format(Locale.US, "%.${dec}f", v) else Calc.vbStr(v)
                is Int -> v.toString()
                else -> v.toString()
            }
        }

    fun visible(e: LabelElement, p: Product, gn: Double, iva: Double): Boolean {
        val m = e.vis.mode
        if (m == "always") return true
        val v = fill("{" + e.vis.field + "}", p, gn, iva).trim()
        val w = e.vis.value.trim()
        return when (m) {
            "filled" -> v.isNotEmpty()
            "empty" -> v.isEmpty()
            "eq" -> v.equals(w, ignoreCase = true)
            "ne" -> !v.equals(w, ignoreCase = true)
            else -> true
        }
    }

    val VIS_MODES: List<Pair<String, String>> = listOf(
        "always" to "Mostrar siempre",
        "filled" to "Si el campo tiene valor",
        "empty" to "Si el campo está vacío",
        "eq" to "Si el campo es igual a",
        "ne" to "Si el campo es distinto de"
    )
}
