package com.catalogo.loyverse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * Rejilla de diseño (múltiplos de 4 dp): todos los campos miden FIELD_H, los botones BTN_S / BTN_M,
 * la separación entre elementos es GAP y el relleno de los paneles PAD.
 */
val FIELD_H = 44.dp
/** Todos los botones del proyecto miden lo mismo (40 dp); "small" solo reduce el relleno y la letra. */
val BTN_S = 40.dp
val BTN_M = 40.dp
val GAP = 12.dp
val PAD = 16.dp
private val FIELD_SHAPE = RoundedCornerShape(8.dp)

/** Texto con la fuente elegida en Configuración. */
@Composable
fun Txt(
    text: String, modifier: Modifier = Modifier, size: TextUnit = 14.sp, weight: FontWeight = FontWeight.Normal,
    color: Color = LocalColors.current.ink, upper: Boolean = false, spacing: TextUnit = 0.sp, maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null
) {
    Text(
        text = if (upper) text.uppercase(Locale.ROOT) else text, modifier = modifier, fontSize = size, fontWeight = weight,
        color = color, letterSpacing = spacing, fontFamily = LocalFont.current, maxLines = maxLines, textAlign = align ?: TextAlign.Start,
        overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis
    )
}

/** Etiqueta de campo: una sola línea (así todos los campos de una fila empiezan a la misma altura). */
@Composable
fun Label(text: String, modifier: Modifier = Modifier, required: Boolean = false) {
    val c = LocalColors.current
    Row(modifier.padding(bottom = 4.dp).heightIn(min = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(text, size = 10.5.sp, weight = FontWeight.SemiBold, color = c.mut, upper = true, spacing = 0.9.sp, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
        if (required) Txt(" •", size = 12.sp, weight = FontWeight.Bold, color = c.acc)
    }
}

/** Botón en forma de píldora; "primary" relleno en azul; con icono opcional. */
@Composable
fun Pill(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, danger: Boolean = false,
    small: Boolean = false, enabled: Boolean = true, fill: Color? = null, icon: ImageVector? = null
) {
    val c = LocalColors.current
    val shape = RoundedCornerShape(50)
    val borderColor = when {
        fill != null -> fill
        danger -> c.bad
        primary -> c.acc
        else -> c.acc
    }
    val bg = fill ?: if (primary) c.acc else if (danger) Color.Transparent else c.accSoft
    val fg = when {
        fill != null || primary -> Color.White
        danger -> c.bad
        else -> c.acc2
    }
    Row(
        modifier
            .clip(shape)
            .background(if (enabled) bg else bg.copy(alpha = 0.4f))
            .border(1.dp, if (enabled) borderColor else borderColor.copy(alpha = 0.4f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .height(if (small) BTN_S else BTN_M)
            .padding(horizontal = if (small) 12.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        val tint = if (enabled) fg else fg.copy(alpha = 0.5f)
        if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(if (small) 16.dp else 18.dp))
        Txt(text, size = 11.sp, weight = FontWeight.SemiBold, upper = true, spacing = 1.sp, color = tint, maxLines = 1)
    }
}

@Composable
fun IconPill(icon: ImageVector, desc: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 40.dp, filled: Boolean = false) {
    val c = LocalColors.current
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (filled) c.acc else c.accSoft)
            .border(1.dp, c.acc, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = if (filled) Color.White else c.acc2, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
fun Chip(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier, borderColor: Color? = null, icon: ImageVector? = null) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .clip(shape)
            .background(bg)
            .then(if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
        Txt(text, size = 11.sp, weight = FontWeight.Medium, color = fg, maxLines = 1)
    }
}

@Composable
fun lyvChipColors(state: String?): Pair<Color, Color> {
    val c = LocalColors.current
    return when (state) {
        "added" -> Color(0xFFF3CFAE) to Color(0xFF6B3A12)
        "sync" -> Color(0xFFDBE9F7) to Color(0xFF164A7A)
        "deleted" -> Color(0xFFBCD3DF) to Color(0xFF22445A)
        "inv" -> Color(0xFFCFDCC6) to Color(0xFF3C5A2C)
        "pend" -> c.warn to c.warnInk
        else -> c.soft2 to c.mut
    }
}

/** Caja común de campos: mismo alto, esquinas, fondo y borde (azul cuando tiene el foco). */
@Composable
private fun FieldBox(
    focused: Boolean, modifier: Modifier = Modifier, multiLine: Boolean = false, leading: ImageVector? = null,
    content: @Composable RowScope.() -> Unit
) {
    val c = LocalColors.current
    Row(
        modifier
            .fillMaxWidth()
            .then(if (multiLine) Modifier.heightIn(min = FIELD_H) else Modifier.height(FIELD_H))
            .clip(FIELD_SHAPE)
            .background(c.field)
            .border(if (focused) 1.6.dp else 1.dp, if (focused) c.acc else c.line2, FIELD_SHAPE)
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = if (multiLine) Alignment.Top else Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // sin iconos decorativos dentro de los campos (diseño minimalista); "leading" se ignora
        content()
    }
}

/** Campo de texto con etiqueta encima. Todos miden lo mismo (FIELD_H); el botón opcional va DENTRO del campo. */
@Composable
fun Field(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text, placeholder: String = "", required: Boolean = false,
    singleLine: Boolean = true, leading: ImageVector? = null, big: Boolean = false,
    onSearch: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    val c = LocalColors.current
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    Column(modifier) {
        if (label.isNotEmpty()) Label(label, required = required)
        FieldBox(focused, multiLine = !singleLine, leading = leading) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = singleLine,
                interactionSource = src,
                textStyle = TextStyle(color = c.ink2, fontSize = if (big) 20.sp else 15.sp, fontFamily = LocalFont.current,
                    fontWeight = if (big) FontWeight.Bold else FontWeight.Normal),
                cursorBrush = SolidColor(c.acc),
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = if (onSearch != null) ImeAction.Search else ImeAction.Default),
                keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
                modifier = Modifier
                    .weight(1f)
                    .then(if (singleLine) Modifier else Modifier.padding(vertical = 12.dp)),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty() && placeholder.isNotEmpty()) Txt(placeholder, size = 14.sp, color = c.mut.copy(alpha = 0.8f), maxLines = 1)
                        inner()
                    }
                }
            )
            if (trailing != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), content = trailing)
            else SpacerW(4.dp)
        }
    }
}

