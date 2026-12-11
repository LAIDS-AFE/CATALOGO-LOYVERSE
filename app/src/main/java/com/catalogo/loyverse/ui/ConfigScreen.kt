package com.catalogo.loyverse.ui

import com.catalogo.loyverse.core.Csv

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catalogo.loyverse.core.Calc
import com.catalogo.loyverse.core.Category
import com.catalogo.loyverse.core.Defaults
import com.catalogo.loyverse.core.GN_MINIMO
import com.catalogo.loyverse.core.LabelDesign
import com.catalogo.loyverse.core.LabelElement
import com.catalogo.loyverse.core.PrintParams
import com.catalogo.loyverse.core.Product
import com.catalogo.loyverse.core.SinCode
import com.catalogo.loyverse.core.Template
import com.catalogo.loyverse.core.Visibility
import com.catalogo.loyverse.print.LabelPrint
import com.catalogo.loyverse.print.LabelRenderer
import com.catalogo.loyverse.print.Metodo
import com.catalogo.loyverse.print.PrintBridge
import com.catalogo.loyverse.print.SunmiPrinter
import com.catalogo.loyverse.print.UsbEscPos
import java.util.Locale
import java.util.UUID

class CfgSec(val key: String, val title: String, val icon: ImageVector)

/** Secciones de Configuración (se abren desde el menú superior). */
val CFG_SECTIONS = listOf(
    CfgSec("gn", "Margen y precios", Icons.Filled.TrendingUp),
    CfgSec("empresa", "Empresa y cotización", Icons.Filled.Business),
    CfgSec("lyv", "Loyverse y categorías", Icons.Filled.Storefront),
    CfgSec("listas", "Tallas, disciplinas, unidades y SIN", Icons.Filled.List),
    CfgSec("etq", "Etiqueta e impresión", Icons.Filled.LocalOffer),
    CfgSec("apariencia", "Apariencia", Icons.Filled.Palette),
    CfgSec("datos", "Datos y CSV", Icons.Filled.Storage)
)

@Composable
fun ConfigScreen(vm: AppVM, onPickLogo: () -> Unit, onExport: () -> Unit, onImport: () -> Unit) {
    val c = LocalColors.current
    val sec = CFG_SECTIONS.firstOrNull { it.key == vm.cfgSec } ?: CFG_SECTIONS.first()
    Column(Modifier.fillMaxSize()) {
        // título de la sección (para cambiar de sección: menú superior)
        Row(
            Modifier.fillMaxWidth().clickable { vm.menuOpen = true }.padding(horizontal = PAD, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(sec.icon, contentDescription = null, tint = c.acc, modifier = Modifier.size(18.dp))
            Txt(sec.title, size = 15.sp, weight = FontWeight.SemiBold, color = c.ink2, modifier = Modifier.weight(1f), maxLines = 1)
            Txt("Otras secciones", size = 12.sp, color = c.acc2)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = c.acc2, modifier = Modifier.size(20.dp))
        }
        Hr()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (sec.key) {
                "gn" -> GnSection(vm)
                "empresa" -> EmpresaSection(vm, onPickLogo)
                "lyv" -> LyvSection(vm)
                "listas" -> ListasSection(vm)
                "etq" -> EtiquetaSection(vm)
                "apariencia" -> AparienciaSection(vm)
                else -> DatosSection(vm, onExport, onImport)
            }
        }
    }
}

/** Etiqueta e impresión en una sola sección: diseño arriba y parámetros de impresión debajo. */
@Composable
private fun EtiquetaSection(vm: AppVM) {
    var verImp by remember { mutableStateOf(false) }
    val c = LocalColors.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = PAD, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Diseño", { verImp = false }, Modifier.weight(1f), small = true, primary = !verImp, icon = Icons.Filled.Brush)
            Pill("Impresión", { verImp = true }, Modifier.weight(1f), small = true, primary = verImp, icon = Icons.Filled.Print)
        }
        Box(Modifier.weight(1f).fillMaxWidth().background(c.bg)) { if (verImp) ImpresionSection(vm) else LabelDesigner(vm) }
    }
}

/** Página de configuración: en pantallas anchas los paneles se reparten en dos columnas. */
@Composable
private fun CfgPage(vararg panels: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val dos = maxWidth >= 760.dp && panels.size > 1
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (dos) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { panels.filterIndexed { i, _ -> i % 2 == 0 }.forEach { it() } }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { panels.filterIndexed { i, _ -> i % 2 == 1 }.forEach { it() } }
                }
            } else panels.forEach { it() }
            SpacerH(60.dp)
        }
    }
}

@Composable
private fun Desc(t: String) = Txt(t, size = 13.sp, color = LocalColors.current.mut)

// ---------------------------------------------------------------- margen y precios
@Composable
private fun GnSection(vm: AppVM) {
    val s = vm.settings
    CfgPage(
        {
            Panel("Margen de ganancia y precios", Modifier.fillMaxWidth(), icon = Icons.Filled.TrendingUp) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Desc("Precio = costo unitario + GN % + ponderación (redondeado hacia arriba), luego + IVA. GN mínimo: 15 %.")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                        SelectField("GN activo", Calc.vbStr(s.gn), s.gns.map { Calc.vbStr(it) }, { v ->
                            Calc.parseNum(v)?.let { n -> vm.updateSettings { it.copy(gn = n) } }
                        }, Modifier.weight(1f), allowEmpty = false, display = { "$it %" }, leading = Icons.Filled.TrendingUp)
                        NumField("IVA (%)", s.iva, Modifier.weight(1f)) { n -> vm.updateSettings { it.copy(iva = n) } }
                    }
                    val ej = Product(cant = 1.0, costo = 100.0)
                    Txt("Ejemplo con costo 100 Bs.: ${Calc.fmt(Calc.precioGN(ej, s.gn))} + IVA = ${Calc.fmt(Calc.precioIVA(ej, s.gn, s.iva))} Bs.", size = 14.sp, weight = FontWeight.Bold, color = LocalColors.current.acc2)
                }
            }
        },
        { ChipList("Opciones de GN %", s.gns.map { Calc.vbStr(it) }, KeyboardType.Decimal, Icons.Filled.TrendingUp) { l ->
            val nums = l.mapNotNull { Calc.parseNum(it) }
            if (nums.any { it < GN_MINIMO }) vm.say("El GN no puede ser menor que ${Calc.fmt(GN_MINIMO)} %")
            vm.updateSettings { st -> st.copy(gns = nums.filter { it >= GN_MINIMO }.distinct().sorted().ifEmpty { listOf(st.gn) }) }
        } },
        { ChipList("Ponderaciones (Bs. extra)", s.ponds.map { Calc.vbStr(it) }, KeyboardType.Decimal, Icons.Filled.Tune) { l -> vm.updateSettings { it.copy(ponds = l.mapNotNull { x -> Calc.parseNum(x) }.distinct().sorted()) } } }
    )
}

