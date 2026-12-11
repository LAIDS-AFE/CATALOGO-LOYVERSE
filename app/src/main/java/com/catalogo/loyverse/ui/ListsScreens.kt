package com.catalogo.loyverse.ui

import android.app.Activity
import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catalogo.loyverse.core.Calc
import com.catalogo.loyverse.core.GN_MINIMO
import com.catalogo.loyverse.core.UnidadesVenta
import com.catalogo.loyverse.data.Db
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.catalogo.loyverse.print.Documents
import com.catalogo.loyverse.print.SunmiPrinter
import java.util.Calendar
import java.util.Locale

// ======================================================================== cantidad (− 3 +)
@Composable
fun QtyStepper(value: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier, ink: Color? = null, line: Color? = null, height: Dp = 36.dp) {
    val c = LocalColors.current
    val fg = ink ?: c.ink2
    val ln = line ?: c.line
    var txt by remember(value) { mutableStateOf(value.toString()) }
    Row(modifier.border(1.dp, ln).height(height), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(34.dp).fillMaxHeight().clickable { if (value > 1) onChange(value - 1) }, contentAlignment = Alignment.Center) {
            Txt("−", size = 18.sp, color = c.acc2, weight = FontWeight.SemiBold)
        }
        BasicTextField(
            value = txt,
            onValueChange = { t ->
                txt = t.filter { it.isDigit() }.take(5)
                txt.toIntOrNull()?.let { if (it >= 1 && it != value) onChange(it) }
            },
            singleLine = true,
            textStyle = TextStyle(color = fg, fontSize = 15.sp, fontFamily = LocalFont.current, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(c.acc),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(48.dp)
        )
        Box(Modifier.width(34.dp).fillMaxHeight().clickable { onChange(value + 1) }, contentAlignment = Alignment.Center) {
            Txt("+", size = 18.sp, color = c.acc2, weight = FontWeight.SemiBold)
        }
    }
}

