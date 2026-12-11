package com.catalogo.loyverse.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catalogo.loyverse.core.Calc
import com.catalogo.loyverse.core.LyvState
import com.catalogo.loyverse.print.LabelRenderer
import com.catalogo.loyverse.print.Metodo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Ficha del producto (sin números de fila).
 *  - Se cambia de ficha deslizando a los lados o con ‹ ›; si hay cambios sin guardar, pregunta si se descartan.
 *  - Teléfono: una columna. Tablet (≥ 600 dp): ficha + columna lateral; los campos se reparten en 2 a 5 columnas.
 */
@Composable
fun FichaScreen(vm: AppVM, activity: Activity, onScan: () -> Unit, onScanQr: () -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(vm.scrollTopTick) { scroll.animateScrollTo(0) }
    val umbral = with(LocalDensity.current) { 110.dp.toPx() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val ancho = maxWidth
        val dosColumnas = ancho >= 600.dp
        val lateral: Dp = when {
            ancho >= 1000.dp -> 360.dp
            dosColumnas -> (ancho * 0.36f).coerceIn(250.dp, 340.dp)
            else -> 0.dp
        }
        val pad = if (dosColumnas) PAD else 10.dp
        val anchoFicha = ancho - pad * 2 - (if (dosColumnas) lateral + GAP else 0.dp)
        val cols = (anchoFicha.value / 170f).toInt().coerceIn(2, 5)
        var arrastre by remember { mutableStateOf(0f) }
        Column(
            Modifier
                .fillMaxSize()
                .pointerInput(vm.curId) {
                    detectHorizontalDragGestures(
                        onDragStart = { arrastre = 0f },
                        onDragEnd = {
                            if (arrastre > umbral) vm.vecina(-1) else if (arrastre < -umbral) vm.vecina(1)
                            arrastre = 0f
                        },
                        onDragCancel = { arrastre = 0f },
                        onHorizontalDrag = { _, d -> arrastre += d }
                    )
                }
                .verticalScroll(scroll)
                .padding(horizontal = pad, vertical = GAP),
            verticalArrangement = Arrangement.spacedBy(GAP)
        ) {
            if (dosColumnas) {
                Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(GAP)) {
                        FormPanel(vm, cols = cols, onScan = onScan)
                    }
                    Column(Modifier.width(lateral), verticalArrangement = Arrangement.spacedBy(GAP)) {
                        SidePanels(vm, activity)
                        HistorialPanel(vm) // al final de la segunda columna
                    }
                }
            } else {
                FormPanel(vm, cols = cols, onScan = onScan)
                SidePanels(vm, activity)
                HistorialPanel(vm)
            }
            SpacerH(48.dp)
        }
    }
    if (vm.showVariants) VariantsDialog(vm) { vm.showVariants = false }
    if (vm.printDialog) PrintMethodDialog(vm, activity) { vm.printDialog = false }
    if (vm.qrDialog) QrDialog(vm, onScanQr) { vm.qrDialog = false }
}

