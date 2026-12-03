package com.elminerogris.agente

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Receptor de respaldo activado por AlarmManager para garantizar que el agente
 * vuelva a levantarse si el sistema o el usuario cerró la app en segundo plano.
 */
class ServiceWatchdogReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_CHECK_AGENT = "com.elminerogris.agente.CHECK_AGENT_ALIVE"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (!AgentKeepAlive.debeEstarActivo(context)) return

        if (!AgentKeepAlive.esServicioSaludable(context)) {
            AgentLog.log(context, "Watchdog", "Alarma detectó servicio caído/sin latido -> reiniciando")
            AgentKeepAlive.iniciarServicioSeguro(context)
        }
        AgentKeepAlive.programarAlarmaPeriodica(context)
    }
}
