package com.catalogo.loyverse

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import com.catalogo.loyverse.ui.DebugLog
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.combinedClickable
import com.catalogo.loyverse.ui.GAP
import com.catalogo.loyverse.ui.PAD
import com.catalogo.loyverse.ui.BTN_S
import com.catalogo.loyverse.ui.Hr
import com.catalogo.loyverse.ui.SelectField
import com.catalogo.loyverse.ui.CFG_SECTIONS
import com.catalogo.loyverse.ui.BuyQuoteDialog
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Switch
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.catalogo.loyverse.print.SunmiPrinter
import com.catalogo.loyverse.ui.AppDialog
import com.catalogo.loyverse.ui.AppTheme
import com.catalogo.loyverse.ui.AppVM
import com.catalogo.loyverse.ui.CatalogoScreen
import com.catalogo.loyverse.ui.ChooseDialog
import com.catalogo.loyverse.ui.FieldButton
import com.catalogo.loyverse.ui.SpacerW
import com.catalogo.loyverse.ui.ComprasScreen
import com.catalogo.loyverse.ui.CotizacionScreen
import com.catalogo.loyverse.ui.FONT_OPTIONS
import com.catalogo.loyverse.ui.FONT_SCALES
import com.catalogo.loyverse.ui.fontFamily
import com.catalogo.loyverse.ui.ConfigScreen
import com.catalogo.loyverse.ui.FichaScreen
import com.catalogo.loyverse.ui.Field
import com.catalogo.loyverse.ui.IconPill
import com.catalogo.loyverse.ui.Pill
import com.catalogo.loyverse.ui.Acciones
import com.catalogo.loyverse.ui.AppSheet
import com.catalogo.loyverse.ui.SheetBtn
import com.catalogo.loyverse.ui.LocalAcciones
import com.catalogo.loyverse.ui.InventoryDialog
import com.catalogo.loyverse.ui.LocalColors
import com.catalogo.loyverse.ui.MoonIcon
import com.catalogo.loyverse.ui.Page
import com.catalogo.loyverse.ui.ScanIcon
import com.catalogo.loyverse.ui.SunIcon
import com.catalogo.loyverse.ui.Txt
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val vm: AppVM by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SunmiPrinter.bind(this)
        setContent { App(vm, this) }
    }
}