/** Botón redondo pequeño para poner dentro de un campo (escáner, añadir…). */
@Composable
fun FieldButton(icon: ImageVector, desc: String, onClick: () -> Unit, filled: Boolean = false) {
    val c = LocalColors.current
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(if (filled) c.acc else c.accSoft).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = desc, tint = if (filled) Color.White else c.acc2, modifier = Modifier.size(19.dp)) }
}

/**
 * Lista desplegable con el mismo aspecto que los campos. Con muchas opciones (o "searchable") abre un buscador
 * con las opciones separadas; "subtitle" agrega una segunda línea a cada opción.
 */
@Composable
fun SelectField(
    label: String, value: String, options: List<String>, onSelect: (String) -> Unit, modifier: Modifier = Modifier,
    required: Boolean = false, onAdd: ((String) -> Unit)? = null, display: (String) -> String = { it }, allowEmpty: Boolean = true,
    searchable: Boolean = options.size > 20, subtitle: ((String) -> String?)? = null, leading: ImageVector? = null
) {
    val c = LocalColors.current
    var menuOpen by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    Column(modifier) {
        if (label.isNotEmpty()) Label(label, required = required)
        Box {
            Box(Modifier.clip(FIELD_SHAPE).clickable { menuOpen = true }) {
                FieldBox(menuOpen, leading = leading) {
                    val fuera = value.isNotEmpty() && options.none { it == value }
                    Txt(
                        if (value.isEmpty()) "—" else display(value), modifier = Modifier.weight(1f), size = 15.sp,
                        color = if (value.isEmpty()) c.mut else c.ink2, maxLines = 1
                    )
                    if (fuera) Icon(Icons.Filled.Warning, contentDescription = "Fuera de la lista", tint = c.warnInk, modifier = Modifier.size(16.dp))
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = c.acc2, modifier = Modifier.size(24.dp))
                }
            }
            if (!searchable) {
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, modifier = Modifier.heightIn(max = 420.dp)) {
                    if (allowEmpty) DropdownMenuItem(text = { Txt("—", color = c.mut) }, onClick = { onSelect(""); menuOpen = false })
                    options.forEachIndexed { i, o ->
                        if (i > 0 || allowEmpty) HorizontalDivider(color = c.line)
                        val on = o == value
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Txt(display(o), color = if (on) c.acc2 else c.ink2, weight = if (on) FontWeight.SemiBold else FontWeight.Normal, size = 14.5.sp)
                                    subtitle?.invoke(o)?.let { Txt(it, size = 12.sp, color = c.mut) }
                                }
                            },
                            leadingIcon = if (on) ({ Icon(Icons.Filled.Check, contentDescription = null, tint = c.acc, modifier = Modifier.size(18.dp)) }) else null,
                            onClick = { onSelect(o); menuOpen = false }
                        )
                    }
                    if (onAdd != null) {
                        HorizontalDivider(color = c.line)
                        DropdownMenuItem(
                            text = { Txt("Agregar nuevo…", color = c.acc2, weight = FontWeight.SemiBold) },
                            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, tint = c.acc) },
                            onClick = { menuOpen = false; adding = true })
                    }
                }
            }
        }
    }
    if (searchable && menuOpen) {
        PickerDialog(
            title = label.ifEmpty { "Elegir" }, options = options, value = value, display = display, subtitle = subtitle,
            allowEmpty = allowEmpty, onAdd = if (onAdd != null) ({ menuOpen = false; adding = true }) else null,
            onDismiss = { menuOpen = false }
        ) { onSelect(it); menuOpen = false }
    }
    if (adding && onAdd != null) {
        InputDialog(title = "Agregar a $label", label = "Nuevo valor", initial = "", onDismiss = { adding = false }) { v ->
            adding = false
            if (v.isNotBlank()) onAdd(v.trim().uppercase(Locale.ROOT))
        }
    }
}

