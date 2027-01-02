package com.elminerogris.agente

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Centraliza la persistencia 24/7 del agente (intención del usuario,
 * alarmas de auto-resurrección, WorkManager persistente y arranque seguro).
 */
object AgentKeepAlive {
    const val PREFS_NAME = "emg_prefs"
    const val KEY_USER_WANTS_RUNNING = "user_wants_running"
    const val KEY_SERVICE_RUNNING = "service_running"
    const val KEY_LAST_HEARTBEAT_MS = "last_heartbeat_ms"
    const val KEY_LAST_OK_SYNC_MS = "last_ok_sync_ms"

    private const val WORK_WATCHDOG_NAME = "emg_agent_watchdog_15m"
    private const val REQ_CODE_PERIODIC_ALARM = 4101
    private const val REQ_CODE_IMMEDIATE_ALARM = 4102
    private const val PERIODIC_ALARM_INTERVAL_MS = 180_000L // 3 min
    private const val HEARTBEAT_STALE_MS = 180_000L

    fun marcarUsuarioQuiereActivo(context: Context, activo: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_USER_WANTS_RUNNING, activo)
            .apply()
    }

    fun debeEstarActivo(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val apiKey = prefs.getString("api_key", "")?.trim() ?: ""
        if (apiKey.isEmpty()) return false
        if (prefs.contains(KEY_USER_WANTS_RUNNING)) {
            return prefs.getBoolean(KEY_USER_WANTS_RUNNING, false)
        }
        // Migración automática desde versiones anteriores que solo usaban service_running
        val legacy = prefs.getBoolean(KEY_SERVICE_RUNNING, false)
        if (legacy) {
            prefs.edit().putBoolean(KEY_USER_WANTS_RUNNING, true).apply()
        }
        return legacy
    }

    fun registrarLatido(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_HEARTBEAT_MS, System.currentTimeMillis())
            .apply()
    }

    fun registrarSyncExitoso(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_OK_SYNC_MS, System.currentTimeMillis())
            .apply()
    }

    fun esServicioSaludable(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val running = prefs.getBoolean(KEY_SERVICE_RUNNING, false)
        val lastHb = prefs.getLong(KEY_LAST_HEARTBEAT_MS, 0L)
        val hbReciente = lastHb > 0L && (System.currentTimeMillis() - lastHb) < HEARTBEAT_STALE_MS
        if (running && hbReciente && estaServicioEnSistema(context)) return true
        return false
    }

    @Suppress("DEPRECATION")
    private fun estaServicioEnSistema(context: Context): Boolean {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
            am.getRunningServices(100).any {
                it.service.className == AgentService::class.java.name && it.foreground
            }
        } catch (_: Exception) {
            false
        }
    }

    fun iniciarServicioSeguro(context: Context): Boolean {
        return try {
            val appCtx = context.applicationContext
            val svc = Intent(appCtx, AgentService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appCtx.startForegroundService(svc)
            } else {
                appCtx.startService(svc)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun activarGuardia247(context: Context) {
        val appCtx = context.applicationContext
        programarAlarmaPeriodica(appCtx, PERIODIC_ALARM_INTERVAL_MS)
        programarWorkManager(appCtx)
    }

    fun desactivarGuardia247(context: Context) {
        val appCtx = context.applicationContext
        cancelarAlarma(appCtx, REQ_CODE_PERIODIC_ALARM)
        cancelarAlarma(appCtx, REQ_CODE_IMMEDIATE_ALARM)
        try {
            WorkManager.getInstance(appCtx).cancelUniqueWork(WORK_WATCHDOG_NAME)
        } catch (_: Exception) {}
    }

    fun programarResurreccionInmediata(context: Context, delayMs: Long = 2_500L) {
        val appCtx = context.applicationContext
        if (!debeEstarActivo(appCtx)) return
        programarAlarma(appCtx, REQ_CODE_IMMEDIATE_ALARM, delayMs.coerceAtLeast(1_500L))
    }

    fun programarAlarmaPeriodica(context: Context, delayMs: Long = PERIODIC_ALARM_INTERVAL_MS) {
        val appCtx = context.applicationContext
        if (!debeEstarActivo(appCtx)) return
        programarAlarma(appCtx, REQ_CODE_PERIODIC_ALARM, delayMs)
    }

    private fun pendingWatchdogIntent(context: Context, reqCode: Int): PendingIntent {
        val intent = Intent(context, ServiceWatchdogReceiver::class.java).apply {
            action = ServiceWatchdogReceiver.ACTION_CHECK_AGENT
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        return PendingIntent.getBroadcast(context, reqCode, intent, flags)
    }

    private fun programarAlarma(context: Context, reqCode: Int, delayMs: Long) {
        try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = pendingWatchdogIntent(context, reqCode)
            val triggerAt = SystemClock.elapsedRealtime() + delayMs
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
            } else {
                am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
            }
        } catch (_: Exception) {}
    }

    private fun cancelarAlarma(context: Context, reqCode: Int) {
        try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            am.cancel(pendingWatchdogIntent(context, reqCode))
        } catch (_: Exception) {}
    }

    private fun programarWorkManager(context: Context) {
        try {
            val req = PeriodicWorkRequestBuilder<AgentWatchdogWorker>(15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_WATCHDOG_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        } catch (_: Exception) {}
    }
}
