package com.catalogo.loyverse.print

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.util.Base64
import androidx.core.content.ContextCompat
import com.catalogo.loyverse.core.LabelDesign
import com.catalogo.loyverse.core.PrintParams
import com.catalogo.loyverse.core.Product
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/** Métodos para imprimir la etiqueta. */
object Metodo {
    const val ASK = "ask"
    const val SUNMI = "sunmi"
    const val USB = "usb"
    const val BRIDGE = "bridge"
    const val ANDROID = "android"

    fun nombre(m: String): String = when (m) {
        SUNMI -> "Impresora interna (Sunmi)"
        USB -> "Impresora térmica por USB"
        BRIDGE -> "ADB / Sunmi Print Bridge (formato del Excel)"
        ANDROID -> "Impresión de Android"
        else -> "Preguntar cada vez"
    }

    fun detalle(m: String): String = when (m) {
        SUNMI -> "Imprime directo en la impresora térmica integrada del equipo."
        USB -> "Impresora ESC/POS conectada por cable USB (OTG) a este equipo."
        BRIDGE -> "Envía la imagen a la app puente com.example.printbridge, igual que la macro CELDAM2 por ADB."
        ANDROID -> "Cualquier impresora instalada en Android, o «Guardar como PDF»."
        else -> ""
    }
}

/**
 * Arma la imagen que se manda a la impresora térmica según Configuración → Impresión:
 * columnas × filas de etiquetas, separaciones, márgenes, alternas giradas 180°, recorte de compensación,
 * ajuste al ancho imprimible y avance final. Con los valores por defecto da 384 × 211 puntos, como el Excel.
 */
object LabelPrint {

    private fun px(mm: Double, dpm: Double): Int = (mm * dpm).roundToInt()

