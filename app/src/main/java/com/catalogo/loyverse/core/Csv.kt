package com.catalogo.loyverse.core

import java.util.Locale

/**
 * Exportación / importación CSV del catálogo.
 * Columnas equivalentes a la tabla del Excel; VARIANTES lista los CÓDIGOS INTERNOS del grupo separados por "|".
 */
object Csv {

    val HEADER: List<String> = listOf(
        "ORDEN", "CATEGORIA", "TIPO", "MARCA", "MODELO", "CARACTERISTICA / MATERIAL", "CODIGO BARRAS PRODUCTO",
        "COLOR", "TALLA / TAMANO", "DISCIPLINA", "CANTIDAD / PRESENTACION", "COSTO X MAYOR", "COSTO ANTERIOR",
        "COSTO X UNIDAD ACTUAL", "PONDERACION", "COSTO + GN%", "COSTO + IVA", "UNIDAD", "DESCRIPCION CODIGO SIN",
        "CODIGO PRODUCTO SIN", "CODIGO ACTIVIDAD CAEB", "DEFINICION", "DEFINICION COMPLETA", "CATEGORIA UUID",
        "SKU", "IMAGEN URL", "ULTIMA FECHA DE MODIFICACION", "ESTADO LOYVERSE", "PRECIO VALIDADO", "VARIANTES",
        "FECHA DE REGISTRO", "EXISTENCIA LOYVERSE"
    )

    /** SKU que empieza con 0: se escribe ="0137" para que Excel no le borre el cero. */
    private fun skuTxt(c: String): String = if (c.startsWith("0")) "=\"$c\"" else c

    /** Quita el ="…" de Excel al importar. */
    private fun sinFormula(v: String): String = v.trim().let { if (it.startsWith("=\"") && it.endsWith("\"")) it.substring(2, it.length - 1) else it }

    private fun num(v: Double?, sep: String): String {
        if (v == null || v.isNaN()) return ""
        val s = Calc.vbStr(v)
        return if (sep == ";") s.replace('.', ',') else s
    }

