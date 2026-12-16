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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale

enum class AppTab(val label: String, val iconText: String) {
    RESUMEN("Resumen", "📊"),
    MINEROS("Mineros", "⛏️"),
    GRANJAS("Granjas", "🏭"),
    AGENTE("Agente", "📱")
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

private data class MgPalette(
    val bg: Color,
    val topBar: Color,
    val card: Color,
    val well: Color,
    val border: Color,
    val textMain: Color,
    val textSec: Color,
    val textMuted: Color,
    val blue: Color,
    val cyan: Color,
    val green: Color,
    val amber: Color,
    val red: Color,
    val gold: Color
)

private fun paletteFor(light: Boolean): MgPalette = if (light) {
    MgPalette(
        bg = Color(0xFFF1F5F9),
        topBar = Color(0xFFFFFFFF),
        card = Color(0xFFFFFFFF),
        well = Color(0xFFF8FAFC),
        border = Color(0xFFCBD5E1),
        textMain = Color(0xFF0F172A),
        textSec = Color(0xFF334155),
        textMuted = Color(0xFF64748B),
        blue = Color(0xFF2563EB),
        cyan = Color(0xFF0284C7),
        green = Color(0xFF059669),
        amber = Color(0xFFD97706),
        red = Color(0xFFDC2626),
        gold = Color(0xFFD97706)
    )
} else {
    MgPalette(
        bg = Color(0xFF0D0F17),
        topBar = Color(0xFF12141F),
        card = Color(0xFF161926),
        well = Color(0xFF0A0C12),
        border = Color(0xFF25283A),
        textMain = Color(0xFFFFFFFF),
        textSec = Color(0xFFCBD5E1),
        textMuted = Color(0xFF9499B0),
        blue = Color(0xFF3366FF),
        cyan = Color(0xFF38BDF8),
        green = Color(0xFF00E676),
        amber = Color(0xFFFFB300),
        red = Color(0xFFFF5252),
        gold = Color(0xFFFFD54F)
    )
}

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