/** «Enviar × QR»: escanear la ficha de otro equipo o mostrar el QR de esta ficha (solo los datos escritos). */
@Composable
private fun QrDialog(vm: AppVM, onScanQr: () -> Unit, onClose: () -> Unit) {
    val c = LocalColors.current
    var mostrar by remember { mutableStateOf(false) }
    val texto = remember(vm.form) { vm.qrFicha() }
    AppSheet("Enviar ficha por QR", onClose, icon = Icons.Filled.QrCode, buttons = listOf(
        SheetBtn("Escanear", { onClose(); onScanQr() }, icon = Icons.Filled.QrCodeScanner),
        SheetBtn("Generar QR", { if (texto == null) vm.say("Llena primero los datos de la ficha") else mostrar = true }, primary = true, icon = Icons.Filled.QrCode)
    )) {
        Txt("Pasa los datos escritos en la ficha a otro equipo: en este pulsa «Generar QR» y en el otro «Escanear». " +
            "No se envían GN, ponderación, estado de Loyverse ni historial.", size = 13.sp, color = c.mut)
        if (mostrar && texto != null) {
            val qr = remember(texto) { qrBitmap(texto, 720) }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Image(qr.asImageBitmap(), contentDescription = "QR de la ficha", modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(1f).background(Color.White).padding(8.dp))
            }
            Txt("${texto.length} caracteres", size = 11.sp, color = c.mut, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

private fun qrBitmap(texto: String, size: Int): Bitmap {
    val hints = mapOf(
        com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8",
        com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.L,
        com.google.zxing.EncodeHintType.MARGIN to 1
    )
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(texto, com.google.zxing.BarcodeFormat.QR_CODE, size, size, hints)
    val px = IntArray(m.width * m.height)
    for (y in 0 until m.height) for (x in 0 until m.width) px[y * m.width + x] = if (m.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    return Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888)
}

@Composable
private fun FormPanel(vm: AppVM, cols: Int, onScan: () -> Unit) {
    val c = LocalColors.current
    val s = vm.settings
    val f = vm.form
    val d = vm.draft()
    val existing = vm.current()
    val grupo = vm.grupoActual()
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.clip(shape).border(1.dp, c.line, shape).background(c.card)) {
        // barra de navegación: ‹ 3 de 37 › · nueva · eliminar
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconPill(Icons.Filled.ChevronLeft, "Ficha anterior", { vm.vecina(-1) }, size = BTN_S)
            val (n, total) = vm.posicion()
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Txt(if (existing == null) "Ficha nueva" else "$n de $total", size = 13.sp, weight = FontWeight.SemiBold, color = c.ink2, maxLines = 1)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val (bg, fg) = lyvChipColors(existing?.lyv)
                    if (existing != null) Chip(LyvState.label(existing.lyv), bg, fg)
                    if (vm.dirty()) Chip("Sin guardar", c.warn, c.warnInk)
                    if (grupo.size > 1) Box(Modifier.clip(RoundedCornerShape(50)).clickable { vm.showVariants = true }) { Chip("${grupo.size} variantes", c.accSoft, c.acc2) }
                }
            }
            IconPill(Icons.Filled.ChevronRight, "Ficha siguiente", { vm.vecina(1) }, size = BTN_S)
        }
        ButtonRow(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
            Pill("Nueva", { vm.nuevaFicha() }, Modifier.weight(1f), small = true, icon = Icons.Filled.Add)
            Pill("Enviar × QR", { vm.qrDialog = true }, Modifier.weight(1f), small = true, icon = Icons.Filled.QrCode)
            Pill("Eliminar", { vm.eliminarFicha() }, Modifier.weight(1f), small = true, danger = true, icon = Icons.Filled.Delete)
        }
        Hr()
        // título: definición + precio
        Row(Modifier.fillMaxWidth().padding(horizontal = PAD, vertical = GAP), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(
                    if (d.tipo.isNotEmpty() || d.marca.isNotEmpty()) Calc.defX(d) else "Producto sin nombre",
                    size = 16.sp, weight = FontWeight.SemiBold, color = c.ink2
                )
                val sub = listOfNotNull(d.code.takeIf { it.isNotEmpty() }?.let { "SKU $it" }, d.cat.takeIf { it.isNotEmpty() })
                    .joinToString("  ·  ")
                if (sub.isNotEmpty()) Txt(sub, size = 12.sp, color = c.mut, maxLines = 1)
            }
            val pi = Calc.precioIVA(d, s.gn, s.iva)
            if (pi != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Txt("${Calc.fmt(pi)} Bs.", size = 22.sp, weight = FontWeight.Bold, color = c.acc)
                    Txt("con IVA", size = 10.sp, color = c.mut, upper = true, spacing = 0.8.sp)
                }
            }
        }
        // campos: todos del mismo alto, en la rejilla
        val sinCode = s.sin.firstOrNull { it.desc == f.sin }
        Grid(
            cols = cols,
            modifier = Modifier.padding(horizontal = PAD),
            gap = GAP,
            cells = listOf(
                Cell(1) { m -> SelectField("Categoría", f.cat, s.cats.map { it.name }, { v -> vm.edit { it.copy(cat = v) } }, m, required = true) },
                Cell(1) { m -> Field("Tipo", f.tipo, { v -> vm.edit { it.copy(tipo = v) } }, m, required = true) },
                Cell(1) { m -> Field("Marca", f.marca, { v -> vm.edit { it.copy(marca = v) } }, m, required = true) },
                Cell(1) { m -> Field("Modelo", f.modelo, { v -> vm.edit { it.copy(modelo = v) } }, m, required = true) },
                Cell(1) { m -> Field("Material / característica", f.mat, { v -> vm.edit { it.copy(mat = v) } }, m) },
                Cell(1) { m ->
                    Field("Código de barras", f.barras, { v -> vm.edit { it.copy(barras = v) } }, m, keyboard = KeyboardType.Number) {
                        FieldButton(ScanIcon, "Escanear con la cámara", onScan)
                    }
                },
                Cell(1) { m -> Field("Color", f.color, { v -> vm.edit { it.copy(color = v) } }, m, required = true) },
                Cell(1) { m ->
                    SelectField("Talla / tamaño", f.talla, s.tallas, { v -> vm.edit { it.copy(talla = v) } }, m, required = true,
                        onAdd = { v -> vm.updateSettings { st -> st.copy(tallas = st.tallas + v) }; vm.edit { it.copy(talla = v) } })
                },
                Cell(1) { m ->
                    SelectField("Disciplina", f.disc, s.disc, { v -> vm.edit { it.copy(disc = v) } }, m,
                        onAdd = { v -> vm.updateSettings { st -> st.copy(disc = st.disc + v) }; vm.edit { it.copy(disc = v) } })
                },
                Cell(1) { m ->
                    // unidades de Configuración → Listas → Unidades (descripción completa · código del SIN)
                    SelectField("Unidad", f.unidad, s.medidas.map { it.desc }, { v -> vm.edit { it.copy(unidad = v) } }, m, required = true,
                        display = { d -> Calc.oracion(d) + (s.medidas.firstOrNull { it.desc == d }?.let { "  · " + it.code } ?: "") })
                },
                Cell(1) { m -> Field("Cantidad presentación", f.cant, { v -> vm.edit { it.copy(cant = v) } }, m, keyboard = KeyboardType.Decimal, required = true) },
                Cell(1) { m -> Field("Costo por mayor (Bs.)", f.costo, { v -> vm.edit { it.copy(costo = v) } }, m, keyboard = KeyboardType.Decimal, required = true) },
                Cell(1) { m ->
                    SelectField("Ponderación (Bs.)", f.pond, s.ponds.map { Calc.vbStr(it) }, { v -> vm.edit { it.copy(pond = v.ifEmpty { "0" }) } }, m,
                        onAdd = { v ->
                            val n = Calc.parseNum(v)
                            if (n != null) {
                                vm.updateSettings { st -> st.copy(ponds = (st.ponds + n).distinct().sorted()) }
                                vm.edit { it.copy(pond = Calc.vbStr(n)) }
                            }
                        })
                },
                Cell(1) { m ->
                    Field("SKU", f.code, { v -> vm.edit { it.copy(code = v.filter { ch -> ch.isDigit() }.take(4)) } }, m, keyboard = KeyboardType.Number,
                        placeholder = "automático")
                },
                Cell(cols) { m ->
                    Column(m) {
                        SelectField(
                            "Descripción código SIN", f.sin, s.sin.map { it.desc }, { v -> vm.edit { it.copy(sin = v) } }, Modifier.fillMaxWidth(),
                            required = true, searchable = true,
                            display = { Calc.oracion(it) },
                            subtitle = { k -> s.sin.firstOrNull { it.desc == k }?.let { "SIN ${it.sin} · CAEB ${it.caeb}" } }
                        )
                        if (sinCode != null) Txt("SIN ${sinCode.sin} · CAEB ${sinCode.caeb}", size = 11.5.sp, color = c.mut, modifier = Modifier.padding(top = 4.dp))
                    }
                },
                Cell(cols) { m ->
                    Field("Imagen URL", f.img, { v -> vm.edit { it.copy(img = Calc.limpiarImg(v)) } }, m, keyboard = KeyboardType.Uri, required = true,
                        placeholder = "https://… o el BBCode de Imgur")
                }
            )
        )
        // fechas de registro y modificación
        if (existing != null) {
            Txt(
                "Registrado ${existing.creado.ifEmpty { "—" }}  ·  Modificado ${existing.fecha.ifEmpty { "—" }}",
                size = 11.5.sp, color = c.mut, modifier = Modifier.padding(start = PAD, end = PAD, top = GAP)
            )
        }
        SpacerH(GAP)
        // franja de cálculo
        val u = Calc.unit(d)
        Row(Modifier.fillMaxWidth().padding(horizontal = PAD), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CalcCell("Costo unit.", Calc.fmt(u), Modifier.weight(1f))
            CalcCell("GN ${Calc.fmt(s.gn)} %", "+ ${Calc.fmt(d.pond)}", Modifier.weight(1f))
            CalcCell("Costo + GN", Calc.fmt(Calc.precioGN(d, s.gn)), Modifier.weight(1f), bold = true)
            CalcCell("+ IVA ${Calc.fmt(s.iva)} %", Calc.fmt(Calc.precioIVA(d, s.gn, s.iva)), Modifier.weight(1f), bold = true, accent = true)
        }
        // validado + acciones
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp).clip(RoundedCornerShape(8.dp)).clickable { vm.setValid(!f.valid) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = f.valid, onCheckedChange = { vm.setValid(it) }, colors = CheckboxDefaults.colors(checkedColor = c.acc, uncheckedColor = c.line2))
            Txt("Precio validado", size = 14.sp, color = if (f.valid) c.acc2 else c.ink2)
        }
        Grid(
            cols = if (cols >= 4) 4 else 2, modifier = Modifier.padding(start = PAD, end = PAD, bottom = PAD), gap = 8.dp,
            cells = listOf(
                Cell(1) { m -> Pill("Traer de Loyverse", { vm.completarDesdeLoyverse() }, m, small = true, icon = Icons.Filled.CloudDownload) },
                Cell(1) { m -> Pill("Variantes", { if (existing == null) vm.infoNow("Variantes", "Guarda primero esta ficha.") else vm.showVariants = true }, m, small = true, icon = Icons.Filled.ViewModule) },
                Cell(1) { m -> Pill("Vaciar campos", { vm.vaciarCampos() }, m, small = true, icon = Icons.Filled.Clear) },
                Cell(1) { m -> Pill("Guardar", { vm.guardar() }, m, small = true, primary = true, icon = Icons.Filled.Save) }
            )
        )
    }
}