/** Panel (tarjeta) minimalista: título pequeño en mayúsculas con icono opcional y acciones a la derecha. */
@Composable
fun Panel(
    title: String, modifier: Modifier = Modifier, icon: ImageVector? = null, actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalColors.current
    val shape = RoundedCornerShape(12.dp)
    Column(modifier.clip(shape).border(1.dp, c.line, shape).background(c.card)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = PAD),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = c.acc, modifier = Modifier.size(16.dp))
            Txt(title, size = 11.sp, weight = FontWeight.SemiBold, upper = true, spacing = 1.4.sp, color = c.mut, maxLines = 1, modifier = Modifier.weight(1f))
            actions()
        }
        content()
    }
}

/** Fila de botones de la rejilla: todos del mismo alto, repartidos y centrados. */
@Composable
fun ButtonRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
fun Hr() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(LocalColors.current.line))
}

class Cell(val span: Int, val content: @Composable (Modifier) -> Unit)

/** Rejilla: reparte las celdas en filas de "cols" columnas iguales; todas alineadas arriba. */
@Composable
fun Grid(cols: Int, cells: List<Cell>, modifier: Modifier = Modifier, gap: Dp = 10.dp) {
    val rows = ArrayList<List<Cell>>()
    var row = ArrayList<Cell>()
    var used = 0
    for (cell in cells) {
        val sp = minOf(cell.span, cols)
        if (used + sp > cols) {
            rows.add(row); row = ArrayList(); used = 0
        }
        row.add(cell); used += sp
    }
    if (row.isNotEmpty()) rows.add(row)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        for (r in rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
                var u = 0
                for (cell in r) {
                    val sp = minOf(cell.span, cols)
                    cell.content(Modifier.weight(sp.toFloat()))
                    u += sp
                }
                if (u < cols) Spacer(Modifier.weight((cols - u).toFloat()))
            }
        }
    }
}

/** Botón del pie de una ventana: todos del mismo tamaño, lado a lado. */
class SheetBtn(val text: String, val onClick: () -> Unit, val primary: Boolean = false, val danger: Boolean = false, val icon: ImageVector? = null, val enabled: Boolean = true)