// ======================================================================== «Comprar / cotizar» la ficha actual (botón superior derecho)
/** Ventana a lo ancho de la pantalla (sin paneles laterales deslizantes): nombre, modelo, barras y cantidad. */
@Composable
fun BuyQuoteDialog(vm: AppVM) {
    val c = LocalColors.current
    if (!vm.drawer) return
    val p = vm.current()
    AppSheet("Comprar / cotizar", { vm.drawer = false }, icon = Icons.Filled.AddShoppingCart) {
            if (p == null || p.code.isEmpty()) {
                Txt(if (p == null) "Esta ficha no está guardada. Guárdala primero." else "Esta ficha no tiene SKU: guárdala para generarlo.", size = 14.sp, color = c.mut)
            } else {
                val enC = vm.itemOf(Db.COMPRAS, p.code)
                val enQ = vm.itemOf(Db.COTIZACION, p.code)
                var cant by remember(p.id, enC?.cant, enQ?.cant) { mutableStateOf(enC?.cant ?: enQ?.cant ?: 1) }
                Grid(
                    cols = 2, gap = GAP,
                    cells = listOf(
                        Cell(1) { m -> Column(m) { Label("Nombre"); Txt(Calc.nombreCorto(p), size = 15.sp, weight = FontWeight.Medium, color = c.ink2) } },
                        Cell(1) { m -> Column(m) { Label("Modelo"); Txt(Calc.modeloT(p).ifEmpty { "—" }, size = 15.sp, color = c.ink2) } },
                        Cell(1) { m -> Column(m) { Label("SKU"); Txt(p.code, size = 15.sp, weight = FontWeight.SemiBold, color = c.acc2) } },
                        Cell(1) { m -> Column(m) { Label("Barras fabricante"); Txt(p.barras.ifEmpty { "—" }, size = 15.sp, color = c.ink2) } }
                    )
                )
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Label("Cantidad")
                    QtyStepper(cant, { cant = it }, height = FIELD_H)
                }
                Grid(
                    cols = 2, gap = 8.dp,
                    cells = listOf(
                        Cell(1) { m -> Pill(if (enC != null) "Actualizar compra" else "A compras", { vm.addCurrentTo(Db.COMPRAS, cant) }, m, primary = true, icon = Icons.Filled.ShoppingCart) },
                        Cell(1) { m -> Pill(if (enQ != null) "Actualizar cotiz." else "A cotización", { vm.addCurrentTo(Db.COTIZACION, cant) }, m, primary = true, icon = Icons.Filled.Description) },
                        Cell(1) { m -> Pill("Ver compras (${vm.compras.size})", { vm.drawer = false; vm.page = Page.COMPRAS }, m, small = true) },
                        Cell(1) { m -> Pill("Ver cotización (${vm.cotizacion.size})", { vm.drawer = false; vm.page = Page.COTIZACION }, m, small = true) }
                    )
                )
                Txt("En compras: ${enC?.cant ?: 0}  ·  En cotización: ${enQ?.cant ?: 0}", size = 12.sp, color = c.mut, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
    }
}

// ======================================================================== lista de compras
@Composable
fun ComprasScreen(vm: AppVM, activity: Activity) {
    val c = LocalColors.current
    val ctx = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 600.dp
        val rows = vm.compras.mapNotNull { item -> vm.byCode(item.code)?.let { p -> item to p } }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = if (narrow) 10.dp else PAD, vertical = GAP),
            verticalArrangement = Arrangement.spacedBy(GAP)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt("Lista de compras", size = 20.sp, weight = FontWeight.SemiBold, color = c.ink2, modifier = Modifier.weight(1f))
                if (vm.compras.isNotEmpty()) Pill("Vaciar", { vm.clearCompras() }, small = true, danger = true, icon = Icons.Filled.DeleteSweep)
            }
            Txt("Añade con el buscador o la cámara de arriba.", size = 12.5.sp, color = c.mut)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("Bajo el mínimo…", { vm.minDialog = true }, Modifier.weight(1f), small = true, icon = Icons.Filled.Inventory)
                Row(
                    Modifier.weight(1f).height(BTN_S).clip(RoundedCornerShape(50)).border(1.dp, c.line2, RoundedCornerShape(50))
                        .clickable { vm.verPreciosCompra = !vm.verPreciosCompra }.padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = vm.verPreciosCompra, onCheckedChange = { vm.verPreciosCompra = it }, colors = CheckboxDefaults.colors(checkedColor = c.acc))
                    Txt("Precios por mayor", size = 12.sp, color = c.ink2, maxLines = 1)
                }
            }
            if (rows.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, c.line, RoundedCornerShape(12.dp)).background(c.card).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.ShoppingCart, contentDescription = null, tint = c.line2, modifier = Modifier.size(36.dp))
                    Txt("La lista está vacía.", size = 14.sp, color = c.mut)
                }
            } else {
                Panel("${rows.size} productos · ${rows.sumOf { it.first.cant }} unidades", Modifier.fillMaxWidth(), icon = Icons.Filled.ShoppingCart,
                    actions = { Txt(Documents.fechaDmy(vm.today()), size = 12.sp, color = c.mut) }) {
                    Row(Modifier.fillMaxWidth().background(c.soft).padding(horizontal = PAD, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Head("Producto", Modifier.weight(1f))
                        if (!narrow) Head("Modelo", Modifier.weight(1f))
                        if (!narrow) Head("Barras fabricante", Modifier.width(130.dp))
                        Head("Cantidad", Modifier.width(118.dp), TextAlign.Center)
                        if (vm.verPreciosCompra && !narrow) {
                            Head("P. mayor", Modifier.width(84.dp), TextAlign.End)
                            Head("Subtotal", Modifier.width(84.dp), TextAlign.End)
                        }
                        Box(Modifier.width(36.dp))
                    }
                    rows.forEach { (item, p) ->
                        Hr()
                        Row(Modifier.fillMaxWidth().padding(horizontal = PAD, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                Txt(Calc.nombreCorto(p), size = 14.sp, color = c.ink2, weight = FontWeight.Medium)
                                Txt("SKU ${p.code}" + if (narrow && Calc.modeloT(p).isNotEmpty()) " · " + Calc.modeloT(p) else "", size = 11.5.sp, color = c.mut)
                                if (narrow && p.barras.isNotEmpty()) Txt("Barras ${p.barras}", size = 11.5.sp, color = c.mut)
                                if (narrow && vm.verPreciosCompra) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PrecioMayor(vm, p)
                                    Txt("Subtotal ${Calc.money(p.costo?.let { it * item.cant })}", size = 12.sp, weight = FontWeight.SemiBold, color = c.ink2)
                                }
                            }
                            if (!narrow) Txt(Calc.modeloT(p), size = 13.sp, color = c.ink2, modifier = Modifier.weight(1f).padding(end = 8.dp))
                            if (!narrow) Txt(p.barras.ifEmpty { "—" }, size = 13.sp, color = c.ink2, modifier = Modifier.width(130.dp), maxLines = 1)
                            QtyStepper(item.cant, { n -> vm.setCant(Db.COMPRAS, item.code, n) }, Modifier.width(118.dp))
                            if (vm.verPreciosCompra && !narrow) {
                                Box(Modifier.width(84.dp), contentAlignment = Alignment.CenterEnd) { PrecioMayor(vm, p) }
                                Txt(Calc.money(p.costo?.let { it * item.cant }), size = 13.sp, weight = FontWeight.Bold, color = c.ink2, modifier = Modifier.width(84.dp), maxLines = 1, align = TextAlign.End)
                            }
                            Box(Modifier.width(36.dp), contentAlignment = Alignment.CenterEnd) {
                                Icon(Icons.Filled.Close, contentDescription = "Quitar", tint = c.bad, modifier = Modifier.clip(CircleShape).clickable { vm.removeItem(Db.COMPRAS, item.code) }.padding(8.dp).size(16.dp))
                            }
                        }
                    }
                    if (vm.verPreciosCompra) {
                        Hr()
                        val totalMayor = rows.sumOf { (it.second.costo ?: 0.0) * it.first.cant }
                        Row(Modifier.fillMaxWidth().padding(horizontal = PAD, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Txt("Total a precio por mayor, sin GN, ponderación ni IVA (no se imprime)", size = 12.sp, color = c.mut, modifier = Modifier.weight(1f))
                            Txt("Bs. ${Calc.money(totalMayor)}", size = 16.sp, weight = FontWeight.Bold, color = c.acc2)
                        }
                    }
                    Hr()
                    AccionesLista(
                        cols = if (narrow) 2 else 5, modifier = Modifier.padding(PAD),
                        otros = listOfNotNull(
                            Cell(1) { m ->
                                CopiarCompartir(m, {
                                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Lista de compras", vm.listaTexto()))
                                    vm.registrarCopia(Db.COMPRAS, "copiada")
                                    vm.say("Lista copiada")
                                }, { vm.compartirCompras(activity, false) })
                            },
                            Cell(1) { m -> Pill("PDF", { vm.compartirCompras(activity, true) }, m, small = true, icon = Icons.Filled.PictureAsPdf) },
                            if (SunmiPrinter.available()) Cell(1) { m -> Pill("Ticket", { vm.ticketCompras() }, m, small = true, icon = Icons.Filled.Receipt) } else null,
                            Cell(1) { m -> Pill("Guardar copia", { vm.guardarCopia(Db.COMPRAS) }, m, small = true, icon = Icons.Filled.Save) }
                        ),
                        imprimir = Cell(1) { m -> Pill("Imprimir", { vm.imprimirCompras(activity) }, m, small = true, primary = true, icon = Icons.Filled.Print) }
                    )
                }
            }
            CopiasPanel(vm, Db.COMPRAS, narrow)
            SpacerH(48.dp)
        }
    }
    if (vm.minDialog) MinimoDialog(vm) { vm.minDialog = false }
}

