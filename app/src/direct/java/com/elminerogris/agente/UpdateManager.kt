package com.elminerogris.agente

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Button
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Canal Directo (APK): verifica nuevas versiones en elminerogris.com / GitHub Releases.
 */
object UpdateManager {
    private const val URL_VERSION = "https://elminerogris.com/api/agente/apk_version?refresh=1"
    private const val URL_GH_VERSION = "https://github.com/elminerogris/el-minero-gris-android/releases/download/latest/version.json"
    private const val URL_GH_LATEST_VERSION = "https://github.com/elminerogris/el-minero-gris-android/releases/latest/download/version.json"
    private const val FALLBACK_APK_URL = "https://github.com/elminerogris/el-minero-gris-android/releases/download/latest/MinerGris.apk"

    @Volatile
    private var apkUpdateUrl: String = ""

    @Volatile
    private var checkingUi: Boolean = false

    fun etiquetaBotonInicial(): String = mTr("Buscar actualizaciones de la app")

    private fun readLocalVersion(context: Context): Pair<Int, String> {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode
            }
            val name = pInfo.versionName ?: "1.0"
            code to name
        } catch (_: Exception) {
            1 to "1.0"
        }
    }

    fun verificarDesdeCompose(activity: Activity, scope: CoroutineScope, onResultado: (String) -> Unit) {
        if (checkingUi) return
        checkingUi = true
        onResultado(mTr("Verificando actualizaciones..."))
        scope.launch {
            try {
                val info = withContext(Dispatchers.IO) { obtenerVersionNube() }
                if (info == null) {
                    onResultado(mTr("Sin conexión para verificar actualización"))
                    return@launch
                }
                val nubeCode = info.optInt("version_code", 1)
                val nubeName = info.optString("version_name", "1.0")
                val apkUrl = info.optString("apk_url", "").ifEmpty { FALLBACK_APK_URL }

                val (localCode, localName) = readLocalVersion(activity)

                if (nubeCode > localCode) {
                    apkUpdateUrl = apkUrl
                    onResultado(mTrf("Nueva versión v%1\$s disponible — abriendo descarga", nubeName))
                    abrirEnlaceDescarga(activity)
                } else {
                    onResultado(mTrf("Ya tienes la última versión (v%1\$s)", localName))
                }
            } finally {
                checkingUi = false
            }
        }
    }

    fun manejarClickActualizar(activity: Activity, btn: Button, scope: CoroutineScope) {
        if (apkUpdateUrl.isNotEmpty()) {
            abrirEnlaceDescarga(activity)
        } else {
            btn.text = mTr("Verificando versión...")
            verificarEnUI(activity, btn, scope, manual = true)
        }
    }

    fun verificarSilenciosoAlIniciar(activity: Activity, btn: Button, scope: CoroutineScope) {
        verificarEnUI(activity, btn, scope, manual = false)
    }

    private fun verificarEnUI(activity: Activity, btn: Button, scope: CoroutineScope, manual: Boolean) {
        scope.launch {
            val info = withContext(Dispatchers.IO) { obtenerVersionNube() }
            if (info == null) {
                if (manual) btn.text = etiquetaBotonInicial()
                return@launch
            }
            val nubeCode = info.optInt("version_code", 1)
            val nubeName = info.optString("version_name", "1.0")
            val apkUrl = info.optString("apk_url", "")

            val pInfo = activity.packageManager.getPackageInfo(activity.packageName, 0)
            val localCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode
            }

            if (nubeCode > localCode && apkUrl.isNotEmpty()) {
                apkUpdateUrl = apkUrl
                btn.text = mTrf("Descargar nueva versión v%1\$s", nubeName)
            } else if (manual) {
                btn.text = mTrf("App actualizada (v%1\$s)", nubeName)
                delay(2500)
                btn.text = etiquetaBotonInicial()
            }
        }
    }

    private fun abrirEnlaceDescarga(context: Context) {
        try {
            val url = apkUpdateUrl.ifEmpty { FALLBACK_APK_URL }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, mTr("No se pudo abrir el enlace de descarga"), Toast.LENGTH_SHORT).show()
        }
    }

    fun verificarEnSegundoPlano(context: Context, forzar: Boolean = false) {
        val prefs = context.getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        val ahora = System.currentTimeMillis() / 1000L
        val prevCheck = prefs.getLong("last_update_check_s", 0L)
        if (!forzar && (ahora - prevCheck) < 21600L) return
        prefs.edit().putLong("last_update_check_s", ahora).apply()

        var dlConn: HttpURLConnection? = null
        try {
            val info = obtenerVersionNube() ?: return
            val nubeCode = info.optInt("version_code", 1)
            val nubeName = info.optString("version_name", "1.0")
            val apkUrl = info.optString("apk_url", "").ifEmpty { FALLBACK_APK_URL }

            val (localCode, _) = readLocalVersion(context)
            if (nubeCode <= localCode) return

            dlConn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
            }
            if (dlConn.responseCode != 200) return
            val outFile = File(context.cacheDir, "MinerGris-Update.apk")
            dlConn.inputStream.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output) }
            }
            mostrarNotificacionUpdate(context, outFile, nubeName)
        } catch (_: Exception) {
        } finally {
            try { dlConn?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun fetchJsonUrl(urlStr: String): JSONObject? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Cache-Control", "no-cache")
            }
            if (conn.responseCode == 200) JSONObject(conn.inputStream.bufferedReader().readText()) else null
        } catch (_: Exception) {
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    private fun obtenerVersionNube(): JSONObject? {
        val candidatos = listOf(URL_VERSION, URL_GH_VERSION, URL_GH_LATEST_VERSION)
        var mejor: JSONObject? = null
        var mejorCode = -1
        for (u in candidatos) {
            val obj = fetchJsonUrl(u) ?: continue
            val code = obj.optInt("version_code", 0)
            if (code > mejorCode) {
                mejorCode = code
                if (obj.optString("apk_url", "").isEmpty()) {
                    obj.put("apk_url", FALLBACK_APK_URL)
                }
                mejor = obj
            }
            if (code > 0 && u == URL_VERSION) break
        }
        return mejor
    }

    private fun mostrarNotificacionUpdate(context: Context, file: File, versionName: String) {
        try {
            val channelId = "emg_update_channel"
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(channelId, mTr("Actualizaciones MinerGris"), NotificationManager.IMPORTANCE_HIGH)
                nm.createNotificationChannel(ch)
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getActivity(context, 202, installIntent, flags)

            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(context, channelId)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(context)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                builder.setColor(0xFF3366FF.toInt())
            }
            val notif = builder
                .setContentTitle(mTrf("⬆️ MinerGris v%1\$s disponible", versionName))
                .setContentText(mTr("Toca aquí para instalar la nueva versión"))
                .setSmallIcon(R.drawable.ic_stat_minergris)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()
            nm.notify(2, notif)
        } catch (_: Exception) {}
    }
}