/**
 * Ventana común de la app: ocupa el ancho (máx. 640 dp), el contenido se DESLIZA cuando no cabe (p. ej. en apaisado)
 * y los botones del pie van lado a lado con el mismo tamaño. Con "scroll = false" el contenido maneja su propia lista.
 */
@Composable
fun AppSheet(
    title: String, onDismiss: () -> Unit, icon: ImageVector? = null, buttons: List<SheetBtn> = emptyList(), scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalColors.current
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth().widthIn(max = 640.dp).padding(horizontal = 12.dp, vertical = 12.dp)
                .clip(RoundedCornerShape(16.dp)).background(c.card)
        ) {
            Row(Modifier.fillMaxWidth().padding(start = PAD, end = 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (icon != null) Icon(icon, contentDescription = null, tint = c.acc, modifier = Modifier.size(18.dp))
                Txt(title, size = 13.sp, weight = FontWeight.SemiBold, upper = true, spacing = 1.2.sp, color = c.ink2, modifier = Modifier.weight(1f), maxLines = 2)
                Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Clear, contentDescription = "Cerrar", tint = c.mut, modifier = Modifier.size(20.dp))
                }
            }
            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth()
                    .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = PAD, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(GAP), content = content
            )
            if (buttons.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(PAD), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    buttons.forEach { b -> Pill(b.text, b.onClick, Modifier.weight(1f), primary = b.primary, danger = b.danger, icon = b.icon, enabled = b.enabled) }
                }
            } else SpacerH(PAD)
        }
    }
}

@Composable
fun AppDialog(spec: DialogSpec, onClose: () -> Unit) {
    val c = LocalColors.current
    val btns = ArrayList<SheetBtn>()
    if (spec.no != null) btns.add(SheetBtn(spec.no, { spec.onResult(false); onClose() }))
    if (spec.yes != null) btns.add(SheetBtn(spec.yes, { spec.onResult(true); onClose() }, primary = !spec.danger, danger = spec.danger))
    AppSheet(spec.title, { spec.onResult(false); onClose() }, icon = if (spec.danger) Icons.Filled.Warning else Icons.Filled.Info, buttons = btns) {
        Txt(spec.message, size = 15.sp, color = c.ink2)
    }
}

@Composable
fun InputDialog(
    title: String, label: String, initial: String, onDismiss: () -> Unit,
    keyboard: KeyboardType = KeyboardType.Text, onOk: (String) -> Unit
) {
    var v by remember { mutableStateOf(initial) }
    AppSheet(title, onDismiss, icon = Icons.Filled.Edit, buttons = listOf(SheetBtn("Cancelar", onDismiss), SheetBtn("Aceptar", { onOk(v) }, primary = true))) {
        Field(label, v, { v = it }, keyboard = keyboard, modifier = Modifier.fillMaxWidth())
    }
}

/** Buscador de opciones: cada opción en su renglón, separadas, con segunda línea opcional. */
@Composable
fun PickerDialog(
    title: String, options: List<String>, value: String, display: (String) -> String, subtitle: ((String) -> String?)?,
    allowEmpty: Boolean, onAdd: (() -> Unit)?, onDismiss: () -> Unit, onPick: (String) -> Unit
) {
    val c = LocalColors.current
    var q by remember { mutableStateOf("") }
    val norm = { t: String -> java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT) }
    val filtro = norm(q.trim())
    val lista = remember(options, filtro) {
        if (filtro.isEmpty()) options else options.filter { o -> norm(display(o)).contains(filtro) || (subtitle?.invoke(o)?.let { norm(it).contains(filtro) } ?: false) }
    }
    AppSheet(title, onDismiss, icon = Icons.Filled.Search, scroll = false,
        buttons = if (onAdd != null) listOf(SheetBtn("Cerrar", onDismiss), SheetBtn("Agregar nuevo", onAdd, primary = true, icon = Icons.Filled.Add)) else emptyList()) {
        Field("", q, { q = it }, Modifier.fillMaxWidth(), placeholder = "Buscar…",
            trailing = if (q.isNotEmpty()) ({ FieldButton(Icons.Filled.Clear, "Borrar", { q = "" }) }) else null)
        Txt("${lista.size} de ${options.size}", size = 11.sp, color = c.mut)
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 520.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, c.line, RoundedCornerShape(8.dp))) {
            if (allowEmpty && filtro.isEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth().clickable { onPick("") }.padding(12.dp)) { Txt("— (vacío)", color = c.mut) }
                    HorizontalDivider(color = c.line)
                }
            }
            items(lista) { o ->
                val on = o == value
                Row(
                    Modifier.fillMaxWidth().background(if (on) c.accSoft else Color.Transparent).clickable { onPick(o) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Txt(display(o), size = 14.5.sp, color = if (on) c.acc2 else c.ink2, weight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                        subtitle?.invoke(o)?.let { Txt(it, size = 12.sp, color = c.mut) }
                    }
                    if (on) Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = c.acc, modifier = Modifier.size(20.dp))
                }
                HorizontalDivider(color = c.line)
            }
        }
    }
}