/** Historial de precios del producto (cada cambio de costo, presentación o ponderación con su fecha). */
@Composable
private fun HistorialPanel(vm: AppVM) {
    val c = LocalColors.current
    val h = vm.historial
    if (vm.current() == null) return
    var todo by remember { mutableStateOf(false) }
    Panel("Historial de precios", Modifier.fillMaxWidth(), icon = Icons.Filled.History, actions = {
        if (h.size > 4) Txt(if (todo) "Ver menos" else "Ver todo (${h.size})", size = 12.sp, color = c.acc2, weight = FontWeight.SemiBold,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { todo = !todo }.padding(6.dp))
    }) {
        if (h.isEmpty()) {
            Txt("Sin registros todavía. Se agrega uno cada vez que guardas un cambio de costo.", size = 12.5.sp, color = c.mut, modifier = Modifier.padding(start = PAD, end = PAD, bottom = PAD))
        } else {
            Row(Modifier.fillMaxWidth().background(c.soft).padding(horizontal = PAD, vertical = 6.dp)) {
                listOf("Fecha" to 1.4f, "Costo unit." to 1f, "GN" to 0.7f, "Precio" to 1f).forEach { (t, w) ->
                    Txt(t, size = 10.sp, weight = FontWeight.SemiBold, upper = true, color = c.mut, modifier = Modifier.weight(w), maxLines = 1)
                }
            }
            val s = vm.settings
            (if (todo) h else h.take(4)).forEachIndexed { i, e ->
                val unit = if (e.costo != null && e.cant != null && e.cant > 0) e.costo / e.cant else null
                val precio = e.precio ?: unit?.let { Calc.roundUp(Calc.roundUp(it * (e.gn ?: s.gn) / 100 + it + e.pond) * (e.iva ?: s.iva) / 100 + Calc.roundUp(it * (e.gn ?: s.gn) / 100 + it + e.pond)) }
                Row(Modifier.fillMaxWidth().padding(horizontal = PAD, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt(e.fecha, size = 12.sp, color = c.ink2, modifier = Modifier.weight(1.4f), maxLines = 1)
                    Txt(Calc.fmt(unit), size = 12.sp, color = c.ink2, modifier = Modifier.weight(1f), maxLines = 1)
                    Txt(e.gn?.let { Calc.fmt(it) + " %" } ?: "—", size = 12.sp, color = c.mut, modifier = Modifier.weight(0.7f), maxLines = 1)
                    Txt(precio?.let { Calc.fmt(it) } ?: "—", size = 12.sp, weight = FontWeight.Bold, color = if (i == 0) c.acc else c.ink2, modifier = Modifier.weight(1f), maxLines = 1)
                }
            }
            SpacerH(8.dp)
        }
    }
}

/** Fila de botones que salta de línea cuando no caben (alineados a la derecha). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BotonesFlujo(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }
}

@Composable
private fun CalcCell(label: String, value: String, modifier: Modifier, bold: Boolean = false, accent: Boolean = false) {
    val c = LocalColors.current
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier.clip(shape).background(if (accent) c.acc else c.soft).border(1.dp, if (accent) c.acc else c.line, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Txt(label, size = 9.5.sp, color = if (accent) Color.White.copy(alpha = 0.85f) else c.mut, upper = true, spacing = 0.6.sp, maxLines = 1)
        Txt(value, size = if (accent) 21.sp else 17.sp, weight = if (bold) FontWeight.Bold else FontWeight.Normal, color = if (accent) Color.White else c.ink2, maxLines = 1)
    }
}

/** Descarga la imagen del producto (en segundo plano, con caché en memoria). */
private val imageCache = HashMap<String, Bitmap?>()

@Composable
private fun rememberUrlBitmap(url: String): Bitmap? {
    val state = produceState<Bitmap?>(initialValue = imageCache[url], url) {
        if (url.isBlank()) { value = null; return@produceState }
        if (imageCache.containsKey(url)) { value = imageCache[url]; return@produceState }
        value = withContext(Dispatchers.IO) {
            try {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 20000
                try {
                    if (c.responseCode == 200) {
                        // se reduce al leer (máx. ~800 px) para no gastar memoria con fotos grandes
                        val bytes = c.inputStream.use { it.readBytes() }
                        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
                        var k = 1
                        while (maxOf(o.outWidth, o.outHeight) / (k * 2) >= 800) k *= 2
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = k })
                    } else null
                } finally {
                    c.disconnect()
                }
            } catch (e: Exception) {
                null
            }
        }
        imageCache[url] = value
    }
    return state.value
}