/** Precio por mayor (costo de la presentación), editable: al cambiarlo pregunta si se guarda como nuevo precio. */
@Composable
private fun PrecioMayor(vm: AppVM, p: com.catalogo.loyverse.core.Product) {
    val c = LocalColors.current
    var editar by remember { mutableStateOf(false) }
    Txt(Calc.money(p.costo), size = 13.sp, weight = FontWeight.SemiBold, color = c.acc2, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).border(1.dp, c.line2, RoundedCornerShape(6.dp)).clickable { editar = true }.padding(horizontal = 6.dp, vertical = 4.dp))
    if (editar) InputDialog("Precio por mayor", "Bs. por presentación de ${Calc.fmt(p.cant ?: 1.0)}", p.costo?.let { Calc.vbStr(it) } ?: "", { editar = false }, KeyboardType.Decimal) { t ->
        editar = false
        val v = Calc.parseNum(t)
        if (v == null || v < 0) vm.say("Escribe un número válido") else vm.guardarPrecioMayor(p.code, v)
    }
}

/** «Bajo el mínimo»: categoría (obligatoria, para consultar solo esos productos), mínimo y hasta cuánto reponer. */
@Composable
private fun MinimoDialog(vm: AppVM, onClose: () -> Unit) {
    val c = LocalColors.current
    val cats = vm.settings.cats.map { it.name }
    var cat by remember { mutableStateOf("") }
    var minimo by remember { mutableStateOf("6") }
    var hasta by remember { mutableStateOf("12") }
    var err by remember { mutableStateOf("") }
    val n = if (cat.isEmpty()) 0 else vm.products.count { it.code.isNotEmpty() && it.cat.equals(cat, true) }
    AppSheet("Bajo el mínimo", onClose, icon = Icons.Filled.Inventory, buttons = listOf(
        SheetBtn("Cancelar", onClose),
        SheetBtn("Buscar y añadir", {
            val mn = Calc.parseNum(minimo)
            val h = Calc.parseNum(hasta) ?: mn
            when {
                cat.isEmpty() -> err = "Elige la categoría."
                mn == null || mn < 0 -> err = "La existencia mínima debe ser un número."
                h == null || h < mn -> err = "«Reponer hasta» debe ser mayor o igual que el mínimo."
                n == 0 -> err = "No hay productos con SKU en $cat."
                else -> { onClose(); vm.sugerirBajoMinimo(cat, mn, h) }
            }
        }, primary = true)
    )) {
        Txt("Solo se consultan en Loyverse las existencias de la categoría elegida.", size = 13.sp, color = c.mut)
        SelectField("Categoría", cat, cats, { cat = it; err = "" }, Modifier.fillMaxWidth(), required = true, allowEmpty = false)
        if (cat.isNotEmpty()) Txt("$n productos con SKU en $cat", size = 12.sp, color = c.acc2)
        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
            Field("Existencia mínima", minimo, { minimo = it; err = "" }, Modifier.weight(1f), keyboard = KeyboardType.Decimal, required = true)
            Field("Reponer hasta", hasta, { hasta = it; err = "" }, Modifier.weight(1f), keyboard = KeyboardType.Decimal)
        }
        Txt("Ejemplo: mínimo 6 y reponer hasta 12 → si quedan 4, se piden 8.", size = 12.sp, color = c.mut)
        if (err.isNotEmpty()) Txt(err, size = 13.sp, color = c.bad)
    }
}