/** Ventana de inventario: campos grandes, visibles en modo claro y oscuro. */
@Composable
fun InventoryDialog(spec: InvSpec, onClose: () -> Unit) {
    val c = LocalColors.current
    var stock by remember { mutableStateOf(com.catalogo.loyverse.core.Calc.vbStr(spec.stock)) }
    var min by remember { mutableStateOf(com.catalogo.loyverse.core.Calc.vbStr(spec.minimo)) }
    var err by remember { mutableStateOf("") }
    val cancelar = { spec.onResult(null); onClose() }
    AppSheet("Actualizar inventario", cancelar, icon = Icons.Filled.Inventory, buttons = listOf(
        SheetBtn("Cancelar", cancelar),
        SheetBtn("Guardar", {
            val a = com.catalogo.loyverse.core.Calc.parseNum(stock)
            val b = com.catalogo.loyverse.core.Calc.parseNum(min)
            when {
                a == null || b == null -> err = "Las cantidades deben ser números."
                a < 0 || b < 0 -> err = "Las cantidades no pueden ser negativas."
                else -> { spec.onResult(Pair(a, b)); onClose() }
            }
        }, primary = true, icon = Icons.Filled.CloudUpload)
    )) {
        Txt(spec.title, size = 14.sp, weight = FontWeight.Medium, color = c.ink2)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(c.accSoft).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column {
                Txt("En Loyverse", size = 10.5.sp, color = c.mut, upper = true, spacing = 0.8.sp)
                Txt(com.catalogo.loyverse.core.Calc.fmt(spec.stock), size = 20.sp, weight = FontWeight.Bold, color = c.acc2)
            }
            Column {
                Txt("Mínimo actual", size = 10.5.sp, color = c.mut, upper = true, spacing = 0.8.sp)
                Txt(com.catalogo.loyverse.core.Calc.fmt(spec.minimo), size = 20.sp, weight = FontWeight.Bold, color = c.acc2)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
            Field("Nueva existencia", stock, { stock = it; err = "" }, Modifier.weight(1f), keyboard = KeyboardType.Decimal, big = true)
            Field("Nuevo mínimo", min, { min = it; err = "" }, Modifier.weight(1f), keyboard = KeyboardType.Decimal, big = true)
        }
        if (err.isNotEmpty()) Txt(err, size = 13.sp, color = c.bad)
    }
}

/** Resultado de búsqueda con varias coincidencias: el usuario elige una (o todas, cuando la pantalla lo permite). */
@Composable
fun ChooseDialog(spec: ChooseSpec, precio: (com.catalogo.loyverse.core.Product) -> String, onClose: () -> Unit) {
    val c = LocalColors.current
    val all = spec.onAll
    AppSheet(spec.title, onClose, icon = Icons.Filled.Search, scroll = false,
        buttons = if (all != null) listOf(SheetBtn("Cerrar", onClose), SheetBtn(spec.allLabel, { all(); onClose() }, primary = true)) else emptyList()) {
        Txt("${spec.items.size} coincidencias. ${spec.hint}", size = 13.sp, color = c.mut)
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 520.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, c.line, RoundedCornerShape(8.dp))) {
            items(spec.items) { p ->
                Row(
                    Modifier.fillMaxWidth().clickable { spec.onPick(p); onClose() }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Chip(p.code.ifEmpty { "s/SKU" }, c.accSoft, c.acc2)
                    Column(Modifier.weight(1f)) {
                        Txt(com.catalogo.loyverse.core.Calc.defX(p), size = 14.sp, color = c.ink2, maxLines = 2)
                        Txt(listOf(p.cat, p.barras).filter { it.isNotEmpty() }.joinToString(" · "), size = 11.5.sp, color = c.mut)
                    }
                    Txt(precio(p), size = 14.sp, weight = FontWeight.Bold, color = c.acc2)
                }
                HorizontalDivider(color = c.line)
            }
        }
    }
}