/** Lista editable como fichas (chips): tocar ✕ quita, el campo de abajo agrega. Con muchas, se puede filtrar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipList(
    title: String, items: List<String>, keyboard: KeyboardType = KeyboardType.Text, icon: ImageVector? = null,
    upper: Boolean = true, onChange: (List<String>) -> Unit
) {
    val c = LocalColors.current
    var nuevo by remember { mutableStateOf("") }
    var filtro by remember { mutableStateOf("") }
    var abierta by remember { mutableStateOf(false) }
    Panel("$title (${items.size})", Modifier.fillMaxWidth(), icon = icon, actions = {
        Txt(if (abierta) "Cerrar" else "Editar", size = 12.sp, weight = FontWeight.SemiBold, color = c.acc2,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { abierta = !abierta }.padding(6.dp))
    }) {
        if (!abierta) {
            // vista mínima: resumen en una línea
            Txt(items.take(8).joinToString(" · ") + if (items.size > 8) " …" else "", size = 12.5.sp, color = c.ink2, maxLines = 2,
                modifier = Modifier.fillMaxWidth().clickable { abierta = true }.padding(start = PAD, end = PAD, bottom = PAD))
        } else Column(Modifier.padding(start = PAD, end = PAD, bottom = PAD), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            fun agregar() {
                val v = nuevo.trim().let { if (upper) it.uppercase(Locale.ROOT) else it }
                if (v.isNotEmpty() && v !in items) onChange(items + v)
                nuevo = ""
            }
            Field("Agregar", nuevo, { nuevo = it }, Modifier.fillMaxWidth(), keyboard = keyboard, placeholder = "Nuevo valor", leading = Icons.Filled.Add) {
                FieldButton(Icons.Filled.Add, "Agregar", { agregar() }, filled = true)
            }
            if (items.size > 24) Field("", filtro, { filtro = it }, Modifier.fillMaxWidth(), placeholder = "Filtrar…", leading = Icons.Filled.Search)
            val vis = if (filtro.isBlank()) items else items.filter { it.contains(filtro.trim(), ignoreCase = true) }
            Box(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    vis.forEach { v ->
                        val shape = RoundedCornerShape(50)
                        Row(
                            Modifier.clip(shape).background(c.accSoft).border(1.dp, c.acc.copy(alpha = 0.5f), shape).padding(start = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Txt(v, size = 13.5.sp, color = c.acc2, weight = FontWeight.Medium)
                            Box(Modifier.size(32.dp).clip(CircleShape).clickable { onChange(items.filter { it != v }) }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Close, contentDescription = "Quitar $v", tint = c.bad, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- empresa
@Composable
private fun EmpresaSection(vm: AppVM, onPickLogo: () -> Unit) {
    val c = LocalColors.current
    val s = vm.settings
    CfgPage(
        {
            Panel("Empresa", Modifier.fillMaxWidth(), icon = Icons.Filled.Business) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Desc("Logo, nombre y dirección van arriba en todas las pantallas y en cada cotización. Un logo blanco se muestra en negro en modo claro y en papel.")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LogoTile(vm, Color.White, "Claro / papel", if (vm.logoClaro) Color.Black else null)
                        LogoTile(vm, Color(0xFF232120), "Oscuro", if (vm.logoClaro) null else Color.White)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Pill("Subir logo (SVG)", onPickLogo, small = true, icon = Icons.Filled.FileUpload)
                            if (vm.logo != null) Pill("Icono en azul", { vm.crearAccesoLogo() }, small = true, icon = Icons.Filled.AddToHomeScreen)
                            if (vm.logo != null) Pill("Quitar logo", { vm.setLogo(null) }, small = true, danger = true, icon = Icons.Filled.Delete)
                        }
                    }
                    Field("Nombre del negocio", s.empresaNombre, { v -> vm.updateSettings { it.copy(empresaNombre = v) } }, Modifier.fillMaxWidth(), leading = Icons.Filled.Storefront)
                    Field("Dirección y teléfono", s.empresaDir, { v -> vm.updateSettings { it.copy(empresaDir = v) } }, Modifier.fillMaxWidth(), singleLine = false, leading = Icons.Filled.LocationOn)
                }
            }
        },
        {
            Panel("Leyendas al pie de la cotización", Modifier.fillMaxWidth(), icon = Icons.Filled.Description) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field("Formas de pago", s.empresaPago, { v -> vm.updateSettings { it.copy(empresaPago = v) } }, Modifier.fillMaxWidth(), singleLine = false, leading = Icons.Filled.AttachMoney)
                    Field("Validez de precios", s.empresaValidez, { v -> vm.updateSettings { it.copy(empresaValidez = v) } }, Modifier.fillMaxWidth(), singleLine = false, leading = Icons.Filled.Event)
                    Field("Facturación", s.empresaFactura, { v -> vm.updateSettings { it.copy(empresaFactura = v) } }, Modifier.fillMaxWidth(), singleLine = false, leading = Icons.Filled.Receipt)
                }
            }
        }
    )
}

@Composable
private fun LogoTile(vm: AppVM, bg: Color, label: String, tint: Color?) {
    val c = LocalColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, c.line, RoundedCornerShape(10.dp)).background(bg), contentAlignment = Alignment.Center) {
            val l = vm.logo
            if (l != null) Image(l.asImageBitmap(), contentDescription = "Logo", modifier = Modifier.fillMaxSize().padding(8.dp),
                colorFilter = tint?.let { ColorFilter.tint(it, BlendMode.SrcIn) })
            else Txt("Sin logo", size = 12.sp, color = Color(0xFF888888))
        }
        Txt(label, size = 11.sp, color = c.mut)
    }
}

// ---------------------------------------------------------------- Loyverse y categorías
@Composable
private fun LyvSection(vm: AppVM) {
    val c = LocalColors.current
    val s = vm.settings
    val cats = s.cats
    fun setCats(l: List<Category>) = vm.updateSettings { it.copy(cats = l) }
    var ver by remember { mutableStateOf(false) }
    var editarCats by remember { mutableStateOf(false) }
    var pedir by remember { mutableStateOf<String?>(null) } // "conexion" | "tienda"
    val cx = vm.conexionActiva()
    val tienda = vm.tiendaActiva()
    CfgPage(
        {
            Panel("Conexión Loyverse", Modifier.fillMaxWidth(), icon = Icons.Filled.Storefront) {
                Column(Modifier.padding(start = PAD, end = PAD, bottom = PAD), verticalArrangement = Arrangement.spacedBy(GAP)) {
                    // conexión y tienda activas (las demás quedan detrás de estos selectores)
                    Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                        SelectField("Conexión", s.conActiva, s.conexiones.map { it.id }, { id ->
                            s.conexiones.firstOrNull { it.id == id }?.let { x -> vm.activarTienda(x.id, x.tiendas.firstOrNull()?.id ?: "") }
                        }, Modifier.weight(1f), allowEmpty = false, display = { id -> s.conexiones.firstOrNull { it.id == id }?.nombre ?: "—" })
                        SelectField("Tienda", s.tiendaActiva, cx?.tiendas?.map { it.id } ?: emptyList(), { id -> if (cx != null) vm.activarTienda(cx.id, id) },
                            Modifier.weight(1f), allowEmpty = false, display = { id -> cx?.tiendas?.firstOrNull { it.id == id }?.nombre ?: "—" })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                        Field("Nombre de la conexión", cx?.nombre ?: "", { vm.renombrarConexion(it) }, Modifier.weight(1f))
                        Field("Nombre de la tienda", tienda?.nombre ?: "", { vm.renombrarTienda(it) }, Modifier.weight(1f))
                    }
                    Field(
                        "Token de API", if (ver) s.token else (if (s.token.isEmpty()) "" else "•".repeat(minOf(s.token.length, 24))),
                        { v -> if (ver) vm.updateSettings { it.copy(token = v.trim()) } }, Modifier.fillMaxWidth(), placeholder = "Pega aquí el token"
                    ) { FieldButton(if (ver) Icons.Filled.VisibilityOff else Icons.Filled.Edit, if (ver) "Ocultar" else "Editar", { ver = !ver }) }
                    Field("ID de la tienda en Loyverse", s.storeId, { v -> vm.updateSettings { it.copy(storeId = v.trim()) } }, Modifier.fillMaxWidth())
                    Grid(
                        cols = 2, gap = 8.dp,
                        cells = listOf(
                            Cell(1) { m -> Pill("Probar conexión", { vm.probarConexion() }, m, small = true, icon = Icons.Filled.Wifi) },
                            Cell(1) { m -> Pill("Actualizar estados", { vm.sincronizarEstados() }, m, small = true, icon = Icons.Filled.Sync) },
                            Cell(1) { m -> Pill("Añadir tienda", { pedir = "tienda" }, m, small = true, icon = Icons.Filled.Add) },
                            Cell(1) { m -> Pill("Añadir conexión", { pedir = "conexion" }, m, small = true, icon = Icons.Filled.Add) }
                        )
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if ((cx?.tiendas?.size ?: 0) > 1) Pill("Quitar tienda", { vm.eliminarTienda(s.tiendaActiva) }, Modifier.weight(1f), small = true, danger = true)
                        if (s.conexiones.size > 1) Pill("Quitar conexión", { vm.eliminarConexion(s.conActiva) }, Modifier.weight(1f), small = true, danger = true)
                    }
                    Desc("Cada conexión es una cuenta (token) de Loyverse; cada tienda tiene su ID y sus propias categorías. «Actualizar estados» lee SKU y existencias de la tienda activa.")
                }
            }
        },
        {
            Panel("Categorías y UUID · ${tienda?.nombre ?: ""}", Modifier.fillMaxWidth(), icon = Icons.Filled.Category, actions = {
                Txt(if (editarCats) "Cerrar" else "Editar", size = 12.sp, weight = FontWeight.SemiBold, color = c.acc2,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { editarCats = !editarCats }.padding(6.dp))
            }) {
                if (!editarCats) {
                    // vista mínima: una línea por categoría
                    Column(Modifier.padding(start = PAD, end = PAD, bottom = PAD).clickable { editarCats = true }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        cats.forEach { cat ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Txt(cat.name, size = 13.sp, weight = FontWeight.Medium, color = c.ink2, modifier = Modifier.weight(1f), maxLines = 1)
                                Txt(cat.rangoTxt(), size = 12.sp, color = c.acc2)
                                SpacerW(8.dp)
                                Icon(if (cat.uuid.isNotBlank()) Icons.Filled.Link else Icons.Filled.LinkOff, contentDescription = null, tint = if (cat.uuid.isNotBlank()) c.okInk else c.mut, modifier = Modifier.size(14.dp))
                            }
                        }
                        Calc.cruceRangos(cats)?.let { Txt("Los rangos se cruzan: $it", size = 12.sp, color = c.bad) }
                    }
                } else Column(Modifier.padding(start = PAD, end = PAD, bottom = PAD), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Desc("Rango de SKU de cada categoría y su UUID en Loyverse. Sin UUID, se busca por nombre o se crea.")
                    cats.forEachIndexed { i, cat ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, c.line, RoundedCornerShape(10.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Field("Categoría", cat.name, { v -> setCats(cats.mapIndexed { j, x -> if (j == i) x.copy(name = v.uppercase(Locale.ROOT)) else x }) }, Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                                RangoField("SKU desde", cat.desde, Modifier.weight(1f)) { n -> setCats(cats.mapIndexed { j, x -> if (j == i) x.copy(desde = n) else x }) }
                                RangoField("SKU hasta", cat.hasta, Modifier.weight(1f)) { n -> setCats(cats.mapIndexed { j, x -> if (j == i) x.copy(hasta = n) else x }) }
                            }
                            Field("UUID en Loyverse", cat.uuid, { v -> setCats(cats.mapIndexed { j, x -> if (j == i) x.copy(uuid = v.trim()) else x }) }, Modifier.fillMaxWidth()) {
                                FieldButton(Icons.Filled.Delete, "Quitar categoría", { setCats(cats.filterIndexed { j, _ -> j != i }) })
                            }
                            val usados = vm.products.count { cat.contiene(it.code) }
                            Txt("${cat.rangoTxt()} · $usados de ${cat.hasta - cat.desde + 1} SKU usados", size = 11.5.sp, color = if (cat.hasta < cat.desde) c.bad else c.mut)
                        }
                    }
                    Calc.cruceRangos(cats)?.let { Txt("Los rangos se cruzan: $it. Corrígelos para que cada SKU pertenezca a una sola categoría.", size = 12.5.sp, color = c.bad) }
                    Pill("Agregar categoría", {
                        val desde = ((cats.maxOfOrNull { it.hasta } ?: -1) + 1).coerceAtMost(9999)
                        setCats(cats + Category("NUEVA", desde, (desde + 999).coerceAtMost(9999), ""))
                    }, Modifier.fillMaxWidth(), small = true, icon = Icons.Filled.Add)
                }
            }
        }
    )
    val q = pedir
    if (q != null) {
        InputDialog(if (q == "tienda") "Añadir tienda" else "Añadir conexión", if (q == "tienda") "Nombre de la tienda" else "Nombre de la conexión", "", { pedir = null }) { nombre ->
            pedir = null
            if (q == "tienda") vm.agregarTienda(nombre.trim()) else vm.agregarConexion(nombre.trim())
        }
    }
}

// ---------------------------------------------------------------- listas: tallas, disciplinas, unidades y SIN
@Composable
private fun ListasSection(vm: AppVM) {
    val s = vm.settings
    CfgPage(
        { ChipList("Tallas / tamaños", s.tallas, icon = Icons.Filled.Straighten) { l -> vm.updateSettings { it.copy(tallas = l) } } },
        { ChipList("Disciplinas", s.disc, icon = Icons.Filled.FitnessCenter) { l -> vm.updateSettings { it.copy(disc = l) } } },
        { UnidadesPanel(vm) },
        { SinPanel(vm) }
    )
}

/** Línea «Última actualización: …» bajo los botones de importar. */
@Composable
private fun UltimaActualizacion(fecha: String) {
    val c = LocalColors.current
    Txt(
        if (fecha.isEmpty()) "Última actualización: nunca. Importa el archivo para cargar la lista."
        else "Última actualización: " + com.catalogo.loyverse.print.Documents.fechaDmy(fecha.take(10)) + fecha.drop(10),
        size = 12.5.sp, color = if (fecha.isEmpty()) c.bad else c.mut
    )
}

