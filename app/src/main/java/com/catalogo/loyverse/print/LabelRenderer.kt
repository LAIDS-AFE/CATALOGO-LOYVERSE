package com.catalogo.loyverse.print

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.catalogo.loyverse.R
import com.catalogo.loyverse.core.Calc
import com.catalogo.loyverse.core.LabelDesign
import com.catalogo.loyverse.core.LabelElement
import com.catalogo.loyverse.core.Product
import com.catalogo.loyverse.core.Template
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import java.util.Locale

/**
 * Dibuja la etiqueta a partir del diseño configurable. El mismo dibujo se usa para la vista previa,
 * el diseñador, la impresora Sunmi y la impresión del sistema, así que lo que se ve es lo que se imprime.
 */
object LabelRenderer {

    private var jostBold: Typeface? = null

    private fun typeface(ctx: Context, font: String, weight: Int): Typeface {
        val bold = weight >= 600
        val style = if (bold) Typeface.BOLD else Typeface.NORMAL
        val base: Typeface = when (font) {
            "grot" -> {
                val j = jostBold ?: try {
                    ResourcesCompat.getFont(ctx, R.font.jost_bold)
                } catch (e: Exception) {
                    null
                }
                jostBold = j
                j ?: Typeface.create("sans-serif", Typeface.BOLD)
            }
            "mono" -> Typeface.create(Typeface.MONOSPACE, style)
            else -> Typeface.create("sans-serif-condensed", style)
        }
        return if (Build.VERSION.SDK_INT >= 28 && font != "grot") Typeface.create(base, weight.coerceIn(100, 900), false) else base
    }

    fun render(
        ctx: Context, design: LabelDesign, p: Product, gn: Double, iva: Double, size: Int,
        edit: Boolean = false, selected: String? = null
    ): Bitmap {
        val s = size.toFloat()
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)