/** Icono de escáner (marco + barras), dibujado aquí para no depender de la librería grande de iconos. */
val ScanIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Scan", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 3f); lineTo(9f, 3f); lineTo(9f, 5f); lineTo(5f, 5f); lineTo(5f, 9f); lineTo(3f, 9f); close()
            moveTo(15f, 3f); lineTo(21f, 3f); lineTo(21f, 9f); lineTo(19f, 9f); lineTo(19f, 5f); lineTo(15f, 5f); close()
            moveTo(3f, 15f); lineTo(5f, 15f); lineTo(5f, 19f); lineTo(9f, 19f); lineTo(9f, 21f); lineTo(3f, 21f); close()
            moveTo(19f, 15f); lineTo(21f, 15f); lineTo(21f, 21f); lineTo(15f, 21f); lineTo(15f, 19f); lineTo(19f, 19f); close()
            moveTo(7f, 8f); lineTo(8.5f, 8f); lineTo(8.5f, 16f); lineTo(7f, 16f); close()
            moveTo(10f, 8f); lineTo(11f, 8f); lineTo(11f, 16f); lineTo(10f, 16f); close()
            moveTo(12.5f, 8f); lineTo(14.5f, 8f); lineTo(14.5f, 16f); lineTo(12.5f, 16f); close()
            moveTo(16f, 8f); lineTo(17f, 8f); lineTo(17f, 16f); lineTo(16f, 16f); close()
        }
    }.build()
}

val MoonIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Moon", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(20f, 14.5f)
            curveTo(18.9f, 15.0f, 17.7f, 15.3f, 16.5f, 15.3f)
            curveTo(11.8f, 15.3f, 8.0f, 11.5f, 8.0f, 6.8f)
            curveTo(8.0f, 5.6f, 8.3f, 4.4f, 8.8f, 3.3f)
            curveTo(5.4f, 4.6f, 3.0f, 7.9f, 3.0f, 11.8f)
            curveTo(3.0f, 16.9f, 7.1f, 21.0f, 12.2f, 21.0f)
            curveTo(16.1f, 21.0f, 19.4f, 18.6f, 20.7f, 15.2f)
            close()
        }
    }.build()
}

val SunIcon: ImageVector by lazy {
    ImageVector.Builder(name = "Sun", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 7f); curveTo(14.8f, 7f, 17f, 9.2f, 17f, 12f); curveTo(17f, 14.8f, 14.8f, 17f, 12f, 17f)
            curveTo(9.2f, 17f, 7f, 14.8f, 7f, 12f); curveTo(7f, 9.2f, 9.2f, 7f, 12f, 7f); close()
            moveTo(11f, 1f); lineTo(13f, 1f); lineTo(13f, 4f); lineTo(11f, 4f); close()
            moveTo(11f, 20f); lineTo(13f, 20f); lineTo(13f, 23f); lineTo(11f, 23f); close()
            moveTo(1f, 11f); lineTo(4f, 11f); lineTo(4f, 13f); lineTo(1f, 13f); close()
            moveTo(20f, 11f); lineTo(23f, 11f); lineTo(23f, 13f); lineTo(20f, 13f); close()
        }
    }.build()
}

@Composable
fun SpacerW(w: Dp) = Spacer(Modifier.width(w))

@Composable
fun SpacerH(h: Dp) = Spacer(Modifier.height(h))

/** Acciones que abren el selector de archivos de Android (los lanzadores viven en MainActivity). */
class Acciones(
    val importarUnidades: () -> Unit = {}, val importarSin: () -> Unit = {},
    val exportarSin: () -> Unit = {}, val exportarPrueba: () -> Unit = {}
)

val LocalAcciones = androidx.compose.runtime.staticCompositionLocalOf { Acciones() }