/**
 * Unidades: descripción completa (la que se elige en la ficha) y su código abreviado del SIN
 * (el que va en el CSV del SIN). Se cargan con «Códigos_Unidades_Medida.xlsx».
 */
@Composable
private fun UnidadesPanel(vm: AppVM) {
    val c = LocalColors.current
    val s = vm.settings
    val list = s.medidas
    var filtro by remember { mutableStateOf("") }
    var abierto by remember { mutableStateOf(false) }
    Panel("Unidades (${list.size})", Modifier.fillMaxWidth(), icon = Icons.Filled.LinearScale,
        actions = {
            if (list.isNotEmpty()) Txt(if (abierto) "Ocultar" else "Ver", size = 12.5.sp, weight = FontWeight.SemiBold, color = c.acc2,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { abierto = !abierto }.padding(6.dp))
        }) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Desc("Descripción completa (la que eliges en la ficha) y código abreviado (el que va en el CSV del SIN). «Importar unidades» reemplaza la lista con «Códigos_Unidades_Medida.xlsx»: Nro. · Código Unidad de Medida · Descripción Unidad de Medida.")
            Pill("Importar unidades", LocalAcciones.current.importarUnidades, small = true, primary = true, icon = Icons.Filled.FileUpload)
            UltimaActualizacion(s.medidasFecha)
            val enUso = remember(vm.products) { vm.products.map { it.unidad }.filter { it.isNotBlank() }.distinct() }
            val sinCodigo = enUso.filter { Csv.codigoMedida(it, list).isEmpty() }
            if (list.isNotEmpty() && sinCodigo.isNotEmpty()) Txt("Unidades del catálogo que no están en la lista: " + sinCodigo.joinToString(", "), size = 12.5.sp, color = c.bad)
            if (abierto && list.isNotEmpty()) {
                if (list.size > 12) Field("", filtro, { filtro = it }, Modifier.fillMaxWidth(), placeholder = "Buscar código o descripción…", leading = Icons.Filled.Search)
                val f = filtro.trim()
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    list.filter { f.isEmpty() || it.code.contains(f, true) || it.desc.contains(f, true) }.forEach { m ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Txt(Calc.oracion(m.desc), size = 13.5.sp, color = c.ink2, modifier = Modifier.weight(1f))
                            SpacerW(10.dp)
                            Chip(m.code, c.accSoft, c.acc2)
                        }
                    }
                }
            }
        }
    }
}

