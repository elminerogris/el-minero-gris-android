package com.elminerogris.agente

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale

@Composable
fun AlertasWatchdogNativeScreen(
    palette: MgPalette,
    apiKey: String,
    initialAlertas: List<AlertaEventoItem>,
    onUnauthorized: () -> Unit,
    onShowToast: (String) -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) } // 0=Eventos, 1=Watchdog & Prot, 2=Telegram & Pico
    var loading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var testingTg by remember { mutableStateOf(false) }
    var config by remember { mutableStateOf(AlertasConfigData()) }
    var alertas by remember(initialAlertas) { mutableStateOf(initialAlertas) }
    var tempLimTxt by remember { mutableStateOf("85") }
    val scope = rememberCoroutineScope()

    fun load() {
        scope.launch {
            loading = true
            val res = AppApiClient.fetchAlertas(apiKey)
            loading = false
            if (res.unauthorized) {
                onUnauthorized()
                return@launch
            }
            if (res.ok && res.data != null) {
                config = res.data.config
                tempLimTxt = res.data.config.protTempVal.toString()
                alertas = res.data.alertas
            }
        }
    }

    LaunchedEffect(apiKey) { load() }

    fun saveAll() {
        if (saving) return
        scope.launch {
            saving = true
            val res = AppApiClient.saveAlertasConfig(apiKey, config)
            saving = false
            onShowToast(if (res.ok) (res.data ?: "Guardado") else (res.errorMsg ?: "Error"))
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PageHeaderBanner(
                icon = MgIconType.SHIELD,
                title = "Alertas & Automatización",
                subtitle = "Watchdog 24/7, cortes térmicos y Telegram",
                badgeText = if (config.wdActivo || config.protActivo) "Protección ON" else "En espera",
                badgeColor = if (config.wdActivo || config.protActivo) palette.green else palette.amber,
                palette = palette,
                trailing = {
                    VectorActionPill(icon = MgIconType.REFRESH, palette = palette) { load() }
                }
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterPill("Eventos (${alertas.size})", subTab == 0, palette) { subTab = 0 }
                FilterPill("Watchdog & Térmico", subTab == 1, palette) { subTab = 1 }
                FilterPill("Telegram & Tarifa Pico", subTab == 2, palette) { subTab = 2 }
            }
        }

        if (subTab == 0) {
            if (alertas.isEmpty()) {
                item {
                    SectionCard(palette) {
                        Text(
                            text = "No hay eventos recientes registrados todavía.",
                            color = palette.textMuted,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                items(alertas, key = { "${it.id}_${it.fecha}_${it.ip}" }) { al ->
                    val badgeCol = when {
                        al.tipo.contains("TEMP", true) || al.tipo.contains("CAIDA", true) || al.tipo.contains("CUARENTENA", true) -> palette.red
                        al.tipo.contains("RESTART", true) || al.tipo.contains("WD", true) || al.tipo.contains("SLEEP", true) -> palette.amber
                        al.tipo.contains("ONLINE", true) || al.tipo.contains("NORMAL", true) -> palette.green
                        else -> palette.cyan
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.card)
                            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(badgeCol)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = al.tipo,
                                    color = badgeCol,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = al.fecha.takeLast(8),
                                    color = palette.textMuted,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Text(al.mensaje, color = palette.textMain, fontSize = 12.5.sp, lineHeight = 16.sp)
                            if (al.ip.isNotEmpty()) {
                                Text(
                                    text = "Equipo: ${al.ip} · ${al.fecha}",
                                    color = palette.textMuted,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        } else if (subTab == 1) {
            item {
                SectionCard(palette) {
                    Text("WATCHDOG INTELIGENTE 24/7", color = palette.cyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    ProSwitchRow(
                        title = "Watchdog Activo",
                        subtitle = "Reinicio automático de equipos caídos o sin hashrate",
                        checked = config.wdActivo,
                        palette = palette
                    ) { config = config.copy(wdActivo = it) }
                    ProSwitchRow(
                        title = "Reinicio por Hashrate en 0",
                        subtitle = "Reinicia si el equipo está en línea pero sin minar",
                        checked = config.wdZeroHr,
                        palette = palette
                    ) { config = config.copy(wdZeroHr = it) }
                    ProSwitchRow(
                        title = "Detectar Placa Muerta / Chips 0",
                        subtitle = "Reinicia si cae una hashboard",
                        checked = config.wdDeadBoard,
                        palette = palette
                    ) { config = config.copy(wdDeadBoard = it) }
                    ProSwitchRow(
                        title = "Protección Arranque en Frío",
                        subtitle = "Pausa/protege por debajo de ${config.wdColdTemp}°C",
                        checked = config.wdColdOn,
                        palette = palette
                    ) { config = config.copy(wdColdOn = it) }
                }
            }

            item {
                SectionCard(palette) {
                    Text("PROTECCIÓN TÉRMICA & VENTILADORES", color = palette.amber, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    ProSwitchRow(
                        title = "Protección Automática Activa",
                        subtitle = "Activa cortes de emergencia y resguardo",
                        checked = config.protActivo,
                        palette = palette
                    ) { config = config.copy(protActivo = it) }
                    ProSwitchRow(
                        title = "Corte por Temperatura Alta",
                        subtitle = "Acción al superar el límite de chip (${config.protTempVal}°C)",
                        checked = config.protTempOn,
                        palette = palette
                    ) { config = config.copy(protTempOn = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                        ProInputField(
                            modifier = Modifier.weight(1f),
                            value = tempLimTxt,
                            onValueChange = {
                                tempLimTxt = it
                                it.toIntOrNull()?.let { v ->
                                    if (v in 60..105) config = config.copy(protTempVal = v)
                                }
                            },
                            placeholder = "85",
                            label = "Máx. Chip (°C)",
                            keyboardType = KeyboardType.Number,
                            palette = palette
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterPill("Reposo", config.protTempAccion == "sleep", palette, palette.amber) {
                                config = config.copy(protTempAccion = "sleep")
                            }
                            FilterPill("Modo Low", config.protTempAccion == "profile_low", palette, palette.cyan) {
                                config = config.copy(protTempAccion = "profile_low")
                            }
                        }
                    }
                    ProSwitchRow(
                        title = "Corte por Falla de Ventilador (0 RPM)",
                        subtitle = "Suspende el equipo si un ventilador falla",
                        checked = config.protFanOn,
                        palette = palette
                    ) { config = config.copy(protFanOn = it) }
                    ProSwitchRow(
                        title = "Reanudación Automática",
                        subtitle = "Despierta el ASIC al normalizarse la temperatura",
                        checked = config.protWakeupOn,
                        palette = palette
                    ) { config = config.copy(protWakeupOn = it) }
                }
            }

            item {
                Button(
                    onClick = { saveAll() },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                ) {
                    if (saving) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text("Guardar Reglas de Protección", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            item {
                SectionCard(palette) {
                    Text("NOTIFICACIONES TELEGRAM", color = palette.cyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    ProSwitchRow(
                        title = "Alertas Telegram Activas",
                        subtitle = "Avisos instantáneos por caída, temperatura o reinicios",
                        checked = config.alertasActivas,
                        palette = palette
                    ) { config = config.copy(alertasActivas = it) }
                    ProInputField(
                        value = config.tgToken,
                        onValueChange = { config = config.copy(tgToken = it) },
                        placeholder = "123456:ABC-DEF...",
                        label = "Bot Token (BotFather)",
                        palette = palette
                    )
                    ProInputField(
                        value = config.tgChatId,
                        onValueChange = { config = config.copy(tgChatId = it) },
                        placeholder = "Ej: 987654321",
                        label = "Tu Chat ID",
                        keyboardType = KeyboardType.Number,
                        palette = palette
                    )
                    OutlinedButton(
                        onClick = {
                            if (testingTg) return@OutlinedButton
                            scope.launch {
                                testingTg = true
                                val res = AppApiClient.testTelegram(apiKey, config.tgToken, config.tgChatId)
                                testingTg = false
                                onShowToast(if (res.ok) (res.data ?: "Mensaje enviado") else (res.errorMsg ?: "Error"))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            if (testingTg) "Enviando prueba..." else "Enviar Mensaje de Prueba a Telegram",
                            color = palette.cyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            item {
                SectionCard(palette) {
                    Text("HORARIO TARIFA PICO (CURTAILMENT)", color = palette.gold, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    ProSwitchRow(
                        title = "Programación Horaria Activa",
                        subtitle = "Reduce potencia o suspende en hora punta eléctrica",
                        checked = config.curtActivo,
                        palette = palette
                    ) { config = config.copy(curtActivo = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ProInputField(
                            modifier = Modifier.weight(1f),
                            value = config.curtInicio,
                            onValueChange = { config = config.copy(curtInicio = it) },
                            placeholder = "18:00",
                            label = "Hora Inicio",
                            palette = palette
                        )
                        ProInputField(
                            modifier = Modifier.weight(1f),
                            value = config.curtFin,
                            onValueChange = { config = config.copy(curtFin = it) },
                            placeholder = "22:00",
                            label = "Hora Fin",
                            palette = palette
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterPill("Modo Bajo (Low)", config.curtAccion == "profile|low", palette, palette.cyan) {
                            config = config.copy(curtAccion = "profile|low")
                        }
                        FilterPill("Modo Reposo (Sleep)", config.curtAccion == "sleep", palette, palette.amber) {
                            config = config.copy(curtAccion = "sleep")
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = { saveAll() },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                ) {
                    if (saving) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text("Guardar Telegram y Horarios", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun CuentaAjustesModal(
    palette: MgPalette,
    isLightTheme: Boolean,
    apiKey: String,
    usuario: UsuarioInfo,
    minerosTotal: Int,
    onDismiss: () -> Unit,
    onToggleTheme: () -> Unit,
    onSaved: () -> Unit,
    onOpenWebPage: (String) -> Unit,
    onCheckUpdate: () -> Unit = {},
    onLogout: () -> Unit,
    onShowToast: (String) -> Unit
) {
    var tarifaTxt by remember(usuario.tarifaKwh) { mutableStateOf(String.format(Locale.US, "%.4f", usuario.tarifaKwh).trimEnd('0').trimEnd('.')) }
    var poolTxt by remember(usuario.comisionPool) { mutableStateOf(String.format(Locale.US, "%.2f", usuario.comisionPool).trimEnd('0').trimEnd('.')) }
    var minerUserTxt by remember(usuario.minerUser) { mutableStateOf(usuario.minerUser.ifEmpty { "root" }) }
    var minerPassTxt by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MgVectorIcon(icon = MgIconType.SETTINGS, tint = palette.cyan, size = 18.dp)
                    Text("Cuenta y Ajustes", color = palette.textMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                VectorActionPill(icon = MgIconType.CLOSE, palette = palette, onClick = onDismiss)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.well)
                        .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("@${usuario.username}", color = palette.textMain, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        StatusPillBadge(
                            text = usuario.plan,
                            color = if (usuario.esPro) palette.green else palette.cyan,
                            showDot = false
                        )
                    }
                    Text(
                        "Equipos: $minerosTotal / ${if (usuario.limiteEfectivo <= 0) "Ilimitados" else usuario.limiteEfectivo}",
                        color = palette.textMuted,
                        fontSize = 11.5.sp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.wellDeep)
                            .clickable {
                                clipboard.setText(AnnotatedString(apiKey))
                                onShowToast("API Key copiada")
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "API: ${apiKey.take(10)}••••",
                            color = palette.cyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text("Copiar", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                ProSwitchRow(
                    title = if (isLightTheme) "Tema Claro Activo" else "Tema Oscuro Activo",
                    subtitle = "Cambia la apariencia de toda la app",
                    checked = isLightTheme,
                    palette = palette
                ) { onToggleTheme() }

                Text("PARÁMETROS DE RENTABILIDAD & ASIC", color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProInputField(
                        modifier = Modifier.weight(1f),
                        value = tarifaTxt,
                        onValueChange = { tarifaTxt = it },
                        placeholder = "0.06",
                        label = "Tarifa USD/kWh",
                        keyboardType = KeyboardType.Decimal,
                        palette = palette
                    )
                    ProInputField(
                        modifier = Modifier.weight(1f),
                        value = poolTxt,
                        onValueChange = { poolTxt = it },
                        placeholder = "1.0",
                        label = "Pool Fee %",
                        keyboardType = KeyboardType.Decimal,
                        palette = palette
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProInputField(
                        modifier = Modifier.weight(1f),
                        value = minerUserTxt,
                        onValueChange = { minerUserTxt = it },
                        placeholder = "root",
                        label = "Usuario ASIC",
                        palette = palette
                    )
                    ProInputField(
                        modifier = Modifier.weight(1f),
                        value = minerPassTxt,
                        onValueChange = { minerPassTxt = it },
                        placeholder = "(sin cambio)",
                        label = "Clave ASIC",
                        isPassword = true,
                        palette = palette
                    )
                }

                Button(
                    onClick = {
                        if (saving) return@Button
                        scope.launch {
                            saving = true
                            val res = AppApiClient.saveTarifaAndSettings(
                                apiKey = apiKey,
                                tarifaKwh = tarifaTxt.replace(',', '.').toDoubleOrNull(),
                                comisionPool = poolTxt.replace(',', '.').toDoubleOrNull(),
                                minerUser = minerUserTxt.trim(),
                                minerPass = minerPassTxt.trim()
                            )
                            saving = false
                            onShowToast(if (res.ok) (res.data ?: "Guardado") else (res.errorMsg ?: "Error"))
                            if (res.ok) onSaved()
                        }
                    },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                ) {
                    Text(if (saving) "Guardando..." else "Guardar Ajustes", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(palette.blue.copy(alpha = 0.14f))
                        .border(1.dp, palette.blue.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
                        .clickable {
                            onDismiss()
                            onCheckUpdate()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Buscar actualizaciones (v${BuildConfig.VERSION_NAME})",
                        color = palette.cyan,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    MgVectorIcon(icon = MgIconType.REFRESH, tint = palette.cyan, size = 15.dp)
                }

                Text("MÓDULOS WEB AVANZADOS", color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                val itemsWeb = buildList {
                    if (!BuildConfig.ES_GOOGLE_PLAY) add("Plan Pro y Facturación" to "/plan")
                    add("Racks y Posiciones" to "/racks")
                    add("Enlaces de Hosting" to "/hosting")
                    add("Firmware OTA" to "/firmware")
                    add("Técnicos y Permisos" to "/tecnicos")
                    add("Dispositivos Seguros y 2FA" to "/ajustes")
                    if (usuario.username.equals("Admin", ignoreCase = true)) add("Panel Administrador" to "/admin")
                    add("Política de Privacidad" to "/privacidad")
                    add("Términos de Uso" to "/terminos")
                }
                itemsWeb.forEach { (titulo, ruta) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(palette.well)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(9.dp))
                            .clickable {
                                onDismiss()
                                onOpenWebPage(ruta)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(titulo, color = palette.textMain, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        MgVectorIcon(icon = MgIconType.CHEVRON_RIGHT, tint = palette.cyan, size = 15.dp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onLogout()
            }) {
                Text("Cerrar sesión", color = palette.red, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = palette.textMuted)
            }
        }
    )
}

@Composable
fun SmartScannerModal(
    palette: MgPalette,
    apiKey: String,
    granjas: List<GranjaItem>,
    initialFarmId: String = "",
    onDismiss: () -> Unit,
    onAdded: () -> Unit,
    onShowToast: (String) -> Unit
) {
    var scanning by remember { mutableStateOf(false) }
    var scanProgress by remember { mutableFloatStateOf(0f) }
    var scanStatusTxt by remember { mutableStateOf("") }
    var loadingInitial by remember { mutableStateOf(true) }
    var busyKey by remember { mutableStateOf("") }
    var scanData by remember { mutableStateOf<ScannerScreenData?>(null) }
    var selectedFarmId by remember { mutableStateOf(initialFarmId) }
    var filterMode by remember { mutableStateOf("all") } // all | pending | added | auth_err
    var searchQuery by remember { mutableStateOf("") }

    val customNombres = remember { mutableStateMapOf<String, String>() }
    val credUsers = remember { mutableStateMapOf<String, String>() }
    val credPasses = remember { mutableStateMapOf<String, String>() }
    val authErrMap = remember { mutableStateMapOf<String, String>() }
    val credOkMap = remember { mutableStateMapOf<String, Boolean>() }
    val ledBlinkSet = remember { mutableStateMapOf<String, Boolean>() }
    val collapsedGroups = remember { mutableStateMapOf<String, Boolean>() }
    val scope = rememberCoroutineScope()

    fun itemKey(m: ScannerMinerItem): String = "${m.agentId.ifEmpty { "default" }}|${m.farmId}|${m.ip}"

    suspend fun refreshResults(silent: Boolean = false) {
        if (!silent) loadingInitial = true
        val res = AppApiClient.fetchScanResultsFull(apiKey, selectedFarmId)
        loadingInitial = false
        if (res.ok && res.data != null) {
            scanData = res.data
            res.data.descubiertos.forEach { d ->
                val k = itemKey(d)
                if (!customNombres.containsKey(k)) customNombres[k] = d.nombre
                if (!credUsers.containsKey(k)) credUsers[k] = d.credUser.ifEmpty { "root" }
                if (!credPasses.containsKey(k)) credPasses[k] = d.credPass.ifEmpty { "root" }
            }
        } else if (!silent && res.errorMsg != null) {
            onShowToast(res.errorMsg)
        }
    }

    LaunchedEffect(selectedFarmId) {
        refreshResults(silent = false)
    }

    val allDesc = scanData?.descubiertos ?: emptyList()
    val asicsTotal = allDesc.count { it.esAsic }
    val addedTotal = allDesc.count { it.esAsic && it.yaAgregado }
    val pendingTotal = allDesc.count { it.esAsic && !it.yaAgregado }
    val authErrTotal = allDesc.count { authErrMap.containsKey(itemKey(it)) }

    fun buildAddPayload(m: ScannerMinerItem): JSONObject {
        val k = itemKey(m)
        return JSONObject()
            .put("ip", m.ip)
            .put("farm_id", m.farmId.ifEmpty { selectedFarmId })
            .put("agent_id", m.agentId.ifEmpty { "default" })
            .put("nombre", (customNombres[k] ?: m.nombre).trim())
            .put("usuario", (credUsers[k] ?: m.credUser).ifEmpty { "root" }.trim())
            .put("password", (credPasses[k] ?: m.credPass).trim())
    }

    fun handleAddOne(m: ScannerMinerItem) {
        val k = itemKey(m)
        if (busyKey.isNotEmpty()) return
        scope.launch {
            busyKey = k
            val res = AppApiClient.addScannedItems(apiKey, listOf(buildAddPayload(m)))
            busyKey = ""
            if (res.ok && res.data != null) {
                val j = res.data
                val failedAuth = j.optJSONArray("auth_failed")
                if (failedAuth != null && failedAuth.length() > 0) {
                    authErrMap[k] = "Clave incorrecta"
                    credOkMap.remove(k)
                    onShowToast("Clave incorrecta en ${m.ip}. Edita usuario/clave abajo y reintenta.")
                } else {
                    authErrMap.remove(k)
                    credOkMap[k] = true
                    onShowToast(j.optString("msg", "Minero ${m.ip} agregado"))
                    refreshResults(silent = true)
                    onAdded()
                }
            } else {
                val err = res.errorMsg ?: "No se pudo agregar ${m.ip}"
                if (err.contains("401") || err.contains("incorrecta", ignoreCase = true) || err.contains("contraseña", ignoreCase = true)) {
                    authErrMap[k] = "Clave incorrecta"
                    credOkMap.remove(k)
                }
                onShowToast(err)
            }
        }
    }

    fun handleRemoveOne(m: ScannerMinerItem) {
        val k = itemKey(m)
        if (busyKey.isNotEmpty()) return
        scope.launch {
            busyKey = k
            val delObj = JSONObject()
                .put("ip", m.ip)
                .put("farm_id", m.farmId)
                .put("agent_id", m.agentId)
            val res = AppApiClient.addScannedItems(apiKey, items = emptyList(), eliminarItems = listOf(delObj))
            busyKey = ""
            if (res.ok) {
                onShowToast("Minero ${m.ip} quitado del panel")
                refreshResults(silent = true)
                onAdded()
            } else {
                onShowToast(res.errorMsg ?: "Error quitando ${m.ip}")
            }
        }
    }

    fun handleAddBatch(targetList: List<ScannerMinerItem>, tag: String) {
        if (targetList.isEmpty() || busyKey.isNotEmpty()) return
        scope.launch {
            busyKey = tag
            val payloads = targetList.map { buildAddPayload(it) }
            val res = AppApiClient.addScannedItems(apiKey, payloads)
            busyKey = ""
            if (res.ok && res.data != null) {
                val j = res.data
                val failedAuth = j.optJSONArray("auth_failed")
                if (failedAuth != null) {
                    for (idx in 0 until failedAuth.length()) {
                        val f = failedAuth.optJSONObject(idx) ?: continue
                        val match = targetList.firstOrNull {
                            it.ip == f.optString("ip") &&
                                (f.optString("agent_id").isEmpty() || it.agentId == f.optString("agent_id"))
                        }
                        if (match != null) {
                            authErrMap[itemKey(match)] = "Clave incorrecta"
                            credOkMap.remove(itemKey(match))
                        }
                    }
                }
                onShowToast(j.optString("msg", "Operación completada"))
                refreshResults(silent = true)
                onAdded()
            } else {
                onShowToast(res.errorMsg ?: "Error agregando lote")
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(16.dp),
            color = palette.bg,
            border = androidx.compose.foundation.BorderStroke(1.dp, palette.border)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header estilo Web Pro
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(palette.card, palette.blue.copy(alpha = 0.10f), palette.card)
                            )
                        )
                        .border(1.dp, palette.border)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(palette.cyan.copy(alpha = 0.14f))
                                    .border(1.dp, palette.cyan.copy(alpha = 0.35f), RoundedCornerShape(9.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                MgVectorIcon(MgIconType.RADAR, tint = palette.cyan, size = 18.dp)
                            }
                            Column {
                                Text(
                                    "Escáner de ASICs en Red",
                                    color = palette.textMain,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                val activosCnt = scanData?.activosCount ?: 0
                                val limiteCnt = scanData?.limite ?: 5000
                                Text(
                                    "Capacidad: $activosCnt / $limiteCnt mineros",
                                    color = palette.green,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.well)
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✕", color = palette.textMuted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    val farmChoices = granjas.ifEmpty { scanData?.granjas ?: emptyList() }
                    if (farmChoices.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterPill("Todas las Granjas", selectedFarmId.isEmpty(), palette, palette.cyan) {
                                selectedFarmId = ""
                            }
                            farmChoices.forEach { g ->
                                FilterPill(g.nombre, selectedFarmId == g.farmId, palette, palette.blue) {
                                    selectedFarmId = g.farmId
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (scanning) return@Button
                                scope.launch {
                                    scanning = true
                                    scanProgress = 0.15f
                                    scanStatusTxt = "Enviando señal radar al agente LAN..."
                                    val res = AppApiClient.startLanScan(apiKey, selectedFarmId)
                                    if (!res.ok) {
                                        scanning = false
                                        scanProgress = 0f
                                        onShowToast(res.errorMsg ?: "Error iniciando escaneo")
                                        return@launch
                                    }
                                    onShowToast(res.data ?: "Escaneo iniciado")
                                    for (step in 1..4) {
                                        delay(2200L)
                                        scanProgress = 0.25f + (step * 0.18f)
                                        scanStatusTxt = "Analizando IPs, CGMiner/BMMiner y HTTP... (${(scanProgress * 100).toInt()}%)"
                                        refreshResults(silent = true)
                                    }
                                    scanProgress = 1f
                                    scanStatusTxt = "Escaneo completado"
                                    delay(500L)
                                    scanning = false
                                    scanProgress = 0f
                                }
                            },
                            enabled = !scanning,
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = RoundedCornerShape(9.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.blue),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            if (scanning) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Escaneando...", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            } else {
                                MgVectorIcon(MgIconType.RADAR, tint = Color.White, size = 15.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Escanear Red Ahora", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        val pendAllList = allDesc.filter { it.esAsic && !it.yaAgregado }
                        if (pendAllList.isNotEmpty()) {
                            Button(
                                onClick = { handleAddBatch(pendAllList, "ADD_ALL") },
                                enabled = busyKey.isEmpty(),
                                modifier = Modifier.height(40.dp),
                                shape = RoundedCornerShape(9.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.green),
                                contentPadding = PaddingValues(horizontal = 12.dp)
                            ) {
                                Text(
                                    if (busyKey == "ADD_ALL") "..." else "+ Todos (${pendAllList.size})",
                                    color = Color(0xFF062814),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    if (scanning || scanProgress > 0f) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                progress = { scanProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
                                color = palette.cyan,
                                trackColor = palette.well
                            )
                            Text(scanStatusTxt, color = palette.cyan, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Cuerpo Scrollable
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 3 KPIs clicables iguales a la web
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            ScannerKpiCard(
                                title = "ASICs Detectados",
                                value = asicsTotal.toString(),
                                color = Color(0xFF38BDF8),
                                icon = MgIconType.MINERS,
                                selected = filterMode == "all",
                                palette = palette,
                                modifier = Modifier.weight(1f),
                                onClick = { filterMode = "all" }
                            )
                            ScannerKpiCard(
                                title = "Por Configurar",
                                value = pendingTotal.toString(),
                                color = Color(0xFFF59E0B),
                                icon = MgIconType.ZAP,
                                selected = filterMode == "pending",
                                palette = palette,
                                modifier = Modifier.weight(1f),
                                onClick = { filterMode = "pending" }
                            )
                            ScannerKpiCard(
                                title = "Ya Añadidos",
                                value = addedTotal.toString(),
                                color = Color(0xFF10B981),
                                icon = MgIconType.CHECK,
                                selected = filterMode == "added",
                                palette = palette,
                                modifier = Modifier.weight(1f),
                                onClick = { filterMode = "added" }
                            )
                        }
                    }

                    // Buscador + Filtros rápidos
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            ProInputField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = "Buscar por IP, modelo, MAC o nombre...",
                                palette = palette
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterPill("Todos ($asicsTotal)", filterMode == "all", palette) { filterMode = "all" }
                                FilterPill("Por agregar ($pendingTotal)", filterMode == "pending", palette, palette.amber) { filterMode = "pending" }
                                FilterPill("Añadidos ($addedTotal)", filterMode == "added", palette, palette.green) { filterMode = "added" }
                                if (authErrTotal > 0 || filterMode == "auth_err") {
                                    FilterPill("🔒 Sin acceso ($authErrTotal)", filterMode == "auth_err", palette, palette.red) { filterMode = "auth_err" }
                                }
                            }
                        }
                    }

                    if (loadingInitial && scanData == null) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = palette.cyan)
                            }
                        }
                    } else {
                        val gruposList = scanData?.grupos ?: emptyList()
                        val groupsToRender = if (gruposList.isNotEmpty()) {
                            gruposList
                        } else if (allDesc.isNotEmpty()) {
                            listOf(
                                ScannerGroupInfo(
                                    farmId = selectedFarmId.ifEmpty { "default" },
                                    farmNombre = "Red Local Detectada",
                                    onlineCount = 1,
                                    mineros = allDesc
                                )
                            )
                        } else {
                            emptyList()
                        }

                        if (groupsToRender.isEmpty() || groupsToRender.all { it.mineros.isEmpty() }) {
                            item {
                                SectionCard(palette) {
                                    Text(
                                        "No se detectaron equipos nuevos en la última ventana de escaneo",
                                        color = palette.textMain,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Verifica que tu Agente local esté encendido en la misma red WiFi/LAN de tus ASICs y presiona 'Escanear Red Ahora'.",
                                        color = palette.textMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        } else {
                            val q = searchQuery.trim().lowercase()
                            groupsToRender.forEach { g ->
                                val filteredMiners = g.mineros.filter { m ->
                                    if (!m.esAsic) return@filter false
                                    val k = itemKey(m)
                                    val passFilter = when (filterMode) {
                                        "pending" -> !m.yaAgregado
                                        "added" -> m.yaAgregado
                                        "auth_err" -> authErrMap.containsKey(k)
                                        else -> true
                                    }
                                    val passQ = q.isEmpty() ||
                                        m.ip.lowercase().contains(q) ||
                                        m.modelo.lowercase().contains(q) ||
                                        m.mac.lowercase().contains(q) ||
                                        m.nombre.lowercase().contains(q) ||
                                        g.farmNombre.lowercase().contains(q)
                                    passFilter && passQ
                                }
                                val isCollapsed = collapsedGroups[g.farmId] == true
                                val pendInGroup = filteredMiners.filter { !it.yaAgregado }
                                val authErrInGroup = filteredMiners.count { authErrMap.containsKey(itemKey(it)) }

                                item(key = "grp_card_${g.farmId}") {
                                    val tblScroll = rememberScrollState()
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(palette.card)
                                            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                                    ) {
                                        // Header azul degradado igual a .scan-group-hdr
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(Color(0x8C1E3A8A), Color(0xF50F172A))
                                                    )
                                                )
                                                .clickable { collapsedGroups[g.farmId] = !isCollapsed }
                                                .padding(horizontal = 11.dp, vertical = 9.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    if (isCollapsed) "▸" else "▾",
                                                    color = Color(0xFF93C5FD),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color(0xFF38BDF8).copy(alpha = 0.16f))
                                                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), RoundedCornerShape(6.dp)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    MgVectorIcon(MgIconType.FARMS, tint = Color(0xFF38BDF8), size = 12.dp)
                                                }
                                                Text(
                                                    g.farmNombre.ifEmpty { g.farmId },
                                                    color = Color(0xFFF8FAFC),
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Text(
                                                    "(${filteredMiners.size} ASIC)",
                                                    color = Color(0xFF94A3B8),
                                                    fontSize = 10.5.sp,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                                if (authErrInGroup > 0) {
                                                    StatusPillBadge("🔒 $authErrInGroup", palette.red, showDot = false)
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                                if (!isCollapsed) {
                                                    Text(
                                                        text = "Desliza →",
                                                        color = Color(0xFF7DD3FC),
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(999.dp))
                                                            .background(Color(0xFF38BDF8).copy(alpha = 0.14f))
                                                            .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                                                            .clickable {
                                                                scope.launch {
                                                                    tblScroll.animateScrollTo((tblScroll.value + 320).coerceAtMost(tblScroll.maxValue))
                                                                }
                                                            }
                                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                                if (pendInGroup.isNotEmpty()) {
                                                    Text(
                                                        text = "+ Nuevos (${pendInGroup.size})",
                                                        color = Color(0xFF34D399),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(Color(0xFF10B981).copy(alpha = 0.18f))
                                                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.48f), RoundedCornerShape(6.dp))
                                                            .clickable { handleAddBatch(pendInGroup, "GRP_${g.farmId}") }
                                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }

                                        if (!isCollapsed) {
                                            // Tabla horizontal idéntica a _escaner_red.html (.scan-table-responsive)
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(tblScroll)
                                            ) {
                                                // Cabecera de tabla
                                                Row(
                                                    modifier = Modifier
                                                        .background(Color(0xFF0F172A))
                                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("EQUIPO / MODELO", color = Color(0xFF94A3B8), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(142.dp))
                                                    Text("IP", color = Color(0xFF94A3B8), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(108.dp))
                                                    Text("ID", color = Color(0xFF94A3B8), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(96.dp))
                                                    Text("USUARIO / CONTRASEÑA", color = Color(0xFF94A3B8), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(205.dp))
                                                    Text("ACCIONES", color = Color(0xFF94A3B8), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(156.dp))
                                                }
                                                Box(modifier = Modifier.width(707.dp).height(1.dp).background(Color(0x14FFFFFF)))

                                                if (filteredMiners.isEmpty()) {
                                                    Text(
                                                        "Sin ASICs detectados en esta red.",
                                                        color = Color(0xFF94A3B8),
                                                        fontSize = 11.5.sp,
                                                        modifier = Modifier.padding(14.dp)
                                                    )
                                                } else {
                                                    filteredMiners.forEachIndexed { rIdx, m ->
                                                        val k = itemKey(m)
                                                        val currNom = customNombres[k] ?: m.nombre
                                                        val currUser = credUsers[k] ?: m.credUser.ifEmpty { "root" }
                                                        val currPass = credPasses[k] ?: m.credPass.ifEmpty { "root" }
                                                        val authErr = authErrMap[k]
                                                        val isLedOn = ledBlinkSet[k] == true
                                                        val isBusy = busyKey == k
                                                        val isTestingCred = busyKey == "TEST_$k"

                                                        val rowBg = when {
                                                            authErr != null -> Color(0x21EF4444)
                                                            rIdx % 2 == 1 -> palette.well.copy(alpha = 0.4f)
                                                            else -> Color.Transparent
                                                        }

                                                        Row(
                                                            modifier = Modifier
                                                                .background(rowBg)
                                                                .then(
                                                                    if (authErr != null) Modifier.border(1.dp, Color(0x47EF4444))
                                                                    else Modifier
                                                                )
                                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            // Col 1: Equipo / Modelo + Auth Badge
                                                            Column(modifier = Modifier.width(142.dp).padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                                    MgVectorIcon(
                                                                        MgIconType.CHIP,
                                                                        tint = if (authErr != null) Color(0xFFF87171) else Color(0xFF10B981),
                                                                        size = 14.dp
                                                                    )
                                                                    Text(
                                                                        m.modelo.ifEmpty { "ASIC Miner" },
                                                                        color = if (authErr != null) Color(0xFFFECACA) else palette.textMain,
                                                                        fontSize = 11.5.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                                Text(
                                                                    "${String.format(Locale.US, "%.1f", m.hashrate)} TH · ${m.tempMax}°C",
                                                                    color = palette.textMuted,
                                                                    fontSize = 9.5.sp,
                                                                    fontFamily = FontFamily.Monospace
                                                                )
                                                                if (authErr != null) {
                                                                    Text(
                                                                        "🔒 $authErr",
                                                                        color = Color(0xFFFECACA),
                                                                        fontSize = 9.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        modifier = Modifier
                                                                            .clip(RoundedCornerShape(4.dp))
                                                                            .background(Color(0x38EF4444))
                                                                            .border(1.dp, Color(0x85F87171), RoundedCornerShape(4.dp))
                                                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                                                    )
                                                                }
                                                            }

                                                            // Col 2: IP Box
                                                            Box(modifier = Modifier.width(108.dp).padding(end = 6.dp)) {
                                                                Text(
                                                                    m.ip,
                                                                    color = if (authErr != null) Color(0xFFFCA5A5) else Color(0xFF38BDF8),
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    fontFamily = FontFamily.Monospace,
                                                                    modifier = Modifier
                                                                        .clip(RoundedCornerShape(5.dp))
                                                                        .background(palette.wellDeep)
                                                                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(5.dp))
                                                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                                                )
                                                            }

                                                            // Col 3: ID editable inline (max 15 chars)
                                                            Box(modifier = Modifier.width(96.dp).padding(end = 6.dp)) {
                                                                ScanCompactField(
                                                                    value = currNom,
                                                                    onValueChange = { customNombres[k] = it.take(15) },
                                                                    placeholder = "ID",
                                                                    palette = palette
                                                                )
                                                            }

                                                            // Col 4: Usuario + Contraseña + Probar inline
                                                            Row(
                                                                modifier = Modifier.width(205.dp).padding(end = 6.dp),
                                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                ScanCompactField(
                                                                    value = currUser,
                                                                    onValueChange = {
                                                                        credUsers[k] = it.take(40)
                                                                        authErrMap.remove(k)
                                                                        credOkMap.remove(k)
                                                                    },
                                                                    placeholder = "root",
                                                                    palette = palette,
                                                                    modifier = Modifier.weight(0.85f)
                                                                )
                                                                ScanCompactField(
                                                                    value = currPass,
                                                                    onValueChange = {
                                                                        credPasses[k] = it.take(80)
                                                                        authErrMap.remove(k)
                                                                        credOkMap.remove(k)
                                                                    },
                                                                    placeholder = "root",
                                                                    palette = palette,
                                                                    isError = authErr != null,
                                                                    modifier = Modifier.weight(1f)
                                                                )
                                                                Text(
                                                                    text = if (isTestingCred) "..." else if (credOkMap[k] == true) "✓" else "Probar",
                                                                    color = if (credOkMap[k] == true) palette.green else if (authErr != null) Color(0xFFFCA5A5) else palette.cyan,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    modifier = Modifier
                                                                        .clip(RoundedCornerShape(6.dp))
                                                                        .background(palette.wellDeep)
                                                                        .border(
                                                                            1.dp,
                                                                            if (credOkMap[k] == true) palette.green else if (authErr != null) palette.red else palette.border,
                                                                            RoundedCornerShape(6.dp)
                                                                        )
                                                                        .clickable(enabled = !isTestingCred) {
                                                                            if (busyKey.isNotEmpty()) return@clickable
                                                                            scope.launch {
                                                                                busyKey = "TEST_$k"
                                                                                val tr = AppApiClient.testScannerCredentials(
                                                                                    apiKey, m.ip, m.farmId, m.agentId, currUser, currPass
                                                                                )
                                                                                busyKey = ""
                                                                                if (tr.ok) {
                                                                                    authErrMap.remove(k)
                                                                                    credOkMap[k] = true
                                                                                    onShowToast(tr.data ?: "Acceso correcto en ${m.ip}")
                                                                                } else {
                                                                                    authErrMap[k] = tr.errorMsg ?: "Clave incorrecta"
                                                                                    credOkMap.remove(k)
                                                                                    onShowToast(tr.errorMsg ?: "Clave incorrecta para ${m.ip}")
                                                                                }
                                                                            }
                                                                        }
                                                                        .padding(horizontal = 6.dp, vertical = 5.dp)
                                                                )
                                                            }

                                                            // Col 5: LED + Agregar / Añadido
                                                            Row(
                                                                modifier = Modifier.width(156.dp),
                                                                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Text(
                                                                    text = if (isLedOn) "💡 ON" else "💡 LED",
                                                                    color = if (isLedOn) Color(0xFF38BDF8) else palette.textMain,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    modifier = Modifier
                                                                        .clip(RoundedCornerShape(6.dp))
                                                                        .background(if (isLedOn) Color(0x2438BDF8) else palette.wellDeep)
                                                                        .border(1.dp, if (isLedOn) Color(0xFF38BDF8) else palette.border, RoundedCornerShape(6.dp))
                                                                        .clickable {
                                                                            val nextLed = !isLedOn
                                                                            ledBlinkSet[k] = nextLed
                                                                            scope.launch {
                                                                                val br = AppApiClient.blinkScannedMiner(apiKey, m.ip, m.agentId, nextLed)
                                                                                onShowToast(
                                                                                    if (br.ok) (if (nextLed) "LED activado en ${m.ip}" else "LED apagado en ${m.ip}")
                                                                                    else (br.errorMsg ?: "Error LED")
                                                                                )
                                                                            }
                                                                        }
                                                                        .padding(horizontal = 7.dp, vertical = 6.dp)
                                                                )

                                                                if (m.yaAgregado) {
                                                                    Text(
                                                                        text = if (isBusy) "..." else "✓ Añadido",
                                                                        color = Color(0xFF34D399),
                                                                        fontSize = 10.5.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        modifier = Modifier
                                                                            .clip(RoundedCornerShape(6.dp))
                                                                            .background(Color(0x2110B981))
                                                                            .border(1.dp, Color(0x8010B981), RoundedCornerShape(6.dp))
                                                                            .clickable(enabled = !isBusy) { handleRemoveOne(m) }
                                                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                                                    )
                                                                } else {
                                                                    Text(
                                                                        text = if (isBusy) "..." else "+ Agregar",
                                                                        color = Color(0xFF062814),
                                                                        fontSize = 10.5.sp,
                                                                        fontWeight = FontWeight.ExtraBold,
                                                                        modifier = Modifier
                                                                            .clip(RoundedCornerShape(6.dp))
                                                                            .background(Color(0xFF10B981))
                                                                            .clickable(enabled = !isBusy) { handleAddOne(m) }
                                                                            .padding(horizontal = 9.dp, vertical = 6.dp)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                        if (rIdx < filteredMiners.lastIndex) {
                                                            Box(modifier = Modifier.width(707.dp).height(1.dp).background(Color(0x0DFFFFFF)))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanCompactField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: MgPalette,
    modifier: Modifier = Modifier,
    isError: Boolean = false
) {
    Box(
        modifier = modifier
            .height(29.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.wellDeep)
            .border(1.dp, if (isError) palette.red else palette.borderSubtle, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = palette.textMuted.copy(alpha = 0.7f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = palette.textMain,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium
            ),
            cursorBrush = SolidColor(palette.cyan),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ScannerKpiCard(
    title: String,
    value: String,
    color: Color,
    icon: MgIconType,
    selected: Boolean,
    palette: MgPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.card)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) Color(0xA638BDF8) else palette.border,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(value, color = color, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(color.copy(alpha = 0.14f))
                    .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center
            ) {
                MgVectorIcon(icon = icon, tint = color, size = 13.dp)
            }
        }
        Text(title, color = palette.textMuted, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun FarmPoolsWebModal(
    palette: MgPalette,
    apiKey: String,
    farm: GranjaItem,
    farmMiners: List<MineroItem>,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onUnauthorized: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val presets = remember {
        listOf(
            Triple("viabtc", "ViaBTC", listOf("stratum+tcp://btc.viabtc.io:3333", "stratum+tcp://btc.viabtc.io:443", "stratum+tcp://btc.viabtc.io:25")),
            Triple("braiins", "Braiins", listOf("stratum+tcp://stratum.braiins.com:3333", "stratum+tcp://stratum.braiins.com:443", "stratum+tcp://stratum.braiins.com:80")),
            Triple("f2pool", "F2Pool", listOf("stratum+tcp://btc.f2pool.com:3333", "stratum+tcp://btc.f2pool.com:13333", "stratum+tcp://btc.f2pool.com:25")),
            Triple("nicehash", "NiceHash", listOf("stratum+tcp://sha256asicboost.auto.nicehash.com:9200", "stratum+tcp://sha256.auto.nicehash.com:9200", "stratum+tcp://sha256.eu.nicehash.com:3334")),
            Triple("antpool", "AntPool", listOf("stratum+tcp://stratum.antpool.com:3333", "stratum+tcp://stratum.antpool.com:443", "stratum+tcp://stratum.antpool.com:25"))
        )
    }

    val sortedMiners = remember(farmMiners) {
        farmMiners.sortedWith { a, b ->
            val pa = a.ip.split('.').map { it.toIntOrNull() ?: 0 }
            val pb = b.ip.split('.').map { it.toIntOrNull() ?: 0 }
            for (i in 0..3) {
                val da = pa.getOrElse(i) { 0 }
                val db = pb.getOrElse(i) { 0 }
                if (da != db) return@sortedWith da - db
            }
            0
        }
    }

    fun minerKey(m: MineroItem): String = "${m.agentId}|${m.ip}"
    fun calcularWorkerFila(baseWorker: String, idxFila: Int, ip: String): String {
        val bw = baseWorker.trim()
        if (bw.isEmpty()) {
            val oct = ip.substringAfterLast('.', (idxFila + 1).toString())
            return "worker.$oct"
        }
        val m = Regex("^(.*?[._\\-\\s]?)([0-9]+)$").find(bw)
        if (m != null) {
            val pref = m.groupValues[1]
            val numStr = m.groupValues[2]
            val baseNum = numStr.toIntOrNull() ?: 1
            return "$pref${(baseNum + idxFila).toString().padStart(numStr.length, '0')}"
        }
        return "$bw.${(idxFila + 1).toString().padStart(3, '0')}"
    }

    val sample = sortedMiners.firstOrNull()
    var activePreset by remember { mutableStateOf("viabtc") }
    var s1 by remember { mutableStateOf(sample?.pool1?.takeIf { it.isNotEmpty() && it != "-" } ?: presets[0].third[0]) }
    var s2 by remember { mutableStateOf(sample?.pool2?.takeIf { it.isNotEmpty() && it != "-" } ?: presets[0].third[1]) }
    var s3 by remember { mutableStateOf(sample?.pool3?.takeIf { it.isNotEmpty() && it != "-" } ?: presets[0].third[2]) }
    var baseWorker by remember { mutableStateOf(sample?.worker1?.takeIf { it.isNotEmpty() && it != "-" } ?: "") }
    var basePass by remember { mutableStateOf("123") }
    var autoNum by remember { mutableStateOf(true) }
    var openDrawerKey by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var showConfirmSave by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val rowWorkers = remember(sortedMiners) {
        mutableStateMapOf<String, String>().apply {
            sortedMiners.forEachIndexed { idx, m ->
                val curW = m.worker1.takeIf { it.isNotEmpty() && it != "-" } ?: calcularWorkerFila(baseWorker, idx, m.ip)
                put(minerKey(m), curW)
            }
        }
    }
    val rowPasses = remember(sortedMiners) {
        mutableStateMapOf<String, String>().apply {
            sortedMiners.forEach { m -> put(minerKey(m), "123") }
        }
    }

    fun applyAutoSeq(bw: String) {
        sortedMiners.forEachIndexed { idx, m ->
            rowWorkers[minerKey(m)] = calcularWorkerFila(bw, idx, m.ip)
        }
    }

    fun execSavePools() {
        if (saving) return
        val u1 = s1.trim()
        if (u1.isEmpty()) {
            onShowToast("Ingresa la dirección de la Pool 1.")
            return
        }
        val u2 = s2.trim()
        val u3 = s3.trim()
        val orders = sortedMiners.mapNotNull { m ->
            val mk = minerKey(m)
            val w = (rowWorkers[mk] ?: "").trim()
            val p = (rowPasses[mk] ?: "123").trim().ifEmpty { "123" }
            if (w.isEmpty()) return@mapNotNull null
            val w2 = if (u2.isNotEmpty()) w else ""
            val p2 = if (u2.isNotEmpty()) p else "123"
            val w3 = if (u3.isNotEmpty()) w else ""
            val p3 = if (u3.isNotEmpty()) p else "123"
            JSONObject()
                .put("ip", m.ip)
                .put("agent_id", m.agentId)
                .put("farm_id", m.farmId)
                .put("comando", "guardar_pools|$u1|$w|$p|$u2|$w2|$p2|$u3|$w3|$p3")
        }
        if (orders.isEmpty()) {
            onShowToast("Escribe un Worker válido para los ASICs.")
            return
        }
        scope.launch {
            saving = true
            val res = AppApiClient.sendCustomPoolOrders(apiKey, orders)
            saving = false
            if (res.unauthorized) {
                onUnauthorized()
                return@launch
            }
            onShowToast(if (res.ok) (res.data ?: "Pools enviadas a ${orders.size} ASICs") else (res.errorMsg ?: "Error enviando pools"))
            if (res.ok) {
                onSaved()
            }
        }
    }

    if (showConfirmSave) {
        AlertDialog(
            onDismissRequest = { showConfirmSave = false },
            containerColor = palette.card,
            title = { Text("Aplicar Pools a Granja", color = palette.textMain, fontWeight = FontWeight.Bold) },
            text = { Text("¿Aplicar esta configuración a los ${sortedMiners.size} ASICs de '${farm.nombre}'?", color = palette.textSec, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    showConfirmSave = false
                    execSavePools()
                }) { Text("Aplicar", color = palette.green, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmSave = false }) { Text("Cancelar", color = palette.textMuted) }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.90f),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF090E17),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x5938BDF8))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header (.cp-header)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xF20F172A))
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    Brush.linearGradient(listOf(Color(0x3810B981), Color(0x2E38BDF8)))
                                )
                                .border(1.dp, Color(0x7310B981), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            MgVectorIcon(MgIconType.SLIDERS, tint = Color(0xFF34D399), size = 15.dp)
                        }
                        Text("Configurar Pools", color = Color(0xFFF8FAFC), fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                        Text(
                            farm.nombre,
                            color = Color(0xFF38BDF8),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0x1F38BDF8))
                                .border(1.dp, Color(0x5938BDF8), RoundedCornerShape(999.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF10B981))
                                .clickable(enabled = !saving) { showConfirmSave = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(if (saving) "..." else "Aplicar", color = Color(0xFF062814), fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x10FFFFFF))
                                .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(8.dp))
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✕", color = Color(0xFF94A3B8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))

                // Cuerpo scrollable (.cp-body)
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Card 1: Plantillas de Pools Rápidas + 3 Stratums
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xA60F172A))
                                .border(1.dp, Color(0x3838BDF8), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Text("★ PLANTILLAS DE POOLS RÁPIDAS", color = Color(0xFF38BDF8), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                presets.forEach { (key, label, urls) ->
                                    val isAct = activePreset == key
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (isAct) Color(0x382563EB) else Color(0xB31E293B))
                                            .border(1.dp, if (isAct) Color(0xFF38BDF8) else Color(0x1AFFFFFF), RoundedCornerShape(7.dp))
                                            .clickable {
                                                activePreset = key
                                                s1 = urls[0]
                                                s2 = urls[1]
                                                s3 = urls[2]
                                            }
                                            .padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            label,
                                            color = if (isAct) Color(0xFFE0F2FE) else Color(0xFFCBD5E1),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            listOf(
                                Triple("Pool 1", s1) { v: String -> s1 = v },
                                Triple("Pool 2", s2) { v: String -> s2 = v },
                                Triple("Pool 3", s3) { v: String -> s3 = v }
                            ).forEach { (tag, valStr, onChg) ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        tag,
                                        color = Color(0xFF94A3B8),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .width(48.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFF1E293B))
                                            .padding(vertical = 5.dp)
                                    )
                                    ScanCompactField(
                                        value = valStr,
                                        onValueChange = onChg,
                                        placeholder = if (tag == "Pool 3") "Opcional" else "stratum+tcp://...",
                                        palette = palette,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Card 2: Barra Rápida (Usuario Base + Contraseña + Auto-Numerar ON/OFF)
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x801E293B))
                                .border(1.dp, Color(0x2E38BDF8), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("👤 Usuario Base:", color = Color(0xFFCBD5E1), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(86.dp))
                                ScanCompactField(
                                    value = baseWorker,
                                    onValueChange = {
                                        baseWorker = it
                                        if (autoNum) applyAutoSeq(it)
                                    },
                                    placeholder = "Ej: MiCuenta.001",
                                    palette = palette,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("🔒 Contraseña:", color = Color(0xFFCBD5E1), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(86.dp))
                                ScanCompactField(
                                    value = basePass,
                                    onValueChange = { np ->
                                        basePass = np
                                        if (autoNum) {
                                            sortedMiners.forEach { m -> rowPasses[minerKey(m)] = np }
                                        }
                                    },
                                    placeholder = "123",
                                    palette = palette,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (autoNum) Color(0x2910B981) else Color(0x14FFFFFF))
                                        .border(1.dp, if (autoNum) Color(0x8010B981) else Color(0x26FFFFFF), RoundedCornerShape(7.dp))
                                        .clickable {
                                            autoNum = !autoNum
                                            if (autoNum) applyAutoSeq(baseWorker)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (autoNum) Color(0xFF10B981) else Color(0xFF64748B))
                                    )
                                    Text(
                                        if (autoNum) "Auto-Num: ON" else "Auto-Num: OFF",
                                        color = if (autoNum) Color(0xFF34D399) else Color(0xFF94A3B8),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Card 3: Tabla de ASICs (Ver | ASIC / IP | Worker | Contraseña) + Drawer 3 pools
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xA60F172A))
                                .border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(10.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF161F33))
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Ver", color = Color(0xFF94A3B8), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(26.dp))
                                Text("ASIC / IP", color = Color(0xFF94A3B8), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.05f))
                                Text("Worker", color = Color(0xFF94A3B8), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.25f).padding(start = 4.dp))
                                Text("Pass", color = Color(0xFF94A3B8), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.65f).padding(start = 4.dp))
                            }
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))

                            sortedMiners.forEach { m ->
                                val mk = minerKey(m)
                                val isOpen = openDrawerKey == mk
                                val wCur = rowWorkers[mk] ?: ""
                                val pCur = rowPasses[mk] ?: "123"

                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (isOpen) Color(0x1438BDF8) else Color.Transparent)
                                            .padding(horizontal = 8.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(26.dp)
                                                .height(26.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(Color(0x1438BDF8))
                                                .clickable { openDrawerKey = if (isOpen) null else mk },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(if (isOpen) "▾" else "▸", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Column(modifier = Modifier.weight(1.05f).padding(start = 4.dp)) {
                                            Text(m.nombre, color = Color(0xFFF8FAFC), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(m.ip, color = Color(0xFF38BDF8), fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                                        }
                                        ScanCompactField(
                                            value = wCur,
                                            onValueChange = { rowWorkers[mk] = it },
                                            placeholder = "worker",
                                            palette = palette,
                                            modifier = Modifier.weight(1.25f).padding(start = 4.dp)
                                        )
                                        ScanCompactField(
                                            value = pCur,
                                            onValueChange = { rowPasses[mk] = it },
                                            placeholder = "123",
                                            palette = palette,
                                            modifier = Modifier.weight(0.65f).padding(start = 4.dp)
                                        )
                                    }

                                    if (isOpen) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color(0xFF060A11))
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text("Vista previa (Pool 1, 2 y 3):", color = Color(0xFF94A3B8), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                            listOf(1 to s1, 2 to s2, 3 to s3).forEach { (idxP, urlP) ->
                                                val hasUrl = urlP.trim().isNotEmpty()
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text(
                                                        "P$idxP: ${if (hasUrl) urlP.trim() else "-"}",
                                                        color = if (hasUrl) Color(0xFFCBD5E1) else Color(0xFF64748B),
                                                        fontSize = 9.5.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1.4f)
                                                    )
                                                    Text(
                                                        if (hasUrl) "${wCur.ifEmpty { "-" }} (${pCur.ifEmpty { "123" }})" else "-",
                                                        color = Color(0xFF34D399),
                                                        fontSize = 9.5.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                        textAlign = TextAlign.End
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color(0x0DFFFFFF)))
                                }
                            }
                        }
                    }
                }

                // Footer (.cp-footer)
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Se aplicará a ${sortedMiners.size} ASICs.",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) { Text("Cancelar", color = Color(0xFF94A3B8), fontSize = 12.sp) }
                        Button(
                            onClick = { showConfirmSave = true },
                            enabled = !saving && s1.trim().isNotEmpty(),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                if (saving) "Enviando..." else "Aplicar a la Granja",
                                color = Color(0xFF062814),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PoolsEditorModal(
    palette: MgPalette,
    title: String,
    initialPools: List<PoolInfo>,
    onDismiss: () -> Unit,
    onSave: (Map<String, String>) -> Unit
) {
    val p1Init = initialPools.getOrNull(0)
    val p2Init = initialPools.getOrNull(1)
    val p3Init = initialPools.getOrNull(2)

    var u1 by remember { mutableStateOf(p1Init?.url?.takeIf { it != "-" } ?: "") }
    var w1 by remember { mutableStateOf(p1Init?.worker?.takeIf { it != "-" } ?: "") }
    var pw1 by remember { mutableStateOf("123") }
    var u2 by remember { mutableStateOf(p2Init?.url?.takeIf { it != "-" } ?: "") }
    var w2 by remember { mutableStateOf(p2Init?.worker?.takeIf { it != "-" } ?: "") }
    var pw2 by remember { mutableStateOf("123") }
    var u3 by remember { mutableStateOf(p3Init?.url?.takeIf { it != "-" } ?: "") }
    var w3 by remember { mutableStateOf(p3Init?.worker?.takeIf { it != "-" } ?: "") }
    var pw3 by remember { mutableStateOf("123") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text(title, color = palette.textMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("POOL 1 (PRINCIPAL)", color = palette.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                ProInputField(u1, { u1 = it }, "stratum+tcp://btc.viabtc.io:3333", palette, "URL Pool 1")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProInputField(w1, { w1 = it }, "cuenta.worker", palette, "Worker 1", modifier = Modifier.weight(1.4f))
                    ProInputField(pw1, { pw1 = it }, "123", palette, "Pass 1", modifier = Modifier.weight(0.6f))
                }

                Text("POOL 2 (RESPALDO)", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                ProInputField(u2, { u2 = it }, "stratum+tcp://...", palette, "URL Pool 2")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProInputField(w2, { w2 = it }, "cuenta.worker", palette, "Worker 2", modifier = Modifier.weight(1.4f))
                    ProInputField(pw2, { pw2 = it }, "123", palette, "Pass 2", modifier = Modifier.weight(0.6f))
                }

                Text("POOL 3 (RESPALDO)", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                ProInputField(u3, { u3 = it }, "stratum+tcp://...", palette, "URL Pool 3")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProInputField(w3, { w3 = it }, "cuenta.worker", palette, "Worker 3", modifier = Modifier.weight(1.4f))
                    ProInputField(pw3, { pw3 = it }, "123", palette, "Pass 3", modifier = Modifier.weight(0.6f))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = u1.trim().isNotEmpty(),
                onClick = {
                    onSave(
                        mapOf(
                            "u1" to u1.trim(), "w1" to w1.trim(), "p1" to pw1.trim().ifEmpty { "123" },
                            "u2" to u2.trim(), "w2" to w2.trim(), "p2" to pw2.trim().ifEmpty { "123" },
                            "u3" to u3.trim(), "w3" to w3.trim(), "p3" to pw3.trim().ifEmpty { "123" }
                        )
                    )
                }
            ) {
                Text("Aplicar Pools", color = palette.blue, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = palette.textMuted) }
        }
    )
}

@Composable
fun NetworkConfigModal(
    palette: MgPalette,
    ipActual: String,
    hostnameInit: String,
    netProtoInit: String,
    gatewayInit: String,
    onDismiss: () -> Unit,
    onSave: (Map<String, String>) -> Unit
) {
    var proto by remember { mutableStateOf(if (netProtoInit.equals("DHCP", true)) "1" else "2") }
    var host by remember { mutableStateOf(hostnameInit.ifEmpty { "Antminer" }) }
    var nip by remember { mutableStateOf(ipActual) }
    var mask by remember { mutableStateOf("255.255.255.0") }
    var gw by remember { mutableStateOf(gatewayInit.ifEmpty { "192.168.0.1" }) }
    var dns by remember { mutableStateOf("8.8.8.8") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text("Configuración de Red LAN", color = palette.textMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterPill("IP Fija (Static)", proto == "2", palette, palette.cyan) { proto = "2" }
                    FilterPill("Automática (DHCP)", proto == "1", palette, palette.blue) { proto = "1" }
                }
                ProInputField(host, { host = it }, "Antminer", palette, "Hostname")
                if (proto == "2") {
                    ProInputField(nip, { nip = it }, "192.168.0.10", palette, "Dirección IPv4")
                    ProInputField(mask, { mask = it }, "255.255.255.0", palette, "Máscara de Subred")
                    ProInputField(gw, { gw = it }, "192.168.0.1", palette, "Puerta de Enlace (Router)")
                    ProInputField(dns, { dns = it }, "8.8.8.8", palette, "Servidor DNS")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    mapOf(
                        "host" to host.trim().ifEmpty { "Antminer" },
                        "proto" to proto,
                        "nip" to nip.trim().ifEmpty { ipActual },
                        "mask" to mask.trim().ifEmpty { "255.255.255.0" },
                        "gw" to gw.trim().ifEmpty { "192.168.0.1" },
                        "dns" to dns.trim().ifEmpty { "8.8.8.8" }
                    )
                )
            }) {
                Text("Guardar Red", color = palette.blue, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = palette.textMuted) }
        }
    )
}