@Composable
private fun Head(t: String, modifier: Modifier, align: TextAlign = TextAlign.Start, color: Color? = null) {
    val c = LocalColors.current
    Box(modifier, contentAlignment = if (align == TextAlign.End) Alignment.CenterEnd else Alignment.CenterStart) {
        Txt(t, size = 10.5.sp, weight = FontWeight.SemiBold, upper = true, spacing = 1.sp, color = color ?: c.mut, maxLines = 1)
    }
}

/** Botones que bajan de línea cuando no caben. */
@Composable
private fun FlowButtons(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically, content = content
    )
}

// ======================================================================== cotización
private val Q_INK = Color(0xFF111111)
private val Q_MUT = Color(0xFF666666)
private val Q_LINE = Color(0xFFDDDDDD)
private val Q_HEAD = Color(0xFFF0F2F8)

@Composable
fun CotizacionScreen(vm: AppVM, activity: Activity) {
    val c = LocalColors.current
    val ctx = LocalContext.current
    val s = vm.settings
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 600.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = if (narrow) 8.dp else PAD, vertical = GAP),
            verticalArrangement = Arrangement.spacedBy(GAP)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt("Cotización", size = 20.sp, weight = FontWeight.SemiBold, color = c.ink2, modifier = Modifier.weight(1f), maxLines = 1)
                PreciosCotizacion(vm)
                Pill("Vaciar", { vm.clearCotizacion() }, small = true, danger = true, icon = Icons.Filled.DeleteSweep)
            }
            Txt("Añade con el buscador o la cámara de arriba.", size = 12.5.sp, color = c.mut)
            // hoja de la cotización (siempre blanca, como el papel)
            val rows = vm.quoteRows()
            val total = vm.quoteTotal(rows)
            Column(
                Modifier.fillMaxWidth().widthIn(max = 860.dp).align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(6.dp)).background(Color.White).border(1.dp, c.line, RoundedCornerShape(6.dp))
                    .padding(if (narrow) 14.dp else 32.dp)
            ) {
                // encabezado
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val logo = vm.logoPapel
                    if (logo != null) Image(logo.asImageBitmap(), "Logo", Modifier.heightIn(max = 70.dp).widthIn(max = if (narrow) 90.dp else 160.dp))
                    else Box(Modifier.size(72.dp, 54.dp).border(1.dp, Color(0xFFAAAAAA)), contentAlignment = Alignment.Center) {
                        Txt("Sube tu logo en Configuración", size = 9.sp, color = Color(0xFF888888), modifier = Modifier.padding(4.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        if (s.empresaNombre.isNotBlank()) Txt(s.empresaNombre, size = 15.sp, weight = FontWeight.Bold, color = Q_INK)
                        if (s.empresaDir.isNotBlank()) Txt(s.empresaDir, size = 12.5.sp, color = Q_INK)
                        else Txt("Agrega la dirección en Configuración → Empresa", size = 12.sp, color = Color(0xFF888888))
                    }
                    if (!narrow) Txt("COTIZACIÓN", size = 28.sp, weight = FontWeight.Bold, color = Q_INK, spacing = 1.sp)
                }
                if (narrow) Txt("COTIZACIÓN", size = 22.sp, weight = FontWeight.Bold, color = Q_INK, spacing = 1.sp, modifier = Modifier.padding(top = 8.dp))
                Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(3.dp).background(Q_INK))

                // cliente y fecha
                Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Txt("Cliente", size = 11.sp, weight = FontWeight.SemiBold, color = Q_MUT)
                        PaperField(vm.qCliente, { vm.setQuoteMeta(cliente = it) }, "Nombre del cliente")
                    }
                    Column(Modifier.width(if (narrow) 120.dp else 170.dp)) {
                        Txt("Fecha", size = 11.sp, weight = FontWeight.SemiBold, color = Q_MUT)
                        Box(
                            Modifier.fillMaxWidth().border(1.dp, Color(0xFFCCCCCC)).clickable { pickDate(ctx, vm.qFecha) { vm.setQuoteMeta(fecha = it) } }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                        ) { Txt(Documents.fechaDmy(vm.qFecha), size = 15.sp, color = Q_INK) }
                    }
                }

                // tabla: en pantallas anchas, columnas; en teléfono vertical, cada producto en dos líneas
                if (!narrow) {
                    Row(Modifier.fillMaxWidth().background(Q_HEAD).padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Head("N.º", Modifier.width(28.dp), TextAlign.End, Q_INK)
                        Head("Código", Modifier.width(52.dp).padding(start = 8.dp), color = Q_INK)
                        Head("Nombre", Modifier.weight(1f).padding(start = 8.dp), color = Q_INK)
                        Head("Cant.", Modifier.width(104.dp), TextAlign.Center, Q_INK)
                        Head("Unidad", Modifier.width(112.dp).padding(start = 6.dp), color = Q_INK)
                        Head("P. unitario", Modifier.width(92.dp), TextAlign.End, Q_INK)
                        Head("Subtotal", Modifier.width(100.dp), TextAlign.End, Q_INK)
                        Box(Modifier.width(32.dp))
                    }
                }
                Box(Modifier.fillMaxWidth().height(2.dp).background(Q_INK))
                if (rows.isEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Txt("Sin productos. Búscalos arriba o usa «Comprar / cotizar» desde la ficha.", size = 13.sp, color = Color(0xFF777777))
                    }
                }
                rows.forEachIndexed { i, r ->
                    if (!narrow) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Txt("${i + 1}", size = 13.sp, color = Q_MUT, modifier = Modifier.width(28.dp), maxLines = 1, align = TextAlign.End)
                            Txt(r.code, size = 13.sp, weight = FontWeight.SemiBold, color = Q_INK, modifier = Modifier.width(52.dp).padding(start = 8.dp), maxLines = 1)
                            Txt(r.nombre, size = 13.sp, color = Q_INK, modifier = Modifier.weight(1f).padding(start = 8.dp, end = 6.dp))
                            Box(Modifier.width(104.dp), contentAlignment = Alignment.Center) { MiniStepper(r.cant) { n -> vm.setCant(Db.COTIZACION, r.code, n) } }
                            Box(Modifier.width(112.dp).padding(start = 6.dp)) { UnidadPicker(r.unidad) { u -> vm.setUnidad(r.code, u) } }
                            Txt(Calc.money(r.unit), size = 13.sp, weight = FontWeight.Bold, color = Q_INK, modifier = Modifier.width(92.dp), maxLines = 1, align = TextAlign.End)
                            Txt(Calc.money(r.subtotal), size = 13.sp, weight = FontWeight.Bold, color = Q_INK, modifier = Modifier.width(100.dp), maxLines = 1, align = TextAlign.End)
                            Box(Modifier.width(32.dp), contentAlignment = Alignment.CenterEnd) {
                                Txt("✕", size = 14.sp, color = c.bad, modifier = Modifier.clickable { vm.removeItem(Db.COTIZACION, r.code) }.padding(6.dp))
                            }
                        }
                    } else {
                        // línea 1: número, SKU y nombre completo; línea 2: cantidad, unidad, precio y subtotal (ancho según el texto)
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.Top) {
                                Txt("${i + 1}.", size = 13.sp, color = Q_MUT, maxLines = 1)
                                SpacerW(6.dp)
                                Txt(r.code, size = 13.sp, weight = FontWeight.SemiBold, color = Q_INK, maxLines = 1)
                                SpacerW(8.dp)
                                Txt(r.nombre, size = 13.sp, color = Q_INK, modifier = Modifier.weight(1f))
                                Txt("✕", size = 14.sp, color = c.bad, modifier = Modifier.clickable { vm.removeItem(Db.COTIZACION, r.code) }.padding(start = 8.dp, end = 2.dp))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MiniStepper(r.cant) { n -> vm.setCant(Db.COTIZACION, r.code, n) }
                                UnidadPicker(r.unidad) { u -> vm.setUnidad(r.code, u) }
                                Txt("× ${Calc.money(r.unit)}", size = 12.sp, color = Q_MUT, maxLines = 1, modifier = Modifier.weight(1f))
                                Txt(Calc.money(r.subtotal), size = 14.sp, weight = FontWeight.Bold, color = Q_INK, maxLines = 1)
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Q_LINE))
                }
                Box(Modifier.fillMaxWidth().height(2.dp).background(Q_INK))
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt("TOTAL Bs.", size = 15.sp, weight = FontWeight.Bold, color = Q_INK, modifier = Modifier.weight(1f), align = TextAlign.End)
                    Txt(Calc.money(total), size = 18.sp, weight = FontWeight.Bold, color = Q_INK, modifier = Modifier.padding(start = 14.dp, end = if (narrow) 2.dp else 32.dp))
                }
                // leyendas
                Box(Modifier.fillMaxWidth().height(1.dp).background(Q_LINE))
                Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf(s.empresaPago, s.empresaValidez, s.empresaFactura).filter { it.isNotBlank() }.forEach { Txt(it, size = 13.sp, color = Q_INK) }
                }
            }
            AccionesLista(
                cols = if (narrow) 2 else 5, modifier = Modifier.fillMaxWidth().widthIn(max = 860.dp).align(Alignment.CenterHorizontally),
                otros = listOfNotNull(
                    Cell(1) { m ->
                        CopiarCompartir(m, {
                            if (vm.cotizacion.isEmpty()) vm.say("La cotización está vacía") else {
                                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Cotización", vm.cotizacionTexto()))
                                vm.registrarCopia(Db.COTIZACION, "copiada")
                                vm.say("Cotización copiada")
                            }
                        }, { vm.compartirCotizacionTexto(activity) })
                    },
                    Cell(1) { m -> Pill("PDF", { vm.compartirCotizacion(activity) }, m, small = true, icon = Icons.Filled.PictureAsPdf) },
                    if (SunmiPrinter.available()) Cell(1) { m -> Pill("Ticket", { vm.ticketCotizacion() }, m, small = true, icon = Icons.Filled.Receipt) } else null,
                    Cell(1) { m -> Pill("Guardar copia", { vm.guardarCopia(Db.COTIZACION) }, m, small = true, icon = Icons.Filled.Save) }
                ),
                imprimir = Cell(1) { m -> Pill("Imprimir", { vm.imprimirCotizacion(activity) }, m, small = true, primary = true, icon = Icons.Filled.Print) }
            )
            Box(Modifier.fillMaxWidth().widthIn(max = 860.dp).align(Alignment.CenterHorizontally)) { CopiasPanel(vm, Db.COTIZACION, narrow) }
            SpacerH(60.dp)
        }
    }
}