/** Códigos SIN: cada descripción en su tarjeta, escrita como oración, con su código y actividad CAEB. */
@Composable
private fun SinPanel(vm: AppVM) {
    val c = LocalColors.current
    val list = vm.settings.sin
    var filtro by remember { mutableStateOf("") }
    var editar by remember { mutableStateOf<Int?>(null) }
    Panel("Códigos SIN (${list.size})", Modifier.fillMaxWidth(), icon = Icons.Filled.Receipt) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Desc("Descripciones del SIN con su código de producto y su actividad CAEB. «Importar códigos SIN» reemplaza la lista con «Códigos_Productos_SIN.xlsx» (Nro. · Código Producto SIN · Código Actividad CAEB · Descripción Producto SIN). Toca una para editarla.")
            Field("", filtro, { filtro = it }, Modifier.fillMaxWidth(), placeholder = "Buscar descripción o código…", leading = Icons.Filled.Search)
            BotonesFlujo {
                Pill("Agregar código SIN", { vm.updateSettings { it.copy(sin = listOf(SinCode("NUEVA DESCRIPCIÓN", "", "")) + it.sin) }; editar = 0 }, small = true, icon = Icons.Filled.Add)
                Pill("Importar códigos SIN", LocalAcciones.current.importarSin, small = true, primary = true, icon = Icons.Filled.FileUpload)
            }
            UltimaActualizacion(vm.settings.sinFecha)
            val f = filtro.trim()
            val vis = list.withIndex().filter { (_, x) -> f.isEmpty() || x.desc.contains(f, true) || x.sin.contains(f) || x.caeb.contains(f) }
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                vis.forEach { (i, x) ->
                    val shape = RoundedCornerShape(10.dp)
                    Row(
                        Modifier.fillMaxWidth().clip(shape).border(1.dp, c.line, shape).background(c.card).clickable { editar = i }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Txt(Calc.oracion(x.desc), size = 14.sp, color = c.ink2)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Chip("SIN ${x.sin.ifEmpty { "—" }}", c.accSoft, c.acc2)
                                Chip("CAEB ${x.caeb.ifEmpty { "—" }}", c.soft2, c.mut)
                            }
                        }
                        Icon(Icons.Filled.Edit, contentDescription = "Editar", tint = c.acc, modifier = Modifier.size(18.dp))
                    }
                }
                if (vis.isEmpty()) Txt("Sin resultados.", size = 13.sp, color = c.mut)
            }
        }
    }
    val i = editar
    if (i != null && i in list.indices) {
        val x = list[i]
        var desc by remember(i) { mutableStateOf(Calc.oracion(x.desc)) }
        var sin by remember(i) { mutableStateOf(x.sin) }
        var caeb by remember(i) { mutableStateOf(x.caeb) }
        AppSheet("Código SIN", { editar = null }, icon = Icons.Filled.Receipt, buttons = listOf(
            SheetBtn("Eliminar", { vm.updateSettings { st -> st.copy(sin = st.sin.filterIndexed { j, _ -> j != i }) }; editar = null }, danger = true),
            SheetBtn("Guardar", { vm.guardarSin(i, SinCode(desc.trim(), sin.trim(), caeb.trim())); editar = null }, primary = true)
        )) {
            Field("Descripción", desc, { desc = it }, Modifier.fillMaxWidth(), singleLine = false)
            Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                Field("Código SIN", sin, { sin = it }, Modifier.weight(1f), keyboard = KeyboardType.Number)
                Field("CAEB", caeb, { caeb = it }, Modifier.weight(1f), keyboard = KeyboardType.Number)
            }
        }
    }
}

// ---------------------------------------------------------------- impresión
private class Preset(val nombre: String, val p: PrintParams)

private val PRESETS = listOf(
    Preset("Excel · Sunmi 58 mm · 2 × 25 mm", PrintParams()),
    Preset("58 mm · 1 etiqueta centrada", PrintParams(columnas = 1, girarAlternas = false, recorteMm = 0.0, ajustarAncho = false, avanceMm = 3.0)),
    Preset("80 mm · 3 × 25 mm", PrintParams(papelMm = 80.0, imprimibleMm = 72.0, columnas = 3, recorteMm = 0.0, ajustarAncho = false, sepHMm = 2.0, avanceMm = 3.0)),
    Preset("40 mm · 1 × 30 mm", PrintParams(papelMm = 40.0, imprimibleMm = 36.0, etqAnchoMm = 30.0, etqAltoMm = 30.0, columnas = 1, girarAlternas = false, recorteMm = 0.0, ajustarAncho = false, avanceMm = 3.0))
)

private val PAPELES = listOf(40.0 to 36.0, 50.0 to 46.0, 57.0 to 48.0, 58.0 to 48.0, 76.0 to 68.0, 80.0 to 72.0, 104.0 to 96.0, 112.0 to 104.0)

