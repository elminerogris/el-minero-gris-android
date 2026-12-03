package com.elminerogris.agente

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * Logger circular ligero (hasta 400 eventos recientes) persistido en almacenamiento privado
 * para diagnosticar desconexiones, cortes de red o errores de autenticación en campo.
 */
object AgentLog {
    private const val FILE_NAME = "agent_diag.log"
    private const val MAX_LINES = 400

    private val lock = Any()
    private val buffer = ArrayDeque<String>(MAX_LINES)
    private var cargado = false
    private var appDir: File? = null

    private fun asegurarCarga(context: Context?) {
        if (appDir == null && context != null) {
            appDir = context.applicationContext.filesDir
        }
        if (cargado) return
        val dir = appDir ?: return
        cargado = true
        try {
            val f = File(dir, FILE_NAME)
            if (f.exists() && f.canRead()) {
                f.readLines().takeLast(MAX_LINES).forEach { linea ->
                    if (linea.isNotBlank()) buffer.addLast(linea)
                }
            }
        } catch (_: Exception) {}
    }

    fun init(context: Context) {
        synchronized(lock) {
            asegurarCarga(context)
        }
    }

    fun log(context: Context?, tag: String, mensaje: String) {
        val ts = SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val linea = "[$ts][$tag] $mensaje"
        synchronized(lock) {
            asegurarCarga(context)
            while (buffer.size >= MAX_LINES) buffer.removeFirst()
            buffer.addLast(linea)
            val dir = appDir ?: return
            try {
                File(dir, FILE_NAME).writeText(buffer.joinToString("\n") + "\n")
            } catch (_: Exception) {}
        }
    }

    fun obtenerReciente(context: Context, ultimasLineas: Int = 120): String {
        synchronized(lock) {
            asegurarCarga(context)
            if (buffer.isEmpty()) return "Sin eventos registrados todavía."
            return buffer.toList().takeLast(ultimasLineas).joinToString("\n")
        }
    }

    fun limpiar(context: Context) {
        synchronized(lock) {
            asegurarCarga(context)
            buffer.clear()
            val dir = appDir ?: return
            try { File(dir, FILE_NAME).delete() } catch (_: Exception) {}
        }
    }
}