    private fun q(s: String, sep: String): String {
        val needs = s.contains(sep) || s.contains('"') || s.contains('\n') || s.contains('\r')
        return if (needs) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    fun export(products: List<Product>, st: Settings): String {
        val sep = st.csvSep
        val sb = StringBuilder()
        sb.append('﻿') // BOM: Excel reconoce UTF-8 (tildes y Ñ)
        sb.append(HEADER.joinToString(sep) { q(it, sep) }).append("\r\n")
        for (p in products.sortedBy { it.pos }) {
            val sin = st.sin.firstOrNull { it.desc == p.sin }
            val uuid = st.cats.firstOrNull { it.name.equals(p.cat, true) }?.uuid ?: ""
            val grupo = Calc.grupoDe(p, products)
            val variantes = if (grupo.size > 1) grupo.joinToString("|") { it.code } else ""
            val row = listOf(
                p.pos.toString(), p.cat, p.tipo, p.marca, p.modelo, p.mat, p.barras, p.color, p.talla, p.disc,
                num(p.cant, sep), num(p.costo, sep), num(p.costoAnt, sep), num(p.costoAct, sep), num(p.pond, sep),
                num(Calc.precioGN(p, st.gn), sep), num(Calc.precioIVA(p, st.gn, st.iva), sep), p.unidad, p.sin,
                sin?.sin ?: "", sin?.caeb ?: "", Calc.defX(p), Calc.defY(p), uuid, skuTxt(p.code), p.img, p.fecha,
                LyvState.label(p.lyv), if (p.valid) "SI" else "NO", variantes, p.creado, num(p.stock, sep)
            )
            sb.append(row.joinToString(sep) { q(it, sep) }).append("\r\n")
        }
        return sb.toString()
    }

    /** Código de unidad de medida del SIN para la unidad del producto (PIEZAS → PZA). Acepta también el código directamente. */
    fun codigoMedida(unidad: String, medidas: List<Medida>): String {
        val u = norm(unidad)
        if (u.isEmpty()) return ""
        medidas.firstOrNull { norm(it.desc) == u }?.let { return it.code }
        medidas.firstOrNull { norm(it.code) == u }?.let { return it.code }
        // singular / plural: PIEZA ↔ PIEZAS, UNIDAD ↔ UNIDADES
        fun base(x: String) = x.removeSuffix("ES").removeSuffix("S")
        return medidas.firstOrNull { base(norm(it.desc)) == base(u) }?.code ?: ""
    }

    /** SIN del producto: por su descripción (sin importar mayúsculas ni tildes). */
    fun sinDe(p: Product, lista: List<SinCode>): SinCode? {
        val d = norm(p.sin)
        if (d.isEmpty()) return null
        return lista.firstOrNull { norm(it.desc) == d }
    }

    private fun precioPlano(v: Double): String =
        java.math.BigDecimal(v).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    private fun limpio(t: String): String = t.replace(';', ',').replace('\n', ' ').replace('\r', ' ').replace('"', ' ').trim()

    class SinExport(val texto: String, val filas: Int, val omitidos: List<String>)

    /**
     * Catálogo para el SIN, igual que plantillaCatalogo.csv y SIN cabecera:
     * CodProductoSIN;CodigoCAEB;CodigoProductoContribuyente;DescripcionProductoContribuyente;PrecioBs;CodigoUnidadMedida
     * El código del contribuyente es el SKU y el precio es el de venta con IVA.
     */
    fun exportSin(products: List<Product>, st: Settings): SinExport {
        val sb = StringBuilder()
        val omitidos = ArrayList<String>()
        var n = 0
        for (p in products.sortedBy { it.pos }) {
            val ref = if (p.code.isNotEmpty()) "SKU ${p.code}" else "Fila ${p.pos}"
            val sin = sinDe(p, st.sin)
            val med = codigoMedida(p.unidad, st.medidas)
            val precio = Calc.precioIVA(p, st.gn, st.iva)
            val falta = listOfNotNull(
                if (p.code.isEmpty()) "SKU" else null,
                if (sin == null || sin.sin.isEmpty()) "código SIN" else null,
                if (sin != null && sin.caeb.isEmpty()) "CAEB" else null,
                if (med.isEmpty()) "unidad de medida" else null,
                if (precio == null || precio.isNaN()) "precio" else null
            )
            if (falta.isNotEmpty()) { omitidos.add("$ref: falta ${falta.joinToString(", ")}"); continue }
            val desc = Calc.oracion(Calc.defY(p)) + if (p.talla.isNotBlank()) " talla ${p.talla}" else ""
            sb.append(listOf(sin!!.sin, sin.caeb, p.code, limpio(desc), precioPlano(precio!!), med).joinToString(";")).append("\r\n")
            n++
        }
        return SinExport(sb.toString(), n, omitidos)
    }

    /** Analiza CSV con comillas; detecta ";" o "," mirando la primera línea. */
    fun parse(text: String): List<List<String>> {
        val t = text.removePrefix("﻿")
        val firstLine = t.lineSequence().firstOrNull() ?: return emptyList()
        val sep = if (firstLine.count { it == ';' } >= firstLine.count { it == ',' }) ';' else ','
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var inQ = false
        var i = 0
        while (i < t.length) {
            val c = t[i]
            if (inQ) {
                if (c == '"') {
                    if (i + 1 < t.length && t[i + 1] == '"') {
                        cell.append('"'); i++
                    } else inQ = false
                } else cell.append(c)
            } else {
                when (c) {
                    '"' -> inQ = true
                    sep -> { row.add(cell.toString()); cell.setLength(0) }
                    '\r' -> {}
                    '\n' -> {
                        row.add(cell.toString()); cell.setLength(0)
                        if (row.any { it.isNotBlank() }) rows.add(row)
                        row = ArrayList()
                    }
                    else -> cell.append(c)
                }
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row.add(cell.toString())
            if (row.any { it.isNotBlank() }) rows.add(row)
        }
        return rows
    }

    private fun norm(s: String): String = s.trim().uppercase(Locale.ROOT)
        .replace("Á", "A").replace("É", "E").replace("Í", "I").replace("Ó", "O").replace("Ú", "U")
        .replace("Ñ", "N").replace("Ò", "O").replace("º", "O")

    class ImportResult(val products: List<Product>, val errores: List<String>)

    /**
     * Convierte el CSV en productos. Los grupos de variantes se reconstruyen a partir de los CÓDIGOS INTERNOS
     * de la columna VARIANTES (unión de todos los códigos relacionados).
     */
    fun importCsv(text: String, newGroupId: () -> String): ImportResult {
        val rows = parse(text)
        if (rows.isEmpty()) return ImportResult(emptyList(), listOf("El archivo está vacío."))
        return importRows(rows, newGroupId)
    }

    /** ¿Esta fila es la cabecera del catálogo? (tiene TIPO, MARCA y MODELO) */
    fun esCabecera(r: List<String>): Boolean = r.map { norm(it) }.let { h -> "TIPO" in h && "MARCA" in h && "MODELO" in h }

    /**
     * Libro de Excel con el formato original: cada hoja que tenga la tabla del catálogo (cabecera con TIPO, MARCA y MODELO,
     * en cualquier fila) se importa; VARIANTES puede traer [1,2,3] (números de fila del Excel) o SKU separados por "|".
     */
    fun importLibro(hojas: List<Pair<String, List<List<String>>>>, newGroupId: () -> String): ImportResult {
        val todos = ArrayList<Product>()
        val errores = ArrayList<String>()
        val usados = HashSet<String>()
        var offset = 0
        for ((nombre, filas) in hojas) {
            if (filas.take(40).none { esCabecera(it) }) continue
            val r = importRows(filas, newGroupId)
            errores.addAll(r.errores.map { "Hoja «$nombre»: $it" })
            val maxPos = r.products.maxOfOrNull { it.pos } ?: 0
            for (p in r.products) {
                var q = p.copy(pos = p.pos + offset)
                if (q.code.isNotEmpty() && !usados.add(q.code)) {
                    errores.add("Hoja «$nombre»: el SKU ${q.code} ya estaba en otra hoja; se dejó vacío.")
                    q = q.copy(code = "", grupo = null)
                }
                todos.add(q)
            }
            offset += maxPos
        }
        if (todos.isEmpty() && errores.isEmpty()) errores.add("No se encontró ninguna hoja con la tabla del catálogo (columnas TIPO, MARCA y MODELO).")
        return ImportResult(todos, errores)
    }

    /** Número de serie de fecha de Excel (45925) → "2025-09-25"; un texto de fecha se deja igual. */
    fun fechaExcel(v: String): String {
        val t = v.trim()
        if (t.isEmpty() || t.contains('-') || t.contains('/')) return t
        val n = t.toDoubleOrNull() ?: return t
        if (n < 20000 || n > 80000) return t
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        cal.clear(); cal.set(1899, 11, 30)
        cal.add(java.util.Calendar.DAY_OF_MONTH, n.toInt())
        return String.format(Locale.US, "%04d-%02d-%02d", cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1, cal.get(java.util.Calendar.DAY_OF_MONTH))
    }

    /** Importa filas ya separadas (de un CSV o de una hoja de Excel). La cabecera puede estar en cualquiera de las 40 primeras filas. */
    fun importRows(allRows: List<List<String>>, newGroupId: () -> String): ImportResult {
        val hIdx = allRows.take(40).indexOfFirst { esCabecera(it) }.let { if (it < 0) 0 else it }
        val rows = allRows.drop(hIdx)
        if (rows.isEmpty()) return ImportResult(emptyList(), listOf("El archivo está vacío."))
        val head = rows[0].map { norm(it) }
        fun col(vararg names: String): Int = names.map { norm(it) }.firstNotNullOfOrNull { n ->
            head.indexOf(n).takeIf { it >= 0 }
        } ?: -1

        val iPos = col("ORDEN", "NUMERO", "NÚMERO", "N.º", "N")
        val iCat = col("CATEGORIA")
        val iTipo = col("TIPO")
        val iMarca = col("MARCA")
        val iModelo = col("MODELO")
        val iMat = col("CARACTERISTICA / MATERIAL", "CARACTERISTICA / MATERIAL (OPCIONAL)", "MATERIAL")
        val iBarras = col("CODIGO BARRAS PRODUCTO", "CODIGO BARRAS PRODUCTO (OPCIONAL)", "BARRAS FABRICANTE")
        val iColor = col("COLOR")
        val iTalla = col("TALLA / TAMANO", "TALLA")
        val iDisc = col("DISCIPLINA")
        val iCant = col("CANTIDAD / PRESENTACION", "CANTIDAD")
        val iCosto = col("COSTO X MAYOR")
        val iAnt = col("COSTO ANTERIOR")
        val iAct = col("COSTO X UNIDAD ACTUAL")
        val iPond = col("PONDERACION")
        val iUnidad = col("UNIDAD")
        val iSin = col("DESCRIPCION CODIGO SIN", "DESCRIPCION CODIGO SIN2")
        val iCode = col("SKU", "CODIGO INTERNO", "BARRAS LYV", "CODIGO")
        val iImg = col("IMAGEN URL", "URL LYV")
        val iFecha = col("ULTIMA FECHA DE MODIFICACION")
        val iEstado = col("ESTADO LOYVERSE", "CHECK LOYVERSE")
        val iValid = col("PRECIO VALIDADO")
        val iVar = col("VARIANTES")
        val iCreado = col("FECHA DE REGISTRO")
        val iStock = col("EXISTENCIA LOYVERSE")

        val errores = ArrayList<String>()
        if (iTipo < 0 || iMarca < 0 || iModelo < 0) {
            return ImportResult(emptyList(), listOf("No se encontraron las columnas TIPO, MARCA y MODELO en la primera fila."))
        }
        fun g(r: List<String>, i: Int): String = if (i >= 0 && i < r.size) r[i].trim() else ""

        val list = ArrayList<Product>()
        val varLinks = HashMap<String, List<String>>()
        val varFilas = HashMap<String, List<Int>>()   // formato original: [1,2,3] = números de fila (columna NÚMERO)
        val codigoDePos = HashMap<Int, String>()
        val usados = HashSet<String>()
        var nextPos = 1
        for ((k, r) in rows.drop(1).withIndex()) {
            if (g(r, iTipo).isEmpty() && g(r, iMarca).isEmpty() && g(r, iModelo).isEmpty()) continue
            val pos = g(r, iPos).toIntOrNull() ?: nextPos
            nextPos = maxOf(nextPos, pos + 1)
            var code = sinFormula(g(r, iCode)).removeSuffix(".0")
            if (code.isNotEmpty() && !usados.add(code)) {
                errores.add("Fila ${hIdx + k + 2}: el SKU $code está repetido; se dejó vacío.")
                code = ""
            }
            val estado = norm(g(r, iEstado))
            val lyv = when {
                estado.startsWith("ANADIDO") -> LyvState.ADDED
                estado.startsWith("SINCRONIZADO") -> LyvState.SYNC
                estado.startsWith("BORRADO") -> LyvState.DELETED
                estado.startsWith("INVENTARIO") -> LyvState.INV
                estado.startsWith("CAMBIOS") -> LyvState.PEND
                else -> null
            }
            val p = Product(
                pos = pos, cat = g(r, iCat).uppercase(Locale.ROOT),
                tipo = g(r, iTipo), marca = g(r, iMarca), modelo = g(r, iModelo), mat = g(r, iMat),
                barras = g(r, iBarras).removeSuffix(".0"), color = g(r, iColor), talla = g(r, iTalla).removeSuffix(".0"),
                disc = g(r, iDisc), unidad = g(r, iUnidad), cant = Calc.parseNum(g(r, iCant)),
                costo = Calc.parseNum(g(r, iCosto)), costoAnt = Calc.parseNum(g(r, iAnt)), costoAct = Calc.parseNum(g(r, iAct)),
                pond = Calc.parseNum(g(r, iPond)) ?: 0.0, sin = g(r, iSin), code = code, img = Calc.limpiarImg(g(r, iImg)),
                fecha = fechaExcel(g(r, iFecha)), valid = norm(g(r, iValid)).let { it == "SI" || it == "TRUE" || it == "VERDADERO" || it == "1" },
                lyv = lyv, creado = fechaExcel(g(r, iCreado).ifEmpty { g(r, iFecha) }), stock = Calc.parseNum(g(r, iStock))
            )
            list.add(p)
            if (code.isNotEmpty()) codigoDePos[pos] = code
            val crudo = g(r, iVar)
            val vs = crudo.split('|', ',', ';', ' ', '[', ']').map { sinFormula(it.trim()).removeSuffix(".0") }.filter { it.isNotEmpty() }
            if (code.isNotEmpty() && vs.isNotEmpty()) {
                if (crudo.trim().startsWith("[")) varFilas[code] = vs.mapNotNull { it.toIntOrNull() } else varLinks[code] = vs
            }
        }
        // [1,2,3] → SKU de esas filas
        for ((c, filas) in varFilas) varLinks[c] = filas.mapNotNull { codigoDePos[it] }

        // Unión de grupos por código interno
        val parent = HashMap<String, String>()
        fun find(x: String): String {
            var a = x
            while (parent[a] != null && parent[a] != a) a = parent[a]!!
            return a
        }
        fun union(a: String, b: String) {
            parent.putIfAbsent(a, a); parent.putIfAbsent(b, b)
            val ra = find(a); val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }
        val codes = list.map { it.code }.filter { it.isNotEmpty() }.toSet()
        for ((c, vs) in varLinks) for (v in vs) if (v in codes) union(c, v)
        val roots = HashMap<String, MutableList<String>>()
        for (c in parent.keys) if (c in codes) roots.getOrPut(find(c)) { ArrayList() }.add(c)
        val grupoDeCodigo = HashMap<String, String>()
        for ((_, members) in roots) if (members.size > 1) {
            val id = newGroupId()
            for (m in members) grupoDeCodigo[m] = id
        }
        val out = list.map { p -> if (p.code.isNotEmpty() && grupoDeCodigo.containsKey(p.code)) p.copy(grupo = grupoDeCodigo[p.code]) else p }
        return ImportResult(out, errores)
    }
}