@Composable
private fun ImpresionSection(vm: AppVM) {
    val c = LocalColors.current
    val ctx = LocalContext.current
    val pp = vm.settings.print
    fun cambiar(f: (PrintParams) -> PrintParams) = vm.updateSettings { it.copy(print = f(it.print)) }
    CfgPage(
        {
            Panel("Vista previa de la tira", Modifier.fillMaxWidth(), icon = Icons.Filled.Visibility) {
                val tira = remember(vm.form, vm.settings.label, pp) { vm.tiraEtiquetas(ctx) }
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color.White).border(1.dp, c.line, RoundedCornerShape(8.dp)).padding(8.dp), contentAlignment = Alignment.Center) {
                        Image(tira.asImageBitmap(), contentDescription = "Vista previa", modifier = Modifier.fillMaxWidth().aspectRatio(tira.width.toFloat() / tira.height))
                    }
                    Txt("${tira.width} × ${tira.height} puntos (${Calc.fmt(tira.width / pp.puntosMm)} × ${Calc.fmt(tira.height / pp.puntosMm)} mm), con el producto de la ficha.", size = 12.sp, color = c.mut)
                    Txt("Predefinidos", size = 10.5.sp, weight = FontWeight.SemiBold, upper = true, spacing = 0.9.sp, color = c.mut)
                    BotonesFlujo {
                        PRESETS.forEach { pr -> Pill(pr.nombre, { cambiar { pr.p.copy(metodo = it.metodo, copias = it.copias, bridgePaquete = it.bridgePaquete, bridgeServicio = it.bridgeServicio) } }, small = true) }
                    }
                }
            }
        },
        {
            Panel("Método de impresión", Modifier.fillMaxWidth(), icon = Icons.Filled.Print) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SelectField("Al pulsar «Imprimir etiqueta»", pp.metodo, listOf(Metodo.ASK, Metodo.SUNMI, Metodo.USB, Metodo.BRIDGE, Metodo.ANDROID), { v -> if (v.isNotEmpty()) cambiar { it.copy(metodo = v) } },
                        Modifier.fillMaxWidth(), allowEmpty = false, display = { Metodo.nombre(it) }, subtitle = { Metodo.detalle(it).ifEmpty { null } }, leading = Icons.Filled.Print)
                    Estado("Impresora interna Sunmi", SunmiPrinter.available())
                    Estado("Impresora USB conectada", UsbEscPos.disponible(ctx))
                    Estado("App puente (${pp.bridgePaquete})", PrintBridge.instalada(ctx, pp.bridgePaquete))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IntField("Copias", pp.copias, Modifier.weight(1f), 1, 99) { n -> cambiar { it.copy(copias = n) } }
                        Box(Modifier.weight(1f))
                    }
                }
            }
        },
        {
            Panel("Papel", Modifier.fillMaxWidth(), icon = Icons.Filled.Straighten) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SelectField("Ancho del rollo", Calc.vbStr(pp.papelMm), PAPELES.map { Calc.vbStr(it.first) }, { v ->
                        val mm = Calc.parseNum(v) ?: return@SelectField
                        val imp = PAPELES.firstOrNull { it.first == mm }?.second ?: (mm - 8)
                        cambiar { it.copy(papelMm = mm, imprimibleMm = imp) }
                    }, Modifier.fillMaxWidth(), allowEmpty = false, display = { k -> "$k mm" + (PAPELES.firstOrNull { Calc.vbStr(it.first) == k }?.let { "  (imprime ${Calc.vbStr(it.second)} mm)" } ?: "") },
                        leading = Icons.Filled.Straighten)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Ancho imprimible (mm)", pp.imprimibleMm, Modifier.weight(1f)) { n -> cambiar { it.copy(imprimibleMm = n.coerceIn(10.0, 216.0)) } }
                        SelectField("Resolución", Calc.vbStr(pp.puntosMm), listOf("8", "12"), { v -> Calc.parseNum(v)?.let { n -> cambiar { it.copy(puntosMm = n) } } }, Modifier.weight(1f),
                            allowEmpty = false, display = { if (it == "12") "300 dpi (12 p/mm)" else "203 dpi (8 p/mm)" })
                    }
                    Desc("Sunmi de 58 mm: el cabezal imprime 48 mm (384 puntos). En 80 mm imprime 72 mm (576 puntos).")
                }
            }
        },
        {
            Panel("Tamaño y distribución de etiquetas", Modifier.fillMaxWidth(), icon = Icons.Filled.GridOn) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Ancho etiqueta (mm)", pp.etqAnchoMm, Modifier.weight(1f)) { n -> cambiar { it.copy(etqAnchoMm = n.coerceIn(5.0, 200.0)) } }
                        NumField("Alto etiqueta (mm)", pp.etqAltoMm, Modifier.weight(1f)) { n -> cambiar { it.copy(etqAltoMm = n.coerceIn(5.0, 300.0)) } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IntField("Por fila (por lado)", pp.columnas, Modifier.weight(1f), 1, 8) { n -> cambiar { it.copy(columnas = n) } }
                        IntField("Filas", pp.filas, Modifier.weight(1f), 1, 20) { n -> cambiar { it.copy(filas = n) } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Separación horizontal (mm)", pp.sepHMm, Modifier.weight(1f)) { n -> cambiar { it.copy(sepHMm = n.coerceIn(0.0, 50.0)) } }
                        NumField("Separación vertical (mm)", pp.sepVMm, Modifier.weight(1f)) { n -> cambiar { it.copy(sepVMm = n.coerceIn(0.0, 50.0)) } }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Margen lateral (mm)", pp.margenMm, Modifier.weight(1f)) { n -> cambiar { it.copy(margenMm = n.coerceIn(0.0, 50.0)) } }
                        NumField("Avance final (mm)", pp.avanceMm, Modifier.weight(1f)) { n -> cambiar { it.copy(avanceMm = n.coerceIn(0.0, 50.0)) } }
                    }
                    CheckRow("Girar 180° las etiquetas alternas (como el Excel)", pp.girarAlternas) { v -> cambiar { it.copy(girarAlternas = v) } }
                }
            }
        },
        {
            Panel("Compensación del cabezal (Excel)", Modifier.fillMaxWidth(), icon = Icons.Filled.Tune) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Desc("La macro CELDAM2 componía 2 etiquetas de 25 mm (50 mm reales), recortaba 1,5 mm de cada lado y estiraba el resultado a los 48 mm que imprime la Sunmi. Desactívalo para imprimir a escala real.")
                    NumField("Recorte por lado (mm)", pp.recorteMm, Modifier.fillMaxWidth()) { n -> cambiar { it.copy(recorteMm = n.coerceIn(0.0, 20.0)) } }
                    CheckRow("Estirar al ancho imprimible", pp.ajustarAncho) { v -> cambiar { it.copy(ajustarAncho = v) } }
                }
            }
        },
        {
            Panel("App puente (ADB / Sunmi Print Bridge)", Modifier.fillMaxWidth(), icon = Icons.Filled.SettingsInputComponent) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Desc("El Excel ejecutaba por cable: adb shell am startservice -n paquete/servicio --es image_b64 <imagen>. La app envía el mismo pedido a la app puente instalada en este equipo.")
                    Field("Paquete", pp.bridgePaquete, { v -> cambiar { it.copy(bridgePaquete = v.trim()) } }, Modifier.fillMaxWidth(), leading = Icons.Filled.Android)
                    Field("Servicio", pp.bridgeServicio, { v -> cambiar { it.copy(bridgeServicio = v.trim()) } }, Modifier.fillMaxWidth(), leading = Icons.Filled.SettingsInputComponent)
                }
            }
        }
    )
}

/** Número de SKU (0–9999) para los rangos. */
@Composable
private fun RangoField(label: String, value: Int, modifier: Modifier, onValue: (Int) -> Unit) {
    var t by remember(value) { mutableStateOf(value.toString().padStart(4, '0')) }
    Field(label, t, { v ->
        t = v.filter { it.isDigit() }.take(4)
        t.toIntOrNull()?.let { n -> if (n != value) onValue(n.coerceIn(0, 9999)) }
    }, modifier, keyboard = KeyboardType.Number)
}

@Composable
private fun Estado(texto: String, ok: Boolean) {
    val c = LocalColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(if (ok) Icons.Filled.CheckCircle else Icons.Filled.Cancel, contentDescription = null, tint = if (ok) c.okInk else c.mut, modifier = Modifier.size(18.dp))
        Txt(texto + if (ok) ": disponible" else ": no detectada", size = 13.sp, color = if (ok) c.ink2 else c.mut)
    }
}

/** Campo entero con límites. */
@Composable
private fun IntField(label: String, value: Int, modifier: Modifier, min: Int, max: Int, onValue: (Int) -> Unit) {
    var t by remember(value) { mutableStateOf(value.toString()) }
    Field(label, t, { v ->
        t = v.filter { it.isDigit() }.take(3)
        t.toIntOrNull()?.let { n -> val k = n.coerceIn(min, max); if (k != value) onValue(k) }
    }, modifier, keyboard = KeyboardType.Number)
}

