package com.catalogo.loyverse.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.catalogo.loyverse.core.Calc
import com.catalogo.loyverse.core.LyvState
import com.catalogo.loyverse.core.Product
import kotlin.math.roundToInt

private class Col(val title: String, val width: Dp, val right: Boolean = false)

private val COLS = listOf(
    Col("", 32.dp), Col("V", 22.dp), Col("Producto", 280.dp), Col("Talla", 54.dp), Col("SKU", 52.dp, true),
    Col("Barras fabricante", 124.dp, true), Col("Costo ant.", 72.dp, true), Col("Costo act.", 72.dp, true),
    Col("Pond.", 50.dp, true), Col("+ GN", 60.dp, true), Col("Precio", 68.dp, true), Col("Exist.", 56.dp, true),
    Col("Loyverse", 120.dp), Col("Variantes", 120.dp), Col("Modificado", 116.dp, true), Col("", 48.dp)
)

private val ROW_H = 44.dp

/** Ancho extra para la columna «Producto» cuando la pantalla (tablet) es más ancha que la tabla. */
private val LocalProdExtra = staticCompositionLocalOf { 0.dp }

@Composable
private fun colW(col: Col): Dp = col.width + if (col.title == "Producto") LocalProdExtra.current else 0.dp

private val ORDENES = listOf(
    "manual" to "Orden manual (arrastrar)", "az" to "Nombre A → Z", "za" to "Nombre Z → A", "precio+" to "Precio menor a mayor",
    "precio-" to "Precio mayor a menor", "mod-" to "Modificados recientes", "mod+" to "Modificados hace más tiempo",
    "sku" to "SKU", "stock+" to "Menor existencia"
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CatalogoScreen(vm: AppVM, onExport: () -> Unit, onImport: () -> Unit) {
    val c = LocalColors.current
    val all = vm.products
    val list = remember(all, vm.fCat, vm.fState, vm.fValid, vm.fText, vm.fStock, vm.fFecha, vm.fVar, vm.fPrecioMin, vm.fPrecioMax, vm.orden, vm.settings.gn) { vm.catalogo() }
    val listState = rememberLazyListState()
    LaunchedEffect(vm.catScrollTo, list) {
        val id = vm.catScrollTo ?: return@LaunchedEffect
        val i = list.indexOfFirst { it.id == id }
        if (i >= 0) listState.animateScrollToItem(maxOf(0, i - 3))
        vm.catScrollTo = null
    }
    val hScroll = rememberScrollState()
    var filtros by remember { mutableStateOf(false) }
    val totalW = COLS.fold(0.dp) { acc, col -> acc + col.width } + (if (vm.selectMode) 44.dp else 0.dp)
    val sePuedeArrastrar = vm.orden == "manual" && vm.filtrosActivos() == 0 && !vm.selectMode

    // grupos de variantes calculados una sola vez (antes se buscaban fila por fila y trababan la lista)
    val grupos = remember(all) { all.filter { it.grupo != null }.groupBy { it.grupo } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val bajo = maxHeight < 520.dp // apaisado: barra compacta, más espacio para los registros
    val altoMax = maxHeight
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, c.line, RoundedCornerShape(12.dp)).background(c.card).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // una sola fila: título, acciones y filtros a la misma altura
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column {
                    Txt("Catálogo", size = 15.sp, weight = FontWeight.SemiBold, color = c.ink2, maxLines = 1)
                    Txt("${list.size} de ${all.size}", size = 11.sp, color = c.mut, maxLines = 1)
                }
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (vm.selectMode) {
                        val pend = all.count { it.id in vm.selected && (it.lyv == null || it.lyv == LyvState.DELETED) }
                        Pill("Subir a Loyverse ($pend)", { vm.anadirLote() }, small = true, primary = true, enabled = pend > 0, icon = Icons.Filled.CloudUpload)
                        Pill("Eliminar (${vm.selected.size})", { vm.deleteSelected() }, small = true, danger = true, enabled = vm.selected.isNotEmpty(), icon = Icons.Filled.Delete)
                        Pill("Todos", { vm.selected = list.map { it.id }.toSet() }, small = true, icon = Icons.Filled.DoneAll)
                        Pill("No enlazados", { vm.selected = list.filter { it.lyv == null || it.lyv == LyvState.DELETED }.map { it.id }.toSet() }, small = true, icon = Icons.Filled.CloudOff)
                        Pill("Cancelar", { vm.selectMode = false; vm.selected = emptySet() }, small = true, icon = Icons.Filled.Close)
                    } else {
                        Pill("Seleccionar", { vm.selectMode = true; vm.selected = emptySet(); vm.editRow = null }, small = true, icon = Icons.Filled.CheckBox)
                        Pill("Exportar", onExport, small = true, icon = Icons.Filled.FileDownload)
                        Pill("Importar", onImport, small = true, icon = Icons.Filled.FileUpload)
                        if (vm.hits.isNotEmpty()) Pill("Quitar marcas (${vm.hits.size})", { vm.hits = emptySet() }, small = true, icon = Icons.Filled.Clear)
                    }
                }
                val n = vm.filtrosActivos()
                Pill(if (n > 0) "Filtros ($n)" else "Filtros", { filtros = !filtros }, small = true, primary = filtros || n > 0, icon = Icons.Filled.FilterList)
            }
            if (filtros) Box(Modifier.heightIn(max = altoMax * 0.45f).verticalScroll(rememberScrollState())) { FiltrosPanel(vm) }
            if (!bajo) Txt(
                when {
                    vm.selectMode -> "Toca las filas para marcarlas. «Subir a Loyverse» da de alta los marcados no enlazados."
                    sePuedeArrastrar -> "Toca una fila para abrir su ficha · ✎ edita aquí · arrastra ≡ para reordenar."
                    else -> "Toca una fila para abrir su ficha · ✎ edita aquí. Para reordenar: sin filtros y «Orden manual»."
                },
                size = 11.sp, color = c.mut, maxLines = 1
            )
        }
        // tabla: en tablet ocupa todo el ancho (crece «Producto»); en teléfono se desplaza de lado
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, c.line, RoundedCornerShape(12.dp)).background(c.card)) {
            val vista = maxWidth
            val extra = if (vista > totalW) vista - totalW - 2.dp else 0.dp
            val rowPx = with(LocalDensity.current) { ROW_H.toPx() }
            var arrastrando by remember { mutableStateOf<Long?>(null) }
            var desplaz by remember { mutableStateOf(0f) }
            CompositionLocalProvider(LocalProdExtra provides extra) {
                Box(Modifier.fillMaxSize().horizontalScroll(hScroll)) {
                    Column(Modifier.width(totalW + extra)) {
                        Row(Modifier.fillMaxWidth().background(c.soft).height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (vm.selectMode) Box(Modifier.width(44.dp))
                            COLS.forEach { col -> HeadCell(col) }
                        }
                        Hr()
                        if (list.isEmpty()) Txt("Ningún producto coincide con los filtros.", size = 14.sp, color = c.mut, modifier = Modifier.padding(24.dp))
                        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(list, key = { _, x -> x.id }) { idx, p ->
                                val esArr = arrastrando == p.id
                                Column(
                                    Modifier
                                        .zIndex(if (esArr) 1f else 0f)
                                        .graphicsLayer { translationY = if (esArr) desplaz else 0f; shadowElevation = if (esArr) 12f else 0f }
                                        .background(if (esArr) c.card else Color.Transparent)
                                ) {
                                    CatRow(vm, p, grupos[p.grupo].orEmpty(), sePuedeArrastrar, Modifier.pointerInput(p.id, sePuedeArrastrar) {
                                        if (!sePuedeArrastrar) return@pointerInput
                                        // arrastre inmediato desde el asa ≡ (la pulsación larga queda solo para seleccionar)
                                        detectDragGestures(
                                            onDragStart = { arrastrando = p.id; desplaz = 0f },
                                            onDrag = { ch, amt -> ch.consume(); desplaz += amt.y },
                                            onDragEnd = {
                                                val destino = (idx + (desplaz / rowPx).roundToInt()).coerceIn(0, list.size - 1)
                                                if (destino != idx) vm.mover(p.id, all.indexOfFirst { it.id == list[destino].id })
                                                arrastrando = null; desplaz = 0f
                                            },
                                            onDragCancel = { arrastrando = null; desplaz = 0f }
                                        )
                                    })
                                    if (vm.editRow == p.id) {
                                        // editor en línea: ocupa el ancho visible aunque la tabla se haya desplazado de lado
                                        Box(Modifier.width(vista).offset { IntOffset(hScroll.value, 0) }) { EditorEnLinea(vm, p) }
                                        Hr()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun FiltrosPanel(vm: AppVM) {
    val c = LocalColors.current
    val s = vm.settings
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = when {
            maxWidth >= 900.dp -> 5
            maxWidth >= 600.dp -> 3
            else -> 2
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Grid(
                cols = cols, gap = 8.dp,
                cells = listOf(
                    Cell(1) { m -> SelectField("Ordenar", vm.orden, ORDENES.map { it.first }, { vm.orden = it.ifEmpty { "manual" } }, m, allowEmpty = false, display = { k -> ORDENES.firstOrNull { it.first == k }?.second ?: k }) },
                    Cell(1) { m -> SelectField("Categoría", vm.fCat, s.cats.map { it.name }, { vm.fCat = it }, m) },
                    Cell(1) { m ->
                        SelectField("Existencia", vm.fStock, listOf("*", "con", "sin", "nd"), { vm.fStock = it.ifEmpty { "*" } }, m, allowEmpty = false,
                            display = { when (it) { "con" -> "Con existencia"; "sin" -> "Sin existencia"; "nd" -> "Sin dato de Loyverse"; else -> "Todas" } })
                    },
                    Cell(1) { m ->
                        SelectField("Modificado", vm.fFecha, listOf("*", "1", "7", "30", "90", "viejo"), { vm.fFecha = it.ifEmpty { "*" } }, m, allowEmpty = false,
                            display = { when (it) { "1" -> "Hoy"; "7" -> "Últimos 7 días"; "30" -> "Últimos 30 días"; "90" -> "Últimos 90 días"; "viejo" -> "Hace más de 90 días"; else -> "Cualquier fecha" } })
                    },
                    Cell(1) { m ->
                        SelectField("Variantes", vm.fVar, listOf("*", "con", "sin"), { vm.fVar = it.ifEmpty { "*" } }, m, allowEmpty = false,
                            display = { when (it) { "con" -> "Con variantes"; "sin" -> "Sin variantes"; else -> "Todos" } })
                    },
                    Cell(1) { m ->
                        SelectField(
                            "Loyverse", vm.fState, listOf("*", "none", LyvState.ADDED, LyvState.SYNC, LyvState.PEND, LyvState.INV, LyvState.DELETED),
                            { vm.fState = it.ifEmpty { "*" } }, m, allowEmpty = false,
                            display = { if (it == "*") "Todos" else if (it == "none") "No subido" else LyvState.label(it) }
                        )
                    },
                    Cell(1) { m ->
                        SelectField("Precio validado", vm.fValid, listOf("*", "1", "0"), { vm.fValid = it.ifEmpty { "*" } }, m, allowEmpty = false,
                            display = { when (it) { "1" -> "Validados"; "0" -> "Sin validar"; else -> "Todos" } })
                    },
                    Cell(1) { m -> Field("Precio desde", vm.fPrecioMin, { vm.fPrecioMin = it }, m, keyboard = KeyboardType.Decimal, placeholder = "Bs.") },
                    Cell(1) { m -> Field("Precio hasta", vm.fPrecioMax, { vm.fPrecioMax = it }, m, keyboard = KeyboardType.Decimal, placeholder = "Bs.") },
                    Cell(1) { m -> Field("Contiene", vm.fText, { vm.fText = it }, m, placeholder = "texto") }
                )
            )
            if (vm.filtrosActivos() > 0) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Pill("Limpiar filtros", { vm.limpiarFiltros() }, small = true, icon = Icons.Filled.Clear)
                }
            }
            Txt("La existencia se actualiza en Configuración → Loyverse → «Actualizar estados».", size = 11.sp, color = c.mut)
        }
    }
}

@Composable
private fun HeadCell(col: Col) {
    val c = LocalColors.current
    Box(Modifier.width(colW(col)).padding(horizontal = 6.dp), contentAlignment = if (col.right) Alignment.CenterEnd else Alignment.CenterStart) {
        Txt(col.title, size = 10.sp, weight = FontWeight.SemiBold, upper = true, spacing = 0.6.sp, color = c.mut, maxLines = 1)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CatRow(vm: AppVM, p: Product, grupo: List<Product>, arrastrable: Boolean, handle: Modifier) {
    val c = LocalColors.current
    val s = vm.settings
    val sel = p.id in vm.selected
    val hit = p.id in vm.hits
    val isCur = p.id == vm.curId
    val bg = when {
        sel || hit -> c.hit
        isCur -> c.accSoft
        else -> Color.Transparent
    }
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .height(ROW_H)
                .background(bg)
                .combinedClickable(
                    onClick = { if (vm.selectMode) vm.toggleSelect(p.id) else { vm.hits = emptySet(); vm.openFicha(p) } },
                    onLongClick = { vm.selectMode = true; vm.editRow = null; vm.toggleSelect(p.id) }
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (vm.selectMode) {
                Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) {
                    Checkbox(checked = sel, onCheckedChange = { vm.toggleSelect(p.id) }, colors = CheckboxDefaults.colors(checkedColor = c.acc), modifier = Modifier.size(28.dp))
                }
            }
            // asa para arrastrar (mantener pulsado)
            Box(Modifier.width(colW(COLS[0])).height(ROW_H).then(handle), contentAlignment = Alignment.Center) {
                if (arrastrable) Icon(Icons.Filled.DragIndicator, contentDescription = "Mantén pulsado y arrastra", tint = c.line2, modifier = Modifier.size(18.dp))
            }
            val ant = p.costoAnt
            val act = p.costoAct
            val cmpBg: Color? = if (ant == null || act == null) null
            else if (Math.abs(act - ant) < 1e-9) c.eq
            else if (act < ant) c.ok
            else c.badBg
            TCell(COLS[1]) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(if (p.valid) Color(0xFF9FBF8A) else Color(0xFFE9C2B4)))
            }
            CellT(COLS[2], Calc.defX(p))
            CellT(COLS[3], p.talla)
            CellT(COLS[4], p.code, bold = true)
            CellT(COLS[5], p.barras)
            CellT(COLS[6], Calc.fmt(p.costoAnt))
            TCell(COLS[7], cmpBg) { Txt(Calc.fmt(p.costoAct), size = 12.5.sp, color = c.ink2, maxLines = 1) }
            CellT(COLS[8], Calc.fmt(p.pond))
            CellT(COLS[9], Calc.fmt(Calc.precioGN(p, s.gn)), bold = true)
            CellT(COLS[10], Calc.fmt(Calc.precioIVA(p, s.gn, s.iva)), bold = true)
            CellT(COLS[11], p.stock?.let { Calc.fmt(it) } ?: "—")
            TCell(COLS[12]) {
                val (b, f) = lyvChipColors(p.lyv)
                Chip(LyvState.label(p.lyv), b, f)
            }
            CellT(COLS[13], if (grupo.size > 1) grupo.joinToString(" | ") { it.code } else "")
            CellT(COLS[14], p.fecha)
            // editar en la misma tabla (lo más a la derecha)
            Box(Modifier.width(colW(COLS[15])), contentAlignment = Alignment.Center) {
                if (!vm.selectMode) {
                    Box(
                        Modifier.size(32.dp).clip(RoundedCornerShape(50)).background(if (vm.editRow == p.id) c.acc else c.accSoft)
                            .clickable { vm.editRow = if (vm.editRow == p.id) null else p.id },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Filled.Edit, contentDescription = "Editar", tint = if (vm.editRow == p.id) Color.White else c.acc2, modifier = Modifier.size(16.dp)) }
                }
            }
        }
        Hr()
    }
}

/** Editor del registro dentro de la tabla; «Guardar» muestra los cambios y pide confirmación. */
@Composable
private fun EditorEnLinea(vm: AppVM, p: Product) {
    val c = LocalColors.current
    val s = vm.settings
    var cat by remember(p.id) { mutableStateOf(p.cat) }
    var tipo by remember(p.id) { mutableStateOf(p.tipo) }
    var marca by remember(p.id) { mutableStateOf(p.marca) }
    var modelo by remember(p.id) { mutableStateOf(p.modelo) }
    var talla by remember(p.id) { mutableStateOf(p.talla) }
    var color by remember(p.id) { mutableStateOf(p.color) }
    var barras by remember(p.id) { mutableStateOf(p.barras) }
    var sku by remember(p.id) { mutableStateOf(p.code) }
    var cant by remember(p.id) { mutableStateOf(p.cant?.let { Calc.vbStr(it) } ?: "") }
    var costo by remember(p.id) { mutableStateOf(p.costo?.let { Calc.vbStr(it) } ?: "") }
    var pond by remember(p.id) { mutableStateOf(Calc.vbStr(p.pond)) }
    BoxWithConstraints(Modifier.fillMaxWidth().background(c.soft).padding(PAD)) {
        val cols = when {
            maxWidth >= 900.dp -> 6
            maxWidth >= 600.dp -> 4
            else -> 2
        }
        Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
            Txt("Editar · SKU ${p.code.ifEmpty { "—" }}", size = 11.sp, weight = FontWeight.SemiBold, upper = true, spacing = 1.2.sp, color = c.acc2)
            Grid(
                cols = cols, gap = 8.dp,
                cells = listOf(
                    Cell(1) { m -> SelectField("Categoría", cat, s.cats.map { it.name }, { cat = it }, m, allowEmpty = false) },
                    Cell(1) { m -> Field("Tipo", tipo, { tipo = it }, m) },
                    Cell(1) { m -> Field("Marca", marca, { marca = it }, m) },
                    Cell(1) { m -> Field("Modelo", modelo, { modelo = it }, m) },
                    Cell(1) { m -> SelectField("Talla", talla, s.tallas, { talla = it }, m) },
                    Cell(1) { m -> Field("Color", color, { color = it }, m) },
                    Cell(1) { m -> Field("Barras", barras, { barras = it }, m, keyboard = KeyboardType.Number) },
                    Cell(1) { m -> Field("SKU", sku, { sku = it.filter { ch -> ch.isDigit() }.take(4) }, m, keyboard = KeyboardType.Number) },
                    Cell(1) { m -> Field("Cantidad", cant, { cant = it }, m, keyboard = KeyboardType.Decimal) },
                    Cell(1) { m -> Field("Costo por mayor", costo, { costo = it }, m, keyboard = KeyboardType.Decimal) },
                    Cell(1) { m -> SelectField("Ponderación", pond, s.ponds.map { Calc.vbStr(it) }, { pond = it.ifEmpty { "0" } }, m) }
                )
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                Pill("Cancelar", { vm.editRow = null }, small = true, icon = Icons.Filled.Close)
                Pill("Guardar", {
                    vm.guardarEdicion(
                        p, p.copy(
                            cat = cat, tipo = tipo.trim(), marca = marca.trim(), modelo = modelo.trim(), talla = talla.trim(), color = color.trim(),
                            barras = barras.trim(), code = sku.trim(), cant = Calc.parseNum(cant), costo = Calc.parseNum(costo), pond = Calc.parseNum(pond) ?: 0.0
                        )
                    )
                }, small = true, primary = true, icon = Icons.Filled.Save)
            }
        }
    }
}

@Composable
private fun TCell(col: Col, bg: Color? = null, content: @Composable () -> Unit) {
    Box(
        Modifier
            .width(colW(col))
            .then(if (bg != null) Modifier.background(bg) else Modifier)
            .padding(horizontal = 6.dp)
            .height(24.dp),
        contentAlignment = if (col.right) Alignment.CenterEnd else Alignment.CenterStart
    ) { content() }
}

@Composable
private fun CellT(col: Col, text: String, bold: Boolean = false) {
    val c = LocalColors.current
    TCell(col) { Txt(text, size = 12.5.sp, weight = if (bold) FontWeight.SemiBold else FontWeight.Normal, color = c.ink2, maxLines = 1) }
}