@Composable
fun App(vm: AppVM, activity: Activity) {
    val s = vm.settings
    AppTheme(dark = s.dark, font = s.font, fontScale = s.fontScale, uiScale = s.uiScale) {
        val c = LocalColors.current
        val view = LocalView.current
        SideEffect {
            val w = activity.window
            w.statusBarColor = c.bg.toArgb()
            w.navigationBarColor = c.bg.toArgb()
            val ctl = WindowCompat.getInsetsController(w, view)
            ctl.isAppearanceLightStatusBars = !c.dark
            ctl.isAppearanceLightNavigationBars = !c.dark
        }

        // Cámara: lee códigos de barras con ZXing (funciona sin Google Play, también en equipos Sunmi)
        var scanTarget by remember { mutableStateOf("buscar") }
        val scanner = rememberLauncherForActivityResult(ScanContract()) { r ->
            val txt = r.contents
            if (txt != null) vm.onScan(txt, scanTarget)
        }
        fun scan(target: String) {
            scanTarget = target
            scanner.launch(
                ScanOptions()
                    .setPrompt("Apunta al código de barras")
                    .setBeepEnabled(true)
                    .setOrientationLocked(false)
            )
        }
        val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null) vm.exportCsv(uri)
        }
        val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) vm.importCsv(uri)
        }
        val logoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) vm.setLogo(uri)
        }
        val listaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) vm.importarLista(uri, vm.importarListaTipo)
        }
        val sinLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null) vm.exportarSin(uri)
        }
        val pruebaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            if (uri != null) vm.exportarPrueba(uri)
        }
        val tiposLista = arrayOf(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel.sheet.macroEnabled.12",
            "text/csv", "text/comma-separated-values", "application/octet-stream", "*/*"
        )
        val acciones = remember {
            Acciones(
                importarUnidades = { vm.importarListaTipo = "medidas"; listaLauncher.launch(tiposLista) },
                importarSin = { vm.importarListaTipo = "sin"; listaLauncher.launch(tiposLista) },
                exportarSin = { sinLauncher.launch("catalogo_sin_${vm.today()}.csv") },
                exportarPrueba = { pruebaLauncher.launch("catalogo_prueba.csv") }
            )
        }
        // «Exportar CSV» pregunta si va completo o con el formato del SIN
        val doExport = { vm.elegirExport = true }
        val doImport = { importLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/vnd.ms-excel", "*/*")) }

        BackHandler(enabled = vm.menuOpen || vm.drawer || vm.page != Page.FICHA) {
            when {
                vm.menuOpen -> vm.menuOpen = false
                vm.drawer -> vm.drawer = false
                else -> vm.page = Page.FICHA
            }
        }

        LaunchedEffect(vm.page) { DebugLog.log(DebugLog.Tipo.NAV, "Pantalla: ${vm.page.title}") }
        Box(Modifier.fillMaxSize().background(c.bg)) {
            Column(Modifier.fillMaxSize()) {
                Header(vm, onScan = { scan("buscar") })
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (vm.page) {
                        Page.FICHA -> FichaScreen(vm, activity, onScan = { scan("ficha") }, onScanQr = { scan("qr") })
                        Page.CATALOGO -> CatalogoScreen(vm, onExport = doExport, onImport = doImport)
                        Page.COTIZACION -> CotizacionScreen(vm, activity)
                        Page.COMPRAS -> ComprasScreen(vm, activity)
                        Page.CONFIG -> CompositionLocalProvider(LocalAcciones provides acciones) {
                            ConfigScreen(vm, onPickLogo = { logoLauncher.launch(arrayOf("image/svg+xml", "image/*")) }, onExport = doExport, onImport = doImport)
                        }
                    }
                    // menú superior: panel a lo ancho con cada sección y sus acciones
                    if (vm.menuOpen) MenuPanel(vm, activity, onExport = doExport, onImport = doImport)
                }
            }
            // aviso breve
            val t = vm.toast
            if (t != null) {
                LaunchedEffect(t) {
                    delay(2400)
                    if (vm.toast == t) vm.toast = null
                }
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 28.dp, start = 16.dp, end = 16.dp)
                        .clip(RoundedCornerShape(50))
                        .background(c.ink2)
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) { Txt(t, size = 13.sp, weight = FontWeight.Medium, color = c.bg) }
            }
            // trabajando con Loyverse
            val b = vm.busy
            if (b != null) {
                Box(Modifier.fillMaxSize().background(Color(0x55000000)).clickable(enabled = true) { }, contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.clip(RoundedCornerShape(14.dp)).background(c.card).padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = c.acc)
                        Txt(b, size = 14.sp, color = c.ink2)
                    }
                }
            }
        }

        BuyQuoteDialog(vm)
        if (vm.elegirExport) {
            val cerrar = { vm.elegirExport = false }
            AppSheet("Exportar CSV", cerrar, icon = Icons.Filled.FileDownload, buttons = listOf(
                SheetBtn("Completo", { cerrar(); exportLauncher.launch("catalogo_${vm.today()}.csv") }, primary = true),
                SheetBtn("Formato SIN", { cerrar(); sinLauncher.launch("catalogo_sin_${vm.today()}.csv") })
            )) {
                Txt("Completo: todos los campos del catálogo (SKU, costos, variantes, estado de Loyverse…), para respaldo o para abrirlo en Excel.", size = 14.sp, color = c.ink2)
                Txt("Formato SIN: como plantillaCatalogo.csv, sin cabecera (código SIN ; CAEB ; SKU ; descripción ; precio con IVA ; código de unidad).", size = 14.sp, color = c.ink2)
            }
        }
        val d = vm.dialog
        if (d != null) AppDialog(d) { if (vm.dialog === d) vm.dialog = null }
        val inv = vm.invDialog
        if (inv != null) InventoryDialog(inv) { if (vm.invDialog === inv) vm.invDialog = null }
        val ch = vm.choose
        if (ch != null) {
            ChooseDialog(ch, precio = { p -> com.catalogo.loyverse.core.Calc.precioIVA(p, vm.settings.gn, vm.settings.iva)?.let { "${com.catalogo.loyverse.core.Calc.fmt(it)} Bs." } ?: "" }) {
                if (vm.choose === ch) vm.choose = null
            }
        }
    }
}

private fun pageIcon(p: Page) = when (p) {
    Page.FICHA -> Icons.Filled.Assignment
    Page.CATALOGO -> Icons.Filled.ViewList
    Page.COTIZACION -> Icons.Filled.Description
    Page.COMPRAS -> Icons.Filled.ShoppingCart
    Page.CONFIG -> Icons.Filled.Settings
}

/** Cabecera minimalista: menú · marca al centro · buscar · cámara · comprar/cotizar la ficha actual. */
@Composable
private fun Header(vm: AppVM, onScan: () -> Unit) {
    val c = LocalColors.current
    val s = vm.settings
    var searching by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth().background(c.bg)) {
        val wide = maxWidth >= 900.dp
        val medio = maxWidth >= 600.dp
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    Modifier.height(BTN_S).clip(RoundedCornerShape(50)).background(if (vm.menuOpen) c.acc else c.accSoft)
                        .clickable { vm.menuOpen = !vm.menuOpen }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val fg = if (vm.menuOpen) Color.White else c.acc2
                    Icon(if (vm.menuOpen) Icons.Filled.Close else Icons.Filled.Menu, contentDescription = "Menú", tint = fg, modifier = Modifier.size(18.dp))
                    if (medio) Txt(vm.page.title, size = 11.sp, weight = FontWeight.SemiBold, upper = true, spacing = 1.sp, color = fg, maxLines = 1)
                }
                // marca al centro (el logo blanco se ve negro en modo claro)
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    val logo = vm.logo
                    if (logo != null) {
                        val tinte = when {
                            !c.dark && vm.logoClaro -> Color.Black
                            c.dark && !vm.logoClaro -> Color.White
                            else -> null
                        }
                        Image(
                            logo.asImageBitmap(), contentDescription = "Logo", modifier = Modifier.height(if (medio) 36.dp else 28.dp).widthIn(max = if (medio) 100.dp else 56.dp),
                            colorFilter = tinte?.let { ColorFilter.tint(it, BlendMode.SrcIn) }
                        )
                    }
                    Column(Modifier.padding(start = 8.dp).weight(1f, fill = false)) {
                        Txt(s.empresaNombre.ifEmpty { "Catálogo" }, size = if (wide) 14.sp else 12.sp, weight = FontWeight.SemiBold, upper = true, spacing = if (medio) 1.2.sp else 0.4.sp, color = c.ink2, maxLines = 1)
                        val dir = s.empresaDir.replace("\n", " · ")
                        if (dir.isNotEmpty() && medio) Txt(dir, size = 10.5.sp, color = c.mut, maxLines = 1)
                    }
                }
                if (wide) SearchBox(vm, Modifier.widthIn(max = 340.dp))
                else IconPill(Icons.Filled.Search, "Buscar", { searching = !searching }, size = BTN_S, filled = searching)
                IconPill(ScanIcon, "Escanear con la cámara", onScan, size = BTN_S)
                IconPill(Icons.Filled.AddShoppingCart, "Comprar / cotizar la ficha actual", {
                    vm.menuOpen = false
                    if (vm.current() == null) vm.say("Abre o guarda una ficha para comprarla o cotizarla") else vm.drawer = true
                }, size = BTN_S, filled = true)
            }
            if (!wide && searching) {
                Box(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 8.dp)) { SearchBox(vm, Modifier.fillMaxWidth()) }
            }
            Hr()
        }
    }
}