// ---------------------------------------------------------------- apariencia
@Composable
private fun AparienciaSection(vm: AppVM) {
    val c = LocalColors.current
    val s = vm.settings
    CfgPage(
        {
            Panel("Apariencia", Modifier.fillMaxWidth(), icon = Icons.Filled.Palette) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (s.dark) Icons.Filled.DarkMode else Icons.Filled.LightMode, contentDescription = null, tint = c.acc, modifier = Modifier.size(20.dp))
                        SpacerW(10.dp)
                        Txt("Modo oscuro", size = 15.sp, color = c.ink2, modifier = Modifier.weight(1f))
                        Switch(checked = s.dark, onCheckedChange = { v -> vm.updateSettings { it.copy(dark = v) } }, colors = SwitchDefaults.colors(checkedTrackColor = c.acc))
                    }
                    SelectField("Fuente de texto", s.font, FONT_OPTIONS.map { it.first }, { v -> if (v.isNotEmpty()) vm.updateSettings { it.copy(font = v) } },
                        Modifier.fillMaxWidth(), allowEmpty = false, display = { k -> FONT_OPTIONS.firstOrNull { it.first == k }?.second ?: k }, leading = Icons.Filled.TextFields)
                    SelectField("Tamaño del texto", Calc.vbStr(s.fontScale), FONT_SCALES.map { Calc.vbStr(it.first) }, { v ->
                        Calc.parseNum(v)?.let { n -> vm.updateSettings { it.copy(fontScale = n) } }
                    }, Modifier.fillMaxWidth(), allowEmpty = false, display = { k -> FONT_SCALES.firstOrNull { Calc.vbStr(it.first) == k }?.second ?: k }, leading = Icons.Filled.FormatSize)
                    SelectField("Densidad de la interfaz", Calc.vbStr(s.uiScale), UI_SCALES.map { Calc.vbStr(it.first) }, { v ->
                        Calc.parseNum(v)?.let { n -> vm.updateSettings { it.copy(uiScale = n) } }
                    }, Modifier.fillMaxWidth(), allowEmpty = false, display = { k -> UI_SCALES.firstOrNull { Calc.vbStr(it.first) == k }?.second ?: k }, leading = Icons.Filled.ViewCompact)
                    Txt("Así se ve el texto con esta fuente: 342 Bs. · GUANTE FÚTBOL PENALTY", size = 16.sp, color = c.ink2)
                    Desc("«Densidad» achica o agranda toda la interfaz (botones, campos, márgenes y textos) para que entren más o menos elementos en la pantalla. «Tamaño del texto» cambia solo las letras.")
                }
            }
        }
    )
}

// ---------------------------------------------------------------- datos
@Composable
private fun DatosSection(vm: AppVM, onExport: () -> Unit, onImport: () -> Unit) {
    val s = vm.settings
    val acciones = LocalAcciones.current
    CfgPage(
        {
            Panel("Datos y CSV", Modifier.fillMaxWidth(), icon = Icons.Filled.Storage) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Desc("La base de datos está dentro de la app (SQLite). Exporta el catálogo como CSV para abrirlo en Excel o guardarlo como respaldo; la columna VARIANTES guarda los SKU de cada grupo.")
                    SelectField("Separador del CSV", s.csvSep, listOf(";", ","), { v -> if (v.isNotEmpty()) vm.updateSettings { it.copy(csvSep = v) } }, Modifier.fillMaxWidth(),
                        allowEmpty = false, display = { if (it == ";") "Punto y coma ( ; ) y coma decimal — Excel en español" else "Coma ( , ) y punto decimal" }, leading = Icons.Filled.TableChart)
                    // los cuatro botones lado a lado (dos por fila en un teléfono vertical)
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        Grid(
                            cols = if (maxWidth >= 560.dp) 4 else 2, gap = 8.dp,
                            cells = listOf(
                                Cell(1) { m -> Pill("Exportar CSV", onExport, m, small = true, icon = Icons.Filled.FileDownload) },
                                Cell(1) { m -> Pill("Importar CSV", onImport, m, small = true, icon = Icons.Filled.FileUpload) },
                                Cell(1) { m -> Pill("Vaciar catálogo", { vm.borrarTodo() }, m, small = true, danger = true, icon = Icons.Filled.DeleteForever) },
                                Cell(1) { m -> Pill("CSV de prueba", acciones.exportarPrueba, m, small = true, icon = Icons.Filled.Description) }
                            )
                        )
                    }
                    Desc("«Exportar CSV» pregunta si va completo o con el formato del SIN. «CSV de prueba» guarda la cabecera con dos productos de ejemplo, para ver el formato que acepta «Importar CSV».")
                }
            }
        },
        {
            Panel("Facturación SIN", Modifier.fillMaxWidth(), icon = Icons.Filled.Receipt) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Desc("Exporta el catálogo con el formato de plantillaCatalogo.csv, sin cabecera: CodProductoSIN ; CodigoCAEB ; CodigoProductoContribuyente (SKU) ; DescripcionProductoContribuyente ; PrecioBs (con IVA) ; CodigoUnidadMedida.")
                    val r = remember(vm.products, s.sin, s.medidas, s.gn, s.iva) { Csv.exportSin(vm.products, s) }
                    Txt("Listos: ${r.filas} · Con datos incompletos: ${r.omitidos.size}", size = 13.sp, color = if (r.omitidos.isEmpty()) LocalColors.current.acc2 else LocalColors.current.mut)
                    BotonesFlujo {
                        Pill("Exportar para el SIN", acciones.exportarSin, small = true, primary = true, icon = Icons.Filled.FileDownload)
                    }
                }
            }
        }
    )
}

// ---------------------------------------------------------------- diseñador de etiqueta
private val TYPE_NAMES = mapOf("text" to "Texto", "barcode" to "Código de barras", "qr" to "Código QR", "circle" to "Círculo", "line" to "Línea")

