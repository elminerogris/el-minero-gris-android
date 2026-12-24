package com.elminerogris.agente

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Button
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope

/**
 * Canal Google Play: las actualizaciones se gestionan exclusivamente mediante Google Play Store.
 */
object UpdateManager {
    fun etiquetaBotonInicial(): String = mTr("Buscar actualizaciones en Google Play")

    fun verificarDesdeCompose(activity: Activity, scope: CoroutineScope, onResultado: (String) -> Unit) {
        onResultado(mTr("Abriendo Google Play Store..."))
        val pkg = activity.packageName
        try {
            val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(marketIntent)
        } catch (_: Exception) {
            try {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                activity.startActivity(webIntent)
            } catch (_: Exception) {
                Toast.makeText(activity, mTr("Abre Google Play Store para verificar actualizaciones"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun manejarClickActualizar(activity: Activity, btn: Button, scope: CoroutineScope) {
        val pkg = activity.packageName
        try {
            val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(marketIntent)
        } catch (_: Exception) {
            try {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                activity.startActivity(webIntent)
            } catch (_: Exception) {
                Toast.makeText(activity, mTr("Abre Google Play Store para verificar actualizaciones"), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun verificarSilenciosoAlIniciar(activity: Activity, btn: Button, scope: CoroutineScope) {
        // Google Play gestiona las actualizaciones automáticamente.
    }

    fun verificarEnSegundoPlano(context: Context, forzar: Boolean = false) {
        // Sin descargas externas en compilación Google Play.
    }
}