@Composable
private fun SidePanels(vm: AppVM, activity: Activity) {
    val c = LocalColors.current
    val ctx = LocalContext.current
    val s = vm.settings
    val d = vm.draft()
    // imagen y etiqueta lado a lado (compactas también en el teléfono)
    Panel("Imagen y etiqueta", Modifier.fillMaxWidth(), icon = Icons.Filled.LocalOffer) {
        Row(Modifier.fillMaxWidth().padding(horizontal = PAD), horizontalArrangement = Arrangement.spacedBy(GAP)) {
            val bmp = rememberUrlBitmap(d.img)
            Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(c.soft), contentAlignment = Alignment.Center) {
                if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = "Imagen del producto", modifier = Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit)
                else Txt(if (d.img.isBlank()) "Sin imagen" else "Cargando…", size = 12.sp, color = c.mut)
            }
            // la etiqueta se dibuja en segundo plano y con una pequeña espera mientras se escribe (no traba la ficha)
            val label by produceState<Bitmap?>(null, d, s.label, s.gn, s.iva) {
                delay(180)
                value = withContext(Dispatchers.Default) { LabelRenderer.render(ctx, s.label, d, s.gn, s.iva, 420) }
            }
            Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).border(1.dp, c.line, RoundedCornerShape(10.dp)).background(Color.White)) {
                label?.let { Image(it.asImageBitmap(), contentDescription = "Vista previa de la etiqueta", modifier = Modifier.fillMaxSize()) }
            }
        }
        var verMayor by remember { mutableStateOf(false) }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(8.dp)).clickable { verMayor = !verMayor },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = verMayor, onCheckedChange = { verMayor = it }, colors = CheckboxDefaults.colors(checkedColor = c.acc, uncheckedColor = c.line2))
            Txt("Ver presentación y precio por mayor", size = 13.sp, color = c.ink2)
        }
        if (verMayor) {
            Row(Modifier.fillMaxWidth().padding(horizontal = PAD), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CalcCell("Presentación", Calc.fmt(d.cant), Modifier.weight(1f))
                CalcCell("Precio por mayor", Calc.fmt(d.costo) + " Bs.", Modifier.weight(1f), bold = true)
            }
        }
        Column(Modifier.fillMaxWidth().padding(PAD), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Pill("Imprimir etiqueta", { vm.imprimirEtiqueta(activity) }, Modifier.fillMaxWidth(), primary = true, icon = Icons.Filled.Print)
            Txt(Metodo.nombre(s.print.metodo) + " · cambiar", size = 11.5.sp, color = c.acc2, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { vm.printDialog = true }.padding(4.dp))
        }
    }
    Panel("Loyverse", Modifier.fillMaxWidth(), icon = Icons.Filled.Storefront, actions = { if (vm.lyvStamp.isNotEmpty()) Txt(vm.lyvStamp, size = 11.sp, color = c.mut) }) {
        Grid(
            cols = 2, modifier = Modifier.padding(start = PAD, end = PAD), gap = 8.dp,
            cells = listOf(
                Cell(1) { m -> Pill("Verificar", { vm.verificar() }, m, small = true, icon = Icons.Filled.FindInPage) },
                Cell(1) { m -> Pill("Añadir", { vm.anadir() }, m, small = true, icon = Icons.Filled.CloudUpload) },
                Cell(1) { m -> Pill("Actualizar", { vm.actualizar() }, m, small = true, icon = Icons.Filled.Sync) },
                Cell(1) { m -> Pill("Inventario", { vm.inventario() }, m, small = true, icon = Icons.Filled.Inventory) },
                Cell(2) { m -> Pill("Borrar en Loyverse", { vm.borrarLoyverse() }, m, small = true, danger = true, icon = Icons.Filled.DeleteForever) }
            )
        )
        var verLog by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxWidth().padding(PAD)) {
            val lineas = if (verLog) vm.log else vm.log.take(2)
            if (lineas.isEmpty()) Txt("Sin actividad todavía.", size = 11.5.sp, color = c.mut)
            lineas.forEach { Txt(it, size = 11.5.sp, color = c.mut, maxLines = if (verLog) 3 else 1) }
            if (vm.log.size > 2) Txt(if (verLog) "Ver menos" else "Ver actividad (${vm.log.size})", size = 12.sp, weight = FontWeight.SemiBold, color = c.acc2,
                modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(6.dp)).clickable { verLog = !verLog }.padding(4.dp))
        }
    }
}

