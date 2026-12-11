package com.catalogo.loyverse

import com.catalogo.loyverse.core.Calc
import com.catalogo.loyverse.core.ConfigImport
import com.catalogo.loyverse.core.Medida
import com.catalogo.loyverse.core.SinCode
import com.catalogo.loyverse.core.Csv
import com.catalogo.loyverse.core.Defaults
import com.catalogo.loyverse.core.Product
import com.catalogo.loyverse.core.Settings
import com.catalogo.loyverse.core.Template
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprueba que la app calcula lo mismo que el Excel original (valores tomados de la hoja IMPLEMENTOS).
 * GitHub Actions ejecuta estas pruebas antes de compilar el APK: si un cálculo cambia, la compilación falla.
 */
class CoreTest {

    private val guante = Product(
        pos = 3, cat = "IMPLEMENTOS", tipo = "GUANTE", marca = "PENALTY", modelo = "DELTA TRAINING INFANTIL XXII PT‑CH‑AM",
        mat = "LÁTEX SINTÉTICO", barras = "7909342696939", color = "VARIADO", talla = "G", disc = "FÚTBOL",
        unidad = "PIEZAS", cant = 1.0, costo = 210.0, costoAct = 210.0, pond = 0.0, code = "3539"
    )

    @Test
    fun preciosComoElExcel() {
        // Excel: GN 40 % → COSTO + GN% = 294 ; COSTO + IVA 16 % = 342 (J8: "... 342 Bs.")
        assertEquals(294.0, Calc.precioGN(guante, 40.0)!!, 0.0)
        assertEquals(342.0, Calc.precioIVA(guante, 40.0, 16.0)!!, 0.0)
        // Guantes de 200 Bs. → 280 / 325 ; 260 Bs. → 364 / 423 ; 170 Bs. → 238 / 277
        assertEquals(325.0, Calc.precioIVA(guante.copy(costo = 200.0), 40.0, 16.0)!!, 0.0)
        assertEquals(423.0, Calc.precioIVA(guante.copy(costo = 260.0), 40.0, 16.0)!!, 0.0)
        assertEquals(277.0, Calc.precioIVA(guante.copy(costo = 170.0), 40.0, 16.0)!!, 0.0)
        // ponderación y presentación por mayor: 1250 / 6 = 208,33 → ROUNDUP(208,33*0,4 + 208,33 + 2) = 294
        val caja = guante.copy(cant = 6.0, costo = 1250.0, pond = 2.0)
        assertEquals(294.0, Calc.precioGN(caja, 40.0)!!, 0.0)
        assertEquals(342.0, Calc.precioIVA(caja, 40.0, 16.0)!!, 0.0)
        assertNull(Calc.precioGN(guante.copy(cant = 0.0), 40.0))
    }

    @Test
    fun definicionesYReferencia() {
        assertEquals("GUANTE FÚTBOL PENALTY DELTA TRAINING INFANTIL XXII PT‑CH‑AM [T:G]", Calc.defX(guante))
        assertEquals("GUANTE PENALTY DELTA TRAINING INFANTIL XXII PT‑CH‑AM FÚTBOL LÁTEX SINTÉTICO", Calc.defY(guante))
        assertEquals("SALA", Calc.discCorta("FÚTBOL SALA"))
        // Referencia de la etiqueta: costo codificado + SKU (ya sin número de fila)
        assertEquals("SIN", Calc.codificar(210.0))
        assertEquals("SIN3539", Calc.refLabel(guante))
        assertEquals("S2N", Calc.codificar(200.0))
        assertEquals("G", Calc.codificar(5.0)) // el 5 ya no desaparece
        assertEquals("208.333333333333", Calc.vbStr(1250.0 / 6.0))
        assertEquals("[T:G]", Calc.opcionDe(guante))
        assertEquals("GUANTE FÚTBOL PENALTY DELTA TRAINING INFANTIL XXII PT‑CH‑AM", Calc.nombreBase(guante, true))
    }

    @Test
    fun codigoInterno() {
        // rango de 1000 SKU: misma secuencia que el Excel
        val c1 = Calc.generarCodigo(3000, 3999, emptySet())!!
        assertEquals("3137", c1)
        val c2 = Calc.generarCodigo(3000, 3999, setOf(c1))!!
        assertEquals("3838", c2)
        // rango elegido por el usuario: 0000–1999 para balones
        val b = Calc.generarCodigo(0, 1999, emptySet())!!
        assertEquals("0137", b)
        assertTrue(b.toInt() in 0..1999)
        // recorre TODO el rango sin repetir
        val usados = HashSet<String>()
        repeat(2000) { usados.add(Calc.generarCodigo(0, 1999, usados)!!) }
        assertEquals(2000, usados.size)
        assertNull(Calc.generarCodigo(0, 1999, usados))
        assertNull(Calc.generarCodigo(5, 4, emptySet()))
        assertEquals(3000, Calc.catDe("implementos", Defaults.CATS)?.desde)
        assertTrue(Calc.catDe("implementos", Defaults.CATS)!!.contiene("3539"))
        assertNull(Calc.cruceRangos(Defaults.CATS))
    }

