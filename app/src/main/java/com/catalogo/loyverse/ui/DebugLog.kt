package com.catalogo.loyverse.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Registro de acciones de la sesión (para detectar errores). Solo en memoria: se pierde al cerrar la app.
 * Desactivado por defecto; se activa en el menú superior.
 */
object DebugLog {
    enum class Tipo(val tag: String, val color: Color) {
        NAV("NAV", Color(0xFF7FB2FF)),
        UI("UI ", Color(0xFFB9C3CF)),
        DB("DB ", Color(0xFF9FD38A)),
        API("API", Color(0xFFF2C66D)),
        PRN("PRN", Color(0xFFD7A6F2)),
        MSG("MSG", Color(0xFF8FD8D2)),
        ERR("ERR", Color(0xFFFF7A7A))
    }

    class Entrada(val hora: String, val tipo: Tipo, val texto: String)

    var activo by mutableStateOf(false)
    val entradas = mutableStateListOf<Entrada>()
    private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun log(tipo: Tipo, texto: String) {
        if (!activo) return
        val e = Entrada(fmt.format(Date()), tipo, texto.replace('\n', ' ').take(400))
        val add = {
            entradas.add(e)
            while (entradas.size > 600) entradas.removeAt(0)
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) add()
        else android.os.Handler(android.os.Looper.getMainLooper()).post { add() }
    }

    fun texto(): String = entradas.joinToString("\n") { "${it.hora} [${it.tipo.tag}] ${it.texto}" }
}