        if (design.border != "none") {
            val sw = (s * 0.006f).coerceAtLeast(1f)
            val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = sw
                color = Color.BLACK
                strokeCap = Paint.Cap.ROUND
                pathEffect = when (design.border) {
                    "dotted" -> DashPathEffect(floatArrayOf(0.1f, sw * 2.2f), 0f)
                    "dashed" -> DashPathEffect(floatArrayOf(sw * 4f, sw * 3f), 0f)
                    else -> null
                }
            }
            val r = RectF(s * 0.03f, s * 0.03f, s * 0.97f, s * 0.97f)
            when (design.shape) {
                "circle" -> c.drawOval(r, fp)
                "round" -> c.drawRoundRect(r, s * 0.09f, s * 0.09f, fp)
                else -> c.drawRect(r, fp)
            }
        }

        for (e in design.elements) {
            val show = Template.visible(e, p, gn, iva)
            if (!show && !edit) continue
            drawElement(ctx, c, e, p, gn, iva, s, if (show) 255 else 60)
            if (edit) {
                val box = RectF((e.x / 100 * s).toFloat(), (e.y / 100 * s).toFloat(), ((e.x + e.w) / 100 * s).toFloat(), ((e.y + e.h) / 100 * s).toFloat())
                c.save()
                c.rotate(e.rot.toFloat(), box.centerX(), box.centerY())
                val op = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    if (e.id == selected) {
                        color = Color.rgb(0, 112, 209); strokeWidth = (s * 0.006f).coerceAtLeast(2f)
                    } else {
                        color = Color.rgb(154, 167, 201); strokeWidth = (s * 0.002f).coerceAtLeast(1f)
                        pathEffect = DashPathEffect(floatArrayOf(s * 0.01f, s * 0.008f), 0f)
                    }
                }
                c.drawRect(box, op)
                if (e.id == selected) {
                    val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0, 112, 209) }
                    val hs = s * 0.018f
                    c.drawRect(box.right - hs, box.bottom - hs, box.right + hs, box.bottom + hs, hp)
                }
                c.restore()
            }
        }
        return bmp
    }

    private fun drawElement(ctx: Context, c: Canvas, e: LabelElement, p: Product, gn: Double, iva: Double, s: Float, alpha: Int) {
        val box = RectF((e.x / 100 * s).toFloat(), (e.y / 100 * s).toFloat(), ((e.x + e.w) / 100 * s).toFloat(), ((e.y + e.h) / 100 * s).toFloat())
        if (box.width() <= 0f) return
        c.save()
        c.rotate(e.rot.toFloat(), box.centerX(), box.centerY())
        when (e.type) {
            "text" -> drawText(ctx, c, e, Template.fill(e.tpl, p, gn, iva), box, s, alpha)
            "barcode" -> {
                val data = Template.fill(e.tpl, p, gn, iva).trim()
                if (data.isNotEmpty()) drawBarcode(c, data, e.fmt, box, alpha)
            }
            "qr" -> {
                val data = Template.fill(e.tpl, p, gn, iva).trim()
                if (data.isNotEmpty()) drawQr(c, data, box, alpha)
            }
            "circle" -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = (s * 0.004f).coerceAtLeast(1f); color = Color.BLACK; this.alpha = alpha
                }
                c.drawOval(box, paint)
            }
            "line" -> {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    strokeWidth = (s * 0.004f).coerceAtLeast(1f); color = Color.BLACK; this.alpha = alpha
                }
                c.drawLine(box.left, box.top, box.right, box.top, paint)
            }
        }
        c.restore()
    }

    private fun drawText(ctx: Context, c: Canvas, e: LabelElement, raw: String, box: RectF, s: Float, alpha: Int) {
        var t = raw
        if (e.dash) t = t.replace(Regex("[-‑–]"), " ").replace(Regex("\\s+"), " ")
        if (e.upper) t = t.uppercase(Locale.ROOT)
        t = t.trim()
        if (t.isEmpty()) return
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            this.alpha = alpha
            textSize = (e.size / 100.0 * s).toFloat().coerceAtLeast(4f)
            typeface = typeface(ctx, e.font, e.weight)
        }
        c.save()
        c.clipRect(box)
        if (e.wrap) {
            val align = when (e.align) {
                "left" -> Layout.Alignment.ALIGN_NORMAL
                "right" -> Layout.Alignment.ALIGN_OPPOSITE
                else -> Layout.Alignment.ALIGN_CENTER
            }
            val w = box.width().toInt().coerceAtLeast(1)
            val layout = StaticLayout.Builder.obtain(t, 0, t.length, tp, w)
                .setAlignment(align)
                .setLineSpacing(0f, 0.98f)
                .setIncludePad(false)
                .build()
            val top = box.top + ((box.height() - layout.height) / 2f).coerceAtLeast(0f)
            c.translate(box.left, top)
            layout.draw(c)
        } else {
            val tw = tp.measureText(t)
            val x = when (e.align) {
                "left" -> box.left
                "right" -> box.right - tw
                else -> box.centerX() - tw / 2f
            }
            val fm = tp.fontMetrics
            val y = box.centerY() - (fm.ascent + fm.descent) / 2f
            c.drawText(t, x, y, tp)
        }
        c.restore()
    }

    private fun drawMatrix(c: Canvas, m: BitMatrix, box: RectF, alpha: Int, oneD: Boolean) {
        val paint = Paint().apply { color = Color.BLACK; this.alpha = alpha; isAntiAlias = false }
        if (oneD) {
            val cw = box.width() / m.width
            var x = 0
            while (x < m.width) {
                if (m.get(x, 0)) {
                    var run = 1
                    while (x + run < m.width && m.get(x + run, 0)) run++
                    c.drawRect(box.left + x * cw, box.top, box.left + (x + run) * cw, box.bottom, paint)
                    x += run
                } else x++
            }
        } else {
            val side = minOf(box.width(), box.height())
            val ox = box.left + (box.width() - side) / 2f
            val oy = box.top + (box.height() - side) / 2f
            val cs = side / m.width
            for (y in 0 until m.height) for (x in 0 until m.width) {
                if (m.get(x, y)) c.drawRect(ox + x * cs, oy + y * cs, ox + (x + 1) * cs, oy + (y + 1) * cs, paint)
            }
        }
    }

    private fun drawBarcode(c: Canvas, data: String, fmt: String, box: RectF, alpha: Int) {
        try {
            val format = when (fmt) {
                "EAN13" -> BarcodeFormat.EAN_13
                "CODE39" -> BarcodeFormat.CODE_39
                else -> BarcodeFormat.CODE_128
            }
            val hints = mapOf(EncodeHintType.MARGIN to 0)
            val m = MultiFormatWriter().encode(data, format, 1, 1, hints)
            drawMatrix(c, m, box, alpha, true)
        } catch (e: Exception) {
            // Datos no válidos para el formato (p. ej. EAN-13 con letras): no se dibuja.
        }
    }

    private fun drawQr(c: Canvas, data: String, box: RectF, alpha: Int) {
        try {
            val hints = mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.CHARACTER_SET to "UTF-8")
            val m = QRCodeWriter().encode(data, BarcodeFormat.QR_CODE, 1, 1, hints)
            drawMatrix(c, m, box, alpha, false)
        } catch (e: Exception) {
        }
    }

    // ---------------------------------------------------------------- composiciones de impresión
    /**
     * Imagen doble para la impresora térmica (como CELDAM2 del Excel): dos etiquetas una al lado de la otra,
     * la segunda girada 180°, en 384 px de ancho (48 mm imprimibles a 8 px/mm).
     */
    fun sunmiDouble(ctx: Context, design: LabelDesign, p: Product, gn: Double, iva: Double): Bitmap {
        val one = 192
        val lab = render(ctx, design, p, gn, iva, one)
        val out = Bitmap.createBitmap(one * 2, one, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        c.drawBitmap(lab, 0f, 0f, null)
        c.save()
        c.rotate(180f, one * 1.5f, one / 2f)
        c.drawBitmap(lab, one.toFloat(), 0f, null)
        c.restore()
        return out
    }

    /** Hoja de 6 etiquetas + precio en vertical + QR con el código de barras del fabricante (LABEL_PegarMultiples). */
    fun sheet(ctx: Context, design: LabelDesign, p: Product, gn: Double, iva: Double): Bitmap {
        val one = 300
        val priceW = 80
        val qrW = 220
        val w = one * 6 + priceW + qrW + 40
        val out = Bitmap.createBitmap(w, one + 20, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        val lab = render(ctx, design, p, gn, iva, one)
        for (i in 0 until 6) c.drawBitmap(lab, (i * one).toFloat(), 0f, null)
        val precio = Calc.precioIVA(p, gn, iva)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 34f; typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        val txt = (precio?.let { Calc.fmt(it) } ?: "—") + " Bs."
        c.save()
        val cx = one * 6 + priceW / 2f + 10
        c.rotate(-90f, cx, one / 2f)
        c.drawText(txt, cx - tp.measureText(txt) / 2f, one / 2f + 12f, tp)
        c.restore()
        if (p.barras.isNotBlank()) {
            drawQr(c, p.barras, RectF((one * 6 + priceW + 30).toFloat(), 40f, (one * 6 + priceW + 30 + qrW - 20).toFloat(), (40 + qrW - 20).toFloat()), 255)
        }
        val dot = Paint().apply {
            color = Color.BLACK; strokeWidth = 2f; pathEffect = DashPathEffect(floatArrayOf(4f, 6f), 0f)
        }
        c.drawLine(0f, (one + 10).toFloat(), w.toFloat(), (one + 10).toFloat(), dot)
        return out
    }
}
