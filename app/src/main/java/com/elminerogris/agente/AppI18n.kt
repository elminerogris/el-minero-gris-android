package com.elminerogris.agente

import android.content.Context
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import java.util.Locale

enum class MgLang(
    val code: String,
    val nativeName: String,
    val shortIso: String,
    val esName: String,
    val searchTerms: String
) {
    ES("es", "Español", "ES", "Español", "espanol spanish es"),
    EN("en", "English", "EN", "Inglés", "english ingles en"),
    ZH("zh", "简体中文", "ZH", "Chino", "chinese chino zh mandarin"),
    RU("ru", "Русский", "RU", "Ruso", "russian ruso ru"),
    KK("kk", "Қазақша", "KK", "Kazajo", "kazakh kazajo kk"),
    AM("am", "አማርኛ", "AM", "Amárico", "amharic amarico am"),
    AR("ar", "العربية", "AR", "Árabe", "arabic arabe ar"),
    PT("pt", "Português", "PT", "Portugués", "portuguese portugues pt"),
    FR("fr", "Français", "FR", "Francés", "french frances fr"),
    DE("de", "Deutsch", "DE", "Alemán", "german aleman deutsch de"),
    ID("id", "Indonesia", "ID", "Indonesio", "indonesian indonesio id bahasa"),
    MS("ms", "Melayu", "MS", "Malayo", "malay malayo melayu ms"),
    TR("tr", "Türkçe", "TR", "Turco", "turkish turco turkce tr"),
    VI("vi", "Tiếng Việt", "VI", "Vietnamita", "vietnamese vietnamita tieng viet vi"),
    HI("hi", "हिन्दी", "HI", "Hindi", "hindi hi"),
    JA("ja", "日本語", "JA", "Japonés", "japanese japones nihongo ja");

    companion object {
        fun fromCode(raw: String?): MgLang {
            val clean = raw.orEmpty().trim().lowercase(Locale.ROOT).substringBefore('-').substringBefore('_')
            val canon = if (clean == "in") "id" else clean
            return entries.firstOrNull { it.code == canon } ?: ES
        }
    }
}

val LocalAppLang = compositionLocalOf { MgLang.ES }

object MgI18n {
    private const val PREF_FILE = "emg_prefs"
    private const val KEY_LANG = "emg_lang"

    @Volatile
    var activeMode: String = "auto"
        private set

    @Volatile
    var activeLang: MgLang = MgLang.ES
        private set

