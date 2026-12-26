package com.elminerogris.agente

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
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
    CUENTA("Cuenta", MgIconType.USER)
}

data class AgentLocalSnapshot(
    val running: Boolean = false,
    val tunnel: Boolean = false,
    val minersCount: Int = 0,
    val blindado: Boolean = false,
    val agentId: String = "",
    val lastSync: String = "Esperando...",
    val subnet: String = "192.168.0",
    val gpsEnabled: Boolean = false,
    val batteryOk: Boolean = false,
    val notifOk: Boolean = false,
    val oemAck: Boolean = true,
    val oemTitle: String = "",
    val oemSteps: String = ""
)

@Composable
fun MinerGrisAppRoot(
    context: android.content.Context,
    username: String,
    apiKey: String,
    isLightTheme: Boolean,
    themeMode: String = "auto",
    agentSnapshot: AgentLocalSnapshot,
    selectedTab: AppTab,
    selectedMiner: MineroItem?,
    onSelectTab: (AppTab) -> Unit,
    onSelectMiner: (MineroItem?) -> Unit,
    onToggleTheme: () -> Unit,
    onSetThemeMode: (String) -> Unit = {},
    langMode: String = "auto",
    onSetLangMode: (String) -> Unit = {},
    onLoginSuccess: (JSONObject) -> Unit,
    onOpenAgenteLocal: () -> Unit,
    onToggleAgenteService: (Boolean) -> Unit,
    onToggleGps: (Boolean) -> Unit = {},
    onRequestBatteryShield: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onOpenOemSettings: () -> Unit = {},
    onToggleOemAck: () -> Unit = {},
    onRunDiagnostics: () -> Unit = {},
    onOpenAgentLog: () -> Unit = {},
    onOpenWifiSettings: () -> Unit = {},
    onOpenWebPage: (String) -> Unit,
    onCredentialsUpdated: (String?, String?) -> Unit = { _, _ -> },
    onCheckUpdate: () -> Unit = {},
    onLogout: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val p = remember(isLightTheme) { paletteFor(isLightTheme) }

    if (apiKey.isEmpty()) {
        LoginNativeScreen(
            palette = p,
            langMode = langMode,
            onSetLangMode = onSetLangMode,
            onLoginSuccess = onLoginSuccess,
            onShowToast = onShowToast
        )
        return
    }

    var supportTarget by remember(apiKey) { mutableStateOf<Pair<String, String>?>(null) }
    val effectiveApiKey = supportTarget?.second ?: apiKey
    val effectiveUsername = supportTarget?.first ?: username

    var dashboard by remember(effectiveApiKey) {
        mutableStateOf(AppCacheStore.loadDashboard(context, effectiveUsername.ifEmpty { effectiveApiKey }))
    }
    var loadingDash by remember { mutableStateOf(false) }
    var networkError by remember { mutableStateOf<String?>(null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var showScannerModal by remember { mutableStateOf(false) }
    var showQuickJump by remember { mutableStateOf(false) }
    var minerosSearchActive by remember { mutableStateOf(false) }
    var minerosSearchQuery by remember { mutableStateOf("") }
    var minerosFilterRequest by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var pendingMinerSectionKey by remember { mutableStateOf<String?>(null) }
    var focusCuentaAgenteNonce by remember { mutableIntStateOf(0) }
    val infoAnchorState = remember { InfoAnchorState() }

    LaunchedEffect(effectiveApiKey, refreshTrigger) {
        loadingDash = true
        val res = AppApiClient.fetchDashboard(effectiveApiKey)
        loadingDash = false
        if (res.unauthorized) {
            if (supportTarget != null) {
                supportTarget = null
                onShowToast(mTr("Sesión de soporte expirada; regresando a @Admin"))
            } else {
                onShowToast(mTr("Sesión expirada, inicia sesión nuevamente"))
                onLogout()
            }
            return@LaunchedEffect
        }
        if (res.ok && res.data != null) {
            dashboard = res.data
            networkError = null
            res.rawJson?.let { AppCacheStore.saveDashboard(context, effectiveUsername.ifEmpty { effectiveApiKey }, it) }
        } else {
            networkError = res.errorMsg ?: mTr("Sin conexión")
        }
    }

    LaunchedEffect(effectiveApiKey, selectedMiner?.ip) {
        while (isActive) {
            delay(20_000L)
            if (selectedMiner == null) {
                val res = AppApiClient.fetchDashboard(effectiveApiKey)
                if (res.ok && res.data != null) {
                    dashboard = res.data
                    networkError = null
                    res.rawJson?.let { AppCacheStore.saveDashboard(context, effectiveUsername.ifEmpty { effectiveApiKey }, it) }
                }
            }
        }
    }

    if (showScannerModal) {
        SmartScannerModal(
            palette = p,
            apiKey = effectiveApiKey,
            granjas = dashboard?.granjas ?: emptyList(),
            existingMiners = dashboard?.mineros ?: emptyList(),
            onDismiss = { showScannerModal = false },
            onAdded = { refreshTrigger++ },
            onShowToast = onShowToast
        )
    }

    if (showQuickJump && dashboard != null) {
        QuickJumpSearchModal(
            palette = p,
            dash = dashboard!!,
            onDismiss = { showQuickJump = false },
            onSelectMiner = { onSelectMiner(it) },
            onSelectTab = { onSelectTab(it) },
            onOpenScanner = { showScannerModal = true }
        )
    }

    CompositionLocalProvider(LocalInfoAnchorState provides infoAnchorState) {
        TrackInfoTapHost(
            anchorState = infoAnchorState,
            modifier = Modifier.fillMaxSize()
        ) {
            if (selectedMiner != null) {
                key(effectiveApiKey, selectedMiner.agentId, selectedMiner.farmId, selectedMiner.ip) {
                    MinerDetailNativeScreen(
                        context = context,
                        palette = p,
                        isLightTheme = isLightTheme,
                        apiKey = effectiveApiKey,
                        ownerKey = effectiveUsername.ifEmpty { effectiveApiKey },
                        initialMiner = selectedMiner,
                        siblingMiners = dashboard?.mineros ?: emptyList(),
                        initialSectionKey = pendingMinerSectionKey,
                        onSelectSiblingMiner = {
                            pendingMinerSectionKey = null
                            onSelectMiner(it)
                        },
                        onBack = {
                            pendingMinerSectionKey = null
                            onSelectMiner(null)
                            refreshTrigger++
                        },
                        onOpenWebPage = onOpenWebPage,
                        onUnauthorized = {
                            if (supportTarget != null) {
                                supportTarget = null
                                onSelectMiner(null)
                                onShowToast(mTr("Modo soporte finalizado"))
                            } else {
                                onShowToast(mTr("Sesión expirada"))
                                onLogout()
                            }
                        },
                        onShowToast = onShowToast
                    )
                }
            } else {
                Scaffold(
        containerColor = p.bg,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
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
                            val activeLang = LocalAppLang.current
                            val planLabel = MgI18n.trPlanName(dashboard?.usuario?.plan, activeLang)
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
                            loadingDash && dashboard == null -> tr("Sincronizando flota...")
                            networkError != null && dashboard != null -> tr("Caché local · Sin red")
                            dashboard != null -> "@${dashboard!!.usuario.username.ifEmpty { effectiveUsername }} · ${dashboard!!.resumen.online}/${dashboard!!.resumen.total} ${tr("en línea")}"
                            else -> "@$effectiveUsername"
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
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (dashboard != null || selectedTab == AppTab.MINEROS) {
                        val searchActiveMin = (selectedTab == AppTab.MINEROS && minerosSearchActive)
                        VectorActionPill(
                            icon = MgIconType.SEARCH,
                            palette = p,
                            tint = if (searchActiveMin) p.green else p.cyan,
                            highlightBorder = if (searchActiveMin) p.green.copy(alpha = 0.7f) else null
                        ) {
                            if (selectedTab == AppTab.MINEROS) {
                                minerosSearchActive = !minerosSearchActive
                                if (!minerosSearchActive) minerosSearchQuery = ""
                            } else {
                                showQuickJump = true
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background((if (agentSnapshot.running) p.green else p.amber).copy(alpha = 0.14f))
                            .border(
                                1.dp,
                                (if (agentSnapshot.running) p.green else p.amber).copy(alpha = 0.45f),
                                RoundedCornerShape(999.dp)
                            )
                            .clickable { onSelectTab(AppTab.CUENTA) }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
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
                            text = if (agentSnapshot.running) tr("Agente") else tr("Pausa"),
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
                }
            }
            if (supportTarget != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(p.amber.copy(alpha = 0.16f))
                        .border(1.dp, p.amber.copy(alpha = 0.45f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        MgVectorIcon(icon = MgIconType.SHIELD_CHECK, tint = p.amber, size = 14.dp)
                        AutoSizeSingleLineText(
                            text = trf("Modo Soporte activo: viendo @%1\$s", supportTarget!!.first),
                            color = p.amber,
                            maxFontSize = 11.5.sp,
                            minFontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(p.red.copy(alpha = 0.18f))
                            .border(1.dp, p.red.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                            .clickable {
                                supportTarget = null
                                onSelectMiner(null)
                                refreshTrigger++
                                onShowToast(mTr("Saliste del Modo Soporte"))
                            }
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("Salir ✕"), color = p.red, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(p.topBar)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(p.borderSubtle)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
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
                                .border(
                                    width = 1.dp,
                                    color = if (active) p.cyan.copy(alpha = 0.28f) else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectTab(tab) }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            MgVectorIcon(
                                icon = tab.iconType,
                                tint = if (active) p.cyan else p.textMuted,
                                size = 18.dp
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            AutoSizeSingleLineText(
                                text = tr(tab.label),
                                color = if (active) p.textMain else p.textMuted,
                                maxFontSize = 10.5.sp,
                                minFontSize = 8.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        }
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
                MgShimmerDashboardSkeleton(palette = p)
            } else if (dashboard == null && networkError != null) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    MgVectorIcon(icon = MgIconType.WIFI, tint = p.amber, size = 40.dp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(networkError ?: tr("Sin conexión"), color = p.textMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { refreshTrigger++ },
                        colors = ButtonDefaults.buttonColors(containerColor = p.blue)
                    ) {
                        Text(tr("Reintentar"), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                val dash = dashboard ?: AppDashboardData()
                when (selectedTab) {
                    AppTab.RESUMEN -> ResumenNativeScreen(
                        palette = p,
                        isLightTheme = isLightTheme,
                        apiKey = effectiveApiKey,
                        dash = dash,
                        refreshing = loadingDash,
                        agentSnapshot = agentSnapshot,
                        onOpenMiner = {
                            pendingMinerSectionKey = null
                            onSelectMiner(it)
                        },
                        onOpenMinerAtSection = { minerItem, sectionKey ->
                            pendingMinerSectionKey = sectionKey
                            onSelectMiner(minerItem)
                        },
                        onGoToMineros = { onSelectTab(AppTab.MINEROS) },
                        onFilterToMineros = { filterKey ->
                            minerosFilterRequest = filterKey to ((minerosFilterRequest?.second ?: 0) + 1)
                            onSelectTab(AppTab.MINEROS)
                        },
                        onGoToGranjas = { onSelectTab(AppTab.GRANJAS) },
                        onGoToAlertas = { onSelectTab(AppTab.ALERTAS) },
                        onGoToCuenta = { onSelectTab(AppTab.CUENTA) },
                        onGoToAgente = {
                            focusCuentaAgenteNonce++
                            onSelectTab(AppTab.CUENTA)
                        },
                        onOpenScanner = { showScannerModal = true },
                        onRefresh = { refreshTrigger++ },
                        onUnauthorized = {
                            if (supportTarget != null) {
                                supportTarget = null
                                onShowToast(mTr("Modo soporte finalizado"))
                            } else {
                                onShowToast(mTr("Sesión expirada"))
                                onLogout()
                            }
                        },
                        onShowToast = onShowToast
                    )
                    AppTab.MINEROS -> MinerosNativeScreen(
                        palette = p,
                        apiKey = effectiveApiKey,
                        dash = dash,
                        refreshing = loadingDash,
                        searchQuery = minerosSearchQuery,
                        searchVisible = minerosSearchActive,
                        onSearchQueryChange = { minerosSearchQuery = it },
                        onCloseSearch = {
                            minerosSearchActive = false
                            minerosSearchQuery = ""
                        },
                        externalFilterRequest = minerosFilterRequest,
                        onConsumeExternalFilter = { minerosFilterRequest = null },
                        onOpenMiner = { onSelectMiner(it) },
                        onOpenScanner = { showScannerModal = true },
                        onRefresh = { refreshTrigger++ },
                        onUnauthorized = {
                            if (supportTarget != null) {
                                supportTarget = null
                                onShowToast(mTr("Modo soporte finalizado"))
                            } else {
                                onShowToast(mTr("Sesión expirada"))
                                onLogout()
                            }
                        },
                        onShowToast = onShowToast
                    )
                    AppTab.GRANJAS -> GranjasNativeScreen(
                        palette = p,
                        apiKey = effectiveApiKey,
                        dash = dash,
                        refreshing = loadingDash,
                        onOpenScanner = { showScannerModal = true },
                        onOpenMiner = { onSelectMiner(it) },
                        onOpenAgenteLocal = { onSelectTab(AppTab.CUENTA) },
                        onOpenWebPage = onOpenWebPage,
                        onRefresh = { refreshTrigger++ },
                        onUnauthorized = {
                            if (supportTarget != null) {
                                supportTarget = null
                                onShowToast(mTr("Modo soporte finalizado"))
                            } else {
                                onShowToast(mTr("Sesión expirada"))
                                onLogout()
                            }
                        },
                        onShowToast = onShowToast
                    )
                    AppTab.ALERTAS -> AlertasWatchdogNativeScreen(
                        palette = p,
                        apiKey = effectiveApiKey,
                        initialAlertas = dash.alertasRecientes,
                        onUnauthorized = {
                            if (supportTarget != null) {
                                supportTarget = null
                                onShowToast(mTr("Modo soporte finalizado"))
                            } else {
                                onShowToast(mTr("Sesión expirada"))
                                onLogout()
                            }
                        },
                        onShowToast = onShowToast
                    )
                    AppTab.CUENTA -> CuentaTabScreen(
                        palette = p,
                        isLightTheme = isLightTheme,
                        themeMode = themeMode,
                        langMode = langMode,
                        apiKey = effectiveApiKey,
                        usuario = dash.usuario,
                        minerosTotal = dash.resumen.total,
                        granjasUsadas = dash.granjas.size.coerceAtLeast(dash.usuario.granjasUsadas),
                        minerosList = dash.mineros,
                        agentSnapshot = agentSnapshot,
                        supportModeUser = supportTarget?.first,
                        focusAgenteNonce = focusCuentaAgenteNonce,
                        onSetThemeMode = onSetThemeMode,
                        onSetLangMode = onSetLangMode,
                        onSaved = { refreshTrigger++ },
                        onCredentialsUpdated = onCredentialsUpdated,
                        onOpenMiner = { onSelectMiner(it) },
                        onEnterSupportMode = { tUser, tKey ->
                            supportTarget = tUser to tKey
                            onSelectMiner(null)
                            onSelectTab(AppTab.RESUMEN)
                            refreshTrigger++
                        },
                        onExitSupportMode = {
                            supportTarget = null
                            onSelectMiner(null)
                            refreshTrigger++
                            onShowToast(mTr("Regresaste a tu cuenta @Admin"))
                        },
                        onToggleAgenteService = onToggleAgenteService,
                        onToggleGps = onToggleGps,
                        onRequestBatteryShield = onRequestBatteryShield,
                        onOpenNotificationSettings = onOpenNotificationSettings,
                        onOpenOemSettings = onOpenOemSettings,
                        onToggleOemAck = onToggleOemAck,
                        onRunDiagnostics = onRunDiagnostics,
                        onOpenAgentLog = onOpenAgentLog,
                        onOpenWifiSettings = onOpenWifiSettings,
                        onCheckUpdate = onCheckUpdate,
                        onLogout = onLogout,
                        onShowToast = onShowToast
                    )
                }
            }
        }
        }
            }
        }
    }
}

@Composable
private fun LanguagePickerDropdownChip(
    palette: MgPalette,
    langMode: String,
    onSelectLangMode: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val activeLang = LocalAppLang.current
    val sysLang = MgI18n.resolveSystemLang(ctx)
    val labelTxt = if (langMode == "auto") "${tr("Automático")} · ${activeLang.nativeName}" else "${activeLang.nativeName} (${activeLang.shortIso})"

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(palette.well)
                .border(1.dp, palette.cyan.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                .clickable { expanded = true }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            MgVectorIcon(icon = MgIconType.GLOBE, tint = palette.cyan, size = 13.dp)
            AutoSizeSingleLineText(
                text = "$labelTxt ▾",
                color = palette.textMain,
                maxFontSize = 11.sp,
                minFontSize = 8.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(palette.card)
                .heightIn(max = 420.dp)
        ) {
            DropdownMenuItem(
                text = {
                    val sel = langMode == "auto"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "AUTO",
                            color = if (sel) palette.cyan else palette.textMuted,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp
                        )
                        Text(
                            text = "${tr("Automático")} (${sysLang.nativeName})",
                            color = if (sel) palette.cyan else palette.textMain,
                            fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Medium,
                            fontSize = 12.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (sel) {
                            Text("✓", color = palette.cyan, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                        }
                    }
                },
                onClick = { onSelectLangMode("auto"); expanded = false }
            )
            HorizontalDivider(color = palette.borderSubtle)
            MgLang.entries.forEach { lOpt ->
                val sel = langMode == lOpt.code
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = lOpt.shortIso,
                                color = if (sel) palette.cyan else palette.textMuted,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.5.sp,
                                modifier = Modifier.width(24.dp)
                            )
                            Text(
                                text = lOpt.nativeName,
                                color = if (sel) palette.cyan else palette.textMain,
                                fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Medium,
                                fontSize = 12.5.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (sel) {
                                Text("✓", color = palette.cyan, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                        }
                    },
                    onClick = { onSelectLangMode(lOpt.code); expanded = false }
                )
            }
        }
    }
}

@Composable
private fun LoginNativeScreen(
    palette: MgPalette,
    langMode: String = "auto",
    onSetLangMode: (String) -> Unit = {},
    onLoginSuccess: (JSONObject) -> Unit,
    onShowToast: (String) -> Unit
) {
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showRegisterModal by remember { mutableStateOf(false) }
    var showRecoverModal by remember { mutableStateOf(false) }
    var legalDocIsPrivacy by remember { mutableStateOf<Boolean?>(null) }
    val scope = rememberCoroutineScope()

    if (showRegisterModal) {
        NativeRegisterDialog(
            palette = palette,
            onDismiss = { showRegisterModal = false },
            onSuccess = onLoginSuccess,
            onShowToast = onShowToast
        )
    }

    if (showRecoverModal) {
        NativeRecoverDialog(
            palette = palette,
            onDismiss = { showRecoverModal = false },
            onShowToast = onShowToast
        )
    }

    legalDocIsPrivacy?.let { isPriv ->
        NativeLegalDocumentDialog(isPrivacy = isPriv, palette = palette) { legalDocIsPrivacy = null }
    }

    fun submit() {
        if (user.trim().isEmpty() || pass.isEmpty()) {
            errorMsg = mTr("Ingresa tu usuario/correo y contraseña")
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
                errorMsg = res.errorMsg ?: mTr("Credenciales incorrectas")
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            LanguagePickerDropdownChip(palette = palette, langMode = langMode, onSelectLangMode = onSetLangMode)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Image(
            painter = painterResource(id = R.drawable.logo_minergris),
            contentDescription = "MinerGris",
            modifier = Modifier.size(84.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text("El Minero Gris", color = palette.textMain, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
        Text(tr("Telemetría Industrial ASIC · Gris Systems"), color = palette.textMuted, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(palette.card)
                .border(1.dp, palette.border, RoundedCornerShape(999.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                text = "Antminer · WhatsMiner · Avalon · Braiins / VNISH",
                color = palette.cyan,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        SectionCard(palette = palette) {
            Text(tr("Iniciar Sesión"), color = palette.textMain, fontSize = 17.sp, fontWeight = FontWeight.Bold)

            ProInputField(
                value = user,
                onValueChange = { user = it },
                placeholder = tr("Usuario o correo"),
                palette = palette,
                imeAction = ImeAction.Next
            )

            ProInputField(
                value = pass,
                onValueChange = { pass = it },
                placeholder = tr("Contraseña"),
                palette = palette,
                isPassword = !showPass,
                imeAction = ImeAction.Done,
                onDone = { submit() },
                trailingContent = {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { showPass = !showPass }
                            .padding(2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MgVectorIcon(
                            icon = if (showPass) MgIconType.EYE_OFF else MgIconType.EYE,
                            tint = palette.cyan,
                            size = 16.dp
                        )
                    }
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("¿Olvidaste tu clave?"),
                    color = palette.cyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { showRecoverModal = true }
                )
            }

            if (errorMsg != null) {
                Text(errorMsg!!, color = palette.red, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            }

            ProMetallicButton(
                text = if (loading) tr("Conectando al Panel...") else tr("Entrar al Panel"),
                onClick = { submit() },
                palette = palette,
                loading = loading,
                enabled = !loading
            )

            OutlinedButton(
                onClick = { showRegisterModal = true },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(tr("Crear cuenta gratis"), color = palette.cyan, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = tr("Política de Privacidad"),
                color = palette.textMuted,
                fontSize = 12.sp,
                modifier = Modifier.clickable { legalDocIsPrivacy = true }
            )
            Text("·", color = palette.textMuted, fontSize = 12.sp)
            Text(
                text = tr("Términos de Uso"),
                color = palette.textMuted,
                fontSize = 12.sp,
                modifier = Modifier.clickable { legalDocIsPrivacy = false }
            )
        }
    }
}

@Composable
private fun ResumenNativeScreen(
    palette: MgPalette,
    isLightTheme: Boolean,
    apiKey: String,
    dash: AppDashboardData,
    refreshing: Boolean = false,
    agentSnapshot: AgentLocalSnapshot,
    onOpenMiner: (MineroItem) -> Unit,
    onOpenMinerAtSection: (MineroItem, String) -> Unit,
    onGoToMineros: () -> Unit,
    onFilterToMineros: (String) -> Unit,
    onGoToGranjas: () -> Unit,
    onGoToAlertas: () -> Unit,
    onGoToCuenta: () -> Unit,
    onGoToAgente: () -> Unit,
    onOpenScanner: () -> Unit,
    onRefresh: () -> Unit,
    onUnauthorized: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val r = dash.resumen
    val btc = dash.red
    val allAlertas = remember(dash.mineros) {
        dash.mineros.filter { !it.online || isMinerThermalWarning(it) }
    }
    val criticosOnline = remember(dash.mineros) {
        dash.mineros.filter { isMinerThermalCritical(it) }
    }
    val onlineActivos = remember(dash.mineros) {
        dash.mineros.filter { it.online }.sortedByDescending { it.hashrate }
    }
    var userChoseVista by remember { mutableStateOf(false) }
    var vistaResumenLista by remember {
        mutableStateOf(if (onlineActivos.isNotEmpty() && criticosOnline.isEmpty()) "online" else "alertas")
    }
    LaunchedEffect(onlineActivos.size, criticosOnline.size, allAlertas.size) {
        if (!userChoseVista) {
            vistaResumenLista = when {
                onlineActivos.isNotEmpty() && criticosOnline.isEmpty() -> "online"
                allAlertas.isNotEmpty() -> "alertas"
                else -> "online"
            }
        }
    }
    val alertas = remember(allAlertas) { allAlertas.take(5) }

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

    val resumenScope = rememberCoroutineScope()
    var pickAsicActionSection by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showPickFarmPools by remember { mutableStateOf(false) }
    var poolsModalFarm by remember { mutableStateOf<GranjaItem?>(null) }
    var resActiveModule by remember { mutableStateOf<CuentaModuleType?>(null) }
    var showResPlanesModal by remember { mutableStateOf(false) }

    val resumenListState = rememberLazyListState()

    if (pickAsicActionSection != null) {
        val (pickerTitle, targetSection) = pickAsicActionSection!!
        AlertDialog(
            onDismissRequest = { pickAsicActionSection = null },
            containerColor = palette.card,
            title = {
                Text(pickerTitle, color = palette.textMain, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    items(dash.mineros, key = { "pick_${it.agentId}_${it.ip}" }) { m ->
                        val stCol = if (!m.online) palette.red else if (m.esSleep) palette.amber else palette.green
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(palette.well)
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(9.dp))
                                .clickable {
                                    pickAsicActionSection = null
                                    onOpenMinerAtSection(m, targetSection)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(stCol))
                                Column {
                                    Text(m.nombre.ifBlank { m.ip }, color = palette.textMain, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text(m.modelo.ifBlank { m.ip }, color = palette.textMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Text(
                                text = if (targetSection == "md_red_lan") m.ip else if (m.online) "${String.format(Locale.US, "%.1f", m.hashrate)} ${m.unidad}" else tr("Sin conexión"),
                                color = if (targetSection == "md_red_lan") palette.cyan else if (m.online) palette.blue else palette.red,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pickAsicActionSection = null }) {
                    Text(tr("Cerrar"), color = palette.textSec)
                }
            }
        )
    }

    if (showPickFarmPools) {
        AlertDialog(
            onDismissRequest = { showPickFarmPools = false },
            containerColor = palette.card,
            title = {
                Text(tr("Elegir Granja · Pools"), color = palette.textMain, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    items(dash.granjas, key = { "pickfarm_${it.farmId}" }) { g ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(palette.well)
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(9.dp))
                                .clickable {
                                    showPickFarmPools = false
                                    poolsModalFarm = g
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(g.nombre, color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(g.ciudad.ifEmpty { tr("Sin ubicación GPS") }, color = palette.textMuted, fontSize = 10.5.sp)
                            }
                            Text(
                                text = MgI18n.trOnCountBadge(g.online, g.total, LocalAppLang.current),
                                color = if (g.online > 0) palette.green else palette.textMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPickFarmPools = false }) {
                    Text(tr("Cerrar"), color = palette.textSec)
                }
            }
        )
    }

    if (poolsModalFarm != null) {
        val g = poolsModalFarm!!
        val gMiners = remember(dash.mineros, g.farmId, g.agentId) {
            dash.mineros.filter { m ->
                m.farmId == g.farmId || (m.farmId.isEmpty() && g.agentId.isNotEmpty() && m.agentId == g.agentId)
            }
        }
        FarmPoolsWebModal(
            palette = palette,
            apiKey = apiKey,
            farm = g,
            farmMiners = gMiners,
            onDismiss = { poolsModalFarm = null },
            onSaved = {
                poolsModalFarm = null
                onRefresh()
            },
            onUnauthorized = onUnauthorized,
            onShowToast = onShowToast
        )
    }

    if (resActiveModule != null) {
        CuentaModuleHostDialog(
            module = resActiveModule!!,
            palette = palette,
            apiKey = apiKey,
            usuario = dash.usuario,
            onDismiss = { resActiveModule = null },
            onDashboardRefresh = onRefresh,
            onCredentialsRotated = { _, _ -> },
            onOpenMinerByIp = { ipTarget ->
                val hit = dash.mineros.firstOrNull { it.ip == ipTarget }
                if (hit != null) {
                    resActiveModule = null
                    onOpenMiner(hit)
                } else {
                    onShowToast(mTrf("ASIC %1\$s no encontrado en caché actual", ipTarget))
                }
            },
            onEnterSupportMode = { _, _ -> },
            onShowToast = onShowToast
        )
    }

    if (showResPlanesModal) {
        PlanesSuscripcionDialog(
            palette = palette,
            apiKey = apiKey,
            usuario = dash.usuario,
            minerosUsados = dash.resumen.total,
            granjasUsadas = dash.granjas.size.coerceAtLeast(dash.usuario.granjasUsadas),
            onDismiss = { showResPlanesModal = false },
            onPlanUpdated = { onRefresh() },
            onShowToast = onShowToast
        )
    }

    MgPullToRefreshBox(
        refreshing = refreshing,
        onRefresh = onRefresh,
        palette = palette,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            state = resumenListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        item(key = "res_header") {
            PageHeaderBanner(
                icon = MgIconType.DASHBOARD,
                title = tr("Resumen de Flota"),
                subtitle = if (dash.granjas.isNotEmpty()) trf("%1\$d sede(s) · Telemetría en vivo", dash.granjas.size) else tr("Panel de Control ASIC"),
                badgeText = "${r.online}/${r.total} ${tr("Activos")}",
                badgeColor = if (r.offline > 0) palette.amber else palette.green,
                palette = palette
            )
        }

        item(key = "res_quick_grid") {
            val openMinerSection: (String, String) -> Unit = { titleKey, sectionKey ->
                when {
                    dash.mineros.isEmpty() -> {
                        onShowToast(mTr("Escanea y agrega un ASIC primero"))
                        onOpenScanner()
                    }
                    dash.mineros.size == 1 -> {
                        onOpenMinerAtSection(dash.mineros.first(), sectionKey)
                    }
                    else -> {
                        pickAsicActionSection = titleKey to sectionKey
                    }
                }
            }
            ViaBtcQuickGridCard(
                items = listOf(
                    QuickGridShortcutItem("chart", tr("Gráfico"), MgIconType.LINE_CHART) {
                        openMinerSection(mTr("Elegir ASIC · Gráfico"), "md_chart")
                    },
                    QuickGridShortcutItem("pools", tr("Pools"), MgIconType.POOLS_DB) {
                        when {
                            dash.granjas.size == 1 -> poolsModalFarm = dash.granjas.first()
                            dash.granjas.size > 1 -> showPickFarmPools = true
                            dash.mineros.isNotEmpty() -> openMinerSection(mTr("Elegir ASIC · Pools"), "md_pools")
                            else -> onGoToGranjas()
                        }
                    },
                    QuickGridShortcutItem("calc", tr("Calculadora de Ganancias"), MgIconType.CALC) {
                        calcExpanded = true
                        val calcIdx = 5 + if (r.total == 0) 1 else 0
                        resumenScope.launch {
                            resumenListState.animateScrollToItem(calcIdx)
                        }
                    },
                    QuickGridShortcutItem("agent", tr("Agente"), MgIconType.AGENT) {
                        onGoToAgente()
                    },
                    QuickGridShortcutItem("lan", tr("Configuración Red LAN"), MgIconType.LAN_GLOBE) {
                        openMinerSection(mTr("Elegir ASIC · Red LAN"), "md_red_lan")
                    },
                    QuickGridShortcutItem("hosting", tr("Enlaces de Hosting"), MgIconType.EXTERNAL) {
                        resActiveModule = CuentaModuleType.HOSTING
                    },
                    QuickGridShortcutItem("racks", tr("Racks y Posiciones"), MgIconType.SERVER_RACKS) {
                        resActiveModule = CuentaModuleType.RACKS
                    },
                    QuickGridShortcutItem("plans", tr("Planes"), MgIconType.SHIELD_CHECK) {
                        showResPlanesModal = true
                    }
                ),
                palette = palette,
                isLightTheme = isLightTheme
            )
        }

        if (r.total == 0) {
            item(key = "res_onboarding") {
                OnboardingChecklistCard(
                    palette = palette,
                    agentRunning = agentSnapshot.running,
                    hasMiners = false,
                    onGoToCuenta = onGoToCuenta,
                    onOpenScanner = onOpenScanner,
                    onGoToAlertas = onGoToAlertas
                )
            }
        }

        item(key = "res_kpis_1") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.CHIP,
                    iconTint = palette.blue,
                    title = tr("HASHRATE TOTAL"),
                    titleCandidates = listOf(tr("HASHRATE TOTAL"), tr("HASH TOTAL")),
                    value = if (r.hashrateTh > 0) "${String.format(Locale.US, "%.1f", r.hashrateTh)} TH/s"
                    else if (r.ksolTotal > 0) "${String.format(Locale.US, "%.1f", r.ksolTotal)} kSol/s"
                    else "0.0 TH/s",
                    sub = trf("%1\$d minando · %2\$d reposo", r.minando, r.sleep),
                    valueColor = palette.blue,
                    palette = palette,
                    onClick = onGoToMineros
                )
                ProKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.MINERS,
                    iconTint = if (r.offline > 0) palette.amber else palette.green,
                    title = tr("ESTADO DE FLOTA"),
                    titleCandidates = listOf(tr("ESTADO DE FLOTA"), tr("FLOTA")),
                    value = "${r.online} / ${r.total}",
                    sub = if (r.offline > 0) trf("%1\$d sin conexión", r.offline) else tr("100% operativa"),
                    valueColor = if (r.offline > 0) palette.amber else palette.green,
                    palette = palette,
                    progressFraction = if (r.total > 0) r.online.toFloat() / r.total.toFloat() else 0f,
                    progressColor = if (r.offline > 0) palette.amber else palette.green,
                    onClick = onGoToMineros
                )
            }
        }

        item(key = "res_kpis_2") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.ZAP,
                    iconTint = palette.cyan,
                    title = tr("CONSUMO / EFIC."),
                    titleCandidates = listOf(tr("CONSUMO / EFIC."), tr("CONSUMO")),
                    value = "${r.consumoKw} kW",
                    sub = if (r.efiMedia > 0) trf("Media: %1\$s J/TH", r.efiMedia.toString()) else tr("Potencia activa"),
                    valueColor = palette.cyan,
                    palette = palette
                )
                val hottestMiner = dash.mineros.filter { it.online }.maxByOrNull { it.tempMax }
                val hottestIsHydro = hottestMiner?.let { isHydroMinerModel(it.modelo, it.algoritmo) } == true
                val tempCol = thermalTempColor(r.tempMax, hottestIsHydro, palette, online = dash.resumen.online > 0)
                val tempLbl = thermalStatusLabel(r.tempMax, hottestIsHydro)
                ProKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.THERMO,
                    iconTint = tempCol,
                    title = tr("TEMPERATURA MÁX"),
                    titleCandidates = listOf(tr("TEMPERATURA MÁX"), tr("TEMP. MÁXIMA"), tr("TEMP. MÁX")),
                    value = "${r.tempMax}°C",
                    sub = tempLbl,
                    valueColor = tempCol,
                    palette = palette,
                    progressFraction = (r.tempMax / 100f).coerceIn(0f, 1f),
                    progressColor = tempCol
                )
            }
        }

        item(key = "res_kpis_3") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val btcStr = if (btc.precioBtc > 1000) "$${String.format(Locale.US, "%,.0f", btc.precioBtc)}" else "..."
                ProKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.BITCOIN,
                    iconTint = palette.gold,
                    title = tr("PRECIO BTC / RED"),
                    value = btcStr,
                    sub = "${tr("Dif")} ${btc.dificultadT}T · ${btc.redEhs} EH/s",
                    valueColor = palette.gold,
                    palette = palette
                )
                ProKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.CALC,
                    iconTint = palette.green,
                    title = tr("GANANCIA NETA / DÍA"),
                    value = if (r.gananciaDiaUsd < 0) "-$${String.format(Locale.US, "%.2f", abs(r.gananciaDiaUsd))}"
                    else "$${String.format(Locale.US, "%.2f", r.gananciaDiaUsd)}",
                    sub = "${tr("Mes est.:")} $${String.format(Locale.US, "%.0f", r.gananciaMesUsd)}",
                    valueColor = if (r.gananciaDiaUsd < 0) palette.red else palette.green,
                    palette = palette,
                    onClick = { calcExpanded = !calcExpanded }
                )
            }
        }

        // Calculadora de Rentabilidad BTC (estilo resumen.html móvil)
        item(key = "res_calc") {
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
                            Text(tr("Calculadora Rentabilidad BTC"), color = palette.textMain, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = trf("%1\$s BTC/día · Neto \$%2\$s/día", String.format(Locale.US, "%.6f", btcDia), String.format(Locale.US, "%.2f", ganDia)),
                                color = palette.textMuted,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    Text(
                        text = if (calcExpanded) tr("Ocultar") else tr("Simular"),
                        color = palette.cyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (calcExpanded) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProInputField(calcHrTxt, { calcHrTxt = it }, "100", palette, tr("Hashrate (TH/s)"), keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                        ProInputField(calcWattsTxt, { calcWattsTxt = it }, "3000", palette, tr("Consumo (W)"), keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProInputField(calcKwhTxt, { calcKwhTxt = it }, "0.06", palette, tr("USD / kWh"), keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                        ProInputField(calcPoolTxt, { calcPoolTxt = it }, "1.0", palette, tr("Comisión Pool (%)"), keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniCalcBox(tr("BTC / DÍA"), String.format(Locale.US, "%.6f", btcDia), palette.gold, palette, Modifier.weight(1f))
                        MiniCalcBox(tr("INGRESOS"), "$${String.format(Locale.US, "%.2f", ingDia)}", palette.textMain, palette, Modifier.weight(1f))
                        MiniCalcBox(tr("LUZ / DÍA"), "-$${String.format(Locale.US, "%.2f", elecDia)}", palette.red, palette, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniCalcBox(tr("GANANCIA MES"), "$${String.format(Locale.US, "%.0f", ganDia * 30.0)}", if (ganDia >= 0) palette.green else palette.red, palette, Modifier.weight(1f))
                        MiniCalcBox(tr("EQUILIBRIO"), "$${String.format(Locale.US, "%.4f", eqKwh)}/kWh", palette.cyan, palette, Modifier.weight(1f))
                        MiniCalcBox(tr("COSTE / BTC"), "$${String.format(Locale.US, "%,.0f", costeBtc)}", palette.textMain, palette, Modifier.weight(1f))
                    }
                    Button(
                        onClick = {
                            if (savingTarifa) return@Button
                            scope.launch {
                                savingTarifa = true
                                val res = AppApiClient.saveTarifaAndSettings(apiKey, tarifaKwh = kwhCalc, comisionPool = poolCalc)
                                savingTarifa = false
                                onShowToast(if (res.ok) mTr("Tarifa y comisión guardadas") else mTr(res.errorMsg ?: "Error"))
                                if (res.ok) onRefresh()
                            }
                        },
                        enabled = !savingTarifa,
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                        shape = RoundedCornerShape(9.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                    ) {
                        Text(if (savingTarifa) tr("Guardando...") else tr("Guardar Tarifa y Comisión en Cuenta"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item(key = "res_fleet_tel") {
            FleetPowerTelemetryCard(
                palette = palette,
                dash = dash,
                onOpenMiner = onOpenMiner,
                onGoToMineros = onGoToMineros,
                onFilterMineros = onFilterToMineros
            )
        }

        // Estado compacto de Agente / Blindaje 24/7 sin interrumpir la vista principal
        if (!agentSnapshot.running || !agentSnapshot.blindado) {
            item(key = "res_agent_warn") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(palette.amber.copy(alpha = 0.08f))
                        .border(1.dp, palette.amber.copy(alpha = 0.40f), RoundedCornerShape(11.dp))
                        .clickable { onGoToCuenta() }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        MgVectorIcon(icon = MgIconType.SHIELD, tint = palette.amber, size = 15.dp)
                        Text(
                            text = if (!agentSnapshot.running) tr("Agente Local en Pausa · Activar en Cuenta")
                            else tr("Blindaje 24/7 Pendiente · Optimizar batería"),
                            color = palette.amber,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    MgVectorIcon(icon = MgIconType.CHEVRON_RIGHT, tint = palette.amber, size = 15.dp)
                }
            }
        }

        if (dash.mineros.isNotEmpty()) {
            item(key = "res_list_filter") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterPill("${tr("En línea")} (${onlineActivos.size})", vistaResumenLista == "online", palette, palette.green) {
                            userChoseVista = true
                            vistaResumenLista = "online"
                        }
                        FilterPill("${tr("Alertas")} (${allAlertas.size})", vistaResumenLista == "alertas", palette, palette.amber) {
                            userChoseVista = true
                            vistaResumenLista = "alertas"
                        }
                    }
                    Text(
                        text = tr("Ver todos ›"),
                        color = palette.cyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onGoToMineros() }
                    )
                }
            }
            val mostrarLista = if (vistaResumenLista == "online" && onlineActivos.isNotEmpty()) onlineActivos.take(5) else alertas.ifEmpty { dash.mineros.take(5) }
            items(mostrarLista, key = { "res_${vistaResumenLista}_${it.agentId}_${it.ip}" }) { m ->
                MinerProRowCard(palette = palette, m = m, selectionMode = false, selected = false, onClick = { onOpenMiner(m) }, onToggleSelect = {})
            }
        }

        if (dash.alertasRecientes.isNotEmpty()) {
            item(key = "res_recent_alerts") {
                SectionCard(palette) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("ACTIVIDAD RECIENTE"), color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = tr("Abrir Alertas ›"),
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

private fun naturalOrderKey(raw: String): String =
    Regex("\\d+").replace(raw.lowercase()) { m -> m.value.padStart(6, '0') }

private fun minerHasActiveAlert(m: MineroItem): Boolean = m.online && (
    isMinerThermalWarning(m) ||
    (parseUptimeToSeconds(m.uptime)?.let { upSec ->
        computeHwRateInfo(m.errores, upSec, m.hashrate, m.unidad).severity != HwSeverity.NORMAL
    } ?: false) ||
    m.pctRej > 1.5
)

@Composable
private fun MinerosNativeScreen(
    palette: MgPalette,
    apiKey: String,
    dash: AppDashboardData,
    refreshing: Boolean = false,
    searchQuery: String = "",
    searchVisible: Boolean = false,
    onSearchQueryChange: (String) -> Unit = {},
    onCloseSearch: () -> Unit = {},
    externalFilterRequest: Pair<String, Int>? = null,
    onConsumeExternalFilter: () -> Unit = {},
    onOpenMiner: (MineroItem) -> Unit,
    onOpenScanner: () -> Unit,
    onRefresh: () -> Unit,
    onUnauthorized: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val ctx = LocalContext.current
    val query = searchQuery
    var filterState by remember { mutableStateOf("all") }
    LaunchedEffect(externalFilterRequest) {
        if (externalFilterRequest != null) {
            filterState = externalFilterRequest.first
            onConsumeExternalFilter()
        }
    }
    var sortKey by remember { mutableStateOf("nombre") } // nombre (estable por defecto), hr, temp, efi, gan
    var sortDesc by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIps by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sendingBulk by remember { mutableStateOf(false) }
    var pendingBulkConfirm by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showBulkPoolsModal by remember { mutableStateOf(false) }
    var showFilterMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val expandedFarms = remember { mutableStateMapOf<String, Boolean>() }
    var farmsSeeded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val alertsBadgeCount = remember(dash.mineros) {
        dash.mineros.count { minerHasActiveAlert(it) }
    }

    val filtered = remember(dash.mineros, query, filterState, sortKey, sortDesc) {
        val q = query.trim().lowercase()
        val list = dash.mineros.filter { m ->
            val passState = when (filterState) {
                "online" -> m.online && !m.esSleep
                "offline" -> !m.online
                "alerta" -> minerHasActiveAlert(m)
                "sleep" -> m.online && m.esSleep
                else -> true
            }
            val passQuery = q.isEmpty() ||
                m.nombre.lowercase().contains(q) ||
                m.ip.lowercase().contains(q) ||
                m.modelo.lowercase().contains(q) ||
                m.worker1.lowercase().contains(q) ||
                m.pool1.lowercase().contains(q) ||
                m.granjaNombre.lowercase().contains(q)
            passState && passQuery
        }
        val tieComp = Comparator<MineroItem> { a, b ->
            val stA = if (!a.online) 2 else if (a.esSleep) 1 else 0
            val stB = if (!b.online) 2 else if (b.esSleep) 1 else 0
            val stCmp = stA.compareTo(stB)
            if (stCmp != 0) stCmp
            else naturalOrderKey(a.nombre.ifBlank { a.ip }).compareTo(naturalOrderKey(b.nombre.ifBlank { b.ip }))
                .let { if (it != 0) it else a.ip.compareTo(b.ip) }
        }
        val primaryComp = Comparator<MineroItem> { a, b ->
            when (sortKey) {
                "temp" -> (if (sortDesc) b.tempMax.compareTo(a.tempMax) else a.tempMax.compareTo(b.tempMax))
                "efi" -> (if (sortDesc) b.eficiencia.compareTo(a.eficiencia) else a.eficiencia.compareTo(b.eficiencia))
                "gan" -> (if (sortDesc) b.gananciaDiaUsd.compareTo(a.gananciaDiaUsd) else a.gananciaDiaUsd.compareTo(b.gananciaDiaUsd))
                "hr" -> (if (sortDesc) b.hashrate.compareTo(a.hashrate) else a.hashrate.compareTo(b.hashrate))
                else -> {
                    val cmp = naturalOrderKey(a.nombre.ifBlank { a.ip }).compareTo(naturalOrderKey(b.nombre.ifBlank { b.ip }))
                    if (sortDesc) -cmp else cmp
                }
            }
        }
        if (sortKey == "nombre") {
            val stOrdered = Comparator<MineroItem> { a, b ->
                val stA = if (!a.online) 2 else if (a.esSleep) 1 else 0
                val stB = if (!b.online) 2 else if (b.esSleep) 1 else 0
                val sC = stA.compareTo(stB)
                if (sC != 0) sC else primaryComp.compare(a, b)
                    .let { if (it != 0) it else a.ip.compareTo(b.ip) }
            }
            list.sortedWith(stOrdered)
        } else {
            list.sortedWith { a, b ->
                val p = primaryComp.compare(a, b)
                if (p != 0) p else tieComp.compare(a, b)
            }
        }
    }

    data class MineroFarmGroup(
        val key: String,
        val name: String,
        val miners: List<MineroItem>,
        val onlineCount: Int,
        val hashrateTh: Double,
        val maxTemp: Int
    )

    val farmGroups = remember(filtered) {
        filtered
            .groupBy { it.farmId.ifEmpty { it.granjaNombre.ifEmpty { "default" } } }
            .map { (fKey, rawList) ->
                val fName = rawList.firstOrNull { it.granjaNombre.isNotBlank() }?.granjaNombre
                    ?: if (fKey == "default") mTr("Granja Principal") else "${mTr("Granja")} $fKey"
                val onCnt = rawList.count { it.online }
                val sumHr = rawList.filter { it.online && !it.esSleep && it.unidad == "TH/s" }.sumOf { it.hashrate }
                val peakT = rawList.filter { it.online }.maxOfOrNull { it.tempMax } ?: 0
                MineroFarmGroup(fKey, fName, rawList, onCnt, sumHr, peakT)
            }
            .sortedWith(
                compareBy<MineroFarmGroup> { if (it.onlineCount > 0) 0 else 1 }
                    .thenBy { naturalOrderKey(it.name) }
            )
    }

    LaunchedEffect(farmGroups.size) {
        if (!farmsSeeded && farmGroups.isNotEmpty()) {
            val expandAllDefault = farmGroups.size <= 2 && dash.mineros.size <= 24
            farmGroups.forEachIndexed { idx, fg ->
                expandedFarms[fg.key] = expandAllDefault || idx == 0
            }
            farmsSeeded = true
        }
    }

    val forceAutoExpand = query.isNotBlank() || filterState != "all"
    val allExpandedNow = farmGroups.isNotEmpty() && farmGroups.all { (expandedFarms[it.key] ?: false) }

    fun execBulk(accion: String, extra: Map<String, String> = emptyMap()) {
        if (sendingBulk || selectedIps.isEmpty()) return
        val selectedMiners = dash.mineros.filter { selectedIps.contains("${it.agentId}|${it.ip}") }
        val ipList = selectedMiners.map { it.ip }.ifEmpty { selectedIps.toList() }
        val itemsList = selectedMiners.map { Triple(it.ip, it.agentId, it.farmId) }
        scope.launch {
            sendingBulk = true
            val res = AppApiClient.sendBulkCommand(apiKey, ipList, accion, extra, items = itemsList)
            sendingBulk = false
            if (res.unauthorized) {
                onUnauthorized()
                return@launch
            }
            onShowToast(if (res.ok) mTr(res.data ?: "Aplicado") else mTr(res.errorMsg ?: "Error"))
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
            text = { Text(trf("Se aplicará '%1\$s' a %2\$d equipo(s) seleccionados.", acc, selectedIps.size), color = palette.textSec) },
            confirmButton = {
                TextButton(onClick = {
                    pendingBulkConfirm = null
                    execBulk(acc)
                }) { Text(tr("Confirmar"), color = palette.blue, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { pendingBulkConfirm = null }) { Text(tr("Cancelar"), color = palette.textMuted) }
            }
        )
    }

    if (showBulkPoolsModal) {
        PoolsEditorModal(
            palette = palette,
            title = trf("Cambiar Pools (%1\$d equipos)", selectedIps.size),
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
                .border(1.dp, palette.borderSubtle)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val filterLabel = when (filterState) {
                "online" -> tr("En línea")
                "offline" -> tr("Sin conexión")
                "alerta" -> tr("Alertas")
                "sleep" -> tr("Reposo")
                else -> tr("Todos")
            }
            val filterShortLabel = when (filterState) {
                "online" -> tr("Línea")
                "offline" -> tr("Sin red")
                "alerta" -> tr("Alertas")
                "sleep" -> tr("Reposo")
                else -> tr("Todos")
            }
            val filterAccent = when (filterState) {
                "online" -> palette.green
                "offline" -> palette.red
                "alerta", "sleep" -> palette.amber
                else -> palette.blue
            }
            val sortLabelMap = mapOf(
                "nombre" to tr("Nombre"),
                "hr" to tr("Hashrate"),
                "temp" to tr("Temp"),
                "gan" to tr("Ganancia"),
                "efi" to tr("Eficiencia")
            )
            val sortName = sortLabelMap[sortKey] ?: tr("Nombre")
            val sortArrow = if (sortDesc) "↓" else "↑"

            // Fila única ultra-compacta con ajuste de tamaño automático:
            // [Todos ▾] [Contraer todos / Expandir] [Orden: Nombre] [Buscar ASIC]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Botón desplegable Todos (Todos, En línea, Sin conexión, Alertas...)
                Box(modifier = Modifier.weight(0.92f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(filterAccent.copy(alpha = 0.16f))
                            .border(1.dp, filterAccent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .clickable { showFilterMenu = true }
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        AdaptiveCandidateText(
                            candidates = listOf("$filterLabel ▾", "$filterShortLabel ▾"),
                            color = if (filterState == "all") palette.textMain else filterAccent,
                            maxFontSize = 11.sp,
                            minFontSize = 7.2.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    DropdownMenu(
                        expanded = showFilterMenu,
                        onDismissRequest = { showFilterMenu = false },
                        modifier = Modifier.background(palette.card)
                    ) {
                        val filterItems = buildList {
                            add(Triple("all", "${tr("Todos")} (${dash.resumen.total})", palette.blue))
                            add(Triple("online", "${tr("En línea")} (${dash.resumen.minando})", palette.green))
                            add(Triple("offline", "${tr("Sin conexión")} (${dash.resumen.offline})", palette.red))
                            add(Triple("alerta", "${tr("Alertas")} ($alertsBadgeCount)", palette.amber))
                            if (dash.resumen.sleep > 0) {
                                add(Triple("sleep", "${tr("Reposo")} (${dash.resumen.sleep})", palette.amber))
                            }
                        }
                        filterItems.forEach { (k, lbl, col) ->
                            val isSel = filterState == k
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = lbl,
                                        color = if (isSel) col else palette.textMain,
                                        fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.Medium,
                                        fontSize = 12.5.sp
                                    )
                                },
                                onClick = { filterState = k; showFilterMenu = false }
                            )
                        }
                    }
                }

                // 2. Botón Contraer todos / Expandir todos
                val toggleExpBg = if (allExpandedNow) palette.blue.copy(alpha = 0.16f) else palette.well
                val toggleExpBorder = if (allExpandedNow) palette.blue else palette.border
                Row(
                    modifier = Modifier
                        .weight(1.08f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(toggleExpBg)
                        .border(1.dp, toggleExpBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            if (forceAutoExpand) {
                                filterState = "all"
                                onCloseSearch()
                            } else {
                                val next = !allExpandedNow
                                farmGroups.forEach { expandedFarms[it.key] = next }
                            }
                        }
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    AdaptiveCandidateText(
                        candidates = if (allExpandedNow) listOf(tr("Contraer todos"), tr("Contraer")) else listOf(tr("Expandir todos"), tr("Ver todos")),
                        color = if (allExpandedNow) palette.blue else palette.textMain,
                        maxFontSize = 11.sp,
                        minFontSize = 7.2.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 3. Botón Orden: Nombre (desplegable)
                Box(modifier = Modifier.weight(1.06f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sortKey != "nombre") palette.purple.copy(alpha = 0.16f) else palette.well)
                            .border(1.dp, if (sortKey != "nombre") palette.purple else palette.border, RoundedCornerShape(8.dp))
                            .clickable { showSortMenu = true }
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        AdaptiveCandidateText(
                            candidates = listOf("${tr("Orden:")} $sortName $sortArrow", "$sortName $sortArrow"),
                            color = if (sortKey != "nombre") palette.purple else palette.textMain,
                            maxFontSize = 11.sp,
                            minFontSize = 7.2.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                        modifier = Modifier.background(palette.card)
                    ) {
                        listOf("nombre" to tr("Nombre"), "hr" to tr("Hashrate"), "temp" to tr("Temperatura"), "gan" to tr("Ganancia"), "efi" to tr("Eficiencia")).forEach { (k, lbl) ->
                            val isCurr = sortKey == k
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isCurr) "$lbl (${if (sortDesc) tr("Mayor a menor ↓") else tr("Menor a mayor ↑")})" else lbl,
                                        color = if (isCurr) palette.purple else palette.textMain,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (isCurr) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                onClick = {
                                    if (isCurr) sortDesc = !sortDesc else {
                                        sortKey = k
                                        sortDesc = (k != "nombre" && k != "efi")
                                    }
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }

                // 4. Botón Buscar ASIC (abre SmartScannerModal)
                Row(
                    modifier = Modifier
                        .weight(0.94f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.cyan.copy(alpha = 0.16f))
                        .border(1.dp, palette.cyan.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .clickable { onOpenScanner() }
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    MgVectorIcon(icon = MgIconType.RADAR, tint = palette.cyan, size = 12.5.dp)
                    Spacer(modifier = Modifier.width(3.dp))
                    AutoSizeSingleLineText(
                        text = tr("Buscar ASIC"),
                        color = palette.cyan,
                        maxFontSize = 11.sp,
                        minFontSize = 7.2.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }

            // Buscador interno activado únicamente cuando se pulsa la lupa superior en Mineros
            if (searchVisible || query.isNotEmpty()) {
                ProInputField(
                    value = query,
                    onValueChange = onSearchQueryChange,
                    placeholder = tr("Buscar ASIC por nombre, IP, modelo o granja..."),
                    palette = palette,
                    imeAction = ImeAction.Search,
                    trailingContent = {
                        Text(
                            text = "✕",
                            color = palette.textMuted,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .clickable { onCloseSearch() }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                )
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
                        label = if (selectedIps.size == filtered.size && filtered.isNotEmpty()) tr("Ninguno") else tr("Todos"),
                        active = selectedIps.size == filtered.size && filtered.isNotEmpty(),
                        palette = palette
                    ) {
                        selectedIps = if (selectedIps.size == filtered.size) emptySet() else filtered.map { "${it.agentId}|${it.ip}" }.toSet()
                    }
                    FilterPill(tr("Pools"), selectedIps.isNotEmpty(), palette, palette.blue) {
                        if (selectedIps.isNotEmpty()) showBulkPoolsModal = true
                    }
                    FilterPill(tr("Reiniciar"), selectedIps.isNotEmpty(), palette, palette.amber) {
                        if (selectedIps.isNotEmpty()) pendingBulkConfirm = "restart" to mTr("Reiniciar Seleccionados")
                    }
                    FilterPill(tr("Reposo"), selectedIps.isNotEmpty(), palette, palette.amber) {
                        if (selectedIps.isNotEmpty()) pendingBulkConfirm = "sleep" to mTr("Poner en Reposo")
                    }
                    FilterPill(tr("Reanudar"), selectedIps.isNotEmpty(), palette, palette.green) {
                        if (selectedIps.isNotEmpty()) pendingBulkConfirm = "normal" to mTr("Reanudar Minado")
                    }
                    FilterPill("LED", selectedIps.isNotEmpty(), palette, palette.cyan) {
                        if (selectedIps.isNotEmpty()) execBulk("blink_on")
                    }
                    FilterPill(tr("Quitar"), selectedIps.isNotEmpty(), palette, palette.red) {
                        if (selectedIps.isNotEmpty()) pendingBulkConfirm = "eliminar" to mTr("Quitar del Panel")
                    }
                }
            }
        }

        MgPullToRefreshBox(
            refreshing = refreshing,
            onRefresh = onRefresh,
            palette = palette,
            modifier = Modifier.fillMaxSize()
        ) {
            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
                    Text(tr("No hay mineros que coincidan"), color = palette.textMuted, fontSize = 13.5.sp)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (farmGroups.isNotEmpty()) {
                        farmGroups.forEach { fg ->
                            val isExp = forceAutoExpand || (expandedFarms[fg.key] ?: false)
                            val dotCol = when {
                                fg.onlineCount == fg.miners.size && fg.miners.isNotEmpty() -> palette.green
                                fg.onlineCount > 0 -> palette.amber
                                else -> palette.red
                            }
                            val farmKeysSet = fg.miners.map { "${it.agentId}|${it.ip}" }.toSet()
                            val allFarmSelected = selectionMode && farmKeysSet.isNotEmpty() && farmKeysSet.all { it in selectedIps }

                            item(key = "mineros_farm_hdr_${fg.key}", contentType = "farm_hdr") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isExp) palette.blue.copy(alpha = 0.12f) else palette.card)
                                        .border(
                                            width = if (isExp) 1.2.dp else 1.dp,
                                            color = if (isExp) palette.cyan.copy(alpha = 0.55f) else palette.border,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            if (!forceAutoExpand) {
                                                expandedFarms[fg.key] = !isExp
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (selectionMode) {
                                        Checkbox(
                                            checked = allFarmSelected,
                                            onCheckedChange = {
                                                selectedIps = if (allFarmSelected) selectedIps - farmKeysSet else selectedIps + farmKeysSet
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotCol))
                                    }
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MgVectorIcon(icon = MgIconType.FARMS, tint = if (isExp) palette.cyan else palette.textMuted, size = 13.dp)
                                        AutoSizeSingleLineText(
                                            text = fg.name,
                                            color = if (isExp) palette.textMain else palette.textSec,
                                            maxFontSize = 13.sp,
                                            minFontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = MgI18n.trOnCountBadge(fg.onlineCount, fg.miners.size, LocalAppLang.current),
                                            color = dotCol,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        if (fg.hashrateTh > 0.0) {
                                            Text(
                                                text = "${String.format(Locale.US, "%.0f", fg.hashrateTh)}T",
                                                color = palette.blue,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        MgVectorIcon(
                                            icon = if (isExp) MgIconType.CHEVRON_UP else MgIconType.CHEVRON_DOWN,
                                            tint = if (isExp) palette.cyan else palette.textMuted,
                                            size = 13.dp
                                        )
                                    }
                                }
                            }
                            if (isExp) {
                                items(
                                    items = fg.miners,
                                    key = { "grp_${fg.key}_${it.agentId}_${it.ip}" },
                                    contentType = { "miner_row" }
                                ) { m ->
                                    val selKey = "${m.agentId}|${m.ip}"
                                    val isSel = selectedIps.contains(selKey)
                                    MinerProRowCard(
                                        palette = palette,
                                        m = m,
                                        selectionMode = selectionMode,
                                        selected = isSel,
                                        compact = true,
                                        onClick = {
                                            if (selectionMode) {
                                                selectedIps = if (isSel) selectedIps - selKey else selectedIps + selKey
                                            } else {
                                                onOpenMiner(m)
                                            }
                                        },
                                        onToggleSelect = {
                                            selectedIps = if (isSel) selectedIps - selKey else selectedIps + selKey
                                        }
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
private fun MinerProRowCard(
    palette: MgPalette,
    m: MineroItem,
    selectionMode: Boolean,
    selected: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
    onToggleSelect: () -> Unit
) {
    val isHydroM = remember(m.modelo, m.algoritmo) { isHydroMinerModel(m.modelo, m.algoritmo) }
    val tempColorM = thermalTempColor(m.tempMax, isHydroM, palette, online = m.online)
    val statusDotCol = when {
        !m.online -> palette.red
        m.esSleep -> palette.amber
        else -> palette.green
    }
    val statusLbl = MgI18n.trMinerStateBadge(m.online, m.esSleep, LocalAppLang.current)
    val singleLineHeader = remember(m.nombre, m.modelo, palette) {
        buildAnnotatedString {
            withStyle(SpanStyle(color = palette.textMain, fontWeight = FontWeight.Bold)) {
                append(m.nombre.ifBlank { "ASIC" })
            }
            if (m.modelo.isNotBlank()) {
                withStyle(SpanStyle(color = palette.textMuted, fontWeight = FontWeight.Medium)) {
                    append("  ·  ${m.modelo}")
                }
            }
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (compact) 10.dp else 13.dp))
            .background(palette.card)
            .border(
                1.dp,
                if (selected) palette.blue else if (!m.online) palette.red.copy(alpha = 0.35f) else palette.border,
                RoundedCornerShape(if (compact) 10.dp else 13.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 6.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
                modifier = Modifier.weight(1f).padding(end = 6.dp)
            ) {
                if (selectionMode) {
                    Checkbox(checked = selected, onCheckedChange = { onToggleSelect() }, modifier = Modifier.size(if (compact) 20.dp else 22.dp))
                } else {
                    Box(modifier = Modifier.size(if (compact) 8.dp else 9.dp).clip(CircleShape).background(statusDotCol))
                }
                AutoSizeSingleLineAnnotatedText(
                    text = singleLineHeader,
                    maxFontSize = if (compact) 12.5.sp else 13.5.sp,
                    minFontSize = 9.sp,
                    modifier = Modifier.weight(1f)
                )
            }
            StatusPillBadge(statusLbl, statusDotCol, showDot = true)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(if (compact) 7.dp else 9.dp))
                .background(palette.well)
                .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 4.dp else 7.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1.12f)) {
                AutoSizeSingleLineText(tr("HASHRATE"), color = palette.textMuted, maxFontSize = if (compact) 8.sp else 9.sp, minFontSize = 6.5.sp, fontWeight = FontWeight.Bold)
                AutoSizeSingleLineText(
                    text = if (m.online) "${String.format(Locale.US, "%.1f", m.hashrate)} ${m.unidad}" else "0 ${m.unidad}",
                    color = if (m.online) palette.blue else palette.textMuted,
                    maxFontSize = if (compact) 11.5.sp else 12.5.sp,
                    minFontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Column(modifier = Modifier.weight(1.03f), horizontalAlignment = Alignment.CenterHorizontally) {
                AdaptiveCandidateText(
                    candidates = listOf(tr("TEMPERATURA"), tr("TEMP."), tr("TEMP")),
                    color = palette.textMuted,
                    maxFontSize = if (compact) 8.sp else 9.sp,
                    minFontSize = 6.4.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                AutoSizeSingleLineText(
                    text = if (m.online) "${m.tempMax}°C" else "-",
                    color = tempColorM,
                    maxFontSize = if (compact) 11.5.sp else 12.5.sp,
                    minFontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Column(modifier = Modifier.weight(0.92f), horizontalAlignment = Alignment.CenterHorizontally) {
                AutoSizeSingleLineText(tr("CONSUMO"), color = palette.textMuted, maxFontSize = if (compact) 8.sp else 9.sp, minFontSize = 6.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                AutoSizeSingleLineText(
                    text = if (m.online && m.consumoKw > 0) "${m.consumoKw} kW" else "-",
                    color = palette.cyan,
                    maxFontSize = if (compact) 11.2.sp else 12.sp,
                    minFontSize = 8.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Column(modifier = Modifier.weight(0.93f), horizontalAlignment = Alignment.End) {
                AutoSizeSingleLineText(tr("GANANCIA"), color = palette.textMuted, maxFontSize = if (compact) 8.sp else 9.sp, minFontSize = 6.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                AutoSizeSingleLineText(
                    text = if (m.online && m.gananciaDiaUsd > 0) "$${String.format(Locale.US, "%.2f", m.gananciaDiaUsd)}/d" else "$0.00",
                    color = if (m.online && m.gananciaDiaUsd > 0) palette.green else palette.textMuted,
                    maxFontSize = if (compact) 11.2.sp else 12.sp,
                    minFontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

// GranjasNativeScreen movido a GranjasNativeScreen.kt para paridad visual con la web móvil.

@Composable
private fun CuentaTabScreen(
    palette: MgPalette,
    isLightTheme: Boolean,
    themeMode: String,
    langMode: String,
    apiKey: String,
    usuario: UsuarioInfo,
    minerosTotal: Int,
    granjasUsadas: Int,
    minerosList: List<MineroItem>,
    agentSnapshot: AgentLocalSnapshot,
    supportModeUser: String? = null,
    focusAgenteNonce: Int = 0,
    onSetThemeMode: (String) -> Unit,
    onSetLangMode: (String) -> Unit,
    onSaved: () -> Unit,
    onCredentialsUpdated: (String?, String?) -> Unit,
    onOpenMiner: (MineroItem) -> Unit,
    onEnterSupportMode: (String, String) -> Unit = { _, _ -> },
    onExitSupportMode: () -> Unit = {},
    onToggleAgenteService: (Boolean) -> Unit,
    onToggleGps: (Boolean) -> Unit,
    onRequestBatteryShield: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenOemSettings: () -> Unit,
    onToggleOemAck: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onOpenAgentLog: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onCheckUpdate: () -> Unit = {},
    onLogout: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var showPlanesModal by remember { mutableStateOf(false) }
    var activeModule by remember { mutableStateOf<CuentaModuleType?>(null) }
    var legalDocIsPrivacy by remember { mutableStateOf<Boolean?>(null) }
    val esTecnico = remember(usuario.rol) { usuario.rol.equals("tecnico", ignoreCase = true) }
    val esAdminReal = remember(usuario.esAdmin, usuario.username, esTecnico) {
        !esTecnico && (usuario.esAdmin || usuario.username.equals("Admin", ignoreCase = true))
    }
    var tarifaTxt by remember(usuario.tarifaKwh) {
        mutableStateOf(String.format(Locale.US, "%.4f", usuario.tarifaKwh).trimEnd('0').trimEnd('.').ifEmpty { "0" })
    }
    var poolTxt by remember(usuario.comisionPool) {
        mutableStateOf(String.format(Locale.US, "%.2f", usuario.comisionPool).trimEnd('0').trimEnd('.').ifEmpty { "0" })
    }
    var minerUserTxt by remember(usuario.minerUser) { mutableStateOf(usuario.minerUser.ifEmpty { "root" }) }
    var minerPassTxt by remember { mutableStateOf("") }
    var savingParams by remember { mutableStateOf(false) }
    var showDeleteAccountModal by remember { mutableStateOf(false) }
    var deletePassTxt by remember { mutableStateOf("") }
    var deletingAccount by remember { mutableStateOf(false) }
    val cuentaScrollState = rememberScrollState()
    var agenteSectionY by remember { mutableIntStateOf(0) }
    LaunchedEffect(focusAgenteNonce) {
        if (focusAgenteNonce > 0) {
            delay(85)
            cuentaScrollState.animateScrollTo(agenteSectionY)
        }
    }

    if (showDeleteAccountModal) {
        AlertDialog(
            onDismissRequest = { if (!deletingAccount) showDeleteAccountModal = false },
            containerColor = palette.card,
            title = {
                Text(tr("Eliminar cuenta y datos"), color = palette.red, fontWeight = FontWeight.ExtraBold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = tr("Esta acción es irreversible. Eliminará tu usuario, clave API, granjas, mineros ASIC vinculados e historial de telemetría de nuestros servidores."),
                        color = palette.textSec,
                        fontSize = 12.5.sp
                    )
                    ProInputField(
                        value = deletePassTxt,
                        onValueChange = { deletePassTxt = it },
                        placeholder = tr("Tu contraseña actual"),
                        label = tr("Confirma con tu contraseña"),
                        isPassword = true,
                        palette = palette
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (deletingAccount || deletePassTxt.isBlank()) {
                            if (deletePassTxt.isBlank()) onShowToast(mTr("Ingresa tu contraseña actual"))
                            return@Button
                        }
                        scope.launch {
                            deletingAccount = true
                            val res = AppApiClient.deleteAccount(apiKey, deletePassTxt)
                            deletingAccount = false
                            if (res.ok) {
                                showDeleteAccountModal = false
                                onShowToast(mTr(res.data ?: "Cuenta eliminada permanentemente"))
                                onLogout()
                            } else {
                                onShowToast(mTr(res.errorMsg ?: "No se pudo eliminar la cuenta"))
                            }
                        }
                    },
                    enabled = !deletingAccount,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.red)
                ) {
                    Text(if (deletingAccount) tr("Eliminando...") else tr("Eliminar definitivo"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!deletingAccount) showDeleteAccountModal = false }) {
                    Text(tr("Cancelar"), color = palette.textSec)
                }
            }
        )
    }

    if (showPlanesModal) {
        PlanesSuscripcionDialog(
            palette = palette,
            apiKey = apiKey,
            usuario = usuario,
            minerosUsados = minerosTotal,
            granjasUsadas = granjasUsadas,
            onDismiss = { showPlanesModal = false },
            onPlanUpdated = {
                onSaved()
            },
            onShowToast = onShowToast
        )
    }

    activeModule?.let { modType ->
        CuentaModuleHostDialog(
            module = modType,
            palette = palette,
            apiKey = apiKey,
            usuario = usuario,
            onDismiss = { activeModule = null },
            onDashboardRefresh = onSaved,
            onCredentialsRotated = onCredentialsUpdated,
            onOpenMinerByIp = { ipTarget ->
                val hit = minerosList.firstOrNull { it.ip == ipTarget }
                if (hit != null) onOpenMiner(hit)
                else onShowToast(mTrf("ASIC %1\$s no encontrado en caché actual", ipTarget))
            },
            onEnterSupportMode = onEnterSupportMode,
            onShowToast = onShowToast
        )
    }

    legalDocIsPrivacy?.let { isPriv ->
        NativeLegalDocumentDialog(isPrivacy = isPriv, palette = palette) { legalDocIsPrivacy = null }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(cuentaScrollState)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (supportModeUser != null) {
            SectionCard(palette = palette, borderColor = palette.amber.copy(alpha = 0.65f)) {
                Text(tr("MODO SOPORTE ACTIVO"), color = palette.amber, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                Text(trf("Estás operando el panel de @%1\$s sin alterar tu agente local de @Admin.", supportModeUser), color = palette.textSec, fontSize = 12.sp)
                Button(
                    onClick = onExitSupportMode,
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.red)
                ) {
                    Text(tr("Salir de Modo Soporte"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 1. Perfil y Estado del Plan
        val activeLang = LocalAppLang.current
        val planTitulo = MgI18n.trPlanName(usuario.planDetalle.ifEmpty { usuario.plan }, activeLang)
        val capLimitStr = if (usuario.limiteEfectivo <= 0) tr("Ilimitados") else usuario.limiteEfectivo.toString()
        PageHeaderBanner(
            icon = MgIconType.USER,
            title = "@${usuario.username.ifEmpty { tr("Cuenta") }}",
            subtitle = trf("Plan %1\$s · %2\$d/%3\$s equipos", planTitulo, minerosTotal, capLimitStr),
            badgeText = planTitulo,
            badgeColor = if (usuario.esPro) palette.green else palette.cyan,
            palette = palette
        )

        // 1B. Mi Plan, Uso y Capacidad (nativo completo dentro de la app)
        SectionCard(palette = palette) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (BuildConfig.ES_GOOGLE_PLAY) tr("CAPACIDAD DE CUENTA") else tr("MI PLAN Y CAPACIDAD"),
                        color = palette.cyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = planTitulo,
                        color = palette.textMain,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (!usuario.proHasta.isNullOrEmpty() && (usuario.proDias ?: 0) > 0) {
                        Text(
                            text = trf("%1\$d días activos · Hasta %2\$s", usuario.proDias ?: 0, usuario.proHasta.orEmpty()),
                            color = palette.green,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                if (!BuildConfig.ES_GOOGLE_PLAY) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(palette.well)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(9.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(tr("SALDO USDT"), color = palette.textMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        Text(
                            text = "$${String.format(Locale.US, "%.2f", usuario.saldoUsdt)}",
                            color = palette.green,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Barras de uso compacto (Granjas y Mineros)
            val safeGMax = usuario.granjasMax.coerceAtLeast(1)
            val safeMMax = usuario.limiteEfectivo.coerceAtLeast(3)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.well)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
            ) {
                Column(modifier = Modifier.weight(1f).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("GRANJAS"), color = palette.textMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Text(
                        text = "$granjasUsadas / ${if (safeGMax >= 999) "∞" else safeGMax}",
                        color = palette.cyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.borderSubtle))
                Column(modifier = Modifier.weight(1f).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("MINEROS ASIC"), color = palette.textMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Text(
                        text = "$minerosTotal / $safeMMax",
                        color = palette.blue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            ProMetallicButton(
                text = if (BuildConfig.ES_GOOGLE_PLAY) tr("★ Ver Niveles y Capacidad") else tr("★ Planes, Cupón y USDT"),
                onClick = { showPlanesModal = true },
                palette = palette
            )
        }

        // 1C. Apariencia e Idioma (Automático / Oscuro / Claro + Idioma)
        SectionCard(palette = palette) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(tr("APARIENCIA E IDIOMA"), color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = when (themeMode) {
                        "auto" -> if (isLightTheme) tr("Sistema (Claro)") else tr("Sistema (Oscuro)")
                        "light" -> tr("Modo Claro")
                        else -> tr("Obsidiana Oscuro")
                    },
                    color = palette.cyan,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.well)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
            ) {
                listOf(
                    Triple("auto", tr("Automático"), MgIconType.SETTINGS),
                    Triple("dark", tr("Oscuro"), MgIconType.MOON),
                    Triple("light", tr("Claro"), MgIconType.SUN)
                ).forEachIndexed { idx, (id, lbl, ico) ->
                    val active = themeMode == id
                    if (idx > 0) {
                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.borderSubtle))
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .background(if (active) palette.blue.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable { onSetThemeMode(id) }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MgVectorIcon(icon = ico, tint = if (active) palette.cyan else palette.textMuted, size = 13.dp)
                        Spacer(modifier = Modifier.width(5.dp))
                        AutoSizeSingleLineText(
                            text = lbl,
                            color = if (active) palette.textMain else palette.textMuted,
                            maxFontSize = 11.5.sp,
                            minFontSize = 8.5.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(tr("Idioma de la App"), color = palette.textSec, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                LanguagePickerDropdownChip(palette = palette, langMode = langMode, onSelectLangMode = onSetLangMode)
            }
        }

        // 2. Agente Local 24/7 & Puente LAN + GPS + Diagnóstico (100% nativo Compose)
        Box(modifier = Modifier.fillMaxWidth().onGloballyPositioned { coords -> agenteSectionY = coords.positionInParent().y.toInt() }) {
            SectionCard(
            palette = palette,
            borderColor = if (agentSnapshot.running) palette.green.copy(alpha = 0.45f) else palette.amber.copy(alpha = 0.45f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MgVectorIcon(
                        icon = MgIconType.AGENT,
                        tint = if (agentSnapshot.running) palette.green else palette.amber,
                        size = 16.dp
                    )
                    Text(tr("AGENTE LOCAL 24/7 (LAN)"), color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                StatusPillBadge(
                    text = if (agentSnapshot.running) tr("Activo") else tr("Pausa"),
                    color = if (agentSnapshot.running) palette.green else palette.amber,
                    showDot = true
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(palette.well)
                    .clickable { onOpenWifiSettings() }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(tr("Subred LAN (Toca para Wi-Fi)"), color = palette.textMuted, fontSize = 11.5.sp)
                Text("${agentSnapshot.subnet}.x", color = palette.cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
            InfoPairRow(tr("Última sincronización"), agentSnapshot.lastSync, palette)
            InfoPairRow(
                tr("Túnel en vivo"),
                if (agentSnapshot.tunnel) tr("Conectado") else tr("En espera"),
                palette,
                valueColor = if (agentSnapshot.tunnel) palette.green else palette.amber
            )

            ProSwitchRow(
                title = tr("Clima GPS de Granja"),
                subtitle = tr("Registra temperatura exterior exacta en los gráficos"),
                checked = agentSnapshot.gpsEnabled,
                palette = palette
            ) { onToggleGps(it) }

            // Blindaje 24/7 compacto
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.well)
                    .border(
                        1.dp,
                        if (agentSnapshot.blindado) palette.green.copy(alpha = 0.35f) else palette.amber.copy(alpha = 0.45f),
                        RoundedCornerShape(10.dp)
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("Blindaje Batería 24/7"), color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    StatusPillBadge(
                        text = if (agentSnapshot.blindado) tr("Completo") else tr("Pendiente"),
                        color = if (agentSnapshot.blindado) palette.green else palette.amber,
                        showDot = false
                    )
                }
                if (!agentSnapshot.batteryOk) {
                    OutlinedButton(
                        onClick = onRequestBatteryShield,
                        modifier = Modifier.fillMaxWidth().height(36.dp),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Text(tr("Permitir ejecución sin restricciones de batería"), color = palette.amber, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (!agentSnapshot.notifOk) {
                    OutlinedButton(
                        onClick = onOpenNotificationSettings,
                        modifier = Modifier.fillMaxWidth().height(36.dp),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Text(tr("Activar notificaciones de servicio 24/7"), color = palette.amber, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (agentSnapshot.oemTitle.isNotEmpty() && !agentSnapshot.oemAck) {
                    Text(agentSnapshot.oemTitle, color = palette.textMain, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Text(agentSnapshot.oemSteps, color = palette.textMuted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenOemSettings,
                            modifier = Modifier.weight(1f).height(36.dp),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            AutoSizeSingleLineText(tr("Ajustes marca"), color = palette.cyan, maxFontSize = 11.sp, minFontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onToggleOemAck,
                            modifier = Modifier.weight(1f).height(36.dp),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp)
                        ) {
                            AutoSizeSingleLineText(tr("✓ Listo"), color = palette.green, maxFontSize = 11.sp, minFontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Button(
                onClick = { onToggleAgenteService(!agentSnapshot.running) },
                modifier = Modifier.fillMaxWidth().height(42.dp),
                shape = RoundedCornerShape(9.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (agentSnapshot.running) palette.red else palette.blue
                )
            ) {
                MgVectorIcon(
                    icon = if (agentSnapshot.running) MgIconType.PAUSE else MgIconType.PLAY,
                    tint = Color.White,
                    size = 15.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                AutoSizeSingleLineText(
                    text = if (agentSnapshot.running) tr("Detener Agente Local") else tr("Iniciar Agente 24/7"),
                    color = Color.White,
                    maxFontSize = 12.5.sp,
                    minFontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onRunDiagnostics,
                    modifier = Modifier.weight(1f).height(38.dp),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    AutoSizeSingleLineText(tr("Probar Conexión"), color = palette.cyan, maxFontSize = 11.5.sp, minFontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onOpenAgentLog,
                    modifier = Modifier.weight(1f).height(38.dp),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    AutoSizeSingleLineText(tr("Ver Registro Técnico"), color = palette.textSec, maxFontSize = 11.5.sp, minFontSize = 8.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        }

        // 3. Parámetros de Rentabilidad y Credenciales ASIC (solo Propietario)
        if (!esTecnico) {
            SectionCard(palette = palette) {
                Text(tr("RENTABILIDAD & ACCESO ASIC"), color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProInputField(
                        modifier = Modifier.weight(1f),
                        value = tarifaTxt,
                        onValueChange = { tarifaTxt = it },
                        placeholder = "0.06",
                        label = tr("Tarifa USD/kWh"),
                        keyboardType = KeyboardType.Decimal,
                        palette = palette
                    )
                    ProInputField(
                        modifier = Modifier.weight(1f),
                        value = poolTxt,
                        onValueChange = { poolTxt = it },
                        placeholder = "1.0",
                        label = tr("Comisión Pool %"),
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
                        label = tr("Usuario ASIC"),
                        palette = palette
                    )
                    ProInputField(
                        modifier = Modifier.weight(1f),
                        value = minerPassTxt,
                        onValueChange = { minerPassTxt = it },
                        placeholder = tr("(sin cambio)"),
                        label = tr("Clave ASIC"),
                        isPassword = true,
                        palette = palette
                    )
                }
                Button(
                    onClick = {
                        if (savingParams) return@Button
                        scope.launch {
                            savingParams = true
                            val res = AppApiClient.saveTarifaAndSettings(
                                apiKey = apiKey,
                                tarifaKwh = tarifaTxt.replace(',', '.').toDoubleOrNull(),
                                comisionPool = poolTxt.replace(',', '.').toDoubleOrNull(),
                                minerUser = minerUserTxt.trim(),
                                minerPass = minerPassTxt.trim()
                            )
                            savingParams = false
                            onShowToast(if (res.ok) mTr(res.data ?: "Parámetros guardados") else mTr(res.errorMsg ?: "Error"))
                            if (res.ok) onSaved()
                        }
                    },
                    enabled = !savingParams,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                ) {
                    MgVectorIcon(icon = MgIconType.SAVE, tint = Color.White, size = 14.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (savingParams) tr("Guardando...") else tr("Guardar Parámetros"), color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 4. Módulos y Seguridad de Granja (100% nativo dentro de la app, sin salir al navegador)
        if (!esTecnico) {
            SectionCard(palette = palette) {
                Text(tr("HERRAMIENTAS Y SEGURIDAD"), color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                data class AccountModuleItem(val moduleType: CuentaModuleType, val tint: Color)
                val itemsNative = buildList {
                    add(AccountModuleItem(CuentaModuleType.RACKS, palette.cyan))
                    add(AccountModuleItem(CuentaModuleType.HOSTING, palette.green))
                    add(AccountModuleItem(CuentaModuleType.FIRMWARE, palette.blue))
                    add(AccountModuleItem(CuentaModuleType.TECNICOS, palette.amber))
                    add(AccountModuleItem(CuentaModuleType.SEGURIDAD, palette.purple))
                    if (esAdminReal) {
                        add(AccountModuleItem(CuentaModuleType.ADMIN, palette.red))
                    }
                }
                itemsNative.forEach { mod ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.well)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                            .clickable { activeModule = mod.moduleType }
                            .padding(horizontal = 11.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(mod.tint.copy(alpha = 0.14f))
                                .border(1.dp, mod.tint.copy(alpha = 0.30f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            MgVectorIcon(icon = mod.moduleType.icon, tint = mod.tint, size = 15.dp)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr(mod.moduleType.title), color = palette.textMain, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            Text(tr(mod.moduleType.subtitle), color = palette.textMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        MgVectorIcon(icon = MgIconType.CHEVRON_RIGHT, tint = palette.cyan, size = 15.dp)
                    }
                }
            }
        }

        // 5. Actualizaciones, Legal y Sesión
        SectionCard(palette = palette) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(palette.blue.copy(alpha = 0.14f))
                    .clickable { onCheckUpdate() }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(trf("Buscar actualización (v%1\$s)", BuildConfig.VERSION_NAME), color = palette.cyan, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                MgVectorIcon(icon = MgIconType.REFRESH, tint = palette.cyan, size = 15.dp)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(palette.well)
                    .clickable { legalDocIsPrivacy = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(tr("Política de Privacidad"), color = palette.textMain, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                MgVectorIcon(icon = MgIconType.CHEVRON_RIGHT, tint = palette.cyan, size = 15.dp)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(palette.well)
                    .clickable { legalDocIsPrivacy = false }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(tr("Términos de Uso"), color = palette.textMain, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                MgVectorIcon(icon = MgIconType.CHEVRON_RIGHT, tint = palette.cyan, size = 15.dp)
            }
        }

        OutlinedButton(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(tr("Cerrar sesión"), color = palette.red, fontWeight = FontWeight.Bold)
        }

        if (!usuario.username.equals("Admin", ignoreCase = true)) {
            TextButton(
                onClick = {
                    deletePassTxt = ""
                    showDeleteAccountModal = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(tr("Eliminar mi cuenta y datos permanentemente"), color = palette.textMuted, fontSize = 11.5.sp)
            }
        }
    }
}

// MinerDetailNativeScreen movido a MinerDetailNativeScreen.kt para paridad 100% con la web móvil.
