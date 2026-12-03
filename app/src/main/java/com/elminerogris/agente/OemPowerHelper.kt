package com.elminerogris.agente

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Detecta la marca del dispositivo Android y ofrece accesos directos seguros a los
 * ajustes de inicio automático y ahorro propietario de batería de cada fabricante.
 */
object OemPowerHelper {
    const val KEY_OEM_ACK = "oem_power_configured"

    data class OemProfile(
        val marcaDisplay: String,
        val requierePasoExtra: Boolean,
        val resumenPasos: String,
        val intentsCandidatos: List<Intent>
    )

    fun obtenerPerfil(context: Context): OemProfile {
        val mfg = (Build.MANUFACTURER ?: "").lowercase()
        val brand = (Build.BRAND ?: "").lowercase()
        val texto = "$mfg $brand"

        return when {
            listOf("xiaomi", "redmi", "poco").any { texto.contains(it) } -> OemProfile(
                marcaDisplay = "Xiaomi / Redmi / POCO",
                requierePasoExtra = true,
                resumenPasos = "1) Activa 'Inicio automático'.\n2) En Ahorro de batería elige 'Sin restricciones'.\n3) Abre Recientes y pon el candado 🔒 en El Minero Gris.",
                intentsCandidatos = listOf(
                    compIntent("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                    compIntent("com.miui.securitycenter", "com.miui.powercenter.PowerSettings")
                )
            )
            texto.contains("samsung") -> OemProfile(
                marcaDisplay = "Samsung OneUI",
                requierePasoExtra = true,
                resumenPasos = "1) En Batería de la app elige 'No restringido'.\n2) En Cuidado del dispositivo → Batería → Límites en segundo plano → 'Apps que nunca se suspenden', agrega El Minero Gris.",
                intentsCandidatos = listOf(
                    compIntent("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"),
                    compIntent("com.samsung.android.sm_cn", "com.samsung.android.sm.battery.ui.BatteryActivity")
                )
            )
            listOf("huawei", "honor").any { texto.contains(it) } -> OemProfile(
                marcaDisplay = "Huawei / Honor",
                requierePasoExtra = true,
                resumenPasos = "1) Entra a 'Inicio de aplicaciones'.\n2) Desactiva 'Gestionar automáticamente' en El Minero Gris y deja activados los 3 interruptores (Inicio automático, secundario y segundo plano).",
                intentsCandidatos = listOf(
                    compIntent("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                    compIntent("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
                    compIntent("com.hihonor.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")
                )
            )
            listOf("oppo", "realme", "oneplus").any { texto.contains(it) } -> OemProfile(
                marcaDisplay = "OPPO / Realme / OnePlus",
                requierePasoExtra = true,
                resumenPasos = "1) Activa 'Permitir inicio automático / Auto-launch'.\n2) En Uso de batería permite 'Actividad en segundo plano'.\n3) Bloquea la app con candado en Recientes.",
                intentsCandidatos = listOf(
                    compIntent("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                    compIntent("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity"),
                    compIntent("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
                    compIntent("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity")
                )
            )
            listOf("vivo", "iqoo").any { texto.contains(it) } -> OemProfile(
                marcaDisplay = "Vivo / iQOO",
                requierePasoExtra = true,
                resumenPasos = "1) En Batería → Consumo en segundo plano elige 'Alto consumo en segundo plano'.\n2) Activa 'Inicio automático'.",
                intentsCandidatos = listOf(
                    compIntent("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
                    compIntent("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")
                )
            )
            texto.contains("asus") -> OemProfile(
                marcaDisplay = "ASUS",
                requierePasoExtra = true,
                resumenPasos = "Permite El Minero Gris en Administrador de inicio automático (Auto-start Manager) y pon Batería sin restricciones.",
                intentsCandidatos = listOf(
                    compIntent("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity")
                )
            )
            texto.contains("motorola") -> OemProfile(
                marcaDisplay = "Motorola",
                requierePasoExtra = true,
                resumenPasos = "En Info de la app → Batería elige 'Sin restricciones' y desactiva 'Batería adaptable' si suspende apps de red.",
                intentsCandidatos = emptyList()
            )
            else -> OemProfile(
                marcaDisplay = (Build.MANUFACTURER ?: "Android").replaceFirstChar { it.uppercase() },
                requierePasoExtra = false,
                resumenPasos = "En Info de la app → Batería confirma 'Sin restricciones' y mantén las notificaciones activadas.",
                intentsCandidatos = emptyList()
            )
        }.let { perfil ->
            perfil.copy(intentsCandidatos = perfil.intentsCandidatos + intentDetallesApp(context))
        }
    }

    fun abrirAjustesFabricante(context: Context): Boolean {
        val pm = context.packageManager
        val perfil = obtenerPerfil(context)
        for (intent in perfil.intentsCandidatos) {
            try {
                val flags = PackageManager.MATCH_DEFAULT_ONLY
                if (pm.resolveActivity(intent, flags) != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    return true
                }
            } catch (_: Exception) {}
        }
        return try {
            val fallback = intentDetallesApp(context).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(fallback)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun abrirAjustesNotificacionesApp(context: Context) {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            } else {
                intentDetallesApp(context)
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                context.startActivity(intentDetallesApp(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {}
        }
    }

    private fun compIntent(pkg: String, cls: String): Intent =
        Intent().setComponent(ComponentName(pkg, cls))

    private fun intentDetallesApp(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
}