/** Selector de cantidad compacto: − n +. Tocar el número permite escribirlo. */
@Composable
private fun MiniStepper(value: Int, ink: Color = Q_INK, onChange: (Int) -> Unit) {
    var editar by remember { mutableStateOf(false) }
    Row(
        Modifier.height(30.dp).clip(RoundedCornerShape(6.dp)).border(1.dp, Color(0xFFCCCCCC), RoundedCornerShape(6.dp)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(28.dp).fillMaxHeight().clickable { if (value > 1) onChange(value - 1) }, contentAlignment = Alignment.Center) { Txt("−", size = 15.sp, color = Color(0xFF0058A8)) }
        Txt(value.toString(), size = 13.sp, weight = FontWeight.SemiBold, color = ink, maxLines = 1,
            modifier = Modifier.clickable { editar = true }.padding(horizontal = 6.dp))
        Box(Modifier.width(28.dp).fillMaxHeight().clickable { onChange(value + 1) }, contentAlignment = Alignment.Center) { Txt("+", size = 15.sp, color = Color(0xFF0058A8)) }
    }
    if (editar) InputDialog("Cantidad", "Cantidad", value.toString(), { editar = false }, KeyboardType.Number) { t ->
        editar = false
        t.trim().toIntOrNull()?.let { if (it >= 1) onChange(it.coerceAtMost(99999)) }
    }
}

