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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
                        text = if (BuildConfig.ES_GOOGLE_PLAY) "Buscar actualizaciones (v${BuildConfig.VERSION_NAME})" else "Buscar actualización APK (v${BuildConfig.VERSION_NAME})",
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
    onDismiss: () -> Unit,
    onAdded: () -> Unit,
    onShowToast: (String) -> Unit
) {
    var scanning by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<ScannerMinerItem>>(emptyList()) }
    var selectedIps by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedFarmId by remember { mutableStateOf(granjas.firstOrNull()?.farmId ?: "") }
    val scope = rememberCoroutineScope()

    fun refreshResults() {
        scope.launch {
            val res = AppApiClient.fetchScanResults(apiKey, selectedFarmId)
            if (res.ok && res.data != null) {
                results = res.data
                selectedIps = res.data.filter { !it.yaAgregado }.map { it.ip }.toSet()
            }
        }
    }

    LaunchedEffect(Unit) { refreshResults() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MgVectorIcon(icon = MgIconType.RADAR, tint = palette.cyan, size = 19.dp)
                Text("Escáner de Red LAN", color = palette.textMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (granjas.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        granjas.forEach { g ->
                            FilterPill(g.nombre, selectedFarmId == g.farmId, palette) {
                                selectedFarmId = g.farmId
                                refreshResults()
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        if (scanning) return@Button
                        scope.launch {
                            scanning = true
                            val res = AppApiClient.startLanScan(apiKey, selectedFarmId)
                            onShowToast(if (res.ok) (res.data ?: "Escaneo iniciado") else (res.errorMsg ?: "Error"))
                            delay(4500L)
                            val res2 = AppApiClient.fetchScanResults(apiKey, selectedFarmId)
                            if (res2.ok && res2.data != null) {
                                results = res2.data
                                selectedIps = res2.data.filter { !it.yaAgregado }.map { it.ip }.toSet()
                            }
                            scanning = false
                        }
                    },
                    enabled = !scanning,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                ) {
                    if (scanning) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Escaneando subred...", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Text("Iniciar Escaneo en Red Local", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (results.isEmpty()) {
                    Text(
                        "Pulsa 'Iniciar Escaneo en Red Local' con tu Agente en línea para detectar nuevos Antminer / WhatsMiner.",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(results, key = { "${it.farmId}_${it.ip}" }) { m ->
                            val checked = selectedIps.contains(m.ip)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(palette.well)
                                    .border(1.dp, if (checked) palette.blue else palette.borderSubtle, RoundedCornerShape(9.dp))
                                    .clickable {
                                        if (!m.yaAgregado) {
                                            selectedIps = if (checked) selectedIps - m.ip else selectedIps + m.ip
                                        }
                                    }
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${m.ip} · ${m.modelo}", color = palette.textMain, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${String.format(Locale.US, "%.1f", m.hashrate)} TH/s · ${m.tempMax}°C · ${m.mac}",
                                        color = palette.textMuted,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                if (m.yaAgregado) {
                                    StatusPillBadge("Agregado", palette.green, showDot = false)
                                } else {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = {
                                            selectedIps = if (it) selectedIps + m.ip else selectedIps - m.ip
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (selectedIps.isNotEmpty()) {
                TextButton(
                    enabled = !adding,
                    onClick = {
                        scope.launch {
                            adding = true
                            val res = AppApiClient.addScannedMiners(apiKey, selectedIps.toList(), selectedFarmId)
                            adding = false
                            onShowToast(if (res.ok) (res.data ?: "Agregados") else (res.errorMsg ?: "Error"))
                            if (res.ok) {
                                onAdded()
                                onDismiss()
                            }
                        }
                    }
                ) {
                    Text(if (adding) "Agregando..." else "Agregar (${selectedIps.size})", color = palette.green, fontWeight = FontWeight.Bold)
                }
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
