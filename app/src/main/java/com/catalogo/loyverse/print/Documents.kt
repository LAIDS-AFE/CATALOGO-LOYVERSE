package com.catalogo.loyverse.print

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/** Un renglón ya calculado de la cotización. */
class QuoteRow(val code: String, val nombre: String, val cant: Int, val unit: Double?, val subtotal: Double?, val unidad: String = "PIEZA")

/** Un renglón de la lista de compras. */
class BuyRow(val nombre: String, val modelo: String, val cant: Int, val barras: String = "", val sku: String = "")

/** Datos del encabezado (Configuración → Empresa). */
class Empresa(val nombre: String, val dir: String, val logo: Bitmap?, val pago: String, val validez: String, val factura: String)

/**
 * Documentos imprimibles: cotización y lista de compras en PDF tamaño carta (para imprimir con Android o compartir)
 * y en ticket de 58 mm para la impresora térmica Sunmi.
 */
object Documents {

    private const val W = 612f   // carta: 8,5 × 11 pulgadas en puntos
    private const val H = 792f
    private const val M = 42f    // margen ≈ 15 mm
    private val AZUL = Color.rgb(0, 112, 209)
    private val AZUL_CLARO = Color.rgb(232, 241, 251)
    private val GRIS = Color.rgb(221, 221, 221)

