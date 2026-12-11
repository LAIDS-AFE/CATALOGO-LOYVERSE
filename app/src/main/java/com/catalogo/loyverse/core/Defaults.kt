package com.catalogo.loyverse.core

/** Valores iniciales tomados de la hoja "Unidades" del Excel. Todos se pueden editar en Configuración. */
object Defaults {
    val GNS: List<Double> = listOf(15.0, 20.0, 30.0, 40.0, 50.0, 60.0, 70.0, 80.0, 90.0, 100.0)
    val PONDS: List<Double> = listOf(0.0, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0, 15.0, 20.0, 25.0, 30.0)

    /** Dígito con el que empieza el código interno de cada categoría (el mismo que comprobaba el botón AÑADIR). */
    val CATS: List<Category> = listOf(
        Category("BALONES", 1000, 1999, "c8e93ffa-e73c-4b98-867d-17134b2f46bc"),
        Category("PRENDAS", 2000, 2999, "f5e026f1-6b83-4123-b0c8-9bbc7211f3aa"),
        Category("IMPLEMENTOS", 3000, 3999, "a815c081-45f8-4d41-ae80-1e55c20d80aa"),
        Category("COMPLEMENTOS", 4000, 4999, "67ef6f23-023d-46a6-b0bd-bd850edd8d82"),
        Category("SERVICIOS", 5000, 5999, "88fa8864-4e22-491d-949c-912e0cc3922c")
    )

    val TALLAS: List<String> = listOf(
        "S", "M", "L", "XL", "XXL", "XXXL", "XXXXL", "XXXXXL", "P", "G", "VARIANTE", "NP", "3.5"
    ) + (1..16).map { it.toString() }

    val DISC: List<String> = listOf(
        "FÚTBOL", "FÚTBOL SALA", "VOLEYBOL", "BALONCESTO", "WALLY", "BEISBOL", "RAQUETBOL", "TENIS",
        "BOXEO", "PRENDAS", "GIMNASIA", "NATACIÓN", "ENTRENAMIENTO", "ORTOPEDICO", "SERVICIOS", "PROTECCIÓN", "NP"
    )

    private fun t(
        id: String, name: String, x: Double, y: Double, w: Double, h: Double, tpl: String, size: Double,
        weight: Int = 600, align: String = "center", font: String = "cond", upper: Boolean = true,
        dash: Boolean = false, wrap: Boolean = false, rot: Int = 0, vis: Visibility = Visibility()
    ) = LabelElement(
        id = id, name = name, type = "text", x = x, y = y, w = w, h = h, rot = rot, tpl = tpl, size = size,
        weight = weight, align = align, font = font, upper = upper, dash = dash, wrap = wrap, vis = vis
    )

    /** Diseño de la etiqueta redonda (formato enviado por el usuario). */
    fun label(): LabelDesign = LabelDesign(
        shape = "circle",
        border = "dotted",
        elements = listOf(
            t("marca", "Marca", 20.0, 4.0, 60.0, 6.0, "{marca}", 6.0),
            t("modelo", "Modelo y talla", 17.0, 10.5, 66.0, 25.0, "{modelo} {talla}", 7.6, weight = 700, dash = true, wrap = true),
            t("precio", "Precio", 74.0, 1.0, 25.0, 8.0, "{precio:1}", 7.6, weight = 700, align = "right"),
            LabelElement(
                id = "barcode", name = "Código de barras", type = "barcode", x = 15.5, y = 36.0, w = 63.0, h = 42.0,
                tpl = "{code}", fmt = "CODE128", vis = Visibility("filled", "code", "")
            ),
            t(
                "aviso", "Aviso sin código", 15.0, 50.0, 70.0, 12.0, "Sin código interno: guarda la fila", 5.0,
                weight = 400, upper = false, wrap = true, vis = Visibility("empty", "code", "")
            ),
            LabelElement(id = "agujero", name = "Agujero", type = "circle", x = 5.5, y = 33.0, w = 6.0, h = 6.0),
            t("logo", "Logo", 0.0, 49.0, 20.0, 12.0, "AD", 11.0, weight = 800, font = "grot", rot = -90),
            t(
                "ref", "Referencia", 66.0, 53.5, 42.0, 7.0, "{ref}", 6.6, weight = 400, rot = -90,
                vis = Visibility("filled", "code", "")
            )
        )
    )
}