@Composable
fun LabelDesigner(vm: AppVM) {
    val c = LocalColors.current
    val ctx = LocalContext.current
    val s = vm.settings
    var work by remember { mutableStateOf(s.label) }
    LaunchedEffect(s.label) { work = s.label }
    var sel by remember { mutableStateOf<String?>(null) }
    var resize by remember { mutableStateOf(false) }
    var muestra by remember { mutableStateOf(vm.current()?.code ?: "") }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmDel by remember { mutableStateOf<String?>(null) }

    val sample = vm.products.firstOrNull { it.code == muestra.trim() } ?: vm.current() ?: vm.products.firstOrNull()
    ?: Product(pos = 1, tipo = "GUANTE", marca = "MARCA", modelo = "MODELO", talla = "M", code = "3000", cant = 1.0, costo = 100.0)

    fun commit(d: LabelDesign) {
        work = d
        vm.updateSettings { it.copy(label = d) }
    }
    fun upd(id: String, f: (LabelElement) -> LabelElement) = commit(work.copy(elements = work.elements.map { if (it.id == id) f(it) else it }))

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 900.dp
        val canvas = @Composable { m: Modifier ->
            Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DesignCanvas(work, sample, sel, resize, s.gn, s.iva, ctx,
                    onSelect = { sel = it },
                    onMove = { d -> work = d },
                    onEnd = { commit(work) })
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("Mover", { resize = false }, small = true, primary = !resize)
                    Pill("Redimensionar", { resize = true }, small = true, primary = resize)
                }
                Txt("Arrastra un elemento para ${if (resize) "cambiar su tamaño" else "moverlo"}. Los ocultos por su regla se ven transparentes.", size = 12.sp, color = c.mut)
            }
        }
        val list = @Composable { m: Modifier ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Producto de muestra (SKU)", muestra, { muestra = it.filter { ch -> ch.isDigit() }.take(4) }, Modifier.fillMaxWidth(), keyboard = KeyboardType.Number)
                Label("Añadir")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("text", "barcode", "qr", "circle", "line").forEach { t ->
                        Pill(TYPE_NAMES[t] ?: t, {
                            val id = "e" + UUID.randomUUID().toString().take(6)
                            val e = when (t) {
                                "barcode" -> LabelElement(id, "Código de barras", "barcode", 20.0, 35.0, 60.0, 30.0, tpl = "{code}")
                                "qr" -> LabelElement(id, "QR", "qr", 38.0, 38.0, 24.0, 24.0, tpl = "{barras}")
                                "circle" -> LabelElement(id, "Círculo", "circle", 46.0, 46.0, 8.0, 8.0)
                                "line" -> LabelElement(id, "Línea", "line", 20.0, 50.0, 60.0, 1.0)
                                else -> LabelElement(id, "Texto", "text", 30.0, 45.0, 40.0, 10.0, tpl = "Texto")
                            }
                            commit(work.copy(elements = work.elements + e))
                            sel = id
                        }, small = true)
                    }
                }
                Label("Elementos (${work.elements.size})")
                Column(Modifier.fillMaxWidth().border(1.dp, c.line)) {
                    work.elements.forEach { e ->
                        val on = e.id == sel
                        Row(
                            Modifier.fillMaxWidth().background(if (on) c.soft else androidx.compose.ui.graphics.Color.Transparent).clickable { sel = e.id }.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Txt(e.name.ifEmpty { TYPE_NAMES[e.type] ?: e.type }, size = 14.sp, weight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) c.acc2 else c.ink2, modifier = Modifier.weight(1f), maxLines = 1)
                            if (e.vis.mode != "always") Txt("condicional", size = 11.sp, color = c.mut)
                        }
                    }
                }
                SelectField("Forma", work.shape, listOf("circle", "round", "rect"), { v -> if (v.isNotEmpty()) commit(work.copy(shape = v)) }, Modifier.fillMaxWidth(), allowEmpty = false,
                    display = { when (it) { "circle" -> "Redonda"; "round" -> "Esquinas redondeadas"; else -> "Cuadrada" } })
                SelectField("Borde", work.border, listOf("dotted", "dashed", "solid", "none"), { v -> if (v.isNotEmpty()) commit(work.copy(border = v)) }, Modifier.fillMaxWidth(), allowEmpty = false,
                    display = { when (it) { "dotted" -> "Punteado"; "dashed" -> "Discontinuo"; "solid" -> "Continuo"; else -> "Sin borde" } })
                Pill("Restablecer diseño original", { confirmReset = true }, small = true, danger = true)
            }
        }
        val props = @Composable { m: Modifier ->
            Column(m) {
                val e = work.elements.firstOrNull { it.id == sel }
                if (e == null) Txt("Toca un elemento en la etiqueta o en la lista para editar su contenido, estilo, posición y regla de visibilidad.", size = 13.sp, color = c.mut, modifier = Modifier.padding(8.dp))
                else ElementProps(e, sample, s.gn, s.iva, onChange = { f -> upd(e.id, f) }, onAction = { a ->
                    val l = work.elements
                    val i = l.indexOfFirst { it.id == e.id }
                    when (a) {
                        "dup" -> {
                            val n = e.copy(id = "e" + UUID.randomUUID().toString().take(6), name = e.name + " (copia)", x = e.x + 3, y = e.y + 3)
                            commit(work.copy(elements = l.take(i + 1) + n + l.drop(i + 1))); sel = n.id
                        }
                        "up" -> if (i < l.size - 1) commit(work.copy(elements = l.filter { it.id != e.id } + e))
                        "down" -> if (i > 0) commit(work.copy(elements = listOf(e) + l.filter { it.id != e.id }))
                        "del" -> confirmDel = e.id
                    }
                })
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.width(240.dp).fillMaxSize().verticalScroll(rememberScrollState())) { list(Modifier.fillMaxWidth()) }
                Box(Modifier.weight(1f)) { canvas(Modifier.fillMaxWidth()) }
                Box(Modifier.width(380.dp).fillMaxSize().verticalScroll(rememberScrollState())) { props(Modifier.fillMaxWidth()) }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                canvas(Modifier.fillMaxWidth())
                props(Modifier.fillMaxWidth())
                list(Modifier.fillMaxWidth())
                SpacerH(60.dp)
            }
        }
    }
    if (confirmReset) {
        AppDialog(DialogSpec("Restablecer", "¿Volver al diseño original de la etiqueta? Se perderán tus cambios.", "Restablecer", "Cancelar", true) { ok ->
            if (ok) { commit(Defaults.label()); sel = null }
        }) { confirmReset = false }
    }
    val del = confirmDel
    if (del != null) {
        val name = work.elements.firstOrNull { it.id == del }?.name ?: ""
        AppDialog(DialogSpec("Eliminar elemento", "¿Eliminar «$name» de la etiqueta?", "Eliminar", "Cancelar", true) { ok ->
            if (ok) { commit(work.copy(elements = work.elements.filter { it.id != del })); sel = null }
        }) { confirmDel = null }
    }
}

@Composable
private fun DesignCanvas(
    design: LabelDesign, sample: Product, sel: String?, resize: Boolean, gn: Double, iva: Double, ctx: android.content.Context,
    onSelect: (String?) -> Unit, onMove: (LabelDesign) -> Unit, onEnd: () -> Unit
) {
    val c = LocalColors.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    val bmp = remember(design, sample, sel, gn, iva) { LabelRenderer.render(ctx, design, sample, gn, iva, 600, edit = true, selected = sel) }
    val cur by rememberUpdatedState(design)
    val curSel by rememberUpdatedState(sel)
    val curResize by rememberUpdatedState(resize)
    val selectCb by rememberUpdatedState(onSelect)
    val moveCb by rememberUpdatedState(onMove)
    val endCb by rememberUpdatedState(onEnd)
    fun hitTest(off: Offset): LabelElement? {
        val w = size.width.toFloat().coerceAtLeast(1f)
        val h = size.height.toFloat().coerceAtLeast(1f)
        val px = off.x / w * 100.0
        val py = off.y / h * 100.0
        return cur.elements.lastOrNull { e ->
            val swap = e.rot == 90 || e.rot == -90
            val ew = if (swap) e.h else e.w
            val eh = if (swap) e.w else e.h
            val cx = e.x + e.w / 2
            val cy = e.y + e.h / 2
            px >= cx - ew / 2 - 1.5 && px <= cx + ew / 2 + 1.5 && py >= cy - eh / 2 - 1.5 && py <= cy + eh / 2 + 1.5
        }
    }
    Image(
        bmp.asImageBitmap(), contentDescription = "Diseño de la etiqueta",
        modifier = Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .border(1.dp, c.line)
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                var dragId: String? = null
                var start: LabelElement? = null
                var total = Offset.Zero
                detectDragGestures(
                    onDragStart = { off ->
                        val hit = hitTest(off)
                        val id = hit?.id ?: curSel
                        dragId = id
                        start = cur.elements.firstOrNull { it.id == id }
                        total = Offset.Zero
                        if (hit != null) selectCb(hit.id)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        val e0 = start ?: return@detectDragGestures
                        total += amount
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        var dx = total.x / w * 100.0
                        var dy = total.y / h * 100.0
                        fun snap(v: Double) = Math.round(v * 2.0) / 2.0
                        val ne = if (!curResize) {
                            e0.copy(x = snap(e0.x + dx), y = snap(e0.y + dy))
                        } else {
                            if (e0.rot == 90 || e0.rot == -90) { val t = dx; dx = dy; dy = t }
                            e0.copy(w = maxOf(1.0, snap(e0.w + dx)), h = maxOf(0.5, snap(e0.h + dy)))
                        }
                        val id = dragId
                        moveCb(cur.copy(elements = cur.elements.map { if (it.id == id) ne else it }))
                    },
                    onDragEnd = { endCb() },
                    onDragCancel = { endCb() }
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { off -> selectCb(hitTest(off)?.id) })
            }
    )
}