/** Botones de la lista: los demás en rejilla y «Imprimir» siempre en la esquina inferior derecha. */
@Composable
private fun AccionesLista(cols: Int, otros: List<Cell>, imprimir: Cell, modifier: Modifier = Modifier) {
    val relleno = (cols - 1 - otros.size % cols + cols) % cols
    Grid(cols, otros + List(relleno) { Cell(1) { m -> Spacer(m) } } + imprimir, modifier, 8.dp)
}

/** Un solo botón para copiar el texto o compartirlo con otra app. */
@Composable
private fun CopiarCompartir(m: Modifier, onCopiar: () -> Unit, onCompartir: () -> Unit) {
    val c = LocalColors.current
    var abierto by remember { mutableStateOf(false) }
    Box(m) {
        Pill("Copiar / compartir", { abierto = true }, Modifier.fillMaxWidth(), small = true, icon = Icons.Filled.Share)
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            DropdownMenuItem(
                text = { Txt("Copiar texto", size = 14.sp, color = c.ink2) },
                leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = c.acc) },
                onClick = { abierto = false; onCopiar() }
            )
            DropdownMenuItem(
                text = { Txt("Compartir con otra app…", size = 14.sp, color = c.ink2) },
                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null, tint = c.acc) },
                onClick = { abierto = false; onCompartir() }
            )
        }
    }
}

