package com.catalogo.loyverse.core

import java.util.Locale

/**
 * Listas de configuración que vienen en un Excel:
 *  · «Códigos_Productos_SIN»: Nro. | Código Producto SIN | Código Actividad CAEB | Descripción Producto SIN
 *  · «Códigos_Unidades_Medida»: Nro. | Código Unidad de Medida | Descripción Unidad de Medida
 *  · la hoja «Unidades» del Excel original (además: tallas, disciplinas, categorías con UUID y ponderaciones).
 * Las columnas se buscan por su nombre en cualquiera de las 15 primeras filas, en cualquier hoja que no sea del catálogo.
 */
class ConfigImport(
    val medidas: List<Medida>? = null,
    val sin: List<SinCode>? = null,
    val tallas: List<String>? = null,
    val disc: List<String>? = null,
    val ponds: List<Double>? = null,
    val catsUuid: List<Pair<String, String>>? = null
) {
    val vacio: Boolean get() = listOf(medidas, sin, tallas, disc, ponds, catsUuid).all { it.isNullOrEmpty() }

    fun resumen(): List<String> = listOfNotNull(
        medidas?.takeIf { it.isNotEmpty() }?.let { "Unidades de medida: ${it.size}" },
        sin?.takeIf { it.isNotEmpty() }?.let { "Códigos SIN: ${it.size}" },
        tallas?.takeIf { it.isNotEmpty() }?.let { "Tallas: ${it.size}" },
        disc?.takeIf { it.isNotEmpty() }?.let { "Disciplinas: ${it.size}" },
        ponds?.takeIf { it.isNotEmpty() }?.let { "Ponderaciones: ${it.size}" },
        catsUuid?.takeIf { it.isNotEmpty() }?.let { "UUID de categorías: ${it.size}" }
    )

    /** Aplica las listas encontradas; las categorías solo actualizan su UUID (los rangos de SKU no cambian). */
    fun aplicar(st: Settings, unidadesEnUso: Collection<String>): Settings {
        var s = st
        medidas?.takeIf { it.isNotEmpty() }?.let { m ->
            val descs = m.map { it.desc }
            val extra = unidadesEnUso.filter { u -> u.isNotBlank() && descs.none { it.equals(u, true) } }.distinct()
            s = s.copy(medidas = m, unidades = descs + extra)
        }
        sin?.takeIf { it.isNotEmpty() }?.let { s = s.copy(sin = it) }
        tallas?.takeIf { it.isNotEmpty() }?.let { s = s.copy(tallas = it) }
        disc?.takeIf { it.isNotEmpty() }?.let { s = s.copy(disc = it) }
        ponds?.takeIf { it.isNotEmpty() }?.let { s = s.copy(ponds = it.distinct().sorted()) }
        catsUuid?.takeIf { it.isNotEmpty() }?.let { lista ->
            s = s.copy(cats = s.cats.map { c -> lista.firstOrNull { it.first.equals(c.name, true) }?.let { c.copy(uuid = it.second) } ?: c })
        }
        return s
    }

    companion object {
        private fun norm(s: String): String = s.trim().uppercase(Locale.ROOT)
            .replace("Á", "A").replace("É", "E").replace("Í", "I").replace("Ó", "O").replace("Ú", "U")
            .replace("Ò", "O").replace("Ì", "I").replace("Ñ", "N").replace(Regex("\\s+"), " ")

        fun detectar(hojas: List<List<List<String>>>): ConfigImport {
            var medidas: List<Medida>? = null
            var sin: List<SinCode>? = null
            var tallas: List<String>? = null
            var disc: List<String>? = null
            var ponds: List<Double>? = null
            var cats: List<Pair<String, String>>? = null
            for (filas in hojas) {
                if (filas.take(40).any { Csv.esCabecera(it) }) continue // hoja del catálogo
                val h = filas.take(15).indexOfFirst { r -> r.any { norm(it).let { n -> n.startsWith("CODIGO ") || n == "DISCIPLINAS" || n == "TAMANO / TALLA" } } }
                if (h < 0) continue
                val head = filas[h].map { norm(it) }
                val datos = filas.drop(h + 1)
                fun col(vararg n: String): Int = n.firstNotNullOfOrNull { x -> head.indexOf(x).takeIf { it >= 0 } } ?: -1
                fun g(r: List<String>, i: Int): String = if (i >= 0 && i < r.size) r[i].trim() else ""
                fun columna(i: Int): List<String> = if (i < 0) emptyList() else datos.map { g(it, i) }.filter { it.isNotEmpty() }

                val iMc = col("CODIGO UNIDAD DE MEDIDA"); val iMd = col("DESCRIPCION UNIDAD DE MEDIDA")
                if (iMc >= 0 && iMd >= 0) medidas = datos.mapNotNull { r ->
                    val c = g(r, iMc); val d = g(r, iMd)
                    if (c.isEmpty() || d.isEmpty()) null else Medida(c, d)
                }.distinctBy { it.code }

                val iSc = col("CODIGO PRODUCTO SIN"); val iSd = col("DESCRIPCION PRODUCTO SIN"); val iSa = col("CODIGO ACTIVIDAD CAEB", "CODIGO PRODUCTO CAEB")
                if (iSc >= 0 && iSd >= 0) sin = datos.mapNotNull { r ->
                    val c = g(r, iSc).removeSuffix(".0"); val d = g(r, iSd)
                    if (c.isEmpty() || d.isEmpty()) null else SinCode(d, c, g(r, iSa).removeSuffix(".0"))
                }

                col("TAMANO / TALLA", "TALLA / TAMANO", "TALLAS").let { if (it >= 0) tallas = columna(it).distinct() }
                col("DISCIPLINAS", "DISCIPLINA").let { if (it >= 0) disc = columna(it).distinct() }
                col("PONDERACION PRECIO", "PONDERACION").let { i -> if (i >= 0) ponds = columna(i).mapNotNull { Calc.parseNum(it) } }
                val iCn = col("CATEGORIA"); val iCu = col("CATEGORY UUID", "CATEGORIA UUID")
                if (iCn >= 0 && iCu >= 0) cats = datos.mapNotNull { r ->
                    val n = g(r, iCn); val u = g(r, iCu)
                    if (n.isEmpty() || u.isEmpty()) null else n.uppercase(Locale.ROOT) to u
                }
            }
            return ConfigImport(medidas, sin, tallas, disc, ponds, cats)
        }
    }
}
