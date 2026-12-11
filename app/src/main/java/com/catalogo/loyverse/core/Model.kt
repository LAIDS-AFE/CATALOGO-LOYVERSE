package com.catalogo.loyverse.core

/** Estados de sincronización con Loyverse (equivalen a los colores de la columna "CHECK LOYVERSE" del Excel). */
object LyvState {
    const val ADDED = "added"      // naranja: añadido
    const val SYNC = "sync"        // actualizado / sincronizado
    const val DELETED = "deleted"  // azul: borrado en Loyverse
    const val INV = "inv"          // verde agua: inventario actualizado
    const val PEND = "pend"        // ámbar: cambiado en la app después de subirlo (falta ACTUALIZAR)

    fun label(s: String?): String = when (s) {
        ADDED -> "Añadido"
        SYNC -> "Sincronizado"
        DELETED -> "Borrado"
        INV -> "Inventario"
        PEND -> "Cambios sin subir"
        else -> "No subido"
    }

    /** El producto existe en Loyverse (para ofrecer subir los cambios al guardar). */
    fun enLoyverse(s: String?): Boolean = s == ADDED || s == SYNC || s == INV || s == PEND
}

/**
 * Un producto (una fila de la tabla del Excel).
 * pos   = "NÚMERO" (I3 del Excel): orden y navegación.
 * code  = código interno de 4 dígitos (columna AA, "BARRAS LYV"). Es el código que se sube a Loyverse.
 * grupo = identificador del grupo de variantes. La relación de variantes se guarda por producto/código,
 *         nunca por número de fila, así que insertar o borrar filas no la rompe.
 */
data class Product(
    val id: Long = 0L,
    val pos: Int = 1,
    val cat: String = "",
    val tipo: String = "",
    val marca: String = "",
    val modelo: String = "",
    val mat: String = "",
    val barras: String = "",
    val color: String = "",
    val talla: String = "",
    val disc: String = "",
    val unidad: String = "",
    val cant: Double? = null,
    val costo: Double? = null,
    val costoAnt: Double? = null,
    val costoAct: Double? = null,
    val pond: Double = 0.0,
    val sin: String = "",
    val code: String = "",
    val img: String = "",
    val fecha: String = "",        // última modificación "yyyy-MM-dd HH:mm"
    val valid: Boolean = false,
    val lyv: String? = null,
    val grupo: String? = null,
    val creado: String = "",       // fecha de registro "yyyy-MM-dd HH:mm"
    val stock: Double? = null      // existencia en Loyverse (última lectura); null = sin dato
)

/** Un registro del historial de precios de un producto. */
data class PriceEntry(
    val fecha: String, val sku: String, val costo: Double?, val cant: Double?, val pond: Double,
    val gn: Double?, val iva: Double?, val precio: Double?
)

/**
 * Categoría: nombre, RANGO de SKU (p. ej. 0000–1999 para balones) y UUID de su categoría en Loyverse.
 * El SKU de un producto nuevo se genera dentro del rango de su categoría.
 */
data class Category(val name: String, val desde: Int, val hasta: Int, val uuid: String) {
    fun contiene(sku: String): Boolean = sku.length == 4 && sku.all { it.isDigit() } && sku.toInt() in desde..hasta
    fun rangoTxt(): String = "%04d–%04d".format(desde, hasta)
}

data class SinCode(val desc: String, val sin: String, val caeb: String)

/** Unidad de medida del SIN: código (PZA, ZZ, DZN…) y descripción (PIEZAS, UNIDAD (SERVICIOS)…). */
data class Medida(val code: String, val desc: String)

data class Visibility(val mode: String = "always", val field: String = "code", val value: String = "")

/** Elemento de la etiqueta. Posición y tamaño en % del ancho/alto de la etiqueta; tamaño de letra en % del ancho. */
data class LabelElement(
    val id: String,
    val name: String,
    val type: String = "text", // text | barcode | qr | circle | line
    val x: Double = 10.0,
    val y: Double = 10.0,
    val w: Double = 40.0,
    val h: Double = 10.0,
    val rot: Int = 0,           // 0, -90, 90, 180
    val tpl: String = "",
    val size: Double = 6.0,
    val weight: Int = 600,
    val align: String = "center", // left | center | right
    val font: String = "cond",     // cond | grot | mono
    val upper: Boolean = true,
    val dash: Boolean = false,
    val wrap: Boolean = false,
    val fmt: String = "CODE128",   // CODE128 | EAN13 | CODE39
    val vis: Visibility = Visibility()
)

data class LabelDesign(
    val shape: String = "circle",  // circle | round | rect
    val border: String = "dotted", // dotted | dashed | solid | none
    val elements: List<LabelElement> = emptyList()
)