    @Test
    fun cotizacionConGnPropio() {
        val p = Product(cant = 1.0, costo = 210.0, pond = 2.0)
        // la cotización puede quitar la ponderación sin tocar el producto
        assertTrue(Calc.precioCon(p, 40.0, 16.0, false)!! < Calc.precioCon(p, 40.0, 16.0, true)!!)
        assertEquals(Calc.precioIVA(p, 40.0, 16.0), Calc.precioCon(p, 40.0, 16.0, true))
        assertEquals(12, com.catalogo.loyverse.core.UnidadesVenta.factor("DOCENA"))
    }

    @Test
    fun busqueda() {
        val list = listOf(guante, guante.copy(id = 2, pos = 4, code = "3240", barras = "7909342697110", modelo = "DELTA 1 JUVENIL"))
        assertEquals(Calc.TipoBusqueda.INTERNO, Calc.tipoBusqueda("3240"))
        assertEquals(Calc.TipoBusqueda.BARRAS, Calc.tipoBusqueda("7909342697110"))
        assertEquals(Calc.TipoBusqueda.NOMBRE, Calc.tipoBusqueda("delta"))
        assertEquals(4, Calc.buscar(list, "3240").single().pos)
        assertEquals(4, Calc.buscar(list, "7909342697110").single().pos)
        assertEquals(2, Calc.buscar(list, "delta").size)
    }

    @Test
    fun csvConVariantesPorCodigo() {
        val a = guante.copy(id = 1, pos = 1, code = "3137", talla = "P", grupo = "g1")
        val b = guante.copy(id = 2, pos = 2, code = "3838", talla = "M", grupo = "g1")
        val c = guante.copy(id = 3, pos = 3, code = "3539", talla = "G", grupo = "g1")
        val d = guante.copy(id = 4, pos = 4, code = "3240", talla = "5", grupo = null)
        val st = Settings()
        val txt = Csv.export(listOf(a, b, c, d), st)
        var n = 0
        val r = Csv.importCsv(txt) { "G" + (++n) }
        assertEquals(4, r.products.size)
        val g = r.products.filter { it.grupo != null }
        assertEquals(3, g.size)
        assertEquals(1, g.map { it.grupo }.toSet().size)
        assertNull(r.products.first { it.code == "3240" }.grupo)
        assertEquals(210.0, r.products.first().costo!!, 0.0)
        // Borrar una fila no rompe el grupo: la relación es por código
        val sinPrimera = r.products.filter { it.code != "3137" }.map { it.copy(pos = it.pos - 1) }
        assertEquals(2, Calc.grupoDe(sinPrimera.first { it.code == "3838" }, sinPrimera).size)
    }

    @Test
    fun plantillasDeEtiqueta() {
        assertEquals("342.0", Template.fill("{precio:1}", guante, 40.0, 16.0))
        assertEquals("DELTA TRAINING INFANTIL XXII PT‑CH‑AM G", Template.fill("{modelo} {talla}", guante, 40.0, 16.0))
        assertEquals("Talla G", Template.fill("Talla {talla}", guante, 40.0, 16.0))
        val barcode = Defaults.label().elements.first { it.type == "barcode" }
        assertTrue(Template.visible(barcode, guante, 40.0, 16.0))
        assertTrue(!Template.visible(barcode, guante.copy(code = ""), 40.0, 16.0))
    }

    @Test
    fun comprasYCotizacion() {
        // Nombre de la cotización: tipo + marca + modelo + talla
        val n = Calc.nombreCot(guante)
        assertTrue(n.startsWith(listOf(guante.tipo, guante.marca, guante.modelo).filter { it.isNotBlank() }.joinToString(" ")))
        if (guante.talla.isNotBlank()) assertTrue(n.endsWith("– Talla " + guante.talla))
        assertEquals("MODELO · T. 5", Calc.modeloT(Product(modelo = "MODELO", talla = "5")))
        assertEquals("MODELO", Calc.modeloT(Product(modelo = "MODELO")))
        // Importes como en la web: 1.234,50
        assertEquals("1.234,50", Calc.money(1234.5))
        assertEquals("342,00", Calc.money(342.0))
        assertEquals("—", Calc.money(null))
        // Subtotal = cantidad × precio con IVA (342 Bs. del guante)
        val unit = Calc.precioIVA(guante, 40.0, 16.0)!!
        assertEquals(1026.0, unit * 3, 1e-9)
    }