    /** Una etiqueta del tamaño pedido: el diseño (cuadrado) se centra en el rectángulo. */
    private fun one(ctx: Context, design: LabelDesign, p: Product, gn: Double, iva: Double, w: Int, h: Int): Bitmap {
        val side = minOf(w, h).coerceAtLeast(16)
        val sq = LabelRenderer.render(ctx, design, p, gn, iva, side)
        if (w == side && h == side) return sq
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.WHITE)
        c.drawBitmap(sq, ((w - side) / 2).toFloat(), ((h - side) / 2).toFloat(), null)
        return out
    }

    fun compose(ctx: Context, design: LabelDesign, p: Product, gn: Double, iva: Double, pp: PrintParams): Bitmap {
        val d = pp.puntosMm
        val lw = px(pp.etqAnchoMm, d).coerceAtLeast(16)
        val lh = px(pp.etqAltoMm, d).coerceAtLeast(16)
        val gh = px(pp.sepHMm, d)
        val gv = px(pp.sepVMm, d)
        val mg = px(pp.margenMm, d)
        val cols = pp.columnas.coerceIn(1, 8)
        val rows = pp.filas.coerceIn(1, 20)
        val vw = mg * 2 + cols * lw + (cols - 1) * gh
        val vh = rows * lh + (rows - 1) * gv
        val label = one(ctx, design, p, gn, iva, lw, lh)

        // 1) composición a tamaño real
        val virt = Bitmap.createBitmap(vw, vh, Bitmap.Config.ARGB_8888)
        val vc = Canvas(virt)
        vc.drawColor(Color.WHITE)
        var k = 0
        for (r in 0 until rows) {
            for (col in 0 until cols) {
                val x = (mg + col * (lw + gh)).toFloat()
                val y = (r * (lh + gv)).toFloat()
                if (pp.girarAlternas && k % 2 == 1) {
                    vc.save()
                    vc.rotate(180f, x + lw / 2f, y + lh / 2f)
                    vc.drawBitmap(label, x, y, null)
                    vc.restore()
                } else vc.drawBitmap(label, x, y, null)
                k++
            }
        }

        // 2) recorte de compensación a cada lado
        val crop = px(pp.recorteMm, d).coerceIn(0, (vw - 8) / 2)
        val src = Rect(crop, 0, vw - crop, vh)
        val srcW = src.width()

        // 3) ajuste al ancho imprimible (como el Excel: solo se estira el ancho; el alto queda a 8 puntos/mm)
        val printable = px(pp.imprimibleMm, d).coerceAtLeast(8)
        val (tw, th) = when {
            pp.ajustarAncho -> Pair(printable, vh)
            srcW > printable -> Pair(printable, (vh * printable.toDouble() / srcW).roundToInt())
            else -> Pair(srcW, vh)
        }
        val feed = px(pp.avanceMm, d)
        val out = Bitmap.createBitmap(printable, (th + feed).coerceAtLeast(8), Bitmap.Config.ARGB_8888)
        val oc = Canvas(out)
        oc.drawColor(Color.WHITE)
        val x0 = (printable - tw) / 2
        oc.drawBitmap(virt, src, Rect(x0, 0, x0 + tw, th), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    fun png(b: Bitmap): ByteArray = ByteArrayOutputStream().use { o ->
        b.compress(Bitmap.CompressFormat.PNG, 100, o)
        o.toByteArray()
    }
}

/**
 * App puente de la macro CELDAM2: el Excel ejecutaba por ADB
 *   am startservice -n com.example.printbridge/.PrintBridgeService --es image_b64 <PNG en base64>
 * Aquí se envía el mismo Intent desde el propio equipo (la app puente debe estar instalada en él).
 */
object PrintBridge {
    fun instalada(ctx: Context, paquete: String): Boolean = try {
        @Suppress("DEPRECATION")
        ctx.packageManager.getPackageInfo(paquete, 0)
        true
    } catch (e: Exception) {
        false
    }

    /** Devuelve null si se envió, o el motivo del fallo. */
    fun enviar(ctx: Context, bmp: Bitmap, paquete: String, servicio: String): String? {
        if (!instalada(ctx, paquete)) return "No está instalada la app puente ($paquete) en este equipo."
        val clase = if (servicio.startsWith(".")) paquete + servicio else servicio
        val i = Intent().setComponent(ComponentName(paquete, clase))
            .putExtra("image_b64", Base64.encodeToString(LabelPrint.png(bmp), Base64.NO_WRAP))
        return try {
            if (ctx.startService(i) == null) "La app puente no tiene el servicio $clase." else null
        } catch (e: IllegalStateException) {
            // Android 8+: si la app puente está en segundo plano, se pide como servicio en primer plano.
            try {
                if (Build.VERSION.SDK_INT >= 26) { ctx.startForegroundService(i); null } else e.message
            } catch (e2: Exception) {
                "Android no dejó iniciar la app puente: ${e2.message ?: e2.javaClass.simpleName}"
            }
        } catch (e: SecurityException) {
            "La app puente no acepta pedidos de otras apps (servicio no exportado)."
        } catch (e: Exception) {
            e.message ?: e.javaClass.simpleName
        }
    }
}

/** Impresora térmica ESC/POS por USB (cable OTG): imagen en modo raster (GS v 0). */
object UsbEscPos {
    private const val ACTION = "com.catalogo.loyverse.USB_PERMISSION"

    private fun bulkOut(i: UsbInterface): UsbEndpoint? {
        for (k in 0 until i.endpointCount) {
            val e = i.getEndpoint(k)
            if (e.type == UsbConstants.USB_ENDPOINT_XFER_BULK && e.direction == UsbConstants.USB_DIR_OUT) return e
        }
        return null
    }

    /** Busca una impresora: primero la clase "impresora" (7), si no, cualquier interfaz con salida bulk. */
    fun find(ctx: Context): Pair<UsbDevice, UsbInterface>? {
        val um = ctx.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return null
        var alt: Pair<UsbDevice, UsbInterface>? = null
        for (dev in um.deviceList.values) {
            for (n in 0 until dev.interfaceCount) {
                val itf = dev.getInterface(n)
                if (bulkOut(itf) == null) continue
                if (itf.interfaceClass == UsbConstants.USB_CLASS_PRINTER) return dev to itf
                if (alt == null) alt = dev to itf
            }
        }
        return alt
    }

    fun disponible(ctx: Context): Boolean = find(ctx) != null

    /** Pide permiso (si falta) y llama a "listo" con true cuando se puede imprimir. */
    fun permiso(ctx: Context, listo: (Boolean) -> Unit) {
        val um = ctx.getSystemService(Context.USB_SERVICE) as? UsbManager
        val f = find(ctx)
        if (um == null || f == null) { listo(false); return }
        if (um.hasPermission(f.first)) { listo(true); return }
        val app = ctx.applicationContext
        val rx = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                try { app.unregisterReceiver(this) } catch (e: Exception) { }
                listo(i.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false))
            }
        }
        ContextCompat.registerReceiver(app, rx, IntentFilter(ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val pi = PendingIntent.getBroadcast(app, 0, Intent(ACTION).setPackage(app.packageName), flags)
        um.requestPermission(f.first, pi)
    }

    /** Convierte la imagen a raster de 1 bit en bandas de 128 líneas. */
    fun raster(b: Bitmap): ByteArray {
        val w = b.width
        val h = b.height
        val bpr = (w + 7) / 8
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x40)) // ESC @ (inicializar)
        val px = IntArray(w)
        var y0 = 0
        while (y0 < h) {
            val bh = minOf(128, h - y0)
            out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00, (bpr and 0xFF).toByte(), ((bpr shr 8) and 0xFF).toByte(), (bh and 0xFF).toByte(), ((bh shr 8) and 0xFF).toByte()))
            for (y in y0 until y0 + bh) {
                b.getPixels(px, 0, w, 0, y, w, 1)
                val row = ByteArray(bpr)
                for (x in 0 until w) {
                    val c = px[x]
                    val a = (c ushr 24) and 0xFF
                    val lum = (0.299 * ((c shr 16) and 0xFF) + 0.587 * ((c shr 8) and 0xFF) + 0.114 * (c and 0xFF))
                    if (a > 127 && lum < 140) row[x / 8] = (row[x / 8].toInt() or (0x80 ushr (x % 8))).toByte()
                }
                out.write(row)
            }
            y0 += bh
        }
        return out.toByteArray()
    }

    /** Envía la imagen (bloqueante: llamar en segundo plano). Devuelve null si salió bien. */
    fun print(ctx: Context, b: Bitmap, copias: Int): String? {
        val um = ctx.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return "Este equipo no tiene USB host."
        val (dev, itf) = find(ctx) ?: return "No se encontró ninguna impresora USB conectada."
        if (!um.hasPermission(dev)) return "Falta el permiso para usar la impresora USB."
        val ep = bulkOut(itf) ?: return "La impresora USB no tiene salida de datos."
        val con = um.openDevice(dev) ?: return "No se pudo abrir la impresora USB."
        try {
            if (!con.claimInterface(itf, true)) return "La impresora USB está ocupada."
            val data = raster(b)
            repeat(copias.coerceIn(1, 99)) {
                var off = 0
                while (off < data.size) {
                    val n = minOf(16384, data.size - off)
                    val chunk = data.copyOfRange(off, off + n)
                    val r = con.bulkTransfer(ep, chunk, n, 5000)
                    if (r < 0) return "Se cortó el envío a la impresora USB."
                    off += r
                }
            }
            con.releaseInterface(itf)
            return null
        } finally {
            con.close()
        }
    }
}