data class Settings(
    val gn: Double = 40.0,
    val iva: Double = 16.0,
    val gns: List<Double> = Defaults.GNS,
    val ponds: List<Double> = Defaults.PONDS,
    val cats: List<Category> = Defaults.CATS,
    val tallas: List<String> = Defaults.TALLAS,
    val disc: List<String> = Defaults.DISC,
    val unidades: List<String> = emptyList(),   // siempre = descripciones de "medidas"
    val sin: List<SinCode> = emptyList(),
    val medidas: List<Medida> = emptyList(),
    val sinFecha: String = "",                  // última importación de Códigos_Productos_SIN ("" = nunca)
    val medidasFecha: String = "",              // última importación de Códigos_Unidades_Medida
    val label: LabelDesign = Defaults.label(),
    val empresaNombre: String = "",
    val empresaDir: String = "",
    val empresaPago: String = "Formas de pago: transferencia bancaria, pago con código QR o depósito en cuenta.",
    val empresaValidez: String = "Precios válidos por 15 días a partir de la fecha de emisión.",
    val empresaFactura: String = "Todos los precios incluyen factura.",
    val logoPath: String = "",
    val token: String = "",
    val storeId: String = "",
    val dark: Boolean = false,
    val font: String = "jost",     // jost | inter | sistema | condensada | serif
    val fontScale: Double = 0.92,  // tamaño del texto: 0.78 · 0.85 · 0.92 (normal) · 1.0 · 1.1
    val csvSep: String = ";",
    val uiScale: Double = 1.0,     // densidad de la interfaz: 0.8 · 0.9 · 1.0 (normal) · 1.1
    val print: PrintParams = PrintParams(),
    // conexiones a Loyverse: token, cats y storeId de arriba son SIEMPRE los de la conexión y tienda activas
    val conexiones: List<Conexion> = emptyList(),
    val conActiva: String = "",
    val tiendaActiva: String = ""
)

/** Una tienda de una cuenta de Loyverse, con sus propias categorías (y UUID). */
data class Tienda(val id: String, val nombre: String, val storeId: String, val cats: List<Category>)

/** Una cuenta (token) de Loyverse con nombre para diferenciarla y sus tiendas. */
data class Conexion(val id: String, val nombre: String, val token: String, val tiendas: List<Tienda>)

/**
 * Parámetros de impresión de la etiqueta (Configuración → Impresión).
 * Los valores por defecto reproducen la macro CELDAM2 del Excel: Sunmi de 58 mm (48 mm = 384 puntos imprimibles),
 * 2 etiquetas de 25 × 25 mm por lado, la segunda girada 180°, recorte de 1,5 mm por lado y estirado a 384 px,
 * más 11 puntos (≈1,4 mm) de avance para el corte.
 */
data class PrintParams(
    val metodo: String = "ask",        // ask | sunmi | usb | bridge | android
    val papelMm: Double = 58.0,        // ancho del rollo
    val imprimibleMm: Double = 48.0,   // ancho que imprime el cabezal
    val puntosMm: Double = 8.0,        // 8 = 203 dpi, 12 = 300 dpi
    val etqAnchoMm: Double = 25.0,
    val etqAltoMm: Double = 25.0,
    val columnas: Int = 2,             // etiquetas por fila ("por lado")
    val filas: Int = 1,                // filas por impresión
    val sepHMm: Double = 0.0,          // espacio entre columnas
    val sepVMm: Double = 0.0,          // espacio entre filas
    val margenMm: Double = 0.0,        // margen izquierdo y derecho
    val girarAlternas: Boolean = true, // la 2.ª, 4.ª… girada 180°
    val recorteMm: Double = 1.5,       // compensación del Excel: se recorta a cada lado…
    val ajustarAncho: Boolean = true,  // …y se estira al ancho imprimible
    val avanceMm: Double = 1.4,        // papel extra al final para cortar
    val copias: Int = 1,
    val bridgePaquete: String = "com.example.printbridge",
    val bridgeServicio: String = ".PrintBridgeService"
)

/**
 * Renglón de la lista de compras o de la cotización. Se relaciona con el producto por su CÓDIGO INTERNO
 * (no por número de fila), así que insertar, borrar o reordenar filas no lo altera.
 */
data class ListItem(val code: String, val cant: Int, val unidad: String = "PIEZA")

/** Unidades de venta de la cotización y cuántas piezas son. */
object UnidadesVenta {
    val LISTA: List<Pair<String, Int>> = listOf("PIEZA" to 1, "PAR" to 2, "MEDIA DOCENA" to 6, "DOCENA" to 12, "CENTENA" to 100)
    fun factor(u: String): Int = LISTA.firstOrNull { it.first == u }?.second ?: 1
}

/** GN mínimo permitido (en Configuración y en la cotización). */
const val GN_MINIMO = 15.0
