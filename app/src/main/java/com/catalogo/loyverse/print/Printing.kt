package com.catalogo.loyverse.print

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import androidx.print.PrintHelper
import com.sunmi.peripheral.printer.InnerPrinterCallback
import com.sunmi.peripheral.printer.InnerPrinterManager
import com.sunmi.peripheral.printer.SunmiPrinterService

/**
 * Impresora térmica integrada de los equipos Sunmi (servicio "woyou.aidlservice.jiuiv5").
 * En equipos que no son Sunmi el enlace simplemente no se conecta y la app usa la impresión del sistema.
 */
object SunmiPrinter {

    @Volatile
    private var service: SunmiPrinterService? = null
    private var binding = false

    private val callback = object : InnerPrinterCallback() {
        override fun onConnected(s: SunmiPrinterService) {
            service = s
        }

        override fun onDisconnected() {
            service = null
        }
    }

    /** Intenta enlazar con la impresora. Se llama una vez al abrir la app. */
    fun bind(context: Context) {
        if (binding || service != null) return
        binding = true
        try {
            InnerPrinterManager.getInstance().bindService(context.applicationContext, callback)
        } catch (e: Throwable) {
            // No es un equipo Sunmi o el servicio no está disponible.
        }
    }

    fun available(): Boolean = service != null

    /** Imprime la imagen (máx. 384 px de ancho) y avanza el papel para el corte. */
    fun print(bitmap: Bitmap, feedLines: Int = 3): Boolean {
        val s = service ?: return false
        return try {
            s.printerInit(null)
            s.printBitmap(bitmap, null)
            if (feedLines > 0) s.lineWrap(feedLines, null)
            true
        } catch (e: Throwable) {
            false
        }
    }
}

/** Impresión con el servicio de impresión de Android (cualquier impresora instalada o "Guardar como PDF"). */
object SystemPrint {
    fun printBitmap(activity: Activity, job: String, bitmap: Bitmap) {
        val helper = PrintHelper(activity)
        helper.scaleMode = PrintHelper.SCALE_MODE_FIT
        helper.orientation = if (bitmap.width > bitmap.height) PrintHelper.ORIENTATION_LANDSCAPE else PrintHelper.ORIENTATION_PORTRAIT
        helper.printBitmap(job, bitmap)
    }
}