/** Copias guardadas (con fecha) al final de la página, filtradas por un rango de fechas. */
@Composable
private fun CopiasPanel(vm: AppVM, tipo: String, narrow: Boolean) {
    val c = LocalColors.current
    val ctx = LocalContext.current
    var desde by remember { mutableStateOf("") }
    var hasta by remember { mutableStateOf("") }
    var rapido by remember { mutableStateOf("todo") }
    var abierto by remember { mutableStateOf<Long?>(null) }
    var limite by remember { mutableStateOf(20) }
    val lista = remember(vm.docsRev, desde, hasta) { vm.documentos(tipo, desde, hasta) }
    fun rango(clave: String, dias: Int?) {
        rapido = clave; limite = 20
        if (dias == null) { desde = ""; hasta = "" } else {
            val cal = Calendar.getInstance()
            hasta = String.format(Locale.US, "%04d-%02d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
            cal.add(Calendar.DAY_OF_MONTH, -dias)
            desde = String.format(Locale.US, "%04d-%02d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
        }
    }
    Panel(
        (if (tipo == Db.COMPRAS) "Listas guardadas" else "Cotizaciones guardadas") + " · ${lista.size}",
        Modifier.fillMaxWidth(), icon = Icons.Filled.History
    ) {
        Column(Modifier.padding(start = PAD, end = PAD, bottom = PAD), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Triple("hoy", "Hoy", 0), Triple("7", "7 días", 7), Triple("30", "30 días", 30), Triple("todo", "Todo", null)).forEach { (k, t, d) ->
                    val on = rapido == k
                    Chip(t, if (on) c.accSoft else c.card, if (on) c.acc2 else c.ink2, Modifier.clickable { rango(k, d) }, borderColor = if (on) c.acc else c.line2)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(GAP), verticalAlignment = Alignment.Bottom) {
                FechaCampo("Desde", desde, Modifier.weight(1f)) { desde = it; rapido = ""; limite = 20 }
                FechaCampo("Hasta", hasta, Modifier.weight(1f)) { hasta = it; rapido = ""; limite = 20 }
            }
            if (desde.isNotEmpty() && hasta.isNotEmpty() && desde > hasta) Txt("«Desde» es posterior a «Hasta».", size = 12.sp, color = c.bad)
            if (lista.isEmpty()) Txt(
                if (desde.isEmpty() && hasta.isEmpty()) "Todavía no hay copias. Se guarda una cada vez que imprimes, copias, compartes o pulsas «Guardar copia»."
                else "No hay copias en ese rango de fechas.", size = 13.sp, color = c.mut
            )
            lista.take(limite).forEach { d ->
                val shape = RoundedCornerShape(10.dp)
                Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, c.line, shape).clickable { abierto = if (abierto == d.id) null else d.id }.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Txt(fechaHora(d.fecha), size = 13.sp, weight = FontWeight.SemiBold, color = c.ink2, modifier = Modifier.weight(1f))
                        Chip(d.accion, c.accSoft, c.acc2)
                    }
                    Txt(d.titulo + (d.total?.let { if (tipo == Db.COTIZACION) " · Bs. ${Calc.money(it)}" else "" } ?: ""), size = 12.5.sp, color = c.mut)
                    if (abierto == d.id) {
                        Txt(d.contenido, size = 12.sp, color = c.ink2, modifier = Modifier.padding(top = 4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CopiarCompartir(Modifier.weight(1f), {
                                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText(d.titulo, d.contenido))
                                vm.say("Copiado")
                            }, { (ctx as? Activity)?.let { Documents.shareText(it, d.contenido, d.titulo) } })
                            Pill("Borrar", { vm.borrarDocumento(d.id) }, Modifier.weight(1f), small = true, danger = true, icon = Icons.Filled.Delete)
                        }
                    }
                }
            }
            if (lista.size > limite) Pill("Ver más (${lista.size - limite})", { limite += 20 }, Modifier.fillMaxWidth(if (narrow) 1f else 0.5f).align(Alignment.CenterHorizontally), small = true)
        }
    }
}

