package com.elminerogris.agente

import androidx.compose.foundation.Image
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

enum class AppTab(val label: String, val iconType: MgIconType) {
    RESUMEN("Resumen", MgIconType.DASHBOARD),
    MINEROS("Mineros", MgIconType.MINERS),
    GRANJAS("Granjas", MgIconType.FARMS),
    ALERTAS("Alertas", MgIconType.ALERTS),
    AGENTE("Agente", MgIconType.AGENT)
}

data class AgentLocalSnapshot(
    val running: Boolean = false,
    val tunnel: Boolean = false,
    val minersCount: Int = 0,
    val blindado: Boolean = false,
    val agentId: String = "",
    val lastSync: String = "Esperando...",
    val subnet: String = "192.168.0"
)

@Composable
fun MinerGrisAppRoot(
    context: android.content.Context,
    username: String,
    apiKey: String,
    isLightTheme: Boolean,
    agentSnapshot: AgentLocalSnapshot,
    selectedTab: AppTab,
    selectedMiner: MineroItem?,
    onSelectTab: (AppTab) -> Unit,
    onSelectMiner: (MineroItem?) -> Unit,
    onToggleTheme: () -> Unit,
    onLoginSuccess: (JSONObject) -> Unit,
    onOpenAgenteLocal: () -> Unit,
    onToggleAgenteService: (Boolean) -> Unit,
    onOpenWebPage: (String) -> Unit,
    onCheckUpdate: () -> Unit = {},
    onLogout: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val p = remember(isLightTheme) { paletteFor(isLightTheme) }

    if (apiKey.isEmpty()) {
        LoginNativeScreen(
            palette = p,
            onLoginSuccess = onLoginSuccess,
            onOpenWebPage = onOpenWebPage
        )
        return
    }

    var dashboard by remember(apiKey) {
        mutableStateOf(AppCacheStore.loadDashboard(context, username.ifEmpty { apiKey }))
    }
    var loadingDash by remember { mutableStateOf(false) }
    var networkError by remember { mutableStateOf<String?>(null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var showSettingsModal by remember { mutableStateOf(false) }
    var showScannerModal by remember { mutableStateOf(false) }

    LaunchedEffect(apiKey, refreshTrigger) {
        loadingDash = true
        val res = AppApiClient.fetchDashboard(apiKey)
        loadingDash = false
        if (res.unauthorized) {
            onShowToast("Sesión expirada, inicia sesión nuevamente")
            onLogout()
            return@LaunchedEffect
        }
        if (res.ok && res.data != null) {
            dashboard = res.data
            networkError = null
            res.rawJson?.let { AppCacheStore.saveDashboard(context, username.ifEmpty { apiKey }, it) }
        } else {
            networkError = res.errorMsg ?: "Sin conexión"
        }
    }

    LaunchedEffect(apiKey, selectedMiner?.ip) {
        while (isActive) {
            delay(20_000L)
            if (selectedMiner == null) {
                val res = AppApiClient.fetchDashboard(apiKey)
                if (res.ok && res.data != null) {
                    dashboard = res.data
                    networkError = null
                    res.rawJson?.let { AppCacheStore.saveDashboard(context, username.ifEmpty { apiKey }, it) }
                }
            }
        }
    }

    if (showSettingsModal) {
        val dashCurr = dashboard ?: AppDashboardData(usuario = UsuarioInfo(username = username))
        CuentaAjustesModal(
            palette = p,
            isLightTheme = isLightTheme,
            apiKey = apiKey,
            usuario = dashCurr.usuario,
            minerosTotal = dashCurr.resumen.total,
            onDismiss = { showSettingsModal = false },
            onToggleTheme = onToggleTheme,
            onSaved = { refreshTrigger++ },
            onOpenWebPage = onOpenWebPage,
            onCheckUpdate = onCheckUpdate,
            onLogout = onLogout,
            onShowToast = onShowToast
        )
    }

    if (showScannerModal) {
        SmartScannerModal(
            palette = p,
            apiKey = apiKey,
            granjas = dashboard?.granjas ?: emptyList(),
            onDismiss = { showScannerModal = false },
            onAdded = { refreshTrigger++ },
            onShowToast = onShowToast
        )
    }

    if (selectedMiner != null) {
        MinerDetailNativeScreen(
            context = context,
            palette = p,
            isLightTheme = isLightTheme,
            apiKey = apiKey,
            ownerKey = username.ifEmpty { apiKey },
            initialMiner = selectedMiner,
            onBack = {
                onSelectMiner(null)
                refreshTrigger++
            },
            onOpenWebPage = onOpenWebPage,
            onUnauthorized = {
                onShowToast("Sesión expirada")
                onLogout()
            },
            onShowToast = onShowToast
        )
        return
    }

    Scaffold(
        containerColor = p.bg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.topBar)
                    .border(1.dp, p.border)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.logo_minergris),
                        contentDescription = "MinerGris",
                        modifier = Modifier.size(30.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "MinerGris",
                                color = p.textMain,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            val planLabel = dashboard?.usuario?.plan ?: "Gratis"
                            val planCol = if (dashboard?.usuario?.esPro == true) p.green else p.cyan
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(planCol.copy(alpha = 0.14f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(planLabel, color = planCol, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        val subLabel = when {
                            loadingDash && dashboard == null -> "Sincronizando flota..."
                            networkError != null && dashboard != null -> "Caché local · Sin red"
                            dashboard != null -> "@${dashboard!!.usuario.username.ifEmpty { username }} · ${dashboard!!.resumen.online}/${dashboard!!.resumen.total} online"
                            else -> "@$username"
                        }
                        Text(
                            text = subLabel,
                            color = if (networkError != null) p.amber else p.textMuted,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background((if (agentSnapshot.running) p.green else p.amber).copy(alpha = 0.14f))
                            .border(
                                1.dp,
                                (if (agentSnapshot.running) p.green else p.amber).copy(alpha = 0.45f),
                                RoundedCornerShape(999.dp)
                            )
                            .clickable { onSelectTab(AppTab.AGENTE) }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (agentSnapshot.running) p.green else p.amber)
                        )
                        Text(
                            text = if (agentSnapshot.running) "Agente" else "Pausa",
                            color = if (agentSnapshot.running) p.green else p.amber,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    VectorActionPill(
                        icon = MgIconType.REFRESH,
                        palette = p,
                        tint = if (loadingDash) p.cyan else p.textMain
                    ) { if (!loadingDash) refreshTrigger++ }

                    VectorActionPill(
                        icon = if (isLightTheme) MgIconType.MOON else MgIconType.SUN,
                        palette = p,
                        tint = if (isLightTheme) p.blue else p.gold
                    ) { onToggleTheme() }

                    VectorActionPill(
                        icon = MgIconType.SETTINGS,
                        palette = p,
                        tint = p.cyan
                    ) { showSettingsModal = true }
                }
            }
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.topBar)
                    .border(1.dp, p.border)
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                AppTab.entries.forEach { tab ->
                    val active = tab == selectedTab
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) p.blue.copy(alpha = 0.14f) else Color.Transparent)
                            .clickable { onSelectTab(tab) }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        MgVectorIcon(
                            icon = tab.iconType,
                            tint = if (active) p.blue else p.textMuted,
                            size = 18.dp
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = tab.label,
                            color = if (active) p.blue else p.textMuted,
                            fontSize = 10.5.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(p.bg)
        ) {
            if (dashboard == null && loadingDash) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = p.blue, modifier = Modifier.size(34.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Cargando telemetría de tu flota ASIC...", color = p.textMuted, fontSize = 13.sp)
                }
            } else if (dashboard == null && networkError != null) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    MgVectorIcon(icon = MgIconType.WIFI, tint = p.amber, size = 40.dp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(networkError ?: "Sin conexión", color = p.textMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { refreshTrigger++ },
                        colors = ButtonDefaults.buttonColors(containerColor = p.blue)
                    ) {
                        Text("Reintentar", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                val dash = dashboard ?: AppDashboardData()
                when (selectedTab) {
                    AppTab.RESUMEN -> ResumenNativeScreen(
                        palette = p,
                        apiKey = apiKey,
                        dash = dash,
                        agentSnapshot = agentSnapshot,
                        onOpenMiner = { onSelectMiner(it) },
                        onGoToMineros = { onSelectTab(AppTab.MINEROS) },
                        onGoToAlertas = { onSelectTab(AppTab.ALERTAS) },
                        onGoToAgente = { onSelectTab(AppTab.AGENTE) },
                        onRefresh = { refreshTrigger++ },
                        onShowToast = onShowToast
                    )
                    AppTab.MINEROS -> MinerosNativeScreen(
                        palette = p,
                        apiKey = apiKey,
                        dash = dash,
                        onOpenMiner = { onSelectMiner(it) },
                        onOpenScanner = { showScannerModal = true },
                        onRefresh = { refreshTrigger++ },
                        onUnauthorized = {
                            onShowToast("Sesión expirada")
                            onLogout()
                        },
                        onShowToast = onShowToast
                    )
                    AppTab.GRANJAS -> GranjasNativeScreen(
                        palette = p,
                        dash = dash,
                        onOpenScanner = { showScannerModal = true },
                        onOpenAgenteLocal = onOpenAgenteLocal,
                        onOpenWebPage = onOpenWebPage
                    )
                    AppTab.ALERTAS -> AlertasWatchdogNativeScreen(
                        palette = p,
                        apiKey = apiKey,
                        initialAlertas = dash.alertasRecientes,
                        onUnauthorized = {
                            onShowToast("Sesión expirada")
                            onLogout()
                        },
                        onShowToast = onShowToast
                    )
                    AppTab.AGENTE -> AgenteTabScreen(
                        palette = p,
                        usuario = dash.usuario,
                        agentSnapshot = agentSnapshot,
                        onOpenAgenteLocal = onOpenAgenteLocal,
                        onToggleAgenteService = onToggleAgenteService,
                        onOpenWebPage = onOpenWebPage,
                        onOpenSettings = { showSettingsModal = true },
                        onCheckUpdate = onCheckUpdate,
                        onLogout = onLogout
                    )
                }
            }
        }
    }
}

@Composable
private fun LoginNativeScreen(
    palette: MgPalette,
    onLoginSuccess: (JSONObject) -> Unit,
    onOpenWebPage: (String) -> Unit
) {
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun submit() {
        if (user.trim().isEmpty() || pass.isEmpty()) {
            errorMsg = "Ingresa tu usuario/correo y contraseña"
            return
        }
        loading = true
        errorMsg = null
        scope.launch {
            val res = AppApiClient.login(user, pass)
            loading = false
            if (res.ok && res.data != null) {
                onLoginSuccess(res.data)
            } else {
                errorMsg = res.errorMsg ?: "Credenciales incorrectas"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        Image(
            painter = painterResource(id = R.drawable.logo_minergris),
            contentDescription = "MinerGris",
            modifier = Modifier.size(84.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text("MinerGris", color = palette.textMain, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text("Telemetría Industrial ASIC · Gris Systems", color = palette.textMuted, fontSize = 12.sp)

        Spacer(modifier = Modifier.height(24.dp))

        SectionCard(palette = palette) {
            Text("Iniciar Sesión", color = palette.textMain, fontSize = 17.sp, fontWeight = FontWeight.Bold)

            ProInputField(
                value = user,
                onValueChange = { user = it },
                placeholder = "Usuario o correo",
                palette = palette,
                imeAction = ImeAction.Next
            )

            ProInputField(
                value = pass,
                onValueChange = { pass = it },
                placeholder = "Contraseña",
                palette = palette,
                isPassword = !showPass,
                imeAction = ImeAction.Done,
                onDone = { submit() }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.clickable { showPass = !showPass }
                ) {
                    MgVectorIcon(icon = MgIconType.EYE, tint = palette.cyan, size = 14.dp)
                    Text(
                        text = if (showPass) "Ocultar clave" else "Mostrar clave",
                        color = palette.cyan,
                        fontSize = 12.sp
                    )
                }
                Text(
                    text = "¿Olvidaste tu clave?",
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable { onOpenWebPage("/recuperar") }
                )
            }

            if (errorMsg != null) {
                Text(errorMsg!!, color = palette.red, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            }

            Button(
                onClick = { submit() },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
            ) {
                if (loading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text("Entrar al Panel", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            OutlinedButton(
                onClick = { onOpenWebPage("/register") },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Crear cuenta gratis", color = palette.cyan, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = "Política de Privacidad",
                color = palette.textMuted,
                fontSize = 12.sp,
                modifier = Modifier.clickable { onOpenWebPage("/privacidad") }
            )
            Text("·", color = palette.textMuted, fontSize = 12.sp)
            Text(
                text = "Términos de Uso",
                color = palette.textMuted,
                fontSize = 12.sp,
                modifier = Modifier.clickable { onOpenWebPage("/terminos") }
            )
        }
    }
}

@Composable
private fun ResumenNativeScreen(
    palette: MgPalette,
    apiKey: String,
    dash: AppDashboardData,
    agentSnapshot: AgentLocalSnapshot,
    onOpenMiner: (MineroItem) -> Unit,
    onGoToMineros: () -> Unit,
    onGoToAlertas: () -> Unit,
    onGoToAgente: () -> Unit,
    onRefresh: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val r = dash.resumen
    val btc = dash.red
    val alertas = remember(dash.mineros) {
        dash.mineros.filter { !it.online || it.tempMax >= 78 || it.errores > 50 || it.wdCuarentena }.take(5)
    }

    var calcExpanded by remember { mutableStateOf(false) }
    var calcHrTxt by remember { mutableStateOf(String.format(Locale.US, "%.1f", r.hashrateTh)) }
    var calcWattsTxt by remember { mutableStateOf(String.format(Locale.US, "%.0f", r.consumoKw * 1000.0)) }
    var calcKwhTxt by remember {
        mutableStateOf(String.format(Locale.US, "%.4f", dash.usuario.tarifaKwh).trimEnd('0').trimEnd('.').ifEmpty { "0" })
    }
    var calcPoolTxt by remember {
        mutableStateOf(String.format(Locale.US, "%.2f", dash.usuario.comisionPool).trimEnd('0').trimEnd('.').ifEmpty { "0" })
    }
    LaunchedEffect(r.hashrateTh, r.consumoKw, dash.usuario.tarifaKwh, dash.usuario.comisionPool, calcExpanded) {
        if (!calcExpanded) {
            calcHrTxt = String.format(Locale.US, "%.1f", r.hashrateTh)
            calcWattsTxt = String.format(Locale.US, "%.0f", r.consumoKw * 1000.0)
            calcKwhTxt = String.format(Locale.US, "%.4f", dash.usuario.tarifaKwh).trimEnd('0').trimEnd('.').ifEmpty { "0" }
            calcPoolTxt = String.format(Locale.US, "%.2f", dash.usuario.comisionPool).trimEnd('0').trimEnd('.').ifEmpty { "0" }
        }
    }
    var savingTarifa by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PageHeaderBanner(
                icon = MgIconType.DASHBOARD,
                title = "Resumen de Flota",
                subtitle = if (dash.granjas.isNotEmpty()) "${dash.granjas.size} sede(s) · Telemetría en vivo" else "Panel de Control ASIC",
                badgeText = "${r.online}/${r.total} Activos",
                badgeColor = if (r.offline > 0) palette.amber else palette.green,
                palette = palette
            )
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.CHIP,
                    iconTint = palette.blue,
                    title = "HASHRATE TOTAL",
                    value = if (r.hashrateTh > 0) "${String.format(Locale.US, "%.1f", r.hashrateTh)} TH/s"
                    else if (r.ksolTotal > 0) "${String.format(Locale.US, "%.1f", r.ksolTotal)} kSol/s"
                    else "0.0 TH/s",
                    sub = "${r.minando} minando · ${r.sleep} reposo",
                    valueColor = palette.blue,
                    palette = palette,
                    onClick = onGoToMineros
                )
                ProKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.MINERS,
                    iconTint = if (r.offline > 0) palette.amber else palette.green,
                    title = "ESTADO DE FLOTA",
                    value = "${r.online} / ${r.total}",
                    sub = if (r.offline > 0) "${r.offline} sin conexión" else "100% operativa",
                    valueColor = if (r.offline > 0) palette.amber else palette.green,
                    palette = palette,
                    progressFraction = if (r.total > 0) r.online.toFloat() / r.total.toFloat() else 0f,
                    progressColor = if (r.offline > 0) palette.amber else palette.green,
                    onClick = onGoToMineros
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.ZAP,
                    iconTint = palette.cyan,
                    title = "CONSUMO / EFIC.",
                    value = "${r.consumoKw} kW",
                    sub = if (r.efiMedia > 0) "Media: ${r.efiMedia} J/TH" else "Potencia activa",
                    valueColor = palette.cyan,
                    palette = palette
                )
                val tempCol = if (r.tempMax >= 85) palette.red else if (r.tempMax >= 75) palette.amber else palette.green
                val tempLbl = if (r.tempMax >= 85) "Nivel Crítico" else if (r.tempMax >= 75) "Advertencia" else "Sala Normal"
                ProKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.THERMO,
                    iconTint = tempCol,
                    title = "TEMPERATURA MÁX",
                    value = "${r.tempMax}°C",
                    sub = tempLbl,
                    valueColor = tempCol,
                    palette = palette,
                    progressFraction = (r.tempMax / 100f).coerceIn(0f, 1f),
                    progressColor = tempCol
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val btcStr = if (btc.precioBtc > 1000) "$${String.format(Locale.US, "%,.0f", btc.precioBtc)}" else "..."
                ProKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.BITCOIN,
                    iconTint = palette.gold,
                    title = "PRECIO BTC / RED",
                    value = btcStr,
                    sub = "Dif ${btc.dificultadT}T · ${btc.redEhs} EH/s",
                    valueColor = palette.gold,
                    palette = palette
                )
                ProKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.CALC,
                    iconTint = palette.green,
                    title = "GANANCIA NETA / DÍA",
                    value = if (r.gananciaDiaUsd < 0) "-$${String.format(Locale.US, "%.2f", abs(r.gananciaDiaUsd))}"
                    else "$${String.format(Locale.US, "%.2f", r.gananciaDiaUsd)}",
                    sub = "Mes est.: $${String.format(Locale.US, "%.0f", r.gananciaMesUsd)}",
                    valueColor = if (r.gananciaDiaUsd < 0) palette.red else palette.green,
                    palette = palette,
                    onClick = { calcExpanded = !calcExpanded }
                )
            }
        }

        // Calculadora de Rentabilidad BTC (estilo resumen.html móvil)
        item {
            val hrCalc = calcHrTxt.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val wattsCalc = calcWattsTxt.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val kwhCalc = calcKwhTxt.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val poolCalc = calcPoolTxt.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0

            val dif = if (btc.dificultadT > 0) btc.dificultadT else 134.82
            val btcDia = ((hrCalc * btc.recompensa * 86400.0) / (dif * 4294967296.0)) * (1.0 - poolCalc / 100.0)
            val ingDia = btcDia * btc.precioBtc
            val elecDia = (wattsCalc / 1000.0) * 24.0 * kwhCalc
            val ganDia = ingDia - elecDia
            val eqKwh = if (wattsCalc > 0) ingDia / ((wattsCalc / 1000.0) * 24.0) else 0.0
            val costeBtc = if (btcDia > 0) elecDia / btcDia else 0.0

            SectionCard(palette = palette) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { calcExpanded = !calcExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(palette.gold.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            MgVectorIcon(icon = MgIconType.CALC, tint = palette.gold, size = 15.dp)
                        }
                        Column {
                            Text("Calculadora Rentabilidad BTC", color = palette.textMain, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${String.format(Locale.US, "%.6f", btcDia)} BTC/día · Neto $${String.format(Locale.US, "%.2f", ganDia)}/día",
                                color = palette.textMuted,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    Text(
                        text = if (calcExpanded) "Ocultar" else "Simular",
                        color = palette.cyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (calcExpanded) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProInputField(calcHrTxt, { calcHrTxt = it }, "100", palette, "Hashrate (TH/s)", keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                        ProInputField(calcWattsTxt, { calcWattsTxt = it }, "3000", palette, "Consumo (W)", keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProInputField(calcKwhTxt, { calcKwhTxt = it }, "0.06", palette, "USD / kWh", keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                        ProInputField(calcPoolTxt, { calcPoolTxt = it }, "1.0", palette, "Pool Fee (%)", keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniCalcBox("BTC / DÍA", String.format(Locale.US, "%.6f", btcDia), palette.gold, palette, Modifier.weight(1f))
                        MiniCalcBox("INGRESOS", "$${String.format(Locale.US, "%.2f", ingDia)}", palette.textMain, palette, Modifier.weight(1f))
                        MiniCalcBox("LUZ / DÍA", "-$${String.format(Locale.US, "%.2f", elecDia)}", palette.red, palette, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniCalcBox("GANANCIA MES", "$${String.format(Locale.US, "%.0f", ganDia * 30.0)}", if (ganDia >= 0) palette.green else palette.red, palette, Modifier.weight(1f))
                        MiniCalcBox("EQUILIBRIO", "$${String.format(Locale.US, "%.4f", eqKwh)}/kWh", palette.cyan, palette, Modifier.weight(1f))
                        MiniCalcBox("COSTE / BTC", "$${String.format(Locale.US, "%,.0f", costeBtc)}", palette.textMain, palette, Modifier.weight(1f))
                    }
                    Button(
                        onClick = {
                            if (savingTarifa) return@Button
                            scope.launch {
                                savingTarifa = true
                                val res = AppApiClient.saveTarifaAndSettings(apiKey, tarifaKwh = kwhCalc, comisionPool = poolCalc)
                                savingTarifa = false
                                onShowToast(if (res.ok) "Tarifa y comisión guardadas" else (res.errorMsg ?: "Error"))
                                if (res.ok) onRefresh()
                            }
                        },
                        enabled = !savingTarifa,
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                        shape = RoundedCornerShape(9.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                    ) {
                        Text(if (savingTarifa) "Guardando..." else "Guardar Tarifa y Comisión en Cuenta", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Agente Local Quick Banner
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .background(palette.card)
                    .border(
                        1.dp,
                        if (agentSnapshot.running) palette.green.copy(alpha = 0.45f) else palette.border,
                        RoundedCornerShape(13.dp)
                    )
                    .clickable { onGoToAgente() }
                    .padding(13.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background((if (agentSnapshot.running) palette.green else palette.amber).copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        MgVectorIcon(icon = MgIconType.AGENT, tint = if (agentSnapshot.running) palette.green else palette.amber, size = 18.dp)
                    }
                    Column {
                        Text(
                            text = if (agentSnapshot.running) "Agente Local 24/7 Activo" else "Agente Local en Pausa",
                            color = if (agentSnapshot.running) palette.green else palette.amber,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (agentSnapshot.tunnel) "Túnel en vivo · ${agentSnapshot.minersCount} ASICs locales"
                            else "Toca para gestionar escaneo LAN y puente",
                            color = palette.textMuted,
                            fontSize = 11.sp
                        )
                    }
                }
                MgVectorIcon(icon = MgIconType.CHEVRON_RIGHT, tint = palette.cyan, size = 16.dp)
            }
        }

        if (alertas.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ATENCIÓN INMEDIATA (${alertas.size})", color = palette.amber, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Ver todos ›",
                        color = palette.cyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onGoToMineros() }
                    )
                }
            }
            items(alertas, key = { "al_${it.agentId}_${it.ip}" }) { m ->
                MinerProRowCard(palette = palette, m = m, selectionMode = false, selected = false, onClick = { onOpenMiner(m) }, onToggleSelect = {}, onQuickLed = {})
            }
        } else if (dash.mineros.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("EQUIPOS EN PRODUCCIÓN", color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Ver flota (${dash.mineros.size}) ›",
                        color = palette.cyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onGoToMineros() }
                    )
                }
            }
            items(dash.mineros.take(5), key = { "top_${it.agentId}_${it.ip}" }) { m ->
                MinerProRowCard(palette = palette, m = m, selectionMode = false, selected = false, onClick = { onOpenMiner(m) }, onToggleSelect = {}, onQuickLed = {})
            }
        }

        if (dash.alertasRecientes.isNotEmpty()) {
            item {
                SectionCard(palette) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ACTIVIDAD RECIENTE", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Abrir Alertas ›",
                            color = palette.cyan,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { onGoToAlertas() }
                        )
                    }
                    dash.alertasRecientes.take(3).forEach { ev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.well)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = ev.mensaje,
                                color = palette.textSec,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(ev.fecha.takeLast(8), color = palette.textMuted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniCalcBox(label: String, valStr: String, col: Color, palette: MgPalette, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.well)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(valStr, color = col, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1)
        Text(label, color = palette.textMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun MinerosNativeScreen(
    palette: MgPalette,
    apiKey: String,
    dash: AppDashboardData,
    onOpenMiner: (MineroItem) -> Unit,
    onOpenScanner: () -> Unit,
    onRefresh: () -> Unit,
    onUnauthorized: () -> Unit,
    onShowToast: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filterState by remember { mutableStateOf("all") }
    var selectedFarm by remember { mutableStateOf("all") }
    var sortKey by remember { mutableStateOf("hr") } // hr, temp, nombre, efi, gan
    var sortDesc by remember { mutableStateOf(true) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIps by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sendingBulk by remember { mutableStateOf(false) }
    var pendingBulkConfirm by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showBulkPoolsModal by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val farmsList = remember(dash.mineros) {
        dash.mineros.map { it.granjaNombre }.distinct().sorted()
    }

    val filtered = remember(dash.mineros, query, filterState, selectedFarm, sortKey, sortDesc) {
        val q = query.trim().lowercase()
        val list = dash.mineros.filter { m ->
            val passFarm = (selectedFarm == "all" || m.granjaNombre == selectedFarm)
            val passState = when (filterState) {
                "online" -> m.online && !m.esSleep
                "offline" -> !m.online
                "alerta" -> m.online && (m.tempMax >= 75 || m.errores > 50 || m.pctRej > 1.5 || m.wdCuarentena)
                "sleep" -> m.online && m.esSleep
                else -> true
            }
            val passQuery = q.isEmpty() ||
                m.nombre.lowercase().contains(q) ||
                m.ip.lowercase().contains(q) ||
                m.modelo.lowercase().contains(q) ||
                m.worker1.lowercase().contains(q) ||
                m.pool1.lowercase().contains(q)
            passFarm && passState && passQuery
        }
        val comparator = Comparator<MineroItem> { a, b ->
            when (sortKey) {
                "temp" -> a.tempMax.compareTo(b.tempMax)
                "nombre" -> a.nombre.lowercase().compareTo(b.nombre.lowercase())
                "efi" -> a.eficiencia.compareTo(b.eficiencia)
                "gan" -> a.gananciaDiaUsd.compareTo(b.gananciaDiaUsd)
                else -> a.hashrate.compareTo(b.hashrate)
            }
        }
        if (sortDesc) list.sortedWith(comparator.reversed()) else list.sortedWith(comparator)
    }

    fun execBulk(accion: String, extra: Map<String, String> = emptyMap()) {
        if (sendingBulk || selectedIps.isEmpty()) return
        scope.launch {
            sendingBulk = true
            val res = AppApiClient.sendBulkCommand(apiKey, selectedIps.toList(), accion, extra)
            sendingBulk = false
            if (res.unauthorized) {
                onUnauthorized()
                return@launch
            }
            onShowToast(if (res.ok) (res.data ?: "Aplicado") else (res.errorMsg ?: "Error"))
            if (res.ok) {
                selectedIps = emptySet()
                selectionMode = false
                onRefresh()
            }
        }
    }

    if (pendingBulkConfirm != null) {
        val (acc, titulo) = pendingBulkConfirm!!
        AlertDialog(
            onDismissRequest = { pendingBulkConfirm = null },
            containerColor = palette.card,
            title = { Text(titulo, color = palette.textMain, fontWeight = FontWeight.Bold) },
            text = { Text("Se aplicará '$acc' a ${selectedIps.size} equipo(s) seleccionados.", color = palette.textSec) },
            confirmButton = {
                TextButton(onClick = {
                    pendingBulkConfirm = null
                    execBulk(acc)
                }) { Text("Confirmar", color = palette.blue, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingBulkConfirm = null }) { Text("Cancelar", color = palette.textMuted) }
            }
        )
    }

    if (showBulkPoolsModal) {
        PoolsEditorModal(
            palette = palette,
            title = "Cambiar Pools (${selectedIps.size} equipos)",
            initialPools = emptyList(),
            onDismiss = { showBulkPoolsModal = false },
            onSave = { poolMap ->
                showBulkPoolsModal = false
                execBulk("guardar_pools", poolMap)
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.topBar)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Flota ASIC (${filtered.size})", color = palette.textMain, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    FilterPill(
                        label = if (selectionMode) "Listo (${selectedIps.size})" else "Seleccionar",
                        active = selectionMode,
                        palette = palette,
                        accent = palette.cyan
                    ) {
                        selectionMode = !selectionMode
                        if (!selectionMode) selectedIps = emptySet()
                    }
                }
                GradientActionButton(
                    icon = MgIconType.RADAR,
                    label = "Buscar ASICs",
                    palette = palette,
                    accent = palette.cyan
                ) { onOpenScanner() }
            }

            ProInputField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Buscar por nombre, IP, modelo o worker...",
                palette = palette
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterPill("Todos (${dash.resumen.total})", filterState == "all", palette) { filterState = "all" }
                FilterPill("Online (${dash.resumen.minando})", filterState == "online", palette, palette.green) { filterState = "online" }
                FilterPill("Offline (${dash.resumen.offline})", filterState == "offline", palette, palette.red) { filterState = "offline" }
                FilterPill("Alertas (${dash.resumen.alertaTemp + dash.resumen.alertaHw})", filterState == "alerta", palette, palette.amber) { filterState = "alerta" }
                if (dash.resumen.sleep > 0) {
                    FilterPill("Reposo (${dash.resumen.sleep})", filterState == "sleep", palette, palette.amber) { filterState = "sleep" }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Orden:", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                listOf("hr" to "Hashrate", "temp" to "Temp", "gan" to "Ganancia", "efi" to "Efic.", "nombre" to "Nombre").forEach { (k, lbl) ->
                    val act = sortKey == k
                    val arrow = if (act) (if (sortDesc) " ↓" else " ↑") else ""
                    FilterPill("$lbl$arrow", act, palette, palette.purple) {
                        if (act) sortDesc = !sortDesc else {
                            sortKey = k
                            sortDesc = (k != "nombre" && k != "efi")
                        }
                    }
                }
            }

            if (farmsList.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterPill("Todas las sedes", selectedFarm == "all", palette) { selectedFarm = "all" }
                    farmsList.forEach { fn ->
                        FilterPill(fn, selectedFarm == fn, palette) { selectedFarm = fn }
                    }
                }
            }

            if (selectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.well)
                        .border(1.dp, palette.blue.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterPill(
                        label = if (selectedIps.size == filtered.size && filtered.isNotEmpty()) "Ninguno" else "Todos",
                        active = selectedIps.size == filtered.size && filtered.isNotEmpty(),
                        palette = palette
                    ) {
                        selectedIps = if (selectedIps.size == filtered.size) emptySet() else filtered.map { it.ip }.toSet()
                    }
                    FilterPill("Pools", selectedIps.isNotEmpty(), palette, palette.blue) {
                        if (selectedIps.isNotEmpty()) showBulkPoolsModal = true
                    }
                    FilterPill("Reiniciar", selectedIps.isNotEmpty(), palette, palette.amber) {
                        if (selectedIps.isNotEmpty()) pendingBulkConfirm = "restart" to "Reiniciar Seleccionados"
                    }
                    FilterPill("Reposo", selectedIps.isNotEmpty(), palette, palette.amber) {
                        if (selectedIps.isNotEmpty()) pendingBulkConfirm = "sleep" to "Poner en Reposo"
                    }
                    FilterPill("Normal", selectedIps.isNotEmpty(), palette, palette.green) {
                        if (selectedIps.isNotEmpty()) pendingBulkConfirm = "normal" to "Reanudar Minado"
                    }
                    FilterPill("LED", selectedIps.isNotEmpty(), palette, palette.cyan) {
                        if (selectedIps.isNotEmpty()) execBulk("blink_on")
                    }
                    FilterPill("Quitar", selectedIps.isNotEmpty(), palette, palette.red) {
                        if (selectedIps.isNotEmpty()) pendingBulkConfirm = "eliminar" to "Quitar del Panel"
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No hay mineros que coincidan", color = palette.textMuted, fontSize = 13.5.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { "${it.agentId}_${it.ip}" }) { m ->
                    val isSel = selectedIps.contains(m.ip)
                    MinerProRowCard(
                        palette = palette,
                        m = m,
                        selectionMode = selectionMode,
                        selected = isSel,
                        onClick = {
                            if (selectionMode) {
                                selectedIps = if (isSel) selectedIps - m.ip else selectedIps + m.ip
                            } else {
                                onOpenMiner(m)
                            }
                        },
                        onToggleSelect = {
                            selectedIps = if (isSel) selectedIps - m.ip else selectedIps + m.ip
                        },
                        onQuickLed = {
                            scope.launch {
                                val res = AppApiClient.sendMinerCommand(apiKey, m.ip, "blink_on", m.agentId)
                                onShowToast(if (res.ok) "LED activado en ${m.ip}" else (res.errorMsg ?: "Error"))
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MinerProRowCard(
    palette: MgPalette,
    m: MineroItem,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onToggleSelect: () -> Unit,
    onQuickLed: () -> Unit
) {
    val dotCol = when {
        !m.online -> palette.red
        m.esSleep -> palette.amber
        m.tempMax >= 85 -> palette.red
        m.tempMax >= 75 -> palette.amber
        else -> palette.green
    }
    val statusLbl = when {
        !m.online -> "Offline"
        m.esSleep -> "Reposo"
        else -> "Online"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(palette.card)
            .border(
                1.dp,
                if (selected) palette.blue else if (!m.online) palette.red.copy(alpha = 0.35f) else palette.border,
                RoundedCornerShape(13.dp)
            )
            .clickable { onClick() }
            .padding(12.dp),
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
                if (selectionMode) {
                    Checkbox(checked = selected, onCheckedChange = { onToggleSelect() }, modifier = Modifier.size(22.dp))
                } else {
                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(dotCol))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(m.nombre, color = palette.textMain, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(m.ip, color = palette.blue, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        Text("· ${m.modelo}", color = palette.textMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPillBadge(statusLbl, dotCol, showDot = true)
                if (!selectionMode) {
                    VectorActionPill(icon = MgIconType.LED, palette = palette, tint = palette.gold) { onQuickLed() }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(palette.well)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("HASHRATE", color = palette.textMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = if (m.online) "${String.format(Locale.US, "%.1f", m.hashrate)} ${m.unidad}" else "0 ${m.unidad}",
                    color = if (m.online) palette.blue else palette.textMuted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("TEMP", color = palette.textMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = if (m.online) "${m.tempMax}°C" else "-",
                    color = if (!m.online) palette.textMuted else if (m.tempMax >= 85) palette.red else if (m.tempMax >= 75) palette.amber else palette.green,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("CONSUMO", color = palette.textMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = if (m.online && m.consumoKw > 0) "${m.consumoKw} kW" else "-",
                    color = palette.cyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("GANANCIA", color = palette.textMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = if (m.online && m.gananciaDiaUsd > 0) "$${String.format(Locale.US, "%.2f", m.gananciaDiaUsd)}/d" else "$0.00",
                    color = if (m.online && m.gananciaDiaUsd > 0) palette.green else palette.textMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun GranjasNativeScreen(
    palette: MgPalette,
    dash: AppDashboardData,
    onOpenScanner: () -> Unit,
    onOpenAgenteLocal: () -> Unit,
    onOpenWebPage: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PageHeaderBanner(
                icon = MgIconType.FARMS,
                title = "Granjas y Sedes",
                subtitle = "${dash.granjas.size} sede(s) · Capacidad y agentes puente",
                palette = palette,
                trailing = {
                    GradientActionButton(icon = MgIconType.RADAR, label = "Escanear", palette = palette, accent = palette.cyan) {
                        onOpenScanner()
                    }
                }
            )
        }

        if (dash.granjas.isEmpty()) {
            item {
                SectionCard(palette) {
                    Text("Aún no tienes granjas registradas.", color = palette.textMuted, fontSize = 13.sp)
                    OutlinedButton(onClick = onOpenAgenteLocal, modifier = Modifier.fillMaxWidth()) {
                        Text("Abrir Agente Local para escanear LAN", color = palette.cyan)
                    }
                }
            }
        } else {
            items(dash.granjas, key = { it.farmId }) { g ->
                val loadPct = if (g.capKw > 0) (g.consumoKw / g.capKw).toFloat().coerceIn(0f, 1f) else 0f
                val loadCol = if (loadPct >= 0.9f) palette.red else if (loadPct >= 0.75f) palette.amber else palette.green
                SectionCard(palette = palette) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(g.nombre, color = palette.textMain, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
                            val loc = listOf(g.ciudad, g.pais, g.subred).filter { it.isNotEmpty() }.joinToString(" · ")
                            if (loc.isNotEmpty()) {
                                Text(loc, color = palette.textMuted, fontSize = 11.sp)
                            }
                        }
                        StatusPillBadge("${g.online}/${g.total} · ${String.format(Locale.US, "%.1f", g.hashrateTh)} TH", palette.blue, showDot = true)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniCalcBox("CARGA ELÉCTRICA", "${g.consumoKw} / ${g.capKw} kW", loadCol, palette, Modifier.weight(1f))
                        MiniCalcBox("LUZ / DÍA", "$${String.format(Locale.US, "%.2f", g.costoDiaUsd)}", palette.cyan, palette, Modifier.weight(1f))
                        MiniCalcBox("TARIFA", "$${String.format(Locale.US, "%.3f", g.tarifaKwh)}", palette.textMain, palette, Modifier.weight(1f))
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.wellDeep)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(loadPct)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(loadCol)
                        )
                    }

                    if (g.agentes.isEmpty()) {
                        Text("Sin dispositivos puente vinculados", color = palette.textMuted, fontSize = 11.5.sp)
                    } else {
                        g.agentes.forEach { ag ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.well)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (ag.online) palette.green else palette.red)
                                        )
                                        Text(ag.device, color = palette.textMain, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    val sub = buildString {
                                        append(ag.runMode)
                                        if (ag.localIp.isNotEmpty()) append(" · ${ag.localIp}")
                                        if (ag.appVersion.isNotEmpty()) append(" · v${ag.appVersion}")
                                    }
                                    Text(sub, color = palette.textMuted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (ag.tunelActivo) {
                                        StatusPillBadge("Túnel", palette.green, showDot = false)
                                    }
                                    if (ag.batteryPct >= 0) {
                                        StatusPillBadge(
                                            text = "${if (ag.charging) "+" else ""}${ag.batteryPct}%",
                                            color = if (ag.batteryPct <= 20 && !ag.charging) palette.red else palette.cyan,
                                            showDot = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onOpenWebPage("/granjas") },
                            modifier = Modifier.weight(1f).height(38.dp),
                            shape = RoundedCornerShape(9.dp)
                        ) {
                            Text("Editar / Router Web", color = palette.cyan, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgenteTabScreen(
    palette: MgPalette,
    usuario: UsuarioInfo,
    agentSnapshot: AgentLocalSnapshot,
    onOpenAgenteLocal: () -> Unit,
    onToggleAgenteService: (Boolean) -> Unit,
    onOpenWebPage: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onCheckUpdate: () -> Unit = {},
    onLogout: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PageHeaderBanner(
            icon = MgIconType.AGENT,
            title = "Agente Local 24/7",
            subtitle = "Puente cifrado para tu red Wi-Fi / LAN",
            badgeText = if (agentSnapshot.running) "Activo" else "Pausa",
            badgeColor = if (agentSnapshot.running) palette.green else palette.amber,
            palette = palette
        )

        SectionCard(
            palette = palette,
            borderColor = if (agentSnapshot.running) palette.green.copy(alpha = 0.55f) else palette.border
        ) {
            InfoPairRow("Cuenta vinculada", "${usuario.username} (${usuario.plan})", palette)
            InfoPairRow("Subred LAN", "${agentSnapshot.subnet}.x", palette)
            InfoPairRow("ID del Agente", agentSnapshot.agentId.ifEmpty { "default" }, palette)
            InfoPairRow("Última sincronización", agentSnapshot.lastSync, palette)
            InfoPairRow(
                "Túnel tiempo real",
                if (agentSnapshot.tunnel) "Conectado" else "En espera",
                palette,
                valueColor = if (agentSnapshot.tunnel) palette.green else palette.amber
            )
            InfoPairRow(
                "Blindaje batería 24/7",
                if (agentSnapshot.blindado) "Completo" else "Pendiente de permisos",
                palette,
                valueColor = if (agentSnapshot.blindado) palette.green else palette.amber
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = { onToggleAgenteService(!agentSnapshot.running) },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (agentSnapshot.running) palette.red else palette.blue
                )
            ) {
                MgVectorIcon(
                    icon = if (agentSnapshot.running) MgIconType.PAUSE else MgIconType.PLAY,
                    tint = Color.White,
                    size = 16.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (agentSnapshot.running) "Detener monitoreo local" else "Iniciar monitoreo 24/7",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = onOpenAgenteLocal,
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Configuración LAN, Clima GPS y Diagnóstico", color = palette.cyan, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        SectionCard(palette = palette) {
            Text("CUENTA Y LEGAL", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.well)
                    .clickable { onOpenSettings() }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Ajustes de Cuenta, Tarifa y Módulos Web", color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                MgVectorIcon(icon = MgIconType.CHEVRON_RIGHT, tint = palette.cyan, size = 15.dp)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.blue.copy(alpha = 0.14f))
                    .clickable { onCheckUpdate() }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Buscar actualización (v${BuildConfig.VERSION_NAME})", color = palette.cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                MgVectorIcon(icon = MgIconType.REFRESH, tint = palette.cyan, size = 15.dp)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.well)
                    .clickable { onOpenWebPage("/privacidad") }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Política de Privacidad", color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                MgVectorIcon(icon = MgIconType.CHEVRON_RIGHT, tint = palette.cyan, size = 15.dp)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.well)
                    .clickable { onOpenWebPage("/terminos") }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Términos de Uso", color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                MgVectorIcon(icon = MgIconType.CHEVRON_RIGHT, tint = palette.cyan, size = 15.dp)
            }
        }

        OutlinedButton(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("Cerrar sesión", color = palette.red, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MinerDetailNativeScreen(
    context: android.content.Context,
    palette: MgPalette,
    isLightTheme: Boolean,
    apiKey: String,
    ownerKey: String,
    initialMiner: MineroItem,
    onBack: () -> Unit,
    onOpenWebPage: (String) -> Unit,
    onUnauthorized: () -> Unit,
    onShowToast: (String) -> Unit
) {
    var rango by remember { mutableStateOf("24h") }
    var detail by remember(initialMiner.ip) {
        mutableStateOf(AppCacheStore.loadMinerDetail(context, ownerKey, initialMiner.ip, "24h"))
    }
    var loading by remember { mutableStateOf(false) }
    var sendingCmd by remember { mutableStateOf(false) }
    var pendingConfirmCmd by remember { mutableStateOf<Pair<String, String>?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var showRenameModal by remember { mutableStateOf(false) }
    var showPoolsModal by remember { mutableStateOf(false) }
    var showNetModal by remember { mutableStateOf(false) }
    var activeLogTab by remember { mutableStateOf<String?>(null) }
    var logContent by remember { mutableStateOf("") }
    var loadingLog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val fetchRango = if (rango == "7d" || rango == "30d") rango else "24h"

    LaunchedEffect(initialMiner.ip, fetchRango, refreshTick) {
        if (detail == null || detail?.rango != fetchRango) {
            AppCacheStore.loadMinerDetail(context, ownerKey, initialMiner.ip, fetchRango)?.let { cached ->
                detail = cached
            }
        }
        loading = true
        val res = AppApiClient.fetchMinerDetail(
            apiKey = apiKey,
            ip = initialMiner.ip,
            rango = fetchRango,
            farmId = initialMiner.farmId,
            agentId = initialMiner.agentId
        )
        loading = false
        if (res.unauthorized) {
            onUnauthorized()
            return@LaunchedEffect
        }
        if (res.ok && res.data != null) {
            detail = res.data
            res.rawJson?.let { AppCacheStore.saveMinerDetail(context, ownerKey, initialMiner.ip, fetchRango, it) }
        }
    }

    LaunchedEffect(initialMiner.ip, fetchRango) {
        while (isActive) {
            delay(25_000L)
            val res = AppApiClient.fetchMinerDetail(
                apiKey = apiKey,
                ip = initialMiner.ip,
                rango = fetchRango,
                farmId = initialMiner.farmId,
                agentId = initialMiner.agentId
            )
            if (res.ok && res.data != null) {
                detail = res.data
                res.rawJson?.let { AppCacheStore.saveMinerDetail(context, ownerKey, initialMiner.ip, fetchRango, it) }
            }
        }
    }

    fun executeCommand(cmd: String, extra: Map<String, String> = emptyMap()) {
        if (sendingCmd) return
        sendingCmd = true
        scope.launch {
            val agId = detail?.agentId?.ifEmpty { initialMiner.agentId } ?: initialMiner.agentId
            val res = AppApiClient.sendMinerCommand(apiKey, initialMiner.ip, cmd, agId, extra)
            sendingCmd = false
            onShowToast(if (res.ok) (res.data ?: "Orden enviada") else (res.errorMsg ?: "Error"))
            if (res.ok) refreshTick++
        }
    }

    fun requestDiagLog(tabCmd: String) {
        activeLogTab = tabCmd
        loadingLog = true
        logContent = "Solicitando $tabCmd al agente..."
        scope.launch {
            val agId = detail?.agentId?.ifEmpty { initialMiner.agentId } ?: initialMiner.agentId
            AppApiClient.sendMinerCommand(apiKey, initialMiner.ip, tabCmd, agId)
            delay(2200L)
            val res = AppApiClient.fetchMinerLog(apiKey, initialMiner.ip)
            loadingLog = false
            if (res.ok && res.data != null) {
                logContent = res.data.first
            } else {
                logContent = res.errorMsg ?: "Sin respuesta del equipo"
            }
        }
    }

    if (pendingConfirmCmd != null) {
        val (cmd, titulo) = pendingConfirmCmd!!
        AlertDialog(
            onDismissRequest = { pendingConfirmCmd = null },
            containerColor = palette.card,
            title = { Text(titulo, color = palette.textMain, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Se enviará '$cmd' al ASIC ${initialMiner.ip} (${detail?.nombre ?: initialMiner.nombre}).",
                    color = palette.textSec
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingConfirmCmd = null
                    executeCommand(cmd)
                }) { Text("Confirmar", color = palette.blue, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmCmd = null }) { Text("Cancelar", color = palette.textMuted) }
            }
        )
    }

    if (showRenameModal) {
        var newName by remember { mutableStateOf(detail?.nombre?.ifEmpty { initialMiner.nombre } ?: initialMiner.nombre) }
        AlertDialog(
            onDismissRequest = { showRenameModal = false },
            containerColor = palette.card,
            title = { Text("Renombrar Equipo", color = palette.textMain, fontWeight = FontWeight.Bold) },
            text = {
                ProInputField(newName, { newName = it }, "Nombre del minero", palette, "Nuevo nombre")
            },
            confirmButton = {
                TextButton(onClick = {
                    showRenameModal = false
                    scope.launch {
                        val res = AppApiClient.renameMiner(apiKey, initialMiner.ip, newName.trim())
                        onShowToast(if (res.ok) (res.data ?: "Renombrado") else (res.errorMsg ?: "Error"))
                        if (res.ok) refreshTick++
                    }
                }) { Text("Guardar", color = palette.blue, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameModal = false }) { Text("Cancelar", color = palette.textMuted) }
            }
        )
    }

    if (showPoolsModal) {
        PoolsEditorModal(
            palette = palette,
            title = "Configurar Pools (${initialMiner.ip})",
            initialPools = detail?.pools ?: emptyList(),
            onDismiss = { showPoolsModal = false },
            onSave = { poolMap ->
                showPoolsModal = false
                executeCommand("guardar_pools", poolMap)
            }
        )
    }

    if (showNetModal) {
        NetworkConfigModal(
            palette = palette,
            ipActual = initialMiner.ip,
            hostnameInit = detail?.hostname ?: initialMiner.hostname,
            netProtoInit = detail?.netProto ?: initialMiner.netProto,
            gatewayInit = detail?.gateway ?: initialMiner.gateway,
            onDismiss = { showNetModal = false },
            onSave = { netMap ->
                showNetModal = false
                executeCommand("set_network", netMap)
            }
        )
    }

    val nom = detail?.nombre?.ifEmpty { initialMiner.nombre } ?: initialMiner.nombre
    val mod = detail?.modelo?.ifEmpty { initialMiner.modelo } ?: initialMiner.modelo
    val online = detail?.online ?: initialMiner.online
    val esSleep = detail?.esSleep ?: initialMiner.esSleep
    val hr = detail?.hashrate ?: initialMiner.hashrate
    val hr30 = detail?.hashrate30m ?: initialMiner.hashrate30m
    val tMax = detail?.tempMax ?: initialMiner.tempMax
    val tAmb = detail?.tempAmb ?: initialMiner.tempAmb
    val consKw = detail?.consumoKw ?: initialMiner.consumoKw
    val efi = detail?.eficiencia ?: initialMiner.eficiencia
    val unHr = detail?.unidad ?: initialMiner.unidad
    val unEfi = detail?.unidadEfi ?: initialMiner.unidadEfi
    val uptime = detail?.uptime?.ifEmpty { initialMiner.uptime } ?: initialMiner.uptime
    val wdCuar = detail?.wdCuarentena ?: initialMiner.wdCuarentena

    var corteOn by remember(initialMiner.ip) { mutableStateOf(detail?.corteActivo ?: initialMiner.corteActivo) }
    var corteTempTxt by remember(initialMiner.ip) { mutableStateOf((detail?.corteTemp ?: initialMiner.corteTemp).toString()) }
    var wdOn by remember(initialMiner.ip) { mutableStateOf(detail?.watchdogActivo ?: initialMiner.watchdogActivo) }
    var protSynced by remember(initialMiner.ip) { mutableStateOf(false) }
    LaunchedEffect(detail?.ts) {
        val d = detail
        if (d != null && !protSynced && !d.desdeCache) {
            corteOn = d.corteActivo
            corteTempTxt = d.corteTemp.toString()
            wdOn = d.watchdogActivo
            protSynced = true
        }
    }

    Scaffold(
        containerColor = palette.bg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.topBar)
                    .border(1.dp, palette.border)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    VectorActionPill(icon = MgIconType.BACK, palette = palette) { onBack() }
                    Column(modifier = Modifier.weight(1f).clickable { showRenameModal = true }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(nom, color = palette.textMain, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            MgVectorIcon(icon = MgIconType.EDIT, tint = palette.cyan, size = 13.dp)
                        }
                        Text("${initialMiner.ip} · $mod", color = palette.textMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    val badgeCol = when {
                        !online -> palette.red
                        esSleep -> palette.amber
                        else -> palette.green
                    }
                    val badgeTxt = when {
                        !online -> "Offline"
                        esSleep -> "Reposo"
                        else -> "Online"
                    }
                    StatusPillBadge(badgeTxt, badgeCol, showDot = true)
                    VectorActionPill(icon = MgIconType.REFRESH, palette = palette, tint = if (loading) palette.cyan else palette.textMain) {
                        if (!loading) refreshTick++
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).background(palette.bg),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (wdCuar) {
                item {
                    SectionCard(palette = palette, borderColor = palette.red.copy(alpha = 0.7f)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("EQUIPO EN CUARENTENA", color = palette.red, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                Text("Watchdog detuvo reinicios automáticos tras fallos seguidos.", color = palette.textSec, fontSize = 11.5.sp)
                            }
                            GradientActionButton(icon = MgIconType.PLAY, label = "Liberar", palette = palette, accent = palette.green) {
                                scope.launch {
                                    val res = AppApiClient.saveMinerProtection(apiKey, initialMiner.ip, corteOn, corteTempTxt.toIntOrNull() ?: 85, wdOn, liberarCuarentena = true)
                                    onShowToast(if (res.ok) (res.data ?: "Liberado") else (res.errorMsg ?: "Error"))
                                    if (res.ok) refreshTick++
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProKpiCard(
                        modifier = Modifier.weight(1f),
                        icon = MgIconType.CHIP,
                        iconTint = palette.blue,
                        title = "HASHRATE ACTUAL",
                        value = "${String.format(Locale.US, "%.2f", hr)} $unHr",
                        sub = "Prom 30m: ${String.format(Locale.US, "%.2f", hr30)}",
                        valueColor = palette.blue,
                        palette = palette
                    )
                    val tCol = if (tMax >= 85) palette.red else if (tMax >= 75) palette.amber else palette.green
                    ProKpiCard(
                        modifier = Modifier.weight(1f),
                        icon = MgIconType.THERMO,
                        iconTint = tCol,
                        title = "TEMPERATURA MÁX",
                        value = "${tMax}°C",
                        sub = if (tAmb > 0) "Exterior: ${tAmb}°C" else "Tiempo real",
                        valueColor = tCol,
                        palette = palette,
                        progressFraction = (tMax / 100f).coerceIn(0f, 1f),
                        progressColor = tCol
                    )
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProKpiCard(
                        modifier = Modifier.weight(1f),
                        icon = MgIconType.ZAP,
                        iconTint = palette.cyan,
                        title = "CONSUMO / EFIC.",
                        value = "$consKw kW",
                        sub = "$efi $unEfi",
                        valueColor = palette.cyan,
                        palette = palette
                    )
                    ProKpiCard(
                        modifier = Modifier.weight(1f),
                        icon = MgIconType.SHIELD,
                        iconTint = palette.textMain,
                        title = "UPTIME / HW ERR",
                        value = uptime,
                        sub = "HW Err: ${detail?.errores ?: initialMiner.errores}",
                        valueColor = palette.textMain,
                        palette = palette
                    )
                }
            }

            // Centro de Control Completo
            item {
                SectionCard(palette = palette) {
                    Text("CENTRO DE CONTROL", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ControlActionTile(Modifier.weight(1f), MgIconType.RESTART, "Reiniciar", palette.amber, palette, enabled = !sendingCmd) {
                            pendingConfirmCmd = "restart" to "¿Reiniciar minero?"
                        }
                        ControlActionTile(Modifier.weight(1f), MgIconType.LED, "LED", palette.gold, palette, enabled = !sendingCmd) {
                            executeCommand("blink_on")
                        }
                        ControlActionTile(
                            Modifier.weight(1f),
                            if (esSleep) MgIconType.PLAY else MgIconType.PAUSE,
                            if (esSleep) "Reanudar" else "Reposo",
                            if (esSleep) palette.green else palette.red,
                            palette,
                            enabled = !sendingCmd
                        ) {
                            pendingConfirmCmd = if (esSleep) ("normal" to "¿Reanudar minado?") else ("sleep" to "¿Poner ASIC en reposo?")
                        }
                    }

                    Text("PERFIL DE POTENCIA (OVERCLOCK)", color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ControlActionTile(Modifier.weight(1f), MgIconType.ZAP, "Low", palette.cyan, palette, enabled = !sendingCmd) {
                            pendingConfirmCmd = "profile_low" to "¿Aplicar perfil Low (Eco)?"
                        }
                        ControlActionTile(Modifier.weight(1f), MgIconType.ZAP, "Normal", palette.green, palette, enabled = !sendingCmd) {
                            pendingConfirmCmd = "profile_normal" to "¿Aplicar perfil Normal?"
                        }
                        ControlActionTile(Modifier.weight(1f), MgIconType.ZAP, "High", palette.red, palette, enabled = !sendingCmd) {
                            pendingConfirmCmd = "profile_high" to "¿Aplicar perfil High (Turbo)?"
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ControlActionTile(Modifier.weight(1f), MgIconType.GLOBE, "Editar Pools", palette.blue, palette) {
                            showPoolsModal = true
                        }
                        ControlActionTile(Modifier.weight(1f), MgIconType.WIFI, "Red LAN", palette.purple, palette) {
                            showNetModal = true
                        }
                        ControlActionTile(Modifier.weight(1f), MgIconType.EXTERNAL, "Web Proxy", palette.cyan, palette) {
                            val ag = detail?.agentId?.ifEmpty { initialMiner.agentId } ?: initialMiner.agentId
                            onOpenWebPage("/proxy/${initialMiner.ip}/?agent=$ag")
                        }
                    }
                }
            }

            item {
                NativeChartCanvas(
                    puntos = detail?.puntos ?: emptyList(),
                    unidad = unHr,
                    rangoSeleccionado = rango,
                    cargandoRango = loading && (rango == "7d" || rango == "30d" || detail == null),
                    isLightTheme = isLightTheme,
                    onRangeSelected = { nuevo -> rango = nuevo }
                )
            }

            // Protección Individual
            item {
                SectionCard(palette = palette) {
                    Text("PROTECCIÓN TÉRMICA & WATCHDOG", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    ProSwitchRow("Watchdog Automático", "Reinicia si el equipo cae a 0 $unHr", wdOn, palette) { wdOn = it }
                    ProSwitchRow("Corte Térmico Individual", "Pasa a reposo si supera límite °C", corteOn, palette) { corteOn = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                        ProInputField(corteTempTxt, { corteTempTxt = it }, "85", palette, "Límite °C", keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
                        Button(
                            onClick = {
                                scope.launch {
                                    val tLim = corteTempTxt.toIntOrNull()?.coerceIn(60, 105) ?: 85
                                    val res = AppApiClient.saveMinerProtection(apiKey, initialMiner.ip, corteOn, tLim, wdOn)
                                    onShowToast(if (res.ok) (res.data ?: "Guardado") else (res.errorMsg ?: "Error"))
                                }
                            },
                            modifier = Modifier.height(42.dp),
                            shape = RoundedCornerShape(9.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                        ) {
                            Text("Guardar", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Consola de Diagnóstico
            item {
                SectionCard(palette = palette) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MgVectorIcon(icon = MgIconType.TERMINAL, tint = palette.green, size = 16.dp)
                        Text("CONSOLA DE DIAGNÓSTICO", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("get_log" to "Kernel Log", "hlog" to "hlog (Placas)", "clog" to "clog", "dlog" to "dlog").forEach { (cmd, lbl) ->
                            FilterPill(lbl, activeLogTab == cmd, palette, palette.cyan) { requestDiagLog(cmd) }
                        }
                    }
                    if (activeLogTab != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 260.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(palette.wellDeep)
                                .border(1.dp, palette.cyan.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp)
                        ) {
                            Text(
                                text = if (loadingLog && logContent.isEmpty()) "Cargando log..." else logContent,
                                color = palette.green,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
            }

            val cadenas = detail?.cadenas.orEmpty()
            if (cadenas.isNotEmpty()) {
                item {
                    SectionCard(palette = palette) {
                        Text("PLACAS HASH (${cadenas.size})", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        cadenas.forEach { c ->
                            val chCol = if (c.tempChip >= 85) palette.red else if (c.tempChip >= 75) palette.amber else palette.green
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.well)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Placa #${c.id} · ${c.chips} chips · ${c.freq} MHz", color = palette.textMain, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text("${String.format(Locale.US, "%.2f", c.hr)} $unHr", color = palette.blue, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Chip ${c.tempChip}°C · PCB ${c.tempPcb}°C", color = chCol, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    Text("HW: ${c.hw}", color = if (c.hw > 50) palette.amber else palette.textMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }

            val pools = detail?.pools.orEmpty()
            if (pools.isNotEmpty()) {
                item {
                    SectionCard(palette = palette) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("POOLS CONFIGURADOS", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("Editar ›", color = palette.cyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { showPoolsModal = true })
                        }
                        pools.forEach { pool ->
                            val alive = pool.status.equals("Alive", ignoreCase = true) || pool.status.equals("Active", ignoreCase = true)
                            val totS = pool.acc + pool.rej
                            val rejPct = if (totS > 0) (pool.rej.toDouble() / totS.toDouble()) * 100.0 else 0.0
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.well)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Pool #${pool.idx}", color = palette.textMain, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    StatusPillBadge(pool.status, if (alive) palette.green else palette.red, showDot = false)
                                }
                                Text(pool.url, color = palette.cyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "Worker: ${pool.worker} · Acc ${pool.acc} / Rej ${pool.rej} (${String.format(Locale.US, "%.2f", rejPct)}%)",
                                    color = palette.textMuted,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(palette = palette) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("RED Y HARDWARE", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text("Configurar LAN ›", color = palette.cyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { showNetModal = true })
                    }
                    InfoPairRow("Ventiladores", detail?.fans ?: initialMiner.fans, palette)
                    InfoPairRow("MAC", detail?.mac ?: initialMiner.mac, palette)
                    InfoPairRow("Serial", detail?.serial ?: "-", palette)
                    InfoPairRow("Firmware", detail?.firmware ?: initialMiner.firmware, palette)
                    InfoPairRow("Hostname", "${detail?.hostname ?: "-"} (${detail?.netProto ?: "Static"})", palette)
                    if (!detail?.gateway.isNullOrEmpty()) {
                        InfoPairRow("Gateway", detail!!.gateway, palette)
                    }
                }
            }
        }
    }
}