/** Elegir cómo imprimir la etiqueta (con vista previa exacta de la tira que se manda). */
@Composable
fun PrintMethodDialog(vm: AppVM, activity: Activity, onClose: () -> Unit) {
    val c = LocalColors.current
    val ctx = LocalContext.current
    var recordar by remember { mutableStateOf(vm.settings.print.metodo != Metodo.ASK) }
    val tira = remember(vm.form, vm.settings.label, vm.settings.print) { vm.tiraEtiquetas(ctx) }
    val pp = vm.settings.print
    AppSheet("Imprimir etiqueta", onClose, icon = Icons.Filled.Print) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color.White).border(1.dp, c.line, RoundedCornerShape(8.dp)).padding(8.dp), contentAlignment = Alignment.Center) {
                    Image(tira.asImageBitmap(), contentDescription = "Vista previa de impresión", modifier = Modifier.fillMaxWidth().aspectRatio(tira.width.toFloat() / tira.height))
                }
                Txt("${tira.width} × ${tira.height} puntos · ${pp.columnas} × ${pp.filas} de ${Calc.fmt(pp.etqAnchoMm)} × ${Calc.fmt(pp.etqAltoMm)} mm · papel ${Calc.fmt(pp.papelMm)} mm · ${pp.copias} copia(s)",
                    size = 11.5.sp, color = c.mut)
                listOf(Metodo.SUNMI, Metodo.USB, Metodo.BRIDGE, Metodo.ANDROID).forEach { m ->
                    val ok = vm.metodoDisponible(ctx, m)
                    val icon = when (m) {
                        Metodo.SUNMI -> Icons.Filled.PhoneAndroid
                        Metodo.USB -> Icons.Filled.Usb
                        Metodo.BRIDGE -> Icons.Filled.SettingsInputComponent
                        else -> Icons.Filled.Print
                    }
                    val shape = RoundedCornerShape(10.dp)
                    Row(
                        Modifier.fillMaxWidth().clip(shape).border(1.dp, if (ok) c.acc else c.line, shape)
                            .background(if (ok) c.accSoft else c.soft)
                            .clickable { onClose(); vm.imprimirCon(activity, m, recordar) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(icon, contentDescription = null, tint = if (ok) c.acc else c.mut, modifier = Modifier.size(24.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(Metodo.nombre(m), size = 14.sp, weight = FontWeight.SemiBold, color = if (ok) c.acc2 else c.ink)
                            Txt(Metodo.detalle(m) + if (ok) "" else "  (no detectado ahora)", size = 11.5.sp, color = c.mut)
                        }
                    }
                }
                Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { recordar = !recordar }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = recordar, onCheckedChange = { recordar = it }, colors = CheckboxDefaults.colors(checkedColor = c.acc, uncheckedColor = c.line2))
                    Txt("Usar siempre este método (se cambia en Configuración → Etiqueta e impresión)", size = 13.sp, color = c.ink2)
                }
            }
    }
}

