package com.elminerogris.agente

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * Watchdog persistente administrado por JobScheduler / WorkManager cada 15 min.
 * Sobrevive reinicios del sistema y limpiezas agresivas de memoria.
 */
class AgentWatchdogWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!AgentKeepAlive.debeEstarActivo(ctx)) {
            return Result.success()
        }

        if (!AgentKeepAlive.esServicioSaludable(ctx)) {
            AgentLog.log(ctx, "WorkMgr", "Watchdog 15m reactivó servicio detenido")
            AgentKeepAlive.iniciarServicioSeguro(ctx)
        }
        AgentKeepAlive.programarAlarmaPeriodica(ctx)
        return Result.success()
    }
}