    @Test
    fun descripcionesSinYNombreLoyverse() {
        assertEquals("Balones de fútbol. Otros artículos", Calc.oracion("BALONES DE FÚTBOL. OTROS ARTÍCULOS"))
        assertEquals("Venta al por menor", Calc.oracion("  venta AL POR MENOR "))
        // DEFINICIÓN = tipo disc marca modelo [T:talla]
        val p = Product(tipo = "GUANTE", disc = "D FUTBOL", marca = "PENALTY", modelo = "DELTA PRO", talla = "8")
        val n = Calc.leerNombre(Calc.defX(p), "", listOf("D FUTBOL", "V VOLEY"))
        assertEquals("GUANTE", n.tipo)
        assertEquals("D FUTBOL", n.disc)
        assertEquals("PENALTY", n.marca)
        assertEquals("DELTA PRO", n.modelo)
        assertEquals("8", n.talla)
        // Con variantes, la talla viene en el valor de la variante
        val m = Calc.leerNombre("GUANTE PENALTY DELTA", "[T:9]", emptyList())
        assertEquals("9", m.talla)
        assertEquals("DELTA", m.modelo)
    }

    // ------------------------------------------------------------ versión 5

    private val medidas = listOf(Medida("PZA", "PIEZAS"), Medida("ZZ", "UNIDAD (SERVICIOS)"), Medida("DZN", "DOCENA"))

    @Test
    fun unidadDeMedidaSin() {
        assertEquals("PZA", Csv.codigoMedida("PIEZAS", medidas))
        assertEquals("PZA", Csv.codigoMedida("pieza", medidas))
        assertEquals("DZN", Csv.codigoMedida("DZN", medidas))
        assertEquals("", Csv.codigoMedida("BOLSA", medidas))
    }

    @Test
    fun exportacionSinComoLaPlantilla() {
        val sin = SinCode("OTROS ARTÍCULOS Y EQUIPO PARA DEPORTES O JUEGOS AL AIRE LIBRE", "38440", "464930")
        val st = Settings(sin = listOf(sin), medidas = medidas)
        val p = guante.copy(sin = "Otros artículos y equipo para deportes o juegos al aire libre")
        val r = Csv.exportSin(listOf(p, guante.copy(pos = 4, code = "3540", sin = "")), st)
        assertEquals(1, r.filas)
        assertEquals(1, r.omitidos.size)
        // sin cabecera: CodProductoSIN;CodigoCAEB;CodigoProductoContribuyente;Descripcion;PrecioBs;CodigoUnidadMedida
        val campos = r.texto.trimEnd().split(";")
        assertEquals(6, campos.size)
        assertEquals("38440", campos[0]); assertEquals("464930", campos[1]); assertEquals("3539", campos[2])
        assertEquals("342", campos[4]); assertEquals("PZA", campos[5])
        assertTrue(campos[3].startsWith("Guante penalty"))
    }

    @Test
    fun excelConFormatoOriginal() {
        val hoja = listOf(
            listOf("", "", "CATEGORIA:", "IMPLEMENTOS"),
            emptyList(),
            listOf("V", "NÚMERO", "CATEGORIA", "TIPO", "MARCA", "MODELO", "TALLA / TAMAÑO", "BARRAS LYV", "ULTIMA FECHA DE MODIFICACION", "VARIANTES"),
            listOf("", "1", "IMPLEMENTOS", "GUANTE", "PENALTY", "DELTA", "P", "3137", "46290", "[1,2]"),
            listOf("", "2", "IMPLEMENTOS", "GUANTE", "PENALTY", "DELTA", "M", "3838", "46290", "[2,1]"),
            listOf("", "3", "IMPLEMENTOS", "BALÓN", "MOLTEN", "V5", "", "0137", "", "")
        )
        val r = Csv.importLibro(listOf("IMPLEMENTOS" to hoja)) { "g1" }
        assertEquals(3, r.products.size)
        assertEquals("2026-09-25", r.products[0].fecha)
        assertEquals("g1", r.products[0].grupo)
        assertEquals("g1", r.products[1].grupo)
        assertNull(r.products[2].grupo)
        assertEquals("0137", r.products[2].code)
    }

    @Test
    fun listasDeConfiguracionDesdeExcel() {
        val sinHoja = listOf(
            listOf("Nro.", "Código Producto SIN", "Código Actividad CAEB", "Descripción Producto SIN"),
            listOf("1", "28210", "475100", "PANTIMEDIAS O MALLAS")
        )
        val medHoja = listOf(
            listOf("Nro.", "Código Unidad de Medida", "Descripción Unidad de Medida"),
            listOf("1", "Q", "QUINTAL"), listOf("28", "PZA", "PIEZAS")
        )
        val cfg = ConfigImport.detectar(listOf(sinHoja, medHoja))
        assertEquals(listOf(SinCode("PANTIMEDIAS O MALLAS", "28210", "475100")), cfg.sin)
        assertEquals(2, cfg.medidas!!.size)
        val st = cfg.aplicar(Settings(unidades = listOf("PIEZAS", "BOLSITA")), listOf("BOLSITA"))
        assertEquals(listOf("QUINTAL", "PIEZAS", "BOLSITA"), st.unidades)
        assertEquals("28210", st.sin.first().sin)
    }
}