/** Campo de fecha (toca para elegir; ✕ la quita). */
@Composable
private fun FechaCampo(label: String, iso: String, modifier: Modifier, onPick: (String) -> Unit) {
    val c = LocalColors.current
    val ctx = LocalContext.current
    Column(modifier) {
        Label(label)
        Row(
            Modifier.fillMaxWidth().height(FIELD_H).clip(RoundedCornerShape(8.dp)).border(1.dp, c.line2, RoundedCornerShape(8.dp))
                .clickable { pickDate(ctx, iso) { onPick(it) } }.padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Event, contentDescription = null, tint = c.mut, modifier = Modifier.size(16.dp))
            SpacerW(8.dp)
            Txt(if (iso.isEmpty()) "Cualquiera" else Documents.fechaDmy(iso), size = 14.sp, color = if (iso.isEmpty()) c.mut else c.ink2, modifier = Modifier.weight(1f), maxLines = 1)
            if (iso.isNotEmpty()) Icon(Icons.Filled.Close, contentDescription = "Quitar", tint = c.mut, modifier = Modifier.clip(CircleShape).clickable { onPick("") }.padding(8.dp).size(14.dp))
        }
    }
}

/** "2026-12-10 14:05" → "10/12/2026 14:05". */
private fun fechaHora(f: String): String = Documents.fechaDmy(f.take(10)) + f.drop(10)

/** Botón discreto «Precios ▾»: GN de la cotización (mínimo 15 %) y ponderación. No cambia el catálogo. */
@Composable
private fun PreciosCotizacion(vm: AppVM) {
    val c = LocalColors.current
    var abierto by remember { mutableStateOf(false) }
    Box {
        Pill("GN ${Calc.fmt(vm.qGn)} %" + if (vm.qPond) " · pond." else "", { abierto = true }, small = true, icon = Icons.Filled.Tune)
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            Txt("GN DE ESTA COTIZACIÓN", size = 10.5.sp, weight = FontWeight.SemiBold, spacing = 1.sp, color = c.mut, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            (vm.settings.gns + vm.qGn).filter { it >= GN_MINIMO }.distinct().sorted().forEach { g ->
                val on = Math.abs(g - vm.qGn) < 1e-9
                DropdownMenuItem(
                    text = { Txt((if (on) "✓  " else "     ") + Calc.fmt(g) + " %", size = 14.sp, color = if (on) c.acc2 else c.ink2) },
                    onClick = { vm.setQuoteOpts(gn = g); abierto = false }
                )
            }
            HorizontalDivider(color = c.line)
            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = vm.qPond, onCheckedChange = { vm.setQuoteOpts(pond = it) }, colors = CheckboxDefaults.colors(checkedColor = c.acc))
                        Txt("Incluir ponderación", size = 14.sp, color = c.ink2)
                    }
                },
                onClick = { vm.setQuoteOpts(pond = !vm.qPond) }
            )
            Txt("No cambia los precios del catálogo.", size = 11.sp, color = c.mut, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        }
    }
}

/** Unidad de venta del renglón (pieza por defecto, par, docena…). */
@Composable
private fun UnidadPicker(value: String, onPick: (String) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(6.dp)).border(1.dp, Color(0xFFCCCCCC), RoundedCornerShape(6.dp)).clickable { abierto = true }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Txt(value.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() }, size = 12.5.sp, color = Q_INK, maxLines = 1)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = Q_MUT, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            UnidadesVenta.LISTA.forEach { (u, n) ->
                DropdownMenuItem(text = { Txt(u.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() } + if (n > 1) "  ($n piezas)" else "", size = 14.sp) },
                    onClick = { abierto = false; onPick(u) })
            }
        }
    }
}

@Composable
private fun PaperField(value: String, onChange: (String) -> Unit, placeholder: String) {
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = TextStyle(color = Q_INK, fontSize = 15.sp, fontFamily = LocalFont.current, fontWeight = FontWeight.SemiBold),
        cursorBrush = SolidColor(Q_INK),
        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFFCCCCCC)).background(Color.White).padding(10.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Txt(placeholder, size = 15.sp, color = Color(0xFF999999), maxLines = 1)
                inner()
            }
        }
    )
}

private fun pickDate(ctx: Context, iso: String, onPick: (String) -> Unit) {
    val cal = Calendar.getInstance()
    val p = iso.split("-").mapNotNull { it.toIntOrNull() }
    if (p.size == 3) cal.set(p[0], p[1] - 1, p[2])
    DatePickerDialog(ctx, { _, y, m, d -> onPick(String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)) },
        cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
}