    fun resolveSystemLang(context: Context? = null): MgLang {
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val sysList = Resources.getSystem().configuration.locales
                for (i in 0 until sysList.size()) sysList[i]?.let(::add)
                context?.resources?.configuration?.locales?.let { ctxList ->
                    for (i in 0 until ctxList.size()) ctxList[i]?.let(::add)
                }
                val defList = LocaleList.getDefault()
                for (i in 0 until defList.size()) defList[i]?.let(::add)
            } else {
                @Suppress("DEPRECATION")
                Resources.getSystem().configuration.locale?.let(::add)
                @Suppress("DEPRECATION")
                context?.resources?.configuration?.locale?.let(::add)
            }
            add(Locale.getDefault())
        }
        for (loc in candidates) {
            val raw = loc.language.orEmpty().trim().lowercase(Locale.ROOT).substringBefore('-').substringBefore('_')
            val canon = if (raw == "in") "id" else raw
            val matched = MgLang.entries.firstOrNull { it.code == canon }
            if (matched != null) return matched
        }
        return MgLang.ES
    }

    fun normalizeMode(raw: String?): String {
        val clean = raw.orEmpty().trim().lowercase(Locale.ROOT)
        if (clean.isEmpty() || clean == "auto" || clean == "sistema" || clean == "system") return "auto"
        val base = clean.substringBefore('-').substringBefore('_')
        val canon = if (base == "in") "id" else base
        return if (MgLang.entries.any { it.code == canon }) canon else "auto"
    }

    fun resolveEffectiveLang(mode: String, context: Context? = null): MgLang {
        val norm = normalizeMode(mode)
        return if (norm == "auto") resolveSystemLang(context) else MgLang.fromCode(norm)
    }

    fun syncFromPrefs(context: Context): MgLang {
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        val mode = normalizeMode(prefs.getString(KEY_LANG, "auto"))
        val lang = resolveEffectiveLang(mode, context)
        activeMode = mode
        activeLang = lang
        return lang
    }

    fun getSavedMode(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        return normalizeMode(prefs.getString(KEY_LANG, "auto"))
    }

    fun setLanguageMode(context: Context, mode: String): MgLang {
        val norm = normalizeMode(mode)
        context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG, norm)
            .apply()
        val lang = resolveEffectiveLang(norm, context)
        activeMode = norm
        activeLang = lang
        return lang
    }

    fun translate(lang: MgLang, esText: String): String {
        if (lang == MgLang.ES || esText.isEmpty()) return esText
        val table = AppI18nData.tableFor(lang) ?: return esText
        return table[esText] ?: esText
    }

    fun format(lang: MgLang, esTemplate: String, vararg args: Any?): String {
        val pat = translate(lang, esTemplate)
        return runCatching {
            String.format(Locale.forLanguageTag(lang.code), pat, *args)
        }.getOrElse { pat }
    }

    fun trCtx(esText: String, lang: MgLang = activeLang): String = translate(lang, esText)

    fun trfCtx(esTemplate: String, vararg args: Any?): String = format(activeLang, esTemplate, *args)

    fun trMinerStateBadge(online: Boolean, esSleep: Boolean, lang: MgLang = activeLang): String = when {
        !online -> translate(lang, "Fuera de línea")
        esSleep -> translate(lang, "Reposo")
        else -> translate(lang, "En línea")
    }

    fun trOnCountBadge(onlineCount: Int, totalCount: Int, lang: MgLang = activeLang): String {
        val suffix = translate(lang, "Act.")
        return "$onlineCount/$totalCount $suffix"
    }

    fun trShortOff(lang: MgLang = activeLang): String = translate(lang, "Apag.")

    fun trPoolStatus(rawStatus: String?, lang: MgLang = activeLang): String {
        val clean = rawStatus.orEmpty().trim()
        val low = clean.lowercase(Locale.ROOT)
        return when {
            low == "alive" || low == "active" || low == "en línea" || low == "activa" -> translate(lang, "Activa")
            low == "dead" || low == "inactive" || low == "inactiva" || low == "off" || low.isEmpty() -> translate(lang, "Inactiva")
            low == "disabled" || low == "deshabilitada" -> translate(lang, "Deshabilitada")
            else -> clean
        }
    }

    fun trOtaJobState(rawState: String?, lang: MgLang = activeLang): String {
        val low = rawState.orEmpty().trim().lowercase(Locale.ROOT)
        return when (low) {
            "completado", "ok", "done", "success" -> translate(lang, "Completado")
            "en_progreso", "running", "in_progress" -> translate(lang, "En progreso")
            "pendiente", "pending", "queued" -> translate(lang, "Pendiente")
            "error", "failed" -> translate(lang, "Error")
            else -> rawState.orEmpty()
        }
    }

    fun trPlanName(rawPlan: String?, lang: MgLang = activeLang): String {
        val clean = rawPlan.orEmpty().trim()
        return when (clean.lowercase(Locale.ROOT)) {
            "", "gratis", "free", "base" -> translate(lang, "Gratis")
            "prueba pro", "trial" -> translate(lang, "Prueba Pro")
            "inicio", "starter" -> translate(lang, "Inicio")
            "pro" -> "Pro"
            "personalizado", "custom" -> translate(lang, "Personalizado")
            "empresarial", "enterprise" -> translate(lang, "Empresarial")
            "flota" -> translate(lang, "Flota")
            else -> translate(lang, clean)
        }
    }

    fun trApiUptime(raw: String?, lang: MgLang = activeLang): String {
        val s = raw.orEmpty().trim()
        if (s.isEmpty()) return translate(lang, "En línea")
        val low = s.lowercase(Locale.ROOT)
        return when {
            low == "modo reposo" || low == "sleep" -> translate(lang, "Modo Reposo")
            low == "en línea" || low == "online" -> translate(lang, "En línea")
            low == "desconectado" || low == "offline" -> translate(lang, "Desconectado")
            low == "sin conexión" -> translate(lang, "Sin conexión")
            low.startsWith("hace ") && low.endsWith("m") -> {
                val mins = s.removePrefix("Hace ").removeSuffix("m").trim()
                format(lang, "Hace %1\$sm", mins)
            }
            low.contains("api 4028 colgada") -> {
                if (low.contains("web")) translate(lang, "API 4028 pausada (Web activa)")
                else translate(lang, "API 4028 pausada")
            }
            else -> s
        }
    }

    fun trCoolingText(raw: String?, lang: MgLang = activeLang): String {
        val s = raw.orEmpty().trim()
        if (s.isEmpty()) return s
        return when {
            s == "Auto / Normal" -> translate(lang, "Automático / Normal")
            s == "Auto / Silencioso" -> translate(lang, "Automático / Silencioso")
            s.contains("Refrigeración Líquida Activa") -> translate(lang, "💧 Hydro (Refrigeración Líquida Activa)")
            s.contains("API 4028 colgada") -> translate(lang, "💧 Hydro (API 4028 pausada)")
            s.startsWith("💧 Hydro (Entrada ") && s.contains(" / Salida ") -> {
                s.replace("Entrada ", "${translate(lang, "Entrada")} ")
                    .replace("Salida ", "${translate(lang, "Salida")} ")
            }
            else -> s
        }
    }

    fun trNetStatusText(raw: String?, lang: MgLang = activeLang): String {
        val s = raw.orEmpty().trim()
        return when (s) {
            "", "Sin red LAN" -> translate(lang, "Sin red LAN")
            "Ethernet", "Wi-Fi", "LAN" -> s
            else -> translate(lang, s)
        }
    }
}

@Composable
fun tr(esText: String): String = MgI18n.translate(LocalAppLang.current, esText)

@Composable
fun trf(esTemplate: String, vararg args: Any?): String =
    MgI18n.format(LocalAppLang.current, esTemplate, *args)

fun mTr(esText: String): String = MgI18n.trCtx(esText)

fun mTrf(esTemplate: String, vararg args: Any?): String = MgI18n.trfCtx(esTemplate, *args)