    private fun paint(size: Float, bold: Boolean = false, color: Int = Color.rgb(17, 17, 17)) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        typeface = if (bold) Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) else Typeface.SANS_SERIF
        this.color = color
    }

    private fun layout(text: String, p: TextPaint, width: Float, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, p, maxOf(1, width.toInt())).setAlignment(align).setIncludePad(false).build()

    private fun StaticLayout.drawAt(c: Canvas, x: Float, y: Float) {
        c.save(); c.translate(x, y); draw(c); c.restore()
    }

    /** Escribe páginas y salta a una nueva cuando falta espacio. */
    private class Pages(val doc: PdfDocument) {
        var n = 0
        lateinit var page: PdfDocument.Page
        val canvas: Canvas get() = page.canvas
        var y = M
        fun start() {
            n++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), n).create())
            y = M
        }
        fun finish() = doc.finishPage(page)
        fun fits(h: Float) = y + h <= H - M
    }

    class Col(val title: String, val width: Float, val right: Boolean = false, val bold: Boolean = false)

    /** Dibuja una tabla con cabecera azul; repite la cabecera en cada página nueva. */
    private fun table(pg: Pages, cols: List<Col>, rows: List<List<String>>, foot: List<String>?) {
        val head = paint(9.5f, true, Color.WHITE)
        val body = paint(9.5f)
        val bodyB = paint(9.5f, true)
        val pad = 5f
        fun xs(): List<Float> {
            val out = ArrayList<Float>(); var x = M
            for (c in cols) { out.add(x); x += c.width }
            return out
        }
        val x0 = xs()
        val line = Paint().apply { color = GRIS; strokeWidth = 0.7f }
        fun header() {
            val h = 20f
            pg.canvas.drawRect(M, pg.y, W - M, pg.y + h, Paint().apply { color = AZUL })
            cols.forEachIndexed { i, c ->
                val l = layout(c.title, head, c.width - 2 * pad, if (c.right) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
                l.drawAt(pg.canvas, x0[i] + pad, pg.y + (h - l.height) / 2)
            }
            pg.y += h
        }
        header()
        fun row(cells: List<String>, fill: Int?, bold: Boolean) {
            val ls = cells.mapIndexed { i, t ->
                val c = cols[i]
                layout(t, if (bold || c.bold) bodyB else body, c.width - 2 * pad, if (c.right) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
            }
            val h = (ls.maxOf { it.height }.toFloat()) + 2 * pad
            if (!pg.fits(h)) { pg.finish(); pg.start(); header() }
            if (fill != null) pg.canvas.drawRect(M, pg.y, W - M, pg.y + h, Paint().apply { color = fill })
            ls.forEachIndexed { i, l -> l.drawAt(pg.canvas, x0[i] + pad, pg.y + pad) }
            pg.y += h
            pg.canvas.drawLine(M, pg.y, W - M, pg.y, line)
        }
        rows.forEach { row(it, null, false) }
        if (foot != null) row(foot, AZUL_CLARO, true)
    }

    private fun legends(pg: Pages, texts: List<String>) {
        val p = paint(9.5f)
        pg.y += 14f
        for (t in texts.filter { it.isNotBlank() }) {
            val l = layout(t, p, W - 2 * M)
            if (!pg.fits(l.height.toFloat())) { pg.finish(); pg.start() }
            l.drawAt(pg.canvas, M, pg.y)
            pg.y += l.height + 4f
        }
    }

    private fun save(doc: PdfDocument, ctx: Context, name: String): File {
        val dir = File(ctx.cacheDir, "pdf").apply { mkdirs() }
        dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 86_400_000L) it.delete() }
        val f = File(dir, name)
        FileOutputStream(f).use { doc.writeTo(it) }
        doc.close()
        return f
    }

    private fun safeName(s: String) = s.replace(Regex("[^\\p{L}\\p{N} _.-]"), "").trim().ifEmpty { "documento" }

    fun fechaDmy(iso: String): String {
        val p = iso.split("-")
        return if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else iso
    }

    // ---------------------------------------------------------------- cotización
    fun quotePdf(ctx: Context, e: Empresa, cliente: String, fecha: String, rows: List<QuoteRow>, total: Double, money: (Double?) -> String): File {
        val doc = PdfDocument()
        val pg = Pages(doc)
        pg.start()
        val c = pg.canvas
        var x = M
        val top = pg.y
        if (e.logo != null) {
            val h = 56f
            val w = minOf(140f, h * e.logo.width / maxOf(1, e.logo.height))
            c.drawBitmap(e.logo, null, RectF(x, top, x + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
            x += w + 14f
        }
        val tituloP = paint(22f, true)
        val tituloW = tituloP.measureText("COTIZACIÓN")
        val textoW = W - M - tituloW - 16f - x
        var ty = top
        if (e.nombre.isNotBlank()) {
            val l = layout(e.nombre, paint(12.5f, true), textoW); l.drawAt(c, x, ty); ty += l.height + 2f
        }
        if (e.dir.isNotBlank()) {
            val l = layout(e.dir, paint(9.5f), textoW); l.drawAt(c, x, ty); ty += l.height
        }
        c.drawText("COTIZACIÓN", W - M - tituloW, top + 30f, tituloP)
        pg.y = maxOf(top + 60f, ty + 6f)
        c.drawRect(M, pg.y, W - M, pg.y + 2.2f, Paint().apply { color = Color.rgb(17, 17, 17) })
        pg.y += 18f
        val lb = paint(10.5f, true)
        val vb = paint(10.5f)
        c.drawText("Cliente:", M, pg.y + 10f, lb)
        val cl = layout(cliente.ifBlank { "—" }, vb, W - 2 * M - 200f)
        cl.drawAt(c, M + lb.measureText("Cliente: ") + 2f, pg.y)
        val fTxt = fechaDmy(fecha)
        c.drawText("Fecha:", W - M - 130f, pg.y + 10f, lb)
        c.drawText(fTxt, W - M - vb.measureText(fTxt), pg.y + 10f, vb)
        pg.y += maxOf(16f, cl.height.toFloat()) + 12f

        val tw = W - 2 * M
        val cols = listOf(
            Col("N.º", 26f, right = true), Col("Código", 46f), Col("Nombre", tw - 26f - 46f - 36f - 62f - 72f - 80f),
            Col("Cant.", 36f, right = true), Col("Unidad", 62f), Col("P. unitario", 72f, right = true, bold = true), Col("Subtotal", 80f, right = true, bold = true)
        )
        val body = rows.mapIndexed { i, r -> listOf((i + 1).toString(), r.code, r.nombre, r.cant.toString(), r.unidad.lowercase(), money(r.unit), money(r.subtotal)) }
        table(pg, cols, body, listOf("", "", "", "", "", "TOTAL Bs.", money(total)))
        legends(pg, listOf(e.pago, e.validez, e.factura))
        pg.finish()
        return save(doc, ctx, "Cotizacion " + safeName(cliente.ifBlank { "cliente" }) + " " + fecha + ".pdf")
    }

    // ---------------------------------------------------------------- compras
    fun comprasPdf(ctx: Context, empresa: String, fecha: String, rows: List<BuyRow>): File {
        val doc = PdfDocument()
        val pg = Pages(doc)
        pg.start()
        val c = pg.canvas
        c.drawText("Lista de compras", M, pg.y + 18f, paint(18f, true))
        val fp = paint(10f)
        val f = fechaDmy(fecha)
        c.drawText(f, W - M - fp.measureText(f), pg.y + 18f, fp)
        pg.y += 26f
        if (empresa.isNotBlank()) { c.drawText(empresa, M, pg.y + 10f, fp); pg.y += 16f }
        pg.y += 8f
        val tw = W - 2 * M
        val cols = listOf(Col("Nombre", tw * 0.34f), Col("Modelo", tw * 0.66f - 60f - 110f), Col("Barras fabricante", 110f), Col("Cantidad", 60f, right = true))
        table(pg, cols, rows.map { listOf(it.nombre, it.modelo, it.barras, it.cant.toString()) }, listOf("", "", "Total unidades", rows.sumOf { it.cant }.toString()))
        pg.finish()
        return save(doc, ctx, "Lista de compras $fecha.pdf")
    }

    // ---------------------------------------------------------------- imprimir y compartir
    fun printPdf(activity: Activity, file: File, job: String) {
        val pm = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?, newAttributes: PrintAttributes, cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback, extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) { callback.onLayoutCancelled(); return }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?, destination: ParcelFileDescriptor, cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(file).use { input -> FileOutputStream(destination.fileDescriptor).use { input.copyTo(it) } }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        pm.print(job, adapter, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.NA_LETTER).build())
    }

    fun sharePdf(activity: Activity, file: File, title: String) {
        val uri = FileProvider.getUriForFile(activity, activity.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activity.startActivity(Intent.createChooser(send, title))
    }

    fun shareText(activity: Activity, text: String, title: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            putExtra(Intent.EXTRA_SUBJECT, title)
        }
        activity.startActivity(Intent.createChooser(send, title))
    }

    // ---------------------------------------------------------------- ticket Sunmi (58 mm = 384 px)
    private const val TW = 384

    /** Dibuja un ticket: cada bloque devuelve el alto usado. Se mide primero y luego se dibuja. */
    private fun ticket(draw: (Canvas?, (String, Float, Boolean, Layout.Alignment) -> Float, (String, String, Boolean) -> Float, () -> Float) -> Unit): Bitmap {
        fun run(canvas: Canvas?): Float {
            var y = 4f
            val text: (String, Float, Boolean, Layout.Alignment) -> Float = { t, size, bold, al ->
                val l = layout(t, paint(size, bold, Color.BLACK), TW.toFloat(), al)
                if (canvas != null) l.drawAt(canvas, 0f, y)
                y += l.height + 2f
                l.height + 2f
            }
            val pair: (String, String, Boolean) -> Float = { a, b, bold ->
                val pr = paint(22f, bold, Color.BLACK)
                val bw = pr.measureText(b)
                val l = layout(a, pr, TW - bw - 10f)
                if (canvas != null) {
                    l.drawAt(canvas, 0f, y)
                    canvas.drawText(b, TW - bw, y - pr.ascent(), pr)
                }
                val h = maxOf(l.height.toFloat(), pr.descent() - pr.ascent()) + 4f
                y += h
                h
            }
            val rule: () -> Float = {
                if (canvas != null) {
                    val p = Paint().apply { color = Color.BLACK; strokeWidth = 2f; pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f, 4f), 0f) }
                    canvas.drawLine(0f, y + 6f, TW.toFloat(), y + 6f, p)
                }
                y += 14f
                14f
            }
            draw(canvas, text, pair, rule)
            return y + 8f
        }
        val h = run(null).toInt().coerceIn(40, 20000)
        val bmp = Bitmap.createBitmap(TW, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.drawColor(Color.WHITE)
        run(cv)
        return bmp
    }

    fun quoteTicket(e: Empresa, cliente: String, fecha: String, rows: List<QuoteRow>, total: Double, money: (Double?) -> String): Bitmap =
        ticket { _, text, pair, rule ->
            val center = Layout.Alignment.ALIGN_CENTER
            if (e.nombre.isNotBlank()) text(e.nombre, 26f, true, center)
            if (e.dir.isNotBlank()) text(e.dir, 19f, false, center)
            rule()
            text("COTIZACIÓN", 30f, true, center)
            text("Cliente: " + cliente.ifBlank { "—" }, 21f, false, Layout.Alignment.ALIGN_NORMAL)
            text("Fecha: " + fechaDmy(fecha), 21f, false, Layout.Alignment.ALIGN_NORMAL)
            rule()
            rows.forEach { r ->
                text(r.nombre + "\nCÓDIGO " + r.code, 21f, false, Layout.Alignment.ALIGN_NORMAL)
                pair("  ${r.cant} ${r.unidad.lowercase()} × ${money(r.unit)}", money(r.subtotal), true)
            }
            rule()
            pair("TOTAL Bs.", money(total), true)
            rule()
            listOf(e.pago, e.validez, e.factura).filter { it.isNotBlank() }.forEach { text(it, 18f, false, Layout.Alignment.ALIGN_NORMAL) }
        }

    fun comprasTicket(empresa: String, fecha: String, rows: List<BuyRow>): Bitmap =
        ticket { _, text, pair, rule ->
            text("LISTA DE COMPRAS", 28f, true, Layout.Alignment.ALIGN_CENTER)
            text((if (empresa.isNotBlank()) "$empresa · " else "") + fechaDmy(fecha), 19f, false, Layout.Alignment.ALIGN_CENTER)
            rule()
            rows.forEach { r -> pair(r.nombre + (if (r.modelo.isNotBlank()) "\n" + r.modelo else "") + (if (r.barras.isNotBlank()) "\n" + r.barras else ""), "× ${r.cant}", false) }
            rule()
            pair("Total unidades", rows.sumOf { it.cant }.toString(), true)
        }
}