/** Consola del registro de depuración: estilo terminal, un color por tipo de acción. */
@Composable
private fun Consola() {
    val ctx = LocalContext.current
    val lista = DebugLog.entradas
    val estado = rememberLazyListState()
    LaunchedEffect(lista.size) { if (lista.isNotEmpty()) estado.scrollToItem(lista.size - 1) }
    Column(Modifier.fillMaxWidth().padding(horizontal = PAD, vertical = 6.dp)) {
        Box(Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF0E1116)).padding(8.dp)) {
            if (lista.isEmpty()) Text("$ esperando acciones…", color = Color(0xFF6B7380), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            LazyColumn(state = estado) {
                items(lista.size) { i ->
                    val e = lista[i]
                    Text(
                        androidx.compose.ui.text.buildAnnotatedString {
                            pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFF6B7380))); append(e.hora + " "); pop()
                            pushStyle(androidx.compose.ui.text.SpanStyle(color = e.tipo.color, fontWeight = FontWeight.Bold)); append("[" + e.tipo.tag + "] "); pop()
                            pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFE6EDF3))); append(e.texto); pop()
                        },
                        fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, lineHeight = 14.sp
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Copiar", {
                val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Registro", DebugLog.texto()))
            }, Modifier.weight(1f), small = true, icon = Icons.Filled.ContentCopy)
            Pill("Limpiar", { DebugLog.entradas.clear() }, Modifier.weight(1f), small = true, icon = Icons.Filled.Clear)
        }
    }
}