@Composable
private fun VariantsDialog(vm: AppVM, onClose: () -> Unit) {
    val c = LocalColors.current
    val p = vm.current() ?: run { onClose(); return }
    var members by remember { mutableStateOf(vm.grupoActual().filter { it.id != p.id }) }
    var code by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    AppSheet("Variantes · SKU ${p.code.ifEmpty { "—" }}", onClose, icon = Icons.Filled.ViewModule, buttons = listOf(
        SheetBtn("Quitar todas", { members = emptyList() }, danger = true),
        SheetBtn("Guardar", { vm.saveVariants(members); onClose() }, primary = true)
    )) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt("Productos que en Loyverse serán uno solo con varias variantes (tallas). Se relacionan por SKU.", size = 13.sp, color = c.mut)
                Column(Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, c.line, RoundedCornerShape(8.dp))) {
                    VariantRow(p.code, Calc.defX(p) + "  · actual", null)
                    members.forEach { m ->
                        Hr()
                        VariantRow(m.code, Calc.defX(m)) { members = members.filter { it.id != m.id } }
                    }
                }
                Field("SKU a añadir", code, { code = it.filter { ch -> ch.isDigit() }; err = "" }, Modifier.fillMaxWidth(), keyboard = KeyboardType.Number, leading = Icons.Filled.ConfirmationNumber) {
                    FieldButton(Icons.Filled.Add, "Añadir", {
                        val t = code.trim()
                        val q = vm.products.firstOrNull { it.code == t }
                        when {
                            t.isEmpty() -> err = "Escribe un SKU."
                            q == null -> err = "No hay ningún producto con el SKU $t."
                            q.id == p.id || members.any { it.id == q.id } -> err = "El SKU $t ya está en la lista."
                            else -> {
                                // como en el Excel: si el producto ya tenía grupo, se suma todo su grupo
                                val extra = Calc.grupoDe(q, vm.products).filter { x -> x.id != p.id && members.none { it.id == x.id } }
                                members = members + extra
                                code = ""
                            }
                        }
                    }, filled = true)
                }
                if (err.isNotEmpty()) Txt(err, size = 13.sp, color = c.bad)
            }
    }
}

@Composable
private fun VariantRow(code: String, text: String, onRemove: (() -> Unit)?) {
    val c = LocalColors.current
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Txt(code.ifEmpty { "—" }, size = 14.sp, weight = FontWeight.Bold, color = c.acc2, modifier = Modifier.width(48.dp))
        Txt(text, size = 13.sp, color = c.ink2, modifier = Modifier.weight(1f), maxLines = 2)
        if (onRemove != null) Txt("Quitar", size = 12.sp, weight = FontWeight.SemiBold, color = c.bad, modifier = Modifier.clickable(onClick = onRemove).padding(6.dp))
    }
}

@Suppress("unused")
private fun keepSize() = Modifier.height(1.dp)