    if (selectedMiner != null) {
        MinerDetailNativeScreen(
            context = context,
            palette = p,
            isLightTheme = isLightTheme,
            apiKey = apiKey,
            ownerKey = username.ifEmpty { apiKey },
            initialMiner = selectedMiner,
            onBack = { onSelectMiner(null) },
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
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.logo_minergris),
                        contentDescription = "MinerGris",
                        modifier = Modifier.size(30.dp)
                    )
                    Column {
                        Text(
                            text = "MinerGris",
                            color = p.textMain,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val subLabel = when {
                            loadingDash && dashboard == null -> "Sincronizando..."
                            networkError != null && dashboard != null -> "Caché local · Sin red"
                            dashboard != null -> "@${dashboard!!.usuario.username.ifEmpty { username }} · ${dashboard!!.usuario.plan}"
                            else -> "@$username"
                        }
                        Text(
                            text = subLabel,
                            color = if (networkError != null) p.amber else p.textMuted,
                            fontSize = 11.sp
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallActionPill(
                        text = if (loadingDash) "⏳" else "↻",
                        palette = p,
                        onClick = { if (!loadingDash) refreshTrigger++ }
                    )
                    SmallActionPill(
                        text = if (isLightTheme) "🌙" else "☀️",
                        palette = p,
                        onClick = onToggleTheme
                    )
                }
            }
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.topBar)
                    .border(1.dp, p.border)
                    .padding(vertical = 6.dp, horizontal = 6.dp),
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
                        Text(text = tab.iconText, fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            color = if (active) p.blue else p.textMuted,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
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
                    Text("Cargando telemetría de tus mineros...", color = p.textMuted, fontSize = 13.sp)
                }
            } else if (dashboard == null && networkError != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("⚠️", fontSize = 36.sp)
                    Spacer(modifier = Modifier.height(8.dp))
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
                        dash = dash,
                        agentSnapshot = agentSnapshot,
                        onOpenMiner = { onSelectMiner(it) },
                        onGoToMineros = { onSelectTab(AppTab.MINEROS) },
                        onOpenAgenteLocal = onOpenAgenteLocal,
                        onOpenWebPage = onOpenWebPage
                    )
                    AppTab.MINEROS -> MinerosNativeScreen(
                        palette = p,
                        dash = dash,
                        onOpenMiner = { onSelectMiner(it) }
                    )
                    AppTab.GRANJAS -> GranjasNativeScreen(
                        palette = p,
                        dash = dash,
                        onOpenWebPage = onOpenWebPage
                    )
                    AppTab.AGENTE -> AgenteTabScreen(
                        palette = p,
                        usuario = dash.usuario,
                        agentSnapshot = agentSnapshot,
                        onOpenAgenteLocal = onOpenAgenteLocal,
                        onToggleAgenteService = onToggleAgenteService,
                        onOpenWebPage = onOpenWebPage,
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
        Spacer(modifier = Modifier.height(28.dp))
        Image(
            painter = painterResource(id = R.drawable.logo_minergris),
            contentDescription = "MinerGris",
            modifier = Modifier.size(86.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text("MinerGris", color = palette.textMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("ASIC & Farm Monitor · Gris Systems", color = palette.textMuted, fontSize = 12.5.sp)

        Spacer(modifier = Modifier.height(26.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.card)
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Iniciar Sesión", color = palette.textMain, fontSize = 17.sp, fontWeight = FontWeight.Bold)

            NativeInputField(
                value = user,
                onValueChange = { user = it },
                placeholder = "Usuario o correo",
                palette = palette,
                imeAction = ImeAction.Next
            )

            NativeInputField(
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
                Text(
                    text = if (showPass) "🙈 Ocultar clave" else "👁 Mostrar clave",
                    color = palette.cyan,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable { showPass = !showPass }
                )
                Text(
                    text = "¿Olvidaste tu clave?",
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable { onOpenWebPage("/recuperar") }
                )
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    color = palette.red,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Button(
                onClick = { submit() },
                enabled = !loading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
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
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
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
    dash: AppDashboardData,
    agentSnapshot: AgentLocalSnapshot,
    onOpenMiner: (MineroItem) -> Unit,
    onGoToMineros: () -> Unit,
    onOpenAgenteLocal: () -> Unit,
    onOpenWebPage: (String) -> Unit
) {
    val r = dash.resumen
    val btc = dash.red
    val alertas = remember(dash.mineros) {
        dash.mineros.filter { !it.online || it.tempMax >= 78 || it.errores > 50 }.take(5)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard(
                    modifier = Modifier.weight(1f),
                    title = "HASHRATE TOTAL",
                    value = if (r.hashrateTh > 0) "${String.format(Locale.US, "%.1f", r.hashrateTh)} TH/s"
                    else if (r.ksolTotal > 0) "${String.format(Locale.US, "%.1f", r.ksolTotal)} kSol/s"
                    else "0.0 TH/s",
                    sub = "${r.consumoKw} kW consumo",
                    valueColor = palette.blue,
                    palette = palette
                )
                KpiCard(
                    modifier = Modifier.weight(1f),
                    title = "MINEROS EN LÍNEA",
                    value = "${r.online} / ${r.total}",
                    sub = if (r.offline > 0) "${r.offline} sin conexión" else "Flota operativa",
                    valueColor = if (r.offline > 0) palette.amber else palette.green,
                    palette = palette
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val btcStr = if (btc.precioBtc > 1000) "$${String.format(Locale.US, "%,.0f", btc.precioBtc)}" else "..."
                KpiCard(
                    modifier = Modifier.weight(1f),
                    title = "PRECIO BTC / RED",
                    value = btcStr,
                    sub = "Dif ${btc.dificultadT}T",
                    valueColor = palette.gold,
                    palette = palette
                )
                KpiCard(
                    modifier = Modifier.weight(1f),
                    title = "GANANCIA NETA / DÍA",
                    value = if (r.gananciaDiaUsd < 0) "-$${String.format(Locale.US, "%.2f", kotlin.math.abs(r.gananciaDiaUsd))}"
                    else "$${String.format(Locale.US, "%.2f", r.gananciaDiaUsd)}",
                    sub = "Bruto $${String.format(Locale.US, "%.2f", r.ingresoDiaUsd)}",
                    valueColor = if (r.gananciaDiaUsd < 0) palette.red else palette.green,
                    palette = palette
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.card)
                    .border(
                        1.dp,
                        if (agentSnapshot.running) palette.green.copy(alpha = 0.45f) else palette.border,
                        RoundedCornerShape(12.dp)
                    )
                    .clickable { onOpenAgenteLocal() }
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (agentSnapshot.running) "● Agente Local Activo (24/7)" else "○ Agente Local en Pausa",
                        color = if (agentSnapshot.running) palette.green else palette.amber,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (agentSnapshot.tunnel) "Túnel tiempo real conectado · ${agentSnapshot.minersCount} ASICs"
                        else "Toca para gestionar red LAN y escaneo",
                        color = palette.textMuted,
                        fontSize = 11.5.sp
                    )
                }
                Text("Abrir ›", color = palette.cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (alertas.isNotEmpty()) {
            item {
                Text(
                    text = "ATENCIÓN INMEDIATA (${alertas.size})",
                    color = palette.amber,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            items(alertas, key = { "${it.agentId}_${it.ip}" }) { m ->
                MinerRowCard(palette = palette, m = m, onClick = { onOpenMiner(m) })
            }
        } else if (dash.mineros.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("EQUIPOS DESTACADOS", color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Ver todos (${dash.mineros.size}) ›",
                        color = palette.cyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onGoToMineros() }
                    )
                }
            }
            items(dash.mineros.take(5), key = { "${it.agentId}_${it.ip}" }) { m ->
                MinerRowCard(palette = palette, m = m, onClick = { onOpenMiner(m) })
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text("HERRAMIENTAS WEB", color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WebShortcutChip("🔔 Alertas", palette) { onOpenWebPage("/alertas") }
                if (!BuildConfig.ES_GOOGLE_PLAY) {
                    WebShortcutChip("⭐ Plan Pro", palette) { onOpenWebPage("/plan") }
                }
                WebShortcutChip("⚙️ Ajustes", palette) { onOpenWebPage("/ajustes") }
                if (dash.usuario.username.equals("Admin", ignoreCase = true)) {
                    WebShortcutChip("🛡️ Admin", palette) { onOpenWebPage("/admin") }
                }
            }
        }
    }
}

@Composable
private fun MinerosNativeScreen(
    palette: MgPalette,
    dash: AppDashboardData,
    onOpenMiner: (MineroItem) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filterState by remember { mutableStateOf("all") }
    var selectedFarm by remember { mutableStateOf("all") }

    val farmsList = remember(dash.mineros) {
        dash.mineros.map { it.granjaNombre }.distinct().sorted()
    }

    val filtered = remember(dash.mineros, query, filterState, selectedFarm) {
        val q = query.trim().lowercase()
        dash.mineros.filter { m ->
            val passFarm = (selectedFarm == "all" || m.granjaNombre == selectedFarm)
            val passState = when (filterState) {
                "online" -> m.online && !m.esSleep
                "offline" -> !m.online
                "alerta" -> m.online && (m.tempMax >= 75 || m.errores > 50 || m.pctRej > 1.5)
                "sleep" -> m.online && m.esSleep
                else -> true
            }
            val passQuery = q.isEmpty() ||
                m.nombre.lowercase().contains(q) ||
                m.ip.lowercase().contains(q) ||
                m.modelo.lowercase().contains(q) ||
                m.worker1.lowercase().contains(q)
            passFarm && passState && passQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.topBar)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NativeInputField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Buscar por nombre, IP, modelo o worker...",
                palette = palette
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChipPill("Todos (${dash.resumen.total})", filterState == "all", palette) { filterState = "all" }
                FilterChipPill("Minando (${dash.resumen.minando})", filterState == "online", palette) { filterState = "online" }
                FilterChipPill("Offline (${dash.resumen.offline})", filterState == "offline", palette) { filterState = "offline" }
                FilterChipPill("Alerta (${dash.resumen.alertaTemp + dash.resumen.alertaHw})", filterState == "alerta", palette) { filterState = "alerta" }
                if (dash.resumen.sleep > 0) {
                    FilterChipPill("Reposo (${dash.resumen.sleep})", filterState == "sleep", palette) { filterState = "sleep" }
                }
            }

            if (farmsList.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChipPill("Todas las granjas", selectedFarm == "all", palette) { selectedFarm = "all" }
                    farmsList.forEach { fn ->
                        FilterChipPill(fn, selectedFarm == fn, palette) { selectedFarm = fn }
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
                    MinerRowCard(palette = palette, m = m, onClick = { onOpenMiner(m) })
                }
            }
        }
    }
}

@Composable
private fun GranjasNativeScreen(
    palette: MgPalette,
    dash: AppDashboardData,
    onOpenWebPage: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SEDES Y AGENTES (${dash.granjas.size})", color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "Gestionar en Web ›",
                    color = palette.cyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { onOpenWebPage("/granjas") }
                )
            }
        }

        if (dash.granjas.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.card)
                        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Aún no tienes granjas registradas", color = palette.textMuted, fontSize = 13.sp)
                }
            }
        } else {
            items(dash.granjas, key = { it.farmId }) { g ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.card)
                        .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(g.nombre, color = palette.textMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                            val loc = listOf(g.ciudad, g.pais).filter { it.isNotEmpty() }.joinToString(", ")
                            if (loc.isNotEmpty()) {
                                Text(loc, color = palette.textMuted, fontSize = 11.5.sp)
                            }
                        }
                        Text(
                            text = "${g.online}/${g.total} · ${String.format(Locale.US, "%.1f", g.hashrateTh)} TH/s",
                            color = palette.blue,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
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
                                    .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${if (ag.online) "●" else "○"} ${ag.device}",
                                        color = if (ag.online) palette.green else palette.textMuted,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val sub = buildString {
                                        append(ag.runMode)
                                        if (ag.localIp.isNotEmpty()) append(" · ${ag.localIp}")
                                        if (ag.appVersion.isNotEmpty()) append(" · v${ag.appVersion}")
                                    }
                                    Text(sub, color = palette.textMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                                if (ag.batteryPct >= 0) {
                                    Text(
                                        text = "${if (ag.charging) "⚡" else "🔋"}${ag.batteryPct}%",
                                        color = if (ag.batteryPct <= 20 && !ag.charging) palette.red else palette.textSec,
                                        fontSize = 11.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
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
private fun AgenteTabScreen(
    palette: MgPalette,
    usuario: UsuarioInfo,
    agentSnapshot: AgentLocalSnapshot,
    onOpenAgenteLocal: () -> Unit,
    onToggleAgenteService: (Boolean) -> Unit,
    onOpenWebPage: (String) -> Unit,
    onLogout: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.card)
                .border(
                    1.dp,
                    if (agentSnapshot.running) palette.green.copy(alpha = 0.55f) else palette.border,
                    RoundedCornerShape(14.dp)
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (agentSnapshot.running) "● AGENTE ACTIVO 24/7" else "⏸ AGENTE EN PAUSA",
                color = if (agentSnapshot.running) palette.green else palette.amber,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Cuenta: ${usuario.username} (${usuario.plan}) · Red ${agentSnapshot.subnet}.x",
                color = palette.textSec,
                fontSize = 12.5.sp
            )
            Text(
                text = "ID Teléfono: ${agentSnapshot.agentId} · Último envío: ${agentSnapshot.lastSync}",
                color = palette.textMuted,
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = if (agentSnapshot.blindado) "🛡️ Blindaje 24/7 completo" else "⚠️ Blindaje 24/7 pendiente de permisos",
                color = if (agentSnapshot.blindado) palette.green else palette.amber,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = { onToggleAgenteService(!agentSnapshot.running) },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (agentSnapshot.running) palette.red else palette.blue
                )
            ) {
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
                Text("Configuración completa del Agente y Diagnóstico LAN", color = palette.cyan, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.card)
                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("PANEL WEB AVANZADO", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            WebMenuRow("🔔  Alertas, Telegram y Watchdog", palette) { onOpenWebPage("/alertas") }
            WebMenuRow("⚙️  Ajustes de Cuenta y Tarifa Eléctrica", palette) { onOpenWebPage("/ajustes") }
            if (!BuildConfig.ES_GOOGLE_PLAY) {
                WebMenuRow("⭐  Plan Pro y Facturación", palette) { onOpenWebPage("/plan") }
            }
            WebMenuRow("📡  Configuración Red / Granjas en Web", palette) { onOpenWebPage("/granjas") }
            WebMenuRow("🔒  Política de Privacidad", palette) { onOpenWebPage("/privacidad") }
            WebMenuRow("📄  Términos de Uso", palette) { onOpenWebPage("/terminos") }
            if (usuario.username.equals("Admin", ignoreCase = true)) {
                WebMenuRow("🛡️  Panel Administrador", palette) { onOpenWebPage("/admin") }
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

    fun executeCommand(cmd: String) {
        if (sendingCmd) return
        sendingCmd = true
        scope.launch {
            val agId = detail?.agentId?.ifEmpty { initialMiner.agentId } ?: initialMiner.agentId
            val res = AppApiClient.sendMinerCommand(apiKey, initialMiner.ip, cmd, agId)
            sendingCmd = false
            onShowToast(if (res.ok) (res.data ?: "Orden enviada") else (res.errorMsg ?: "Error"))
            if (res.ok) refreshTick++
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
                }) {
                    Text("Confirmar", color = palette.blue, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmCmd = null }) {
                    Text("Cancelar", color = palette.textMuted)
                }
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    SmallActionPill("←", palette) { onBack() }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = nom,
                            color = palette.textMain,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${initialMiner.ip} · $mod",
                            color = palette.textMuted,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val badgeCol = when {
                        !online -> palette.red
                        esSleep -> palette.amber
                        else -> palette.green
                    }
                    val badgeTxt = when {
                        !online -> "Offline"
                        esSleep -> "Reposo"
                        else -> "En línea"
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(badgeCol.copy(alpha = 0.16f))
                            .border(1.dp, badgeCol.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(badgeTxt, color = badgeCol, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    SmallActionPill(if (loading) "⏳" else "↻", palette) {
                        if (!loading) refreshTick++
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(palette.bg),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(
                        modifier = Modifier.weight(1f),
                        title = "HASHRATE ACTUAL",
                        value = "${String.format(Locale.US, "%.2f", hr)} $unHr",
                        sub = "Prom 30m: ${String.format(Locale.US, "%.2f", hr30)}",
                        valueColor = palette.blue,
                        palette = palette
                    )
                    KpiCard(
                        modifier = Modifier.weight(1f),
                        title = "TEMPERATURA MÁX",
                        value = "${tMax}°C",
                        sub = if (tAmb > 0) "Ambiente: ${tAmb}°C" else "Tiempo real",
                        valueColor = if (tMax >= 85) palette.red else if (tMax >= 75) palette.amber else palette.green,
                        palette = palette
                    )
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(
                        modifier = Modifier.weight(1f),
                        title = "CONSUMO / EFIC.",
                        value = "$consKw kW",
                        sub = "$efi $unEfi",
                        valueColor = palette.cyan,
                        palette = palette
                    )
                    KpiCard(
                        modifier = Modifier.weight(1f),
                        title = "UPTIME / ERRORES",
                        value = uptime,
                        sub = "HW Err: ${detail?.errores ?: initialMiner.errores}",
                        valueColor = palette.textMain,
                        palette = palette
                    )
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ControlButton(
                        modifier = Modifier.weight(1f),
                        label = "🔄 Reiniciar",
                        accent = palette.amber,
                        palette = palette,
                        enabled = !sendingCmd
                    ) {
                        pendingConfirmCmd = "restart" to "¿Reiniciar minero?"
                    }
                    ControlButton(
                        modifier = Modifier.weight(1f),
                        label = "💡 LED",
                        accent = palette.cyan,
                        palette = palette,
                        enabled = !sendingCmd
                    ) {
                        executeCommand("blink_on")
                    }
                    ControlButton(
                        modifier = Modifier.weight(1f),
                        label = if (esSleep) "▶ Reanudar" else "⏸ Reposo",
                        accent = if (esSleep) palette.green else palette.red,
                        palette = palette,
                        enabled = !sendingCmd
                    ) {
                        if (esSleep) {
                            pendingConfirmCmd = "normal" to "¿Reanudar minado?"
                        } else {
                            pendingConfirmCmd = "sleep" to "¿Poner ASIC en reposo?"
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

            val cadenas = detail?.cadenas.orEmpty()
            if (cadenas.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.card)
                            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("PLACAS HASH (${cadenas.size})", color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        cadenas.forEach { c ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.well)
                                    .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Placa #${c.id}", color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text("${c.chips} chips · HW ${c.hw}", color = palette.textMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        "${String.format(Locale.US, "%.2f", c.hr)} $unHr",
                                        color = palette.blue,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        "Chip ${c.tempChip}°C · PCB ${c.tempPcb}°C",
                                        color = if (c.tempChip >= 85) palette.red else palette.amber,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val pools = detail?.pools.orEmpty()
            if (pools.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.card)
                            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("POOLS CONFIGURADOS", color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        pools.forEach { pool ->
                            val alive = pool.status.equals("Alive", ignoreCase = true) || pool.status.equals("Active", ignoreCase = true)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.well)
                                    .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Pool #${pool.idx}", color = palette.textMain, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        pool.status,
                                        color = if (alive) palette.green else palette.red,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(pool.url, color = palette.cyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Worker: ${pool.worker} · Acc: ${pool.acc} / Rej: ${pool.rej}", color = palette.textMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.card)
                        .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text("RED Y HARDWARE", color = palette.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    InfoPairRow("Fans", detail?.fans ?: initialMiner.fans, palette)
                    InfoPairRow("MAC", detail?.mac ?: initialMiner.mac, palette)
                    InfoPairRow("Serial", detail?.serial ?: "-", palette)
                    InfoPairRow("Firmware", detail?.firmware ?: initialMiner.firmware, palette)
                    InfoPairRow("Red LAN", "${detail?.hostname ?: "-"} (${detail?.netProto ?: "Static"})", palette)
                }
            }
        }
    }
}

@Composable
private fun KpiCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    sub: String,
    valueColor: Color,
    palette: MgPalette
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Text(title, color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, color = valueColor, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(modifier = Modifier.height(2.dp))
        Text(sub, color = palette.textSec, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MinerRowCard(
    palette: MgPalette,
    m: MineroItem,
    onClick: () -> Unit
) {
    val dotCol = when {
        !m.online -> palette.red
        m.esSleep -> palette.amber
        m.tempMax >= 85 -> palette.red
        else -> palette.green
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(dotCol))
                Column(modifier = Modifier.weight(1f)) {
                    Text(m.nombre, color = palette.textMain, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${m.ip} · ${m.modelo} · ${m.granjaNombre}", color = palette.textMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (m.online) "${String.format(Locale.US, "%.1f", m.hashrate)} ${m.unidad}" else "Offline",
                    color = if (m.online) palette.blue else palette.red,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = if (m.online) "${m.tempMax}°C · ${m.consumoKw} kW" else m.uptime,
                    color = if (m.tempMax >= 80 && m.online) palette.amber else palette.textSec,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun SmallActionPill(text: String, palette: MgPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.well)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FilterChipPill(label: String, active: Boolean, palette: MgPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) palette.blue.copy(alpha = 0.16f) else palette.well)
            .border(1.dp, if (active) palette.blue else palette.border, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (active) palette.blue else palette.textMuted,
            fontSize = 11.5.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun WebShortcutChip(label: String, palette: MgPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(label, color = palette.textSec, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun WebMenuRow(label: String, palette: MgPalette, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.well)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text("›", color = palette.cyan, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ControlButton(
    modifier: Modifier = Modifier,
    label: String,
    accent: Color,
    palette: MgPalette,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun InfoPairRow(label: String, value: String, palette: MgPalette) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = palette.textMuted, fontSize = 12.sp)
        Text(value, color = palette.textMain, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun NativeInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: MgPalette,
    isPassword: Boolean = false,
    imeAction: ImeAction = ImeAction.Search,
    onDone: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.well)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp)
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = palette.textMuted, fontSize = 13.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = palette.textMain, fontSize = 13.5.sp),
            cursorBrush = SolidColor(palette.blue),
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Text,
                imeAction = imeAction
            ),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