/** Menú superior: cada sección con su sublista de acciones, más apariencia (modo, fuente y tamaño). Ocupa el ancho. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MenuPanel(vm: AppVM, activity: Activity, onExport: () -> Unit, onImport: () -> Unit) {
    val c = LocalColors.current
    val s = vm.settings
    var abierta by remember { mutableStateOf<Page?>(vm.page) }
    fun ir(p: Page) { vm.menuOpen = false; vm.page = p }
    fun hacer(p: Page, a: () -> Unit) { vm.menuOpen = false; vm.page = p; a() }
    Box(Modifier.fillMaxSize().background(Color(0x55000000)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { vm.menuOpen = false }) {
        Column(
            Modifier.fillMaxWidth().background(c.card).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                // sin tope fijo de alto: llega hasta el borde inferior de la pantalla y se desliza si no cabe
                .verticalScroll(rememberScrollState()).navigationBarsPadding().padding(top = 6.dp, bottom = 24.dp)
        ) {
            Page.values().forEach { p ->
                val on = p == vm.page
                val n = when (p) {
                    Page.CATALOGO -> vm.products.size
                    Page.COTIZACION -> vm.cotizacion.size
                    Page.COMPRAS -> vm.compras.size
                    else -> 0
                }
                Row(
                    // 1 toque: abre/cierra su sublista · 2 toques: va a la sección y cierra el menú
                    Modifier.fillMaxWidth().height(48.dp)
                        .combinedClickable(onClick = { abierta = if (abierta == p) null else p }, onDoubleClick = { ir(p) })
                        .padding(start = PAD, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(pageIcon(p), contentDescription = null, tint = if (on) c.acc else c.mut, modifier = Modifier.size(20.dp))
                    Txt(p.title, size = 15.sp, weight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) c.acc2 else c.ink2, modifier = Modifier.weight(1f))
                    if (n > 0) Txt("$n", size = 12.sp, weight = FontWeight.SemiBold, color = c.mut)
                    Box(Modifier.size(44.dp).clip(CircleShape).clickable { abierta = if (abierta == p) null else p }, contentAlignment = Alignment.Center) {
                        Icon(if (abierta == p) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = "Ver opciones", tint = c.acc2)
                    }
                }
                if (abierta == p) {
                    val subs: List<Pair<String, () -> Unit>> = when (p) {
                        Page.FICHA -> listOf(
                            "Nueva ficha" to { hacer(p) { vm.nuevaFicha() } },
                            "Guardar" to { hacer(p) { vm.guardar() } },
                            "Eliminar ficha" to { hacer(p) { vm.eliminarFicha() } },
                            "Traer de Loyverse" to { hacer(p) { vm.completarDesdeLoyverse() } },
                            "Imprimir etiqueta" to { hacer(p) { vm.imprimirEtiqueta(activity) } },
                            "Comprar / cotizar" to { hacer(p) { if (vm.current() != null) vm.drawer = true } }
                        )
                        Page.CATALOGO -> listOf(
                            "Ver catálogo" to { ir(p) },
                            "Seleccionar varios" to { hacer(p) { vm.selectMode = true; vm.selected = emptySet() } },
                            "Marcar los no enlazados a Loyverse" to { hacer(p) { vm.selectMode = true; vm.selected = vm.products.filter { it.lyv == null || it.lyv == com.catalogo.loyverse.core.LyvState.DELETED }.map { it.id }.toSet() } },
                            "Exportar CSV" to { vm.menuOpen = false; onExport() },
                            "Importar CSV" to { vm.menuOpen = false; onImport() }
                        )
                        Page.COTIZACION -> listOf(
                            "Ver cotización" to { ir(p) },
                            "Imprimir" to { hacer(p) { vm.imprimirCotizacion(activity) } },
                            "Compartir PDF" to { hacer(p) { vm.compartirCotizacion(activity) } },
                            "Vaciar" to { hacer(p) { vm.clearCotizacion() } }
                        )
                        Page.COMPRAS -> listOf(
                            "Ver lista" to { ir(p) },
                            "Bajo el mínimo…" to { hacer(p) { vm.minDialog = true } },
                            "Imprimir" to { hacer(p) { vm.imprimirCompras(activity) } },
                            "Vaciar" to { hacer(p) { vm.clearCompras() } }
                        )
                        Page.CONFIG -> CFG_SECTIONS.map { x -> x.title to { hacer(p) { vm.cfgSec = x.key } } }
                    }
                    Column(Modifier.fillMaxWidth().background(c.soft).padding(vertical = 4.dp)) {
                        subs.forEach { (t, a) ->
                            val activo = p == Page.CONFIG && vm.page == Page.CONFIG && CFG_SECTIONS.firstOrNull { it.title == t }?.key == vm.cfgSec
                            Row(
                                Modifier.fillMaxWidth().height(42.dp).clickable(onClick = a).padding(start = 52.dp, end = PAD),
                                verticalAlignment = Alignment.CenterVertically
                            ) { Txt(t, size = 14.sp, color = if (activo) c.acc2 else c.ink2, weight = if (activo) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1) }
                        }
                    }
                }
            }
            Hr()
            // apariencia: modo claro/oscuro y, debajo, fuente y tamaño
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = PAD), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(if (s.dark) Icons.Filled.DarkMode else Icons.Filled.LightMode, contentDescription = null, tint = c.acc, modifier = Modifier.size(20.dp))
                Txt("Modo oscuro", size = 15.sp, color = c.ink2, modifier = Modifier.weight(1f))
                Switch(checked = s.dark, onCheckedChange = { v -> vm.updateSettings { it.copy(dark = v) } }, colors = SwitchDefaults.colors(checkedTrackColor = c.acc))
            }
            Txt("Un toque abre las opciones de cada sección; dos toques van a la sección.", size = 11.5.sp, color = c.mut, modifier = Modifier.padding(horizontal = PAD))
            Hr()
            // registro de acciones de la sesión (para detectar errores; no se guarda)
            Row(
                Modifier.fillMaxWidth().clickable { DebugLog.activo = !DebugLog.activo }.padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = DebugLog.activo, onCheckedChange = { DebugLog.activo = it }, colors = CheckboxDefaults.colors(checkedColor = c.acc))
                Column(Modifier.weight(1f)) {
                    Txt("Registro de acciones (depuración)", size = 14.sp, color = c.ink2)
                    Txt("Solo durante esta sesión; no se guarda.", size = 11.5.sp, color = c.mut)
                }
            }
            if (DebugLog.activo) Consola()
            Txt("Catálogo Loyverse · versión ${vm.version}", size = 11.5.sp, color = c.mut, modifier = Modifier.padding(horizontal = PAD, vertical = 10.dp))
        }
    }
}

@Composable
private fun SearchBox(vm: AppVM, modifier: Modifier) {
    val ph = when (vm.page) {
        Page.CATALOGO -> "Buscar y marcar en el catálogo"
        Page.COTIZACION -> "Buscar y añadir a la cotización"
        Page.COMPRAS -> "Buscar y añadir a compras"
        else -> "SKU, código de barras o nombre"
    }
    Field("", vm.query, { vm.query = it }, modifier, placeholder = ph, leading = Icons.Filled.Search, onSearch = { vm.buscar() }) {
        if (vm.query.isNotEmpty()) FieldButton(Icons.Filled.Clear, "Borrar", { vm.query = "" })
        FieldButton(Icons.Filled.ArrowForward, "Buscar", { vm.buscar() }, filled = true)
    }
}

@Suppress("unused")
private val keepActions = KeyboardActions()