@Composable
private fun ElementProps(
    e: LabelElement, sample: Product, gn: Double, iva: Double,
    onChange: ((LabelElement) -> LabelElement) -> Unit, onAction: (String) -> Unit
) {
    val c = LocalColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Field("Nombre · ${TYPE_NAMES[e.type] ?: e.type}", e.name, { v -> onChange { it.copy(name = v) } }, Modifier.weight(1f))
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Pill("Duplicar", { onAction("dup") }, small = true)
            Pill("↑ Frente", { onAction("up") }, small = true)
            Pill("↓ Atrás", { onAction("down") }, small = true)
            Pill("Eliminar", { onAction("del") }, small = true, danger = true)
        }
        if (e.type == "text" || e.type == "barcode" || e.type == "qr") {
            Panel("Contenido", Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Field(if (e.type == "text") "Texto (plantilla)" else "Datos que codifica", e.tpl, { v -> onChange { it.copy(tpl = v) } }, Modifier.fillMaxWidth(), singleLine = false)
                    Txt("Mezcla texto libre y {campos}: «Talla {talla}». Decimales: {precio:1}. Toca un campo para añadirlo:", size = 12.sp, color = c.mut)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Template.FIELDS.forEach { (k, l) ->
                            Box(Modifier.border(1.dp, c.line).clickable { onChange { it.copy(tpl = it.tpl + "{" + k + "}") } }.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                Txt(l, size = 12.sp, color = c.ink2, maxLines = 1)
                            }
                        }
                    }
                    Txt("Resultado con SKU ${sample.code}: «${Template.fill(e.tpl, sample, gn, iva)}»", size = 12.sp, weight = FontWeight.SemiBold, color = c.ink2)
                    if (e.type == "barcode") {
                        SelectField("Formato", e.fmt, listOf("CODE128", "EAN13", "CODE39"), { v -> if (v.isNotEmpty()) onChange { it.copy(fmt = v) } }, Modifier.fillMaxWidth(), allowEmpty = false,
                            display = { when (it) { "EAN13" -> "EAN-13 (13 dígitos)"; "CODE39" -> "Code 39"; else -> "Code 128" } })
                    }
                }
            }
        }
        if (e.type == "text") {
            Panel("Estilo", Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NumField("Tamaño", e.size, Modifier.weight(1f)) { v -> onChange { it.copy(size = v.coerceIn(1.0, 60.0)) } }
                        SelectField("Grosor", e.weight.toString(), listOf("400", "600", "700", "800"), { v -> v.toIntOrNull()?.let { n -> onChange { it.copy(weight = n) } } }, Modifier.weight(1f), allowEmpty = false,
                            display = { when (it) { "400" -> "Normal"; "600" -> "Semi"; "700" -> "Negrita"; else -> "Extra" } })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SelectField("Alineación", e.align, listOf("left", "center", "right"), { v -> if (v.isNotEmpty()) onChange { it.copy(align = v) } }, Modifier.weight(1f), allowEmpty = false,
                            display = { when (it) { "left" -> "Izquierda"; "right" -> "Derecha"; else -> "Centro" } })
                        SelectField("Fuente", e.font, listOf("cond", "grot", "mono"), { v -> if (v.isNotEmpty()) onChange { it.copy(font = v) } }, Modifier.weight(1f), allowEmpty = false,
                            display = { when (it) { "grot" -> "Geométrica"; "mono" -> "Monoespaciada"; else -> "Condensada" } })
                    }
                    CheckRow("Mayúsculas", e.upper) { v -> onChange { it.copy(upper = v) } }
                    CheckRow("Guiones → espacios", e.dash) { v -> onChange { it.copy(dash = v) } }
                    CheckRow("Varias líneas", e.wrap) { v -> onChange { it.copy(wrap = v) } }
                }
            }
        }
        Panel("Posición y tamaño (%)", Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NumField("X", e.x, Modifier.weight(1f)) { v -> onChange { it.copy(x = v) } }
                    NumField("Y", e.y, Modifier.weight(1f)) { v -> onChange { it.copy(y = v) } }
                    NumField("Ancho", e.w, Modifier.weight(1f)) { v -> onChange { it.copy(w = maxOf(1.0, v)) } }
                    NumField("Alto", e.h, Modifier.weight(1f)) { v -> onChange { it.copy(h = maxOf(0.5, v)) } }
                }
                SelectField("Rotación", e.rot.toString(), listOf("0", "-90", "90", "180"), { v -> v.toIntOrNull()?.let { n -> onChange { it.copy(rot = n) } } }, Modifier.fillMaxWidth(), allowEmpty = false,
                    display = { when (it) { "-90" -> "Vertical (de abajo hacia arriba)"; "90" -> "Vertical (de arriba hacia abajo)"; "180" -> "Invertido"; else -> "Horizontal" } })
            }
        }
        Panel("Mostrar (regla de visibilidad)", Modifier.fillMaxWidth()) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SelectField("Condición", e.vis.mode, Template.VIS_MODES.map { it.first }, { v -> if (v.isNotEmpty()) onChange { it.copy(vis = it.vis.copy(mode = v)) } }, Modifier.fillMaxWidth(), allowEmpty = false,
                    display = { k -> Template.VIS_MODES.firstOrNull { it.first == k }?.second ?: k })
                if (e.vis.mode != "always") {
                    SelectField("Campo", e.vis.field, Template.FIELDS.map { it.first }, { v -> if (v.isNotEmpty()) onChange { it.copy(vis = it.vis.copy(field = v)) } }, Modifier.fillMaxWidth(), allowEmpty = false,
                        display = { Template.fieldLabel(it) })
                }
                if (e.vis.mode == "eq" || e.vis.mode == "ne") {
                    Field("Valor", e.vis.value, { v -> onChange { it.copy(vis = it.vis.copy(value = v)) } }, Modifier.fillMaxWidth())
                }
                Txt(if (Template.visible(e, sample, gn, iva)) "Con SKU ${sample.code}: se muestra." else "Con SKU ${sample.code}: se oculta.", size = 12.sp, color = c.mut)
            }
        }
    }
}

@Composable
private fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalColors.current
    Row(Modifier.clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange, colors = CheckboxDefaults.colors(checkedColor = c.acc))
        Txt(text, size = 14.sp, color = c.ink2)
    }
}

/** Campo numérico que conserva lo que se está escribiendo (p. ej. "12.") mientras el valor no cambie. */
@Composable
private fun NumField(label: String, value: Double, modifier: Modifier, onValue: (Double) -> Unit) {
    var t by remember(value) { mutableStateOf(Calc.vbStr(value)) }
    Field(label, t, { v ->
        t = v
        Calc.parseNum(v)?.let { n -> if (n != value) onValue(n) }
    }, modifier, keyboard = KeyboardType.Decimal)
}

@Suppress("unused")
private fun keepVis() = Visibility()

@Suppress("unused")
private fun keepHeight() = Modifier.heightIn(max = 1.dp)
