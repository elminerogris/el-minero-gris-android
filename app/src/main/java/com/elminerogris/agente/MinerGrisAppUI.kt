package com.elminerogris.agente

import android.content.Intent
import android.graphics.LinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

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
    webOverlayActive: Boolean = false,
    openAgenteTick: Int = 0,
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

    val isGuest = apiKey.isEmpty()
    var afterLogoutLogin by remember { mutableStateOf(false) }
    LaunchedEffect(apiKey) {
        if (apiKey.isNotEmpty()) afterLogoutLogin = false
    }
    var authGateReason by remember { mutableStateOf<String?>(null) }

    if (isGuest && afterLogoutLogin) {
        AuthPortalScreen(
            palette = p,
            isLightTheme = isLightTheme,
            themeMode = themeMode,
            langMode = langMode,
            contextNotice = null,
            embeddedInCuentaTab = false,
            onSetThemeMode = onSetThemeMode,
            onSetLangMode = onSetLangMode,
            onContinueAsGuest = { afterLogoutLogin = false },
            onLoginSuccess = { resObj ->
                afterLogoutLogin = false
                authGateReason = null
                onLoginSuccess(resObj)
            },
            onShowToast = onShowToast
        )
        return
    }

    fun requireAuth(reason: String, action: () -> Unit) {
        if (isGuest) {
            authGateReason = reason
        } else {
            action()
        }
    }

    var supportTarget by remember(apiKey) { mutableStateOf<Pair<String, String>?>(null) }
    val effectiveApiKey = supportTarget?.second ?: apiKey
    val effectiveUsername = supportTarget?.first ?: username

    var publicRedState by remember { mutableStateOf<RedBtcInfo?>(null) }
    var dashboard by remember(effectiveApiKey, publicRedState) {
        mutableStateOf(
            if (isGuest) DemoFleetData.dashboard(publicRedState)
            else AppCacheStore.loadDashboard(context, effectiveUsername.ifEmpty { effectiveApiKey })
        )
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
    var activeResumenSub by remember(effectiveApiKey) { mutableStateOf<ResumenSubRoute?>(null) }
    var lastResumenSub by remember(effectiveApiKey) { mutableStateOf<ResumenSubRoute?>(null) }
    var showConfiguracion by remember(effectiveApiKey) { mutableStateOf(false) }
    var chartSubMiner by remember(effectiveApiKey) { mutableStateOf<MineroItem?>(null) }
    var alertasRefreshNonce by remember { mutableIntStateOf(0) }
    var alertasProtectedState by remember { mutableStateOf(agentSnapshot.running) }
    val liveSparkHistory = remember(effectiveApiKey) { mutableStateMapOf<String, List<Double>>() }
    LaunchedEffect(dashboard) {
        dashboard?.mineros?.forEach { m ->
            val key = "${m.agentId}|${m.ip}"
            if (!m.online) {
                liveSparkHistory[key] = emptyList()
            } else if (m.sparkline.size >= 2) {
                liveSparkHistory[key] = m.sparkline.takeLast(16)
            } else if (m.hashrate > 0.0) {
                val prev = liveSparkHistory[key].orEmpty().toMutableList()
                if (prev.isEmpty() && m.hashrate30m > 0.0) {
                    prev.add(m.hashrate30m)
                }
                if (prev.isEmpty() || prev.last() != m.hashrate || prev.size < 2) {
                    prev.add(m.hashrate)
                }
                liveSparkHistory[key] = prev.takeLast(16)
            }
        }
    }
    LaunchedEffect(openAgenteTick) {
        if (openAgenteTick > 0) {
            onSelectMiner(null)
            onSelectTab(AppTab.RESUMEN)
            activeResumenSub = ResumenSubRoute.AGENTE
        }
    }
    LaunchedEffect(activeResumenSub) {
        if (activeResumenSub != null) lastResumenSub = activeResumenSub
    }
    BackHandler(enabled = !webOverlayActive && (chartSubMiner != null || showConfiguracion || activeResumenSub != null)) {
        if (chartSubMiner != null) {
            chartSubMiner = null
        } else if (showConfiguracion) {
            showConfiguracion = false
        } else if (activeResumenSub != null) {
            activeResumenSub = null
        }
    }
    val infoAnchorState = remember { InfoAnchorState() }

    val openScannerProtected: () -> Unit = {
        requireAuth(mTr("Inicia sesión o crea tu cuenta gratis para escanear tu red LAN y agregar tus propios equipos ASIC.")) {
            showScannerModal = true
        }
    }

    if (authGateReason != null) {
        AuthGateDialog(
            palette = p,
            isLightTheme = isLightTheme,
            themeMode = themeMode,
            langMode = langMode,
            reasonNotice = authGateReason,
            onSetThemeMode = onSetThemeMode,
            onSetLangMode = onSetLangMode,
            onDismiss = { authGateReason = null },
            onLoginSuccess = { resObj ->
                authGateReason = null
                afterLogoutLogin = false
                onLoginSuccess(resObj)
            },
            onShowToast = onShowToast
        )
    }

    LaunchedEffect(effectiveApiKey, refreshTrigger) {
        if (isGuest) {
            loadingDash = true
            val rRed = AppApiClient.fetchPublicBtcNetwork()
            loadingDash = false
            if (rRed.ok && rRed.data != null) {
                publicRedState = rRed.data
                dashboard = DemoFleetData.dashboard(rRed.data)
            } else {
                dashboard = DemoFleetData.dashboard(publicRedState)
            }
            networkError = null
            return@LaunchedEffect
        }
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
        if (isGuest) return@LaunchedEffect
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

    if (showScannerModal && !isGuest) {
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
            onOpenScanner = openScannerProtected
        )
    }

    CompositionLocalProvider(LocalInfoAnchorState provides infoAnchorState) {
        TrackInfoTapHost(
            anchorState = infoAnchorState,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize().background(p.bg)) {
            if (selectedMiner != null) {
                Column(modifier = Modifier.fillMaxSize().background(p.bg)) {
                    Box(modifier = Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(p.card))
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().imePadding()) {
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
                        onRequireAuth = { reason -> authGateReason = reason },
                        onOpenPlanes = {
                            onSelectMiner(null)
                            onSelectTab(AppTab.RESUMEN)
                            activeResumenSub = ResumenSubRoute.PLANES
                        },
                        onShowToast = onShowToast
                    )
                }
                    }
                }
            } else {
                val density = LocalDensity.current
                val statusTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val adaptiveBottomOffsetDp = adaptiveFloatingNavBottomOffsetDp()
                val imeVisible = WindowInsets.ime.getBottom(density) > 0
                var topBarHeightPx by remember { mutableIntStateOf(0) }
                var bottomBarHeightPx by remember { mutableIntStateOf(0) }
                val showTopBar = !(isGuest && selectedTab == AppTab.CUENTA)
                val effectiveTopBarDp = if (!showTopBar) 0.dp
                else if (topBarHeightPx > 0) with(density) { topBarHeightPx.toDp() } else (statusTopDp + 62.dp)
                val effectiveBottomBarDp = if (imeVisible) 0.dp
                else if (bottomBarHeightPx > 0) with(density) { bottomBarHeightPx.toDp() } else (adaptiveBottomOffsetDp + 58.dp)

                val backdropController = remember { FrostedBackdropController() }
                val topEdgeMaxBlurPx = remember(density) { with(density) { 2.6.dp.toPx().coerceIn(4f, 9f) } }
                val pillBlurPx = remember(density) { with(density) { 1.6.dp.toPx().coerceIn(3f, 6f) } }
                val pillBezelPx = remember(density) { with(density) { 6.5.dp.toPx().coerceIn(12f, 22f) } }
                val pillRefractPx = remember(density) { with(density) { 5.5.dp.toPx().coerceIn(8f, 18f) } }
                val pillAberrationPx = remember(density) { with(density) { 1.2.dp.toPx().coerceIn(1.2f, 3.5f) } }
                val alertBadgeCount = remember(dashboard?.mineros) {
                    dashboard?.mineros?.count { minerHasActiveAlert(it) } ?: 0
                }
                val pulseScope = rememberCoroutineScope()

                LaunchedEffect(
                    selectedTab,
                    dashboard,
                    loadingDash,
                    isLightTheme,
                    minerosSearchActive,
                    supportTarget,
                    alertasProtectedState
                ) {
                    if (!backdropController.supportsRealtimeBlur) return@LaunchedEffect
                    repeat(24) {
                        withFrameNanos { backdropController.bump() }
                    }
                }

                Box(modifier = Modifier.fillMaxSize().background(p.bg)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { coords ->
                                backdropController.contentRootOrigin = coords.positionInRoot()
                            }
                            .nestedScroll(backdropController.nestedScrollConnection)
                            .pointerInput(backdropController) {
                                if (!backdropController.supportsRealtimeBlur) return@pointerInput
                                awaitPointerEventScope {
                                    while (true) {
                                        val ev = awaitPointerEvent(PointerEventPass.Final)
                                        if (ev.type == PointerEventType.Release) {
                                            pulseScope.launch {
                                                repeat(14) {
                                                    withFrameNanos { backdropController.bump() }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            .drawWithContent {
                                backdropController.captureAndDrawContent(this, topEdgeMaxBlurPx)
                            }
                            .background(p.bg)
                    ) {
                        if (dashboard == null && loadingDash) {
                            Box(modifier = Modifier.fillMaxSize().padding(top = effectiveTopBarDp, bottom = effectiveBottomBarDp)) {
                                MgShimmerDashboardSkeleton(palette = p)
                            }
                        } else if (dashboard == null && networkError != null) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp).padding(top = effectiveTopBarDp, bottom = effectiveBottomBarDp),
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
                            AnimatedContent(
                                targetState = selectedTab,
                                transitionSpec = {
                                    val forward = targetState.ordinal >= initialState.ordinal
                                    (slideInHorizontally(tween(190)) { if (forward) it / 12 else -it / 12 } + fadeIn(tween(180)))
                                        .togetherWith(fadeOut(tween(120)))
                                },
                                modifier = Modifier.fillMaxSize(),
                                label = "mainTabContent"
                            ) { currentTab ->
                                when (currentTab) {
                                    AppTab.RESUMEN -> ResumenNativeScreen(
                                        palette = p,
                                        isLightTheme = isLightTheme,
                                        apiKey = effectiveApiKey,
                                        dash = dash,
                                        sparkHistoryMap = liveSparkHistory,
                                        refreshing = loadingDash,
                                        agentSnapshot = agentSnapshot,
                                        topContentPadding = effectiveTopBarDp + 10.dp,
                                        bottomContentPadding = effectiveBottomBarDp + 14.dp,
                                        onOpenMiner = {
                                            pendingMinerSectionKey = null
                                            onSelectMiner(it)
                                        },
                                        onOpenSubRoute = { route ->
                                            if (route == ResumenSubRoute.GRAFICO) {
                                                chartSubMiner = dash.mineros.firstOrNull { it.online } ?: dash.mineros.firstOrNull()
                                            }
                                            activeResumenSub = route
                                        },
                                        onGoToMineros = { onSelectTab(AppTab.MINEROS) },
                                        onFilterToMineros = { filterKey ->
                                            minerosFilterRequest = filterKey to ((minerosFilterRequest?.second ?: 0) + 1)
                                            onSelectTab(AppTab.MINEROS)
                                        },
                                        onGoToAlertas = { onSelectTab(AppTab.ALERTAS) },
                                        onOpenScanner = openScannerProtected,
                                        onRefresh = { refreshTrigger++ },
                                        onShowToast = onShowToast
                                    )
                                    AppTab.MINEROS -> MinerosNativeScreen(
                                        palette = p,
                                        isLightTheme = isLightTheme,
                                        apiKey = effectiveApiKey,
                                        dash = dash,
                                        sparkHistoryMap = liveSparkHistory,
                                        refreshing = loadingDash,
                                        topContentPadding = effectiveTopBarDp + 8.dp,
                                        bottomContentPadding = effectiveBottomBarDp + 14.dp,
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
                                        onOpenScanner = openScannerProtected,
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
                                        onRequireAuth = { reason -> authGateReason = reason },
                                        onShowToast = onShowToast
                                    )
                                    AppTab.GRANJAS -> GranjasNativeScreen(
                                        palette = p,
                                        apiKey = effectiveApiKey,
                                        dash = dash,
                                        refreshing = loadingDash,
                                        topContentPadding = effectiveTopBarDp + 10.dp,
                                        bottomContentPadding = effectiveBottomBarDp + 14.dp,
                                        showInlineHeader = false,
                                        onOpenScanner = openScannerProtected,
                                        onOpenMiner = { onSelectMiner(it) },
                                        onOpenAgenteLocal = { activeResumenSub = ResumenSubRoute.AGENTE },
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
                                        onRequireAuth = { reason -> authGateReason = reason },
                                        onShowToast = onShowToast
                                    )
                                    AppTab.ALERTAS -> AlertasWatchdogNativeScreen(
                                        palette = p,
                                        apiKey = effectiveApiKey,
                                        initialAlertas = dash.alertasRecientes,
                                        topContentPadding = effectiveTopBarDp + 10.dp,
                                        bottomContentPadding = effectiveBottomBarDp + 14.dp,
                                        showInlineHeader = false,
                                        externalRefreshNonce = alertasRefreshNonce,
                                        onProtectedStateChange = { alertasProtectedState = it },
                                        onUnauthorized = {
                                            if (supportTarget != null) {
                                                supportTarget = null
                                                onShowToast(mTr("Modo soporte finalizado"))
                                            } else {
                                                onShowToast(mTr("Sesión expirada"))
                                                onLogout()
                                            }
                                        },
                                        onRequireAuth = { reason -> authGateReason = reason },
                                        onShowToast = onShowToast
                                    )
                                    AppTab.CUENTA -> if (isGuest) {
                                        AuthPortalScreen(
                                            palette = p,
                                            isLightTheme = isLightTheme,
                                            themeMode = themeMode,
                                            langMode = langMode,
                                            contextNotice = mTr("Inicia sesión o crea tu cuenta gratis para vincular tus ASICs, activar tu Agente 24/7 y respaldar configuraciones en la nube."),
                                            embeddedInCuentaTab = true,
                                            bottomPaddingExtra = effectiveBottomBarDp + 16.dp,
                                            onSetThemeMode = onSetThemeMode,
                                            onSetLangMode = onSetLangMode,
                                            onCheckUpdate = onCheckUpdate,
                                            onContinueAsGuest = { onSelectTab(AppTab.RESUMEN) },
                                            onLoginSuccess = { resObj ->
                                                afterLogoutLogin = false
                                                authGateReason = null
                                                onLoginSuccess(resObj)
                                            },
                                            onShowToast = onShowToast
                                        )
                                    } else {
                                        CuentaTabScreen(
                                            palette = p,
                                            isLightTheme = isLightTheme,
                                            themeMode = themeMode,
                                            langMode = langMode,
                                            apiKey = effectiveApiKey,
                                            usuario = dash.usuario,
                                            minerosList = dash.mineros,
                                            supportModeUser = supportTarget?.first,
                                            topContentPadding = effectiveTopBarDp + 10.dp,
                                            bottomContentPadding = effectiveBottomBarDp + 14.dp,
                                            showInlineHeader = false,
                                            onOpenConfiguracion = { showConfiguracion = true },
                                            onSaved = { refreshTrigger++ },
                                            onCredentialsUpdated = onCredentialsUpdated,
                                            onOpenMiner = { onSelectMiner(it) },
                                            onEnterSupportMode = { tUser, tKey ->
                                                activeResumenSub = null
                                                supportTarget = tUser to tKey
                                                onSelectMiner(null)
                                                onSelectTab(AppTab.RESUMEN)
                                                refreshTrigger++
                                            },
                                            onExitSupportMode = {
                                                activeResumenSub = null
                                                supportTarget = null
                                                onSelectMiner(null)
                                                refreshTrigger++
                                                onShowToast(mTr("Regresaste a tu cuenta @Admin"))
                                            },
                                            onLogout = {
                                                activeResumenSub = null
                                                showConfiguracion = false
                                                onSelectMiner(null)
                                                onSelectTab(AppTab.RESUMEN)
                                                afterLogoutLogin = true
                                                onLogout()
                                            },
                                            onShowToast = onShowToast
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (showTopBar) {
                        MinerGrisContextualTopBar(
                            palette = p,
                            isLightTheme = isLightTheme,
                            selectedTab = selectedTab,
                            isGuest = isGuest,
                            effectiveUsername = effectiveUsername,
                            dashboard = dashboard,
                            agentSnapshot = agentSnapshot,
                            loadingDash = loadingDash,
                            minerosSearchActive = minerosSearchActive,
                            alertasProtected = alertasProtectedState,
                            supportTargetUser = supportTarget?.first,
                            edgeMaxBlurPx = topEdgeMaxBlurPx,
                            backdrop = backdropController,
                            onSearchResumen = { showQuickJump = true },
                            onToggleMinerosSearch = {
                                minerosSearchActive = !minerosSearchActive
                                if (!minerosSearchActive) minerosSearchQuery = ""
                            },
                            onOpenAuthGate = {
                                authGateReason = mTr("Inicia sesión o crea tu cuenta gratis para vincular tus ASICs y activar el Agente 24/7.")
                            },
                            onOpenAgente = { activeResumenSub = ResumenSubRoute.AGENTE },
                            onOpenScanner = openScannerProtected,
                            onOpenPlanes = { activeResumenSub = ResumenSubRoute.PLANES },
                            onOpenConfiguracion = { showConfiguracion = true },
                            onRefresh = {
                                if (!loadingDash) refreshTrigger++
                                if (selectedTab == AppTab.ALERTAS) alertasRefreshNonce++
                            },
                            onExitSupport = {
                                supportTarget = null
                                onSelectMiner(null)
                                refreshTrigger++
                                onShowToast(mTr("Saliste del Modo Soporte"))
                            },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .onSizeChanged { topBarHeightPx = it.height }
                        )
                    }

                    AnimatedVisibility(
                        visible = !imeVisible,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(100)),
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            // Debajo/fuera de la cápsula de 5 iconos no se difumina el fondo: solo viñeta sutil hacia el borde inferior
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((effectiveBottomBarDp * 0.72f).coerceAtLeast(32.dp))
                                    .background(
                                        if (isLightTheme) {
                                            Brush.verticalGradient(
                                                0.0f to Color.Transparent,
                                                0.55f to p.bg.copy(alpha = 0.44f),
                                                1.0f to p.bg.copy(alpha = 0.84f)
                                            )
                                        } else {
                                            Brush.verticalGradient(
                                                0.0f to Color.Transparent,
                                                0.55f to Color(0xFF06080F).copy(alpha = 0.48f),
                                                1.0f to Color(0xFF06080F).copy(alpha = 0.86f)
                                            )
                                        }
                                    )
                            )

                            WhatsAppSlidingBottomBar(
                                palette = p,
                                isLightTheme = isLightTheme,
                                selectedTab = selectedTab,
                                alertBadgeCount = alertBadgeCount,
                                pillBlurPx = pillBlurPx,
                                pillBezelPx = pillBezelPx,
                                pillRefractPx = pillRefractPx,
                                pillAberrationPx = pillAberrationPx,
                                backdrop = backdropController,
                                onSelectTab = onSelectTab,
                                modifier = Modifier.onSizeChanged { bottomBarHeightPx = it.height }
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = activeResumenSub != null,
                enter = slideInHorizontally(
                    initialOffsetX = { it },
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                ),
                exit = slideOutHorizontally(
                    targetOffsetX = { it },
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                ),
                modifier = Modifier.fillMaxSize()
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = p.bg) {
                    Column(modifier = Modifier.fillMaxSize().background(p.bg)) {
                        Box(modifier = Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(p.card))
                        Box(modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().imePadding()) {
                    val dashNow = dashboard ?: AppDashboardData()
                    when (lastResumenSub) {
                        ResumenSubRoute.GRAFICO -> {
                            val cm = chartSubMiner?.let { sel ->
                                dashNow.mineros.firstOrNull { it.ip == sel.ip && it.agentId == sel.agentId } ?: sel
                            } ?: dashNow.mineros.firstOrNull { it.online } ?: dashNow.mineros.firstOrNull()
                            if (cm == null) {
                                Column(modifier = Modifier.fillMaxSize().background(p.bg)) {
                                    ModuleTopBar(
                                        title = tr("Gráfico"),
                                        subtitle = tr("Telemetría ASIC"),
                                        icon = MgIconType.LINE_CHART,
                                        accent = p.cyan,
                                        palette = p,
                                        onBack = { activeResumenSub = null }
                                    )
                                    Box(
                                        modifier = Modifier.fillMaxSize().padding(20.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        SectionCard(palette = p) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                MgVectorIcon(icon = MgIconType.LINE_CHART, tint = p.cyan, size = 34.dp)
                                                Text(tr("Escanea y agrega un ASIC primero"), color = p.textMain, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                                Button(
                                                    onClick = {
                                                        activeResumenSub = null
                                                        openScannerProtected()
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = p.blue),
                                                    shape = RoundedCornerShape(9.dp)
                                                ) {
                                                    Text(tr("Escanear Red"), color = Color.White, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                key(effectiveApiKey, cm.agentId, cm.farmId, cm.ip) {
                                    MinerDetailNativeScreen(
                                        context = context,
                                        palette = p,
                                        isLightTheme = isLightTheme,
                                        apiKey = effectiveApiKey,
                                        ownerKey = effectiveUsername.ifEmpty { effectiveApiKey },
                                        initialMiner = cm,
                                        siblingMiners = dashNow.mineros,
                                        chartFocusOnly = true,
                                        onSelectSiblingMiner = { chartSubMiner = it },
                                        onBack = {
                                            activeResumenSub = null
                                            refreshTrigger++
                                        },
                                        onOpenWebPage = onOpenWebPage,
                                        onUnauthorized = {
                                            if (supportTarget != null) {
                                                supportTarget = null
                                                activeResumenSub = null
                                                onShowToast(mTr("Modo soporte finalizado"))
                                            } else {
                                                onShowToast(mTr("Sesión expirada"))
                                                onLogout()
                                            }
                                        },
                                        onRequireAuth = { reason -> authGateReason = reason },
                                        onShowToast = onShowToast
                                    )
                                }
                            }
                        }
                        ResumenSubRoute.POOLS -> PoolsFullScreen(
                            palette = p,
                            apiKey = effectiveApiKey,
                            dash = dashNow,
                            initialFarm = dashNow.granjas.firstOrNull(),
                            onBack = { activeResumenSub = null },
                            onSaved = { refreshTrigger++ },
                            onGoToGranjas = {
                                activeResumenSub = null
                                onSelectTab(AppTab.GRANJAS)
                            },
                            onUnauthorized = {
                                if (supportTarget != null) {
                                    supportTarget = null
                                    activeResumenSub = null
                                    onShowToast(mTr("Modo soporte finalizado"))
                                } else {
                                    onShowToast(mTr("Sesión expirada"))
                                    onLogout()
                                }
                            },
                            onRequireAuth = { reason -> authGateReason = reason },
                            onShowToast = onShowToast
                        )
                        ResumenSubRoute.CALCULADORA -> CalculadoraNiceHashScreen(
                            palette = p,
                            apiKey = effectiveApiKey,
                            dash = dashNow,
                            onBack = { activeResumenSub = null },
                            onSavedSettings = { refreshTrigger++ },
                            onRequireAuth = { reason -> authGateReason = reason },
                            onShowToast = onShowToast
                        )
                        ResumenSubRoute.AGENTE -> AgenteFullScreen(
                            palette = p,
                            agentSnapshot = agentSnapshot,
                            isGuest = isGuest,
                            onBack = { activeResumenSub = null },
                            onToggleAgenteService = onToggleAgenteService,
                            onToggleGps = onToggleGps,
                            onRequestBatteryShield = onRequestBatteryShield,
                            onOpenNotificationSettings = onOpenNotificationSettings,
                            onOpenOemSettings = onOpenOemSettings,
                            onToggleOemAck = onToggleOemAck,
                            onRunDiagnostics = onRunDiagnostics,
                            onOpenAgentLog = onOpenAgentLog,
                            onOpenWifiSettings = onOpenWifiSettings,
                            onOpenScanner = {
                                activeResumenSub = null
                                openScannerProtected()
                            },
                            onRequireAuth = { reason -> authGateReason = reason }
                        )
                        ResumenSubRoute.RED_LAN -> RedLanFullScreen(
                            context = context,
                            palette = p,
                            apiKey = effectiveApiKey,
                            ownerKey = effectiveUsername.ifEmpty { effectiveApiKey },
                            dash = dashNow,
                            onBack = { activeResumenSub = null },
                            onSaved = { refreshTrigger++ },
                            onOpenScanner = {
                                activeResumenSub = null
                                openScannerProtected()
                            },
                            onUnauthorized = {
                                if (supportTarget != null) {
                                    supportTarget = null
                                    activeResumenSub = null
                                    onShowToast(mTr("Modo soporte finalizado"))
                                } else {
                                    onShowToast(mTr("Sesión expirada"))
                                    onLogout()
                                }
                            },
                            onRequireAuth = { reason -> authGateReason = reason },
                            onShowToast = onShowToast
                        )
                        ResumenSubRoute.HOSTING -> HostingFullScreen(
                            palette = p,
                            apiKey = effectiveApiKey,
                            dashMiners = dashNow.mineros,
                            onBack = { activeResumenSub = null },
                            onRequireAuth = { reason -> authGateReason = reason },
                            onOpenPlanes = { activeResumenSub = ResumenSubRoute.PLANES },
                            onShowToast = onShowToast
                        )
                        ResumenSubRoute.RACKS -> RacksFullScreen(
                            palette = p,
                            apiKey = effectiveApiKey,
                            dashMiners = dashNow.mineros,
                            onBack = { activeResumenSub = null },
                            onOpenMinerByIp = { ipTarget ->
                                activeResumenSub = null
                                val hit = dashNow.mineros.firstOrNull { it.ip == ipTarget }
                                if (hit != null) {
                                    onSelectMiner(hit)
                                } else {
                                    onShowToast(mTrf("ASIC %1\$s no encontrado en caché actual", ipTarget))
                                }
                            },
                            onRequireAuth = { reason -> authGateReason = reason },
                            onOpenPlanes = { activeResumenSub = ResumenSubRoute.PLANES },
                            onShowToast = onShowToast
                        )
                        ResumenSubRoute.PLANES -> PlanesFullScreen(
                            palette = p,
                            apiKey = effectiveApiKey,
                            usuario = dashNow.usuario,
                            minerosUsados = dashNow.resumen.total,
                            granjasUsadas = dashNow.granjas.size.coerceAtLeast(dashNow.usuario.granjasUsadas),
                            onBack = { activeResumenSub = null },
                            onPlanUpdated = { refreshTrigger++ },
                            onRequireAuth = { reason -> authGateReason = reason },
                            onShowToast = onShowToast
                        )
                        null -> {}
                    }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showConfiguracion,
                enter = slideInHorizontally(
                    initialOffsetX = { it },
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                ),
                exit = slideOutHorizontally(
                    targetOffsetX = { it },
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                ),
                modifier = Modifier.fillMaxSize()
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = p.bg) {
                    Column(modifier = Modifier.fillMaxSize().background(p.bg)) {
                        Box(modifier = Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(p.card))
                        Box(modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().imePadding()) {
                            ConfiguracionFullScreen(
                                palette = p,
                                isLightTheme = isLightTheme,
                                themeMode = themeMode,
                                langMode = langMode,
                                apiKey = effectiveApiKey,
                                usuario = dashboard?.usuario ?: UsuarioInfo(),
                                isGuest = isGuest,
                                onBack = { showConfiguracion = false },
                                onSetThemeMode = onSetThemeMode,
                                onSetLangMode = onSetLangMode,
                                onSaved = { refreshTrigger++ },
                                onCheckUpdate = onCheckUpdate,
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

private const val GLASS_MODE_OUTER_BAR = 0f
private const val GLASS_MODE_INNER_ACTIVE = 1f
private const val GLASS_MODE_TOP_BUBBLE = 2f

private const val AGSL_LIQUID_BUBBLE_SRC = """
    uniform shader backdrop;
    uniform float2 resolution;
    uniform float bezelPx;
    uniform float refractPx;
    uniform float aberrationPx;
    uniform float isLight;
    uniform float glassMode;

    half4 main(float2 fragCoord) {
        float2 halfExtents = resolution * 0.5;
        float r = min(halfExtents.x, halfExtents.y);
        float2 p = fragCoord - halfExtents;
        float2 sgn = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
        float2 q = abs(p) - (halfExtents - float2(r));
        float2 rim = max(q, float2(0.0));
        float sdf = length(rim) + min(max(q.x, q.y), 0.0) - r;
        float distIn = max(-sdf, 0.0);

        float b = max(bezelPx, 1.0);
        float u = clamp(distIn / b, 0.0, 1.0);
        float edgeCurve = (1.0 - u) * (1.0 - u);

        float rimLen = length(rim);
        float2 n;
        if (rimLen > 0.001) {
            n = (rim / rimLen) * sgn;
        } else if (q.x > q.y) {
            n = float2(sgn.x, 0.0);
        } else {
            n = float2(0.0, sgn.y);
        }

        float2 refractedPos = fragCoord - n * (refractPx * edgeCurve);
        float2 mirrorPos = fragCoord - n * (max(b - distIn, 0.0) * 1.20);

        float2 safeMin = float2(1.0);
        float2 safeMax = max(resolution - float2(1.0), safeMin);
        float2 uvG = clamp(refractedPos, safeMin, safeMax);
        float2 uvR = clamp(refractedPos + n * (aberrationPx * edgeCurve), safeMin, safeMax);
        float2 uvB = clamp(refractedPos - n * (aberrationPx * edgeCurve), safeMin, safeMax);
        float2 uvM = clamp(mirrorPos, safeMin, safeMax);

        half3 refractedRgb = half3(
            backdrop.eval(uvR).r,
            backdrop.eval(uvG).g,
            backdrop.eval(uvB).b
        );
        half3 mirrorRgb = backdrop.eval(uvM).rgb;

        float mirrorStrength = (glassMode > 0.5) ? 0.68 : 0.60;
        float mirrorMix = smoothstep(0.32, 1.0, edgeCurve) * mirrorStrength;
        half3 glassRgb = mix(refractedRgb, mirrorRgb, half(mirrorMix));

        float yFrac = clamp(fragCoord.y / max(resolution.y, 1.0), 0.0, 1.0);
        float interiorMask = 1.0 - edgeCurve;

        if (glassMode > 0.5 && glassMode < 1.5) {
            // Burbuja activa interior (misma refracción espejo en borde + destello cristalino interior)
            if (isLight > 0.5) {
                float mistAmt = (0.50 + 0.14 * yFrac) * interiorMask;
                glassRgb = mix(glassRgb, half3(0.96, 0.98, 1.0), half(mistAmt));
            } else {
                float liftAmt = (0.15 + 0.05 * (1.0 - yFrac)) * interiorMask;
                glassRgb = mix(glassRgb * half(0.86), half3(0.74, 0.84, 0.98), half(liftAmt));
            }
        } else if (glassMode >= 1.5) {
            // Burbujas superiores (logo, MinerGris, lupa y botones superiores)
            if (isLight > 0.5) {
                float mistAmt = (0.42 + 0.16 * yFrac) * interiorMask;
                glassRgb = mix(glassRgb, half3(0.96, 0.98, 1.0), half(mistAmt));
            } else {
                float dimMult = mix(0.68, 0.44, yFrac);
                glassRgb = mix(glassRgb, mix(glassRgb * half(dimMult), half3(0.06, 0.10, 0.18), half(0.30)), half(interiorMask));
            }
        } else {
            // Cápsula exterior de barra inferior: deja leer el texto que pasa detrás
            if (isLight > 0.5) {
                float mistAmt = (0.18 + 0.16 * yFrac) * interiorMask;
                glassRgb = mix(glassRgb, half3(0.95, 0.97, 1.0), half(mistAmt));
            } else {
                float dimMult = mix(0.76, 0.44, yFrac);
                glassRgb = mix(glassRgb, glassRgb * half(dimMult), half(interiorMask));
            }
        }

        float diagHighlight = abs(n.x * 0.48 + n.y * 0.87);
        float cornerGlint = smoothstep(0.50, 1.0, edgeCurve) * (0.30 + 0.70 * diagHighlight);
        float rimScale = (glassMode > 0.5) ? (isLight > 0.5 ? 0.64 : 0.48) : (isLight > 0.5 ? 0.58 : 0.36);
        glassRgb = mix(glassRgb, half3(0.96, 0.98, 1.0), half(cornerGlint * rimScale));

        return half4(glassRgb, 1.0);
    }
"""

private class LiquidGlassBubbleRenderer(
    private val backdrop: FrostedBackdropController
) {
    private val pillNode: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        RenderNode("MgLiquidGlassBubble")
    } else null

    private val agslShader: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        RuntimeShader(AGSL_LIQUID_BUBBLE_SRC)
    } else null

    private var lastW = -1
    private var lastH = -1
    private var lastBlur = -1f
    private var lastBezel = -1f
    private var lastLight: Boolean? = null
    private var lastMode = -1f

    fun draw(
        nativeCanvas: android.graphics.Canvas,
        overlayOriginInRoot: Offset,
        widthPx: Float,
        heightPx: Float,
        blurPx: Float,
        bezelPx: Float,
        refractPx: Float,
        aberrationPx: Float,
        isLightTheme: Boolean,
        glassMode: Float
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !nativeCanvas.isHardwareAccelerated) return false
        val _tick = backdrop.epoch
        if (_tick < 0L) return false
        val node = pillNode as? RenderNode ?: return false
        val sourceNode = backdrop.sourceRenderNodeOrNull() ?: return false
        val pw = widthPx.toInt()
        val ph = heightPx.toInt()
        if (pw <= 0 || ph <= 0) return false

        node.setPosition(0, 0, pw, ph)
        node.setClipToBounds(true)
        if (lastW != pw || lastH != ph || abs(lastBlur - blurPx) > 0.3f ||
            abs(lastBezel - bezelPx) > 0.3f || lastLight != isLightTheme || abs(lastMode - glassMode) > 0.1f
        ) {
            val innerBlur = AndroidRenderEffect.createBlurEffect(
                blurPx.coerceAtLeast(0.8f),
                blurPx.coerceAtLeast(0.8f),
                Shader.TileMode.MIRROR
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslShader is RuntimeShader) {
                agslShader.setFloatUniform("resolution", pw.toFloat(), ph.toFloat())
                agslShader.setFloatUniform("bezelPx", bezelPx)
                agslShader.setFloatUniform("refractPx", refractPx)
                agslShader.setFloatUniform("aberrationPx", aberrationPx)
                agslShader.setFloatUniform("isLight", if (isLightTheme) 1f else 0f)
                agslShader.setFloatUniform("glassMode", glassMode)
                val lensEffect = AndroidRenderEffect.createRuntimeShaderEffect(agslShader, "backdrop")
                node.setRenderEffect(AndroidRenderEffect.createChainEffect(lensEffect, innerBlur))
            } else {
                node.setRenderEffect(innerBlur)
            }
            lastW = pw
            lastH = ph
            lastBlur = blurPx
            lastBezel = bezelPx
            lastLight = isLightTheme
            lastMode = glassMode
        }

        val dx = backdrop.contentRootOrigin.x - overlayOriginInRoot.x
        val dy = backdrop.contentRootOrigin.y - overlayOriginInRoot.y
        val rec = node.beginRecording(pw, ph)
        try {
            rec.translate(dx, dy)
            rec.drawRenderNode(sourceNode)
        } finally {
            node.endRecording()
        }
        nativeCanvas.drawRenderNode(node)
        return true
    }
}

private class FrostedBackdropController {
    var epoch by mutableLongStateOf(0L)
        private set
    var contentRootOrigin: Offset = Offset.Zero
    private val holder: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Api31BackdropHolder()
    } else {
        null
    }

    val supportsRealtimeBlur: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            if (supportsRealtimeBlur && (consumed.x != 0f || consumed.y != 0f)) {
                bump()
            }
            return Offset.Zero
        }
    }

    fun bump() {
        epoch++
    }

    fun createBubbleRenderer(): LiquidGlassBubbleRenderer = LiquidGlassBubbleRenderer(this)

    @RequiresApi(Build.VERSION_CODES.S)
    fun sourceRenderNodeOrNull(): RenderNode? = (holder as? Api31BackdropHolder)?.sourceNodeIfReady()

    fun captureAndDrawContent(scope: ContentDrawScope, blurRadiusPx: Float) {
        val tick = epoch
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            scope.drawContext.canvas.nativeCanvas.isHardwareAccelerated &&
            tick >= 0L
        ) {
            (holder as? Api31BackdropHolder)?.captureAndDrawContent(scope, blurRadiusPx)
                ?: scope.drawContent()
        } else {
            scope.drawContent()
        }
    }

    fun drawBlurredTopFade(
        nativeCanvas: android.graphics.Canvas,
        overlayOriginInRoot: Offset,
        widthPx: Float,
        heightPx: Float,
        maxBlurPx: Float,
        isLightTheme: Boolean
    ): Boolean {
        val tick = epoch
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            nativeCanvas.isHardwareAccelerated &&
            tick >= 0L
        ) {
            val apiHolder = holder as? Api31BackdropHolder ?: return false
            return apiHolder.drawTopFadeBlurred(
                nativeCanvas = nativeCanvas,
                dx = contentRootOrigin.x - overlayOriginInRoot.x,
                dy = contentRootOrigin.y - overlayOriginInRoot.y,
                w = widthPx,
                h = heightPx,
                maxBlurPx = maxBlurPx,
                isLightTheme = isLightTheme
            )
        }
        return false
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private class Api31BackdropHolder {
        private val contentNode = RenderNode("MgFrostedContent")
        private val blurNode = RenderNode("MgTopBlur")
        private val topEdgeNode = RenderNode("MgTopEdgeScroll")
        private var lastBlurPx = -1f
        private var lastMaskH = -1f
        private val maskPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        private var lastTopW = -1
        private var lastTopH = -1
        private var lastTopMaxBlur = -1f
        private var lastTopLight: Boolean? = null

        private val edgeShaderSrc = """
            uniform shader content;
            uniform float2 resolution;
            uniform float maxBlurPx;
            uniform float isTop;
            uniform float isLight;

            half4 main(float2 fragCoord) {
                float2 res = max(resolution, float2(1.0));
                float raw = (isTop > 0.5)
                    ? (1.0 - clamp(fragCoord.y / res.y, 0.0, 1.0))
                    : clamp(fragCoord.y / res.y, 0.0, 1.0);

                // Desenfoque progresivo superior (reducido un 50% en su máximo)
                float blurT = smoothstep(0.02, 0.62, raw);
                float radius = maxBlurPx * blurT;

                half3 acc = content.eval(clamp(fragCoord, float2(1.0), res - float2(1.0))).rgb;
                if (radius > 0.4) {
                    half3 sum = half3(0.0);
                    float2 safeMin = float2(1.0);
                    float2 safeMax = res - float2(1.0);
                    const int TAPS = 16;
                    for (int i = 0; i < TAPS; i++) {
                        float fi = float(i);
                        float angle = fi * 2.3999632;
                        float r = sqrt((fi + 0.5) / 16.0) * radius;
                        float2 off = float2(cos(angle), sin(angle)) * r;
                        sum += content.eval(clamp(fragCoord + off, safeMin, safeMax)).rgb;
                    }
                    acc = sum / half(16.0);
                }

                float tintCurve = smoothstep(0.01, 0.90, raw);
                half3 edgeBg = (isLight > 0.5)
                    ? half3(0.945, 0.965, 0.990)
                    : half3(0.026, 0.040, 0.070);
                float maxFade = (isLight > 0.5) ? 0.92 : 0.90;
                half3 outRgb = mix(acc, edgeBg, half(tintCurve * maxFade));
                return half4(outRgb, 1.0);
            }
        """.trimIndent()

        private val topEdgeShader: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            RuntimeShader(edgeShaderSrc)
        } else {
            null
        }

        fun sourceNodeIfReady(): RenderNode? = if (contentNode.hasDisplayList()) contentNode else null

        fun captureAndDrawContent(scope: ContentDrawScope, blurRadiusPx: Float) {
            val w = scope.size.width.toInt()
            val h = scope.size.height.toInt()
            if (w <= 0 || h <= 0) {
                scope.drawContent()
                return
            }
            val origCanvas = scope.drawContext.canvas
            contentNode.setPosition(0, 0, w, h)
            val recCanvas = contentNode.beginRecording(w, h)
            var drewOk: Boolean
            try {
                scope.drawContext.canvas = androidx.compose.ui.graphics.Canvas(recCanvas)
                scope.drawContent()
                drewOk = true
            } catch (_: Throwable) {
                drewOk = false
            } finally {
                scope.drawContext.canvas = origCanvas
                contentNode.endRecording()
            }
            if (drewOk) {
                origCanvas.nativeCanvas.drawRenderNode(contentNode)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    blurNode.setPosition(0, 0, w, h)
                    if (abs(lastBlurPx - blurRadiusPx) > 0.5f) {
                        blurNode.setRenderEffect(
                            AndroidRenderEffect.createBlurEffect(
                                blurRadiusPx.coerceAtLeast(1f),
                                blurRadiusPx.coerceAtLeast(1f),
                                Shader.TileMode.MIRROR
                            )
                        )
                        lastBlurPx = blurRadiusPx
                    }
                    val blurRec = blurNode.beginRecording(w, h)
                    try {
                        blurRec.drawRenderNode(contentNode)
                    } finally {
                        blurNode.endRecording()
                    }
                }
            }
        }

        fun drawTopFadeBlurred(
            nativeCanvas: android.graphics.Canvas,
            dx: Float,
            dy: Float,
            w: Float,
            h: Float,
            maxBlurPx: Float,
            isLightTheme: Boolean
        ): Boolean {
            if (!contentNode.hasDisplayList() || w <= 0f || h <= 0f) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && topEdgeShader is RuntimeShader) {
                val tw = w.toInt()
                val th = h.toInt()
                if (tw <= 0 || th <= 0) return false
                topEdgeNode.setPosition(0, 0, tw, th)
                topEdgeNode.setClipToBounds(true)
                if (lastTopW != tw || lastTopH != th || abs(lastTopMaxBlur - maxBlurPx) > 0.2f || lastTopLight != isLightTheme) {
                    topEdgeShader.setFloatUniform("resolution", tw.toFloat(), th.toFloat())
                    topEdgeShader.setFloatUniform("maxBlurPx", maxBlurPx)
                    topEdgeShader.setFloatUniform("isTop", 1f)
                    topEdgeShader.setFloatUniform("isLight", if (isLightTheme) 1f else 0f)
                    topEdgeNode.setRenderEffect(
                        AndroidRenderEffect.createRuntimeShaderEffect(topEdgeShader, "content")
                    )
                    lastTopW = tw
                    lastTopH = th
                    lastTopMaxBlur = maxBlurPx
                    lastTopLight = isLightTheme
                }
                val rec = topEdgeNode.beginRecording(tw, th)
                try {
                    rec.translate(dx, dy)
                    rec.drawRenderNode(contentNode)
                } finally {
                    topEdgeNode.endRecording()
                }
                nativeCanvas.drawRenderNode(topEdgeNode)
                return true
            }

            if (!blurNode.hasDisplayList()) return false
            if (abs(lastMaskH - h) > 0.5f) {
                maskPaint.shader = LinearGradient(
                    0f, 0f, 0f, h,
                    intArrayOf(
                        0xFFFFFFFF.toInt(),
                        0xF2FFFFFF.toInt(),
                        0xBAFFFFFF.toInt(),
                        0x00FFFFFF
                    ),
                    floatArrayOf(0.0f, 0.70f, 0.85f, 1.0f),
                    Shader.TileMode.CLAMP
                )
                lastMaskH = h
            }
            val saveCount = nativeCanvas.saveLayer(0f, 0f, w, h, null)
            try {
                nativeCanvas.save()
                nativeCanvas.translate(dx, dy)
                nativeCanvas.drawRenderNode(blurNode)
                nativeCanvas.restore()
                nativeCanvas.drawRect(0f, 0f, w, h, maskPaint)
            } finally {
                nativeCanvas.restoreToCount(saveCount)
            }
            return true
        }
    }
}

@Composable
private fun LiquidGlassBubbleBox(
    backdrop: FrostedBackdropController,
    isLightTheme: Boolean,
    palette: MgPalette,
    glassMode: Float = GLASS_MODE_TOP_BUBBLE,
    shape: Shape = CircleShape,
    highlightBorder: Color? = null,
    tintOverlay: Color? = null,
    blurDp: Dp = 2.0.dp,
    bezelDp: Dp = 4.5.dp,
    refractDp: Dp = 4.2.dp,
    aberrationDp: Dp = 1.0.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val renderer = remember(backdrop) { backdrop.createBubbleRenderer() }
    var originInRoot by remember { mutableStateOf(Offset.Zero) }
    val blurPx = remember(density, blurDp) { with(density) { blurDp.toPx() } }
    val bezelPx = remember(density, bezelDp) { with(density) { bezelDp.toPx() } }
    val refractPx = remember(density, refractDp) { with(density) { refractDp.toPx() } }
    val aberrationPx = remember(density, aberrationDp) { with(density) { aberrationDp.toPx() } }
    val hasAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val fallbackBrush = if (isLightTheme) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.78f), Color(0xFFEAF2FE).copy(alpha = 0.56f)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFF151E2E).copy(alpha = 0.76f), Color(0xFF0B111C).copy(alpha = 0.64f)))
    }
    val rimBrush = if (highlightBorder != null) {
        Brush.linearGradient(
            0.0f to highlightBorder.copy(alpha = 0.92f),
            0.45f to Color.White.copy(alpha = if (isLightTheme) 0.75f else 0.34f),
            1.0f to highlightBorder.copy(alpha = 0.80f)
        )
    } else if (isLightTheme) {
        Brush.linearGradient(
            0.0f to Color.White.copy(alpha = 0.98f),
            0.40f to Color.White.copy(alpha = 0.58f),
            0.72f to palette.blue.copy(alpha = 0.22f),
            1.0f to Color.White.copy(alpha = 0.92f)
        )
    } else {
        Brush.linearGradient(
            0.0f to Color.White.copy(alpha = 0.44f),
            0.35f to Color.White.copy(alpha = 0.14f),
            0.68f to palette.cyan.copy(alpha = 0.12f),
            1.0f to Color.White.copy(alpha = 0.36f)
        )
    }

    Box(
        modifier = modifier
            .clip(shape)
            .onGloballyPositioned { originInRoot = it.positionInRoot() }
            .drawBehind {
                val drew = renderer.draw(
                    nativeCanvas = drawContext.canvas.nativeCanvas,
                    overlayOriginInRoot = originInRoot,
                    widthPx = size.width,
                    heightPx = size.height,
                    blurPx = blurPx,
                    bezelPx = bezelPx,
                    refractPx = refractPx,
                    aberrationPx = aberrationPx,
                    isLightTheme = isLightTheme,
                    glassMode = glassMode
                )
                if (!drew) {
                    drawRect(brush = fallbackBrush)
                }
            }
            .then(
                if (tintOverlay != null) Modifier.background(tintOverlay)
                else if (!hasAgsl) Modifier.background(fallbackBrush)
                else Modifier
            )
            .border(1.dp, rimBrush, shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        contentAlignment = contentAlignment,
        content = content
    )
}

@Composable
private fun GlassCircleActionButton(
    icon: MgIconType,
    isLightTheme: Boolean,
    palette: MgPalette,
    backdrop: FrostedBackdropController,
    tint: Color = palette.textMain,
    highlightBorder: Color? = null,
    onClick: () -> Unit
) {
    LiquidGlassBubbleBox(
        backdrop = backdrop,
        isLightTheme = isLightTheme,
        palette = palette,
        glassMode = GLASS_MODE_TOP_BUBBLE,
        shape = CircleShape,
        highlightBorder = highlightBorder,
        tintOverlay = tint.copy(alpha = if (highlightBorder != null) 0.14f else 0.04f),
        blurDp = 1.8.dp,
        bezelDp = 4.4.dp,
        refractDp = 4.2.dp,
        aberrationDp = 1.0.dp,
        onClick = onClick,
        modifier = Modifier.size(34.dp)
    ) {
        MgVectorIcon(icon = icon, tint = tint, size = 16.5.dp)
    }
}

@Composable
private fun MinerGrisContextualTopBar(
    palette: MgPalette,
    isLightTheme: Boolean,
    selectedTab: AppTab,
    isGuest: Boolean,
    effectiveUsername: String,
    dashboard: AppDashboardData?,
    agentSnapshot: AgentLocalSnapshot,
    loadingDash: Boolean,
    minerosSearchActive: Boolean,
    alertasProtected: Boolean,
    supportTargetUser: String?,
    edgeMaxBlurPx: Float,
    backdrop: FrostedBackdropController,
    onSearchResumen: () -> Unit,
    onToggleMinerosSearch: () -> Unit,
    onOpenAuthGate: () -> Unit,
    onOpenAgente: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenPlanes: () -> Unit,
    onOpenConfiguracion: () -> Unit,
    onRefresh: () -> Unit,
    onExitSupport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeLang = LocalAppLang.current
    val r = dashboard?.resumen ?: ResumenFlota()
    val hasBlur = backdrop.supportsRealtimeBlur
    val hasAgslEdge = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    var topOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    val subtitleColor = palette.textMain.copy(alpha = if (isLightTheme) 0.74f else 0.78f)
    val fallbackBrush = if (isLightTheme) {
        Brush.verticalGradient(
            0.0f to Color(0xFFF6FAFF).copy(alpha = if (hasBlur) 0.90f else 0.96f),
            0.64f to Color.White.copy(alpha = if (hasBlur) 0.72f else 0.90f),
            0.86f to Color.White.copy(alpha = if (hasBlur) 0.28f else 0.52f),
            1.0f to Color.Transparent
        )
    } else {
        Brush.verticalGradient(
            0.0f to Color(0xFF0A111D).copy(alpha = if (hasBlur) 0.88f else 0.95f),
            0.64f to Color(0xFF0C1524).copy(alpha = if (hasBlur) 0.62f else 0.84f),
            0.86f to Color(0xFF0A111D).copy(alpha = if (hasBlur) 0.22f else 0.42f),
            1.0f to Color.Transparent
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(0.dp))
            .onGloballyPositioned { coords ->
                topOriginInRoot = coords.positionInRoot()
            }
            .drawBehind {
                backdrop.drawBlurredTopFade(
                    nativeCanvas = drawContext.canvas.nativeCanvas,
                    overlayOriginInRoot = topOriginInRoot,
                    widthPx = size.width,
                    heightPx = size.height,
                    maxBlurPx = edgeMaxBlurPx,
                    isLightTheme = isLightTheme
                )
            }
            .then(if (hasAgslEdge) Modifier else Modifier.background(fallbackBrush))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .statusBarsPadding()
    ) {
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                (fadeIn(tween(170)) + slideInVertically(tween(170)) { it / 6 })
                    .togetherWith(fadeOut(tween(110)))
            },
            modifier = Modifier.fillMaxWidth(),
            label = "contextualTopBar"
        ) { tab ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                when (tab) {
                    AppTab.RESUMEN -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.weight(1f).padding(end = 6.dp)
                        ) {
                            LiquidGlassBubbleBox(
                                backdrop = backdrop,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                shape = CircleShape,
                                blurDp = 1.8.dp,
                                bezelDp = 4.4.dp,
                                refractDp = 4.0.dp,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.logo_minergris),
                                    contentDescription = "MinerGris",
                                    modifier = Modifier.size(23.dp)
                                )
                            }
                            val planLabel = if (isGuest) tr("DEMO") else MgI18n.trPlanName(dashboard?.usuario?.plan, activeLang)
                            val planCol = if (isGuest) palette.cyan else if (dashboard?.usuario?.esPro == true) palette.green else palette.cyan
                            val subLabel = when {
                                isGuest -> "${tr("Modo Exploración")} · ${r.online}/${r.total} ${tr("demo")}"
                                loadingDash && dashboard == null -> tr("Sincronizando flota...")
                                dashboard != null -> "@${dashboard.usuario.username.ifEmpty { effectiveUsername }} · ${r.online}/${r.total} ${tr("en línea")}"
                                else -> "@$effectiveUsername"
                            }
                            LiquidGlassBubbleBox(
                                backdrop = backdrop,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                shape = CircleShape,
                                blurDp = 2.6.dp,
                                bezelDp = 4.8.dp,
                                refractDp = 4.4.dp,
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = "MinerGris",
                                            color = palette.textMain,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(planCol.copy(alpha = 0.16f))
                                                .border(0.8.dp, planCol.copy(alpha = 0.42f), CircleShape)
                                                .clickable { onOpenPlanes() }
                                                .padding(horizontal = 5.5.dp, vertical = 1.dp)
                                        ) {
                                            Text(planLabel, color = planCol, fontSize = 8.8.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    AutoSizeSingleLineText(
                                        text = subLabel,
                                        color = subtitleColor,
                                        maxFontSize = 10.sp,
                                        minFontSize = 7.4.sp
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (dashboard != null) {
                                GlassCircleActionButton(
                                    icon = MgIconType.SEARCH,
                                    isLightTheme = isLightTheme,
                                    palette = palette,
                                    backdrop = backdrop,
                                    tint = palette.cyan
                                ) {
                                    onSearchResumen()
                                }
                            }
                            if (isGuest) {
                                LiquidGlassBubbleBox(
                                    backdrop = backdrop,
                                    isLightTheme = isLightTheme,
                                    palette = palette,
                                    shape = CircleShape,
                                    highlightBorder = palette.cyan.copy(alpha = 0.65f),
                                    tintOverlay = palette.blue.copy(alpha = if (isLightTheme) 0.14f else 0.22f),
                                    onClick = onOpenAuthGate
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(palette.cyan))
                                        Text(text = tr("Entrar"), color = if (isLightTheme) palette.blue else palette.cyan, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            } else {
                                val agTint = if (agentSnapshot.running) palette.green else palette.amber
                                LiquidGlassBubbleBox(
                                    backdrop = backdrop,
                                    isLightTheme = isLightTheme,
                                    palette = palette,
                                    shape = CircleShape,
                                    highlightBorder = agTint.copy(alpha = 0.55f),
                                    tintOverlay = agTint.copy(alpha = 0.14f),
                                    onClick = onOpenAgente
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(agTint))
                                        Text(
                                            text = if (agentSnapshot.running) tr("Agente") else tr("Pausa"),
                                            color = agTint,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            GlassCircleActionButton(
                                icon = MgIconType.REFRESH,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                backdrop = backdrop,
                                tint = if (loadingDash) palette.cyan else palette.textMain
                            ) {
                                onRefresh()
                            }
                        }
                    }

                    AppTab.MINEROS -> {
                        val hrSub = if (r.hashrateTh > 0) "${String.format(Locale.US, "%.1f", r.hashrateTh)} TH/s"
                        else if (r.ksolTotal > 0) "${String.format(Locale.US, "%.1f", r.ksolTotal)} kSol/s"
                        else "0.0 TH/s"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.weight(1f).padding(end = 6.dp)
                        ) {
                            LiquidGlassBubbleBox(
                                backdrop = backdrop,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                shape = CircleShape,
                                highlightBorder = palette.cyan.copy(alpha = 0.45f),
                                tintOverlay = palette.blue.copy(alpha = 0.14f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                MgVectorIcon(icon = MgIconType.MINERS, tint = palette.cyan, size = 16.dp)
                            }
                            LiquidGlassBubbleBox(
                                backdrop = backdrop,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                shape = CircleShape,
                                blurDp = 2.6.dp,
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                                    Text(
                                        text = tr("Mineros"),
                                        color = palette.textMain,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    AutoSizeSingleLineText(
                                        text = "${r.minando}/${r.total} ${tr("en línea")} · $hrSub",
                                        color = subtitleColor,
                                        maxFontSize = 10.sp,
                                        minFontSize = 7.4.sp
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            GlassCircleActionButton(
                                icon = MgIconType.SEARCH,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                backdrop = backdrop,
                                tint = if (minerosSearchActive) palette.green else palette.cyan,
                                highlightBorder = if (minerosSearchActive) palette.green.copy(alpha = 0.72f) else null
                            ) { onToggleMinerosSearch() }
                            GlassCircleActionButton(
                                icon = MgIconType.RADAR,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                backdrop = backdrop,
                                tint = palette.cyan
                            ) {
                                onOpenScanner()
                            }
                            GlassCircleActionButton(
                                icon = MgIconType.REFRESH,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                backdrop = backdrop,
                                tint = if (loadingDash) palette.cyan else palette.textMain
                            ) {
                                onRefresh()
                            }
                        }
                    }

                    AppTab.GRANJAS -> {
                        val farmsCount = dashboard?.granjas?.size ?: 0
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.weight(1f).padding(end = 6.dp)
                        ) {
                            LiquidGlassBubbleBox(
                                backdrop = backdrop,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                shape = CircleShape,
                                highlightBorder = palette.cyan.copy(alpha = 0.45f),
                                tintOverlay = palette.blue.copy(alpha = 0.14f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                MgVectorIcon(icon = MgIconType.SERVER_RACKS, tint = palette.cyan, size = 16.dp)
                            }
                            LiquidGlassBubbleBox(
                                backdrop = backdrop,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                shape = CircleShape,
                                blurDp = 2.6.dp,
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                                    Text(
                                        text = tr("Mis Granjas"),
                                        color = palette.textMain,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    AutoSizeSingleLineText(
                                        text = "$farmsCount ${tr("Granjas")} · ${String.format(Locale.US, "%.2f", r.consumoKw)} kW",
                                        color = subtitleColor,
                                        maxFontSize = 10.sp,
                                        minFontSize = 7.4.sp
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            LiquidGlassBubbleBox(
                                backdrop = backdrop,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                shape = CircleShape,
                                highlightBorder = palette.cyan.copy(alpha = 0.56f),
                                tintOverlay = palette.cyan.copy(alpha = if (isLightTheme) 0.14f else 0.20f),
                                onClick = onOpenScanner
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    MgVectorIcon(icon = MgIconType.RADAR, tint = palette.cyan, size = 14.dp)
                                    Text(tr("Escanear"), color = palette.textMain, fontSize = 11.2.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                            GlassCircleActionButton(
                                icon = MgIconType.REFRESH,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                backdrop = backdrop,
                                tint = if (loadingDash) palette.cyan else palette.textMain
                            ) {
                                onRefresh()
                            }
                        }
                    }

                    AppTab.ALERTAS -> {
                        val badgeCol = if (alertasProtected) palette.green else palette.amber
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.weight(1f).padding(end = 6.dp)
                        ) {
                            LiquidGlassBubbleBox(
                                backdrop = backdrop,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                shape = CircleShape,
                                highlightBorder = badgeCol.copy(alpha = 0.45f),
                                tintOverlay = badgeCol.copy(alpha = 0.14f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                MgVectorIcon(icon = MgIconType.SHIELD, tint = badgeCol, size = 16.dp)
                            }
                            LiquidGlassBubbleBox(
                                backdrop = backdrop,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                shape = CircleShape,
                                blurDp = 2.6.dp,
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                                    Text(
                                        text = tr("Alertas"),
                                        color = palette.textMain,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    AutoSizeSingleLineText(
                                        text = tr("Watchdog 24/7, térmica y Telegram"),
                                        color = subtitleColor,
                                        maxFontSize = 10.sp,
                                        minFontSize = 7.4.sp
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            LiquidGlassBubbleBox(
                                backdrop = backdrop,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                shape = CircleShape,
                                highlightBorder = badgeCol.copy(alpha = 0.50f),
                                tintOverlay = badgeCol.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(badgeCol))
                                    Text(
                                        text = if (alertasProtected) tr("Protegido") else tr("En espera"),
                                        color = badgeCol,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            GlassCircleActionButton(
                                icon = MgIconType.REFRESH,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                backdrop = backdrop,
                                tint = if (loadingDash) palette.cyan else palette.textMain
                            ) {
                                onRefresh()
                            }
                        }
                    }

                    AppTab.CUENTA -> {
                        val u = dashboard?.usuario ?: UsuarioInfo()
                        val displayUser = u.username.ifEmpty { effectiveUsername.ifEmpty { tr("Cuenta") } }
                        val initialLetter = displayUser.firstOrNull()?.uppercaseChar()?.toString() ?: ""
                        val roleSubtitle = u.email.takeIf { it.isNotBlank() } ?: if (u.rol.equals("tecnico", ignoreCase = true)) {
                            tr("Cuenta Técnico")
                        } else if (u.esAdmin || displayUser.equals("Admin", ignoreCase = true)) {
                            tr("Administrador del Sistema")
                        } else {
                            tr("Cuenta Propietario")
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.weight(1f).padding(end = 6.dp)
                        ) {
                            LiquidGlassBubbleBox(
                                backdrop = backdrop,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                shape = CircleShape,
                                highlightBorder = palette.cyan.copy(alpha = 0.48f),
                                tintOverlay = palette.blue.copy(alpha = 0.16f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                if (initialLetter.isNotEmpty()) {
                                    Text(
                                        text = initialLetter,
                                        color = palette.cyan,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                } else {
                                    MgVectorIcon(icon = MgIconType.USER, tint = palette.cyan, size = 16.dp)
                                }
                            }
                            LiquidGlassBubbleBox(
                                backdrop = backdrop,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                shape = CircleShape,
                                blurDp = 2.6.dp,
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                                    Text(
                                        text = "@$displayUser",
                                        color = palette.textMain,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    AutoSizeSingleLineText(
                                        text = roleSubtitle,
                                        color = subtitleColor,
                                        maxFontSize = 10.sp,
                                        minFontSize = 7.4.sp
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            GlassCircleActionButton(
                                icon = MgIconType.SETTINGS,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                backdrop = backdrop,
                                tint = palette.cyan
                            ) {
                                onOpenConfiguracion()
                            }
                            GlassCircleActionButton(
                                icon = MgIconType.REFRESH,
                                isLightTheme = isLightTheme,
                                palette = palette,
                                backdrop = backdrop,
                                tint = if (loadingDash) palette.cyan else palette.textMain
                            ) {
                                onRefresh()
                            }
                        }
                    }
                }
            }
        }

        if (supportTargetUser != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.amber.copy(alpha = 0.16f))
                    .border(1.dp, palette.amber.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    MgVectorIcon(icon = MgIconType.SHIELD_CHECK, tint = palette.amber, size = 14.dp)
                    AutoSizeSingleLineText(
                        text = trf("Modo Soporte activo: viendo @%1\$s", supportTargetUser),
                        color = palette.amber,
                        maxFontSize = 11.5.sp,
                        minFontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.red.copy(alpha = 0.18f))
                        .border(1.dp, palette.red.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                        .clickable { onExitSupport() }
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("Salir ✕"), color = palette.red, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        // Sin línea o borde abajo (desvanece progresivamente como WhatsApp Liquid Glass)
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun adaptiveFloatingNavBottomOffsetDp(): Dp {
    val density = LocalDensity.current
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    val tappableBottomPx = WindowInsets.tappableElement.getBottom(density)
    val gestureBottomPx = WindowInsets.mandatorySystemGestures.getBottom(density)
    return remember(density, navBottomPx, tappableBottomPx, gestureBottomPx) {
        with(density) {
            when {
                // Navegación de 3 botones / 2 botones (Samsung One UI, Xiaomi, etc.):
                // evita doble margen y pega la cápsula limpiamente 2dp encima de la barra táctil del sistema
                tappableBottomPx > 0 -> tappableBottomPx.toDp() + 2.dp
                // Navegación por gestos (barra/píldora inferior transparente): margen fino estilo WhatsApp/Material 3
                navBottomPx > 0 -> navBottomPx.toDp() + 3.dp
                // Modo gestos sin barra visible en One UI: respeta mitad de zona de gesto + respiro seguro
                gestureBottomPx > 0 -> (gestureBottomPx * 0.5f).toDp() + 6.dp
                // Botones físicos externos / fullscreen sin insets inferiores
                else -> 12.dp
            }
        }
    }
}

@Composable
private fun WhatsAppSlidingBottomBar(
    palette: MgPalette,
    isLightTheme: Boolean,
    selectedTab: AppTab,
    alertBadgeCount: Int = 0,
    pillBlurPx: Float,
    pillBezelPx: Float,
    pillRefractPx: Float,
    pillAberrationPx: Float,
    backdrop: FrostedBackdropController,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = AppTab.entries
    val activeIdx = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val scope = rememberCoroutineScope()

    var dragFloatIdx by remember { mutableStateOf<Float?>(null) }
    val targetIdxFloat = dragFloatIdx ?: activeIdx.toFloat()

    val animTabIdx by animateFloatAsState(
        targetValue = targetIdxFloat,
        animationSpec = if (dragFloatIdx != null) {
            spring(dampingRatio = 0.9f, stiffness = 900f)
        } else {
            spring(dampingRatio = 0.70f, stiffness = 250f)
        },
        label = "bottomPillSlide"
    )

    // Efecto gota/lupa líquida: el círculo/cápsula se agranda notoriamente al cambiar o deslizar entre iconos
    val lensBloom = remember { Animatable(0f) }
    var initializedTab by remember { mutableStateOf(false) }
    LaunchedEffect(selectedTab) {
        if (!initializedTab) {
            initializedTab = true
            return@LaunchedEffect
        }
        lensBloom.animateTo(1f, animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing))
        lensBloom.animateTo(0f, animationSpec = spring(dampingRatio = 0.56f, stiffness = 220f))
    }

    val hasBlur = backdrop.supportsRealtimeBlur
    val outerRenderer = remember(backdrop) { backdrop.createBubbleRenderer() }
    val innerRenderer = remember(backdrop) { backdrop.createBubbleRenderer() }
    val density = LocalDensity.current
    val innerBlurPx = remember(density) { with(density) { 1.4.dp.toPx().coerceIn(2.5f, 5f) } }
    val innerBezelPx = remember(density) { with(density) { 5.2.dp.toPx().coerceIn(10f, 18f) } }
    val innerRefractPx = remember(density) { with(density) { 4.8.dp.toPx().coerceIn(7f, 15f) } }
    val innerAberrationPx = remember(density) { with(density) { 1.1.dp.toPx().coerceIn(1.1f, 3.0f) } }
    var pillOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var innerOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    // Nivel de transparencia cristalina WhatsApp (~6-10% Dark, ~8-14% Light para leer el texto detrás)
    val glassSurfaceBrush = if (isLightTheme) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (hasBlur) 0.08f else 0.86f),
                Color(0xFFEAF2FC).copy(alpha = if (hasBlur) 0.14f else 0.92f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color(0xFF141B26).copy(alpha = if (hasBlur) 0.06f else 0.82f),
                Color(0xFF0A0F18).copy(alpha = if (hasBlur) 0.10f else 0.88f)
            )
        )
    }
    val glassRimBrush = if (isLightTheme) {
        Brush.linearGradient(
            0.0f to Color.White.copy(alpha = 0.98f),
            0.35f to Color.White.copy(alpha = 0.58f),
            0.70f to palette.blue.copy(alpha = 0.22f),
            1.0f to Color.White.copy(alpha = 0.90f)
        )
    } else {
        Brush.linearGradient(
            0.0f to Color.White.copy(alpha = 0.44f),
            0.35f to Color.White.copy(alpha = 0.12f),
            0.68f to Color.White.copy(alpha = 0.08f),
            1.0f to Color.White.copy(alpha = 0.34f)
        )
    }

    val adaptiveBottomDp = adaptiveFloatingNavBottomOffsetDp()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(bottom = adaptiveBottomDp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (isLightTheme) 10.dp else 14.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.22f),
                    spotColor = Color.Black.copy(alpha = 0.20f)
                )
                .clip(CircleShape)
                .onGloballyPositioned { coords ->
                    pillOriginInRoot = coords.positionInRoot()
                }
                .drawBehind {
                    outerRenderer.draw(
                        nativeCanvas = drawContext.canvas.nativeCanvas,
                        overlayOriginInRoot = pillOriginInRoot,
                        widthPx = size.width,
                        heightPx = size.height,
                        blurPx = pillBlurPx,
                        bezelPx = pillBezelPx,
                        refractPx = pillRefractPx,
                        aberrationPx = pillAberrationPx,
                        isLightTheme = isLightTheme,
                        glassMode = GLASS_MODE_OUTER_BAR
                    )
                }
                .background(glassSurfaceBrush)
                .border(width = 1.dp, brush = glassRimBrush, shape = CircleShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        ) {
            // Reflejo especular sutil en arco superior/inferior tipo lente de vidrio curvo
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (isLightTheme) 0.26f else 0.06f),
                                Color.Transparent
                            )
                        )
                    )
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .pointerInput(tabs.size) {
                        var currentX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                currentX = startOffset.x
                                val slotPx = (size.width.toFloat() / tabs.size).coerceAtLeast(1f)
                                dragFloatIdx = ((currentX / slotPx) - 0.5f).coerceIn(0f, (tabs.size - 1).toFloat())
                                scope.launch {
                                    lensBloom.animateTo(1f, tween(110))
                                }
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                currentX = (currentX + dragAmount).coerceIn(0f, size.width.toFloat())
                                val slotPx = (size.width.toFloat() / tabs.size).coerceAtLeast(1f)
                                dragFloatIdx = ((currentX / slotPx) - 0.5f).coerceIn(0f, (tabs.size - 1).toFloat())
                            },
                            onDragEnd = {
                                val chosen = kotlin.math.round(dragFloatIdx ?: activeIdx.toFloat())
                                    .toInt()
                                    .coerceIn(0, tabs.size - 1)
                                val sameTab = chosen == activeIdx
                                dragFloatIdx = null
                                onSelectTab(tabs[chosen])
                                if (sameTab) {
                                    scope.launch {
                                        lensBloom.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = 220f))
                                    }
                                }
                            },
                            onDragCancel = {
                                dragFloatIdx = null
                                scope.launch {
                                    lensBloom.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 300f))
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                val slotW = maxWidth / tabs.size
                val travelDist = abs(animTabIdx - activeIdx)
                val bloom = lensBloom.value
                val basePillW = (slotW - 6.dp).coerceAtLeast(48.dp)
                val dynamicPillW = (basePillW + (travelDist * 14f).coerceAtMost(24f).dp + (bloom * 12f).dp).coerceAtMost(maxWidth)
                val bloomPillH = (42f + bloom * 6f).dp
                val centerX = slotW * (animTabIdx + 0.5f)
                val pillOffsetX = (centerX - dynamicPillW / 2f).coerceIn(
                    0.dp,
                    (maxWidth - dynamicPillW).coerceAtLeast(0.dp)
                )
                val pillOffsetY = ((48f - bloomPillH.value) / 2f).dp

                // Indicador activo estilo WhatsApp: mismo efecto espejo en bordes + gota expansiva al cambiar
                Box(
                    modifier = Modifier
                        .offset(x = pillOffsetX, y = pillOffsetY)
                        .width(dynamicPillW)
                        .height(bloomPillH)
                        .clip(CircleShape)
                        .onGloballyPositioned { coords ->
                            innerOriginInRoot = coords.positionInRoot()
                        }
                        .drawBehind {
                            val drew = innerRenderer.draw(
                                nativeCanvas = drawContext.canvas.nativeCanvas,
                                overlayOriginInRoot = innerOriginInRoot,
                                widthPx = size.width,
                                heightPx = size.height,
                                blurPx = innerBlurPx,
                                bezelPx = innerBezelPx,
                                refractPx = innerRefractPx,
                                aberrationPx = innerAberrationPx,
                                isLightTheme = isLightTheme,
                                glassMode = GLASS_MODE_INNER_ACTIVE
                            )
                            if (!drew) {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            if (isLightTheme) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.22f),
                                            if (isLightTheme) palette.blue.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.11f)
                                        )
                                    )
                                )
                            }
                        }
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = if (isLightTheme) 0.22f else (0.10f + bloom * 0.10f)),
                                    Color.White.copy(alpha = if (isLightTheme) 0.08f else 0.03f)
                                )
                            )
                        )
                        .border(
                            width = (1.dp + (bloom * 0.45f).dp),
                            brush = Brush.linearGradient(
                                0.0f to Color.White.copy(alpha = if (isLightTheme) 0.98f else (0.48f + bloom * 0.24f)),
                                0.38f to Color.White.copy(alpha = if (isLightTheme) 0.52f else 0.16f),
                                0.72f to palette.cyan.copy(alpha = if (isLightTheme) 0.26f else 0.14f),
                                1.0f to Color.White.copy(alpha = if (isLightTheme) 0.90f else (0.38f + bloom * 0.22f))
                            ),
                            shape = CircleShape
                        )
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val nearestHoverIdx = dragFloatIdx?.let { kotlin.math.round(it).toInt() }
                    val foregroundBright = if (isLightTheme) Color(0xFF0F172A) else Color.White
                    val inactiveTint = foregroundBright.copy(alpha = if (isLightTheme) 0.82f else 0.88f)
                    tabs.forEachIndexed { idx, tab ->
                        val active = (nearestHoverIdx ?: activeIdx) == idx
                        val iconCol by animateColorAsState(
                            targetValue = if (active) (if (isLightTheme) palette.blue else Color.White) else inactiveTint,
                            animationSpec = tween(180),
                            label = "tabIconCol"
                        )
                        val labelCol by animateColorAsState(
                            targetValue = if (active) (if (isLightTheme) palette.blue else Color.White) else inactiveTint,
                            animationSpec = tween(180),
                            label = "tabLblCol"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (active) (1.08f + bloom * 0.14f) else 1.0f,
                            animationSpec = spring(dampingRatio = 0.54f, stiffness = 420f),
                            label = "tabIconScale"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onSelectTab(tab) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(contentAlignment = Alignment.TopEnd) {
                                MgVectorIcon(
                                    icon = tab.iconType,
                                    tint = iconCol,
                                    size = 18.dp,
                                    modifier = Modifier
                                        .padding(horizontal = 6.dp)
                                        .scale(iconScale)
                                )
                                if (tab == AppTab.ALERTAS && alertBadgeCount > 0) {
                                    val badgeLabel = if (alertBadgeCount > 99) "99+" else alertBadgeCount.toString()
                                    Box(
                                        modifier = Modifier
                                            .offset(x = 2.dp, y = (-3).dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFEF4444))
                                            .border(0.8.dp, Color.White.copy(alpha = 0.72f), CircleShape)
                                            .padding(horizontal = if (badgeLabel.length > 1) 4.dp else 4.5.dp, vertical = 0.5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = badgeLabel,
                                            color = Color.White,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            lineHeight = 9.sp
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            AutoSizeSingleLineText(
                                text = tr(tab.label),
                                color = labelCol,
                                maxFontSize = 10.sp,
                                minFontSize = 7.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun normalizeLangQuery(raw: String): String {
    val decomposed = Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
}

@Composable
internal fun LanguagePickerDropdownChip(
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
    }

    if (expanded) {
        LanguagePickerModalDialog(
            palette = palette,
            langMode = langMode,
            sysLang = sysLang,
            onDismiss = { expanded = false },
            onSelectLangMode = { code ->
                onSelectLangMode(code)
                expanded = false
            }
        )
    }
}

@Composable
private fun LanguagePickerModalDialog(
    palette: MgPalette,
    langMode: String,
    sysLang: MgLang,
    onDismiss: () -> Unit,
    onSelectLangMode: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val normQ = remember(searchQuery) { normalizeLangQuery(searchQuery) }
    val autoLocalized = tr("Automático")
    val autoSearchHaystack = remember(autoLocalized, sysLang) {
        normalizeLangQuery("auto automatico sistema system $autoLocalized ${sysLang.nativeName} ${sysLang.searchTerms}")
    }
    val showAutoRow = normQ.isEmpty() || autoSearchHaystack.contains(normQ)

    val localizedLangNames = MgLang.entries.associateWith { tr(it.esName) }
    val filteredLangs = remember(normQ, localizedLangNames) {
        if (normQ.isEmpty()) {
            MgLang.entries
        } else {
            MgLang.entries.filter { lOpt ->
                val locName = localizedLangNames[lOpt].orEmpty()
                val hay = normalizeLangQuery("${lOpt.nativeName} ${lOpt.shortIso} ${lOpt.code} ${lOpt.esName} $locName ${lOpt.searchTerms}")
                hay.contains(normQ)
            }
        }
    }

    val listScrollState = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(langMode) {
        if (langMode != "auto") {
            val idx = MgLang.entries.indexOfFirst { it.code == langMode }
            if (idx >= 6) {
                kotlinx.coroutines.yield()
                val estRowPx = with(density) { 36.dp.toPx() }
                val targetPx = ((idx - 3).coerceAtLeast(0) * estRowPx).roundToInt().coerceIn(0, listScrollState.maxValue)
                listScrollState.scrollTo(targetPx)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .imePadding()
                .padding(horizontal = 18.dp, vertical = 22.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 380.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(16.dp),
                color = palette.card,
                border = androidx.compose.foundation.BorderStroke(1.dp, palette.cyan.copy(alpha = 0.42f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Cabecera compacta (estilo Telegram / Binance)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.cyan.copy(alpha = 0.14f))
                                .border(1.dp, palette.cyan.copy(alpha = 0.35f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            MgVectorIcon(icon = MgIconType.GLOBE, tint = palette.cyan, size = 14.dp)
                        }
                        AutoSizeSingleLineText(
                            text = tr("Idioma de la App"),
                            color = palette.textMain,
                            maxFontSize = 14.5.sp,
                            minFontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.wellDeep)
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(999.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "${MgLang.entries.size}",
                                color = palette.cyan,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        MgCloseIconButton(palette = palette, onClick = onDismiss, size = 30.dp)
                    }

                    // Buscador instantáneo bilingüe
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(palette.well)
                            .border(
                                1.dp,
                                if (searchQuery.isNotEmpty()) palette.cyan.copy(alpha = 0.65f) else palette.border,
                                RoundedCornerShape(9.dp)
                            )
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        MgVectorIcon(
                            icon = MgIconType.SEARCH,
                            tint = if (searchQuery.isNotEmpty()) palette.cyan else palette.textMuted,
                            size = 13.5.dp
                        )
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = tr("Buscar idioma..."),
                                    color = palette.textMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = palette.textMain, fontSize = 12.5.sp),
                                cursorBrush = SolidColor(palette.cyan),
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(palette.wellDeep)
                                    .clickable { searchQuery = "" }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("✕", color = palette.textSec, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Opción fija superior: Idioma del sistema (Automático)
                    if (showAutoRow) {
                        val selAuto = langMode == "auto"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selAuto) palette.blue.copy(alpha = 0.14f) else palette.well)
                                .border(
                                    1.dp,
                                    if (selAuto) palette.cyan.copy(alpha = 0.55f) else palette.borderSubtle,
                                    RoundedCornerShape(9.dp)
                                )
                                .clickable { onSelectLangMode("auto") }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (selAuto) palette.cyan.copy(alpha = 0.18f) else palette.wellDeep)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "AUTO",
                                    color = if (selAuto) palette.cyan else palette.textMuted,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 9.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            AutoSizeSingleLineText(
                                text = "$autoLocalized · ${sysLang.nativeName}",
                                color = if (selAuto) palette.cyan else palette.textMain,
                                maxFontSize = 12.5.sp,
                                minFontSize = 9.5.sp,
                                fontWeight = if (selAuto) FontWeight.ExtraBold else FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            if (selAuto) {
                                MgVectorIcon(icon = MgIconType.CHECK, tint = palette.cyan, size = 14.dp)
                            }
                        }
                    }

                    // Lista compacta con barra de desplazamiento lateral siempre visible
                    if (filteredLangs.isEmpty() && !showAutoRow) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = trf("Sin resultados para '%1\$s'", searchQuery.trim()),
                                color = palette.textMuted,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else if (filteredLangs.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 294.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.well.copy(alpha = 0.55f))
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                        ) {
                            val hasScroll = listScrollState.maxValue > 0
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(listScrollState)
                                    .padding(end = if (hasScroll) 15.dp else 0.dp)
                            ) {
                                filteredLangs.forEachIndexed { idx, lOpt ->
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = palette.borderSubtle.copy(alpha = 0.55f)
                                        )
                                    }
                                    val sel = langMode == lOpt.code
                                    val localizedHint = localizedLangNames[lOpt].orEmpty()
                                    val showHint = localizedHint.isNotBlank() &&
                                        !localizedHint.equals(lOpt.nativeName, ignoreCase = true)

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 35.dp)
                                            .background(if (sel) palette.blue.copy(alpha = 0.14f) else Color.Transparent)
                                            .clickable { onSelectLangMode(lOpt.code) }
                                            .padding(horizontal = 9.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(28.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(if (sel) palette.cyan.copy(alpha = 0.18f) else palette.wellDeep)
                                                .padding(vertical = 2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = lOpt.shortIso,
                                                color = if (sel) palette.cyan else palette.textMuted,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 9.5.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Text(
                                                text = lOpt.nativeName,
                                                color = if (sel) palette.cyan else palette.textMain,
                                                fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                fontSize = 12.8.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (showHint) {
                                                Text(
                                                    text = "· $localizedHint",
                                                    color = palette.textMuted,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                            }
                                        }
                                        if (sel) {
                                            MgVectorIcon(icon = MgIconType.CHECK, tint = palette.cyan, size = 14.dp)
                                        }
                                    }
                                }
                            }

                            if (listScrollState.canScrollBackward) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .fillMaxWidth()
                                        .padding(end = if (hasScroll) 15.dp else 0.dp)
                                        .height(14.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(palette.card.copy(alpha = 0.90f), Color.Transparent)
                                            )
                                        )
                                )
                            }

                            if (listScrollState.canScrollForward) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth()
                                        .padding(end = if (hasScroll) 15.dp else 0.dp)
                                        .height(20.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Transparent, palette.card.copy(alpha = 0.94f))
                                            )
                                        )
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .padding(vertical = 4.dp, horizontal = 2.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                CompactVerticalScrollbarRail(
                                    scrollState = listScrollState,
                                    palette = palette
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
private fun ResumenNativeScreen(
    palette: MgPalette,
    isLightTheme: Boolean,
    apiKey: String,
    dash: AppDashboardData,
    sparkHistoryMap: Map<String, List<Double>> = emptyMap(),
    refreshing: Boolean = false,
    agentSnapshot: AgentLocalSnapshot,
    topContentPadding: Dp = 14.dp,
    bottomContentPadding: Dp = 14.dp,
    onOpenMiner: (MineroItem) -> Unit,
    onOpenSubRoute: (ResumenSubRoute) -> Unit,
    onGoToMineros: () -> Unit,
    onFilterToMineros: (String) -> Unit,
    onGoToAlertas: () -> Unit,
    onOpenScanner: () -> Unit,
    onRefresh: () -> Unit,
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
    var dismissEmailBanner by remember(apiKey) { mutableStateOf(false) }
    var showVerifyEmailModal by remember(apiKey) { mutableStateOf(false) }

    if (showVerifyEmailModal && dash.usuario.email.isNotBlank()) {
        EmailVerifyOtpDialog(
            palette = palette,
            apiKey = apiKey,
            email = dash.usuario.email,
            onDismiss = { showVerifyEmailModal = false },
            onVerified = {
                dismissEmailBanner = true
                onRefresh()
            },
            onShowToast = onShowToast
        )
    }

    val resumenListState = rememberLazyListState()

    MgPullToRefreshBox(
        refreshing = refreshing,
        onRefresh = onRefresh,
        palette = palette,
        topOffsetDp = topContentPadding,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            state = resumenListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = topContentPadding, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        item(key = "res_quick_grid") {
            Column(modifier = Modifier.fillMaxWidth()) {
                ViaBtcQuickGridCard(
                    items = listOf(
                        QuickGridShortcutItem("chart", tr("Gráfico"), MgIconType.LINE_CHART) {
                            onOpenSubRoute(ResumenSubRoute.GRAFICO)
                        },
                        QuickGridShortcutItem("pools", tr("Pool de Minería"), MgIconType.POOLS_DB) {
                            onOpenSubRoute(ResumenSubRoute.POOLS)
                        },
                        QuickGridShortcutItem("calc", tr("Calculadora de Ganancias"), MgIconType.CALC) {
                            onOpenSubRoute(ResumenSubRoute.CALCULADORA)
                        },
                        QuickGridShortcutItem("agent", tr("Agente"), MgIconType.AGENT) {
                            onOpenSubRoute(ResumenSubRoute.AGENTE)
                        },
                        QuickGridShortcutItem("lan", tr("Configuración Red LAN"), MgIconType.LAN_GLOBE) {
                            onOpenSubRoute(ResumenSubRoute.RED_LAN)
                        },
                        QuickGridShortcutItem("hosting", tr("Enlaces de Hosting"), MgIconType.EXTERNAL) {
                            onOpenSubRoute(ResumenSubRoute.HOSTING)
                        },
                        QuickGridShortcutItem("racks", tr("Racks y Posiciones"), MgIconType.SERVER_RACKS) {
                            onOpenSubRoute(ResumenSubRoute.RACKS)
                        },
                        QuickGridShortcutItem("plans", tr("Planes"), MgIconType.SHIELD_CHECK) {
                            onOpenSubRoute(ResumenSubRoute.PLANES)
                        }
                    ),
                    palette = palette,
                    isLightTheme = isLightTheme
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .height(1.dp)
                        .background(palette.border)
                )
            }
        }

        val uInfo = dash.usuario
        val isPlayPlg = BuildConfig.ES_GOOGLE_PLAY
        if (apiKey.isNotEmpty() && uInfo.emailEnvioActivo && uInfo.email.isNotBlank() && !uInfo.emailVerificado && !dismissEmailBanner && !uInfo.rol.equals("tecnico", true)) {
            item(key = "res_email_verify_banner") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.cyan.copy(alpha = 0.10f))
                        .border(1.dp, palette.cyan.copy(alpha = 0.38f), RoundedCornerShape(12.dp))
                        .clickable { showVerifyEmailModal = true }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = tr("📩 Verifica tu correo (Opcional)"),
                            color = palette.cyan,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = trf("Confirma %1\$s para recuperar tu clave por email", uInfo.email),
                            color = palette.textSec,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = tr("Verificar"),
                        color = Color(0xFF042F2E),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.cyan)
                            .clickable { showVerifyEmailModal = true }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                    Text(
                        text = tr("Después"),
                        color = palette.textMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { dismissEmailBanner = true }
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                    )
                }
            }
        }
        if (apiKey.isNotEmpty() && uInfo.esPruebaPro) {
            item(key = "res_plg_banner") {
                val dRest = uInfo.proDias ?: 7
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.horizontalGradient(listOf(palette.gold.copy(alpha = 0.16f), palette.blue.copy(alpha = 0.08f))))
                        .border(1.dp, palette.gold.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable { onOpenSubRoute(ResumenSubRoute.PLANES) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = trf("★ Prueba Pro activa · %1\$d día(s)", dRest),
                            color = palette.gold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = trf("Hasta %1\$d ASICs, Watchdog 24/7, Corte Térmico y Racks desbloqueados.", uInfo.limiteEfectivo),
                            color = palette.textSec,
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp
                        )
                    }
                    Text(
                        text = if (isPlayPlg) tr("Ver Nivel") else tr("Asegurar"),
                        color = Color(0xFF05070C),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.gold)
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
        } else if (apiKey.isNotEmpty() && !uInfo.esProAvanzado && r.total > 0 &&
            (r.tempMax >= 78 || (r.offline > 0 && !uInfo.tieneWatchdog) || r.total >= uInfo.limiteEfectivo)
        ) {
            item(key = "res_plg_banner") {
                val (bCol, bTitle, bSub) = when {
                    r.tempMax >= 78 -> Triple(
                        palette.red,
                        trf("🌡️ %1\$d°C sin Corte Térmico auto", r.tempMax),
                        if (isPlayPlg) tr("El nivel Pro protege tus hashboards antes de daños térmicos.") else tr("Protege tus hashboards automáticamente desde ~\$0.22/día.")
                    )
                    r.offline > 0 && !uInfo.tieneWatchdog -> Triple(
                        palette.amber,
                        trf("⚡ %1\$d equipo(s) fuera de línea", r.offline),
                        if (isPlayPlg) tr("Watchdog 24/7 disponible desde Inicio para evitar tiempo muerto.") else tr("Evita caídas nocturnas con Watchdog automático desde ~\$0.14/día.")
                    )
                    else -> Triple(
                        palette.blue,
                        trf("🔒 Capacidad llena (%1\$d/%2\$d ASICs)", r.total, uInfo.limiteEfectivo),
                        if (isPlayPlg) tr("Consulta aquí la capacidad técnica y límites asignados a los niveles de cuenta.") else tr("Amplía capacidad desde ~\$0.14/día para proteger toda tu flota.")
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(bCol.copy(alpha = 0.11f))
                        .border(1.dp, bCol.copy(alpha = 0.42f), RoundedCornerShape(12.dp))
                        .clickable { onOpenSubRoute(ResumenSubRoute.PLANES) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(text = bTitle, color = bCol, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        Text(text = bSub, color = palette.textSec, fontSize = 10.5.sp, lineHeight = 14.sp)
                    }
                    Text(
                        text = if (isPlayPlg) tr("Ver Nivel") else tr("Ver Pro"),
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(bCol)
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
        }

        if (r.total == 0) {
            item(key = "res_onboarding") {
                OnboardingChecklistCard(
                    palette = palette,
                    agentRunning = agentSnapshot.running,
                    hasMiners = false,
                    onGoToCuenta = { onOpenSubRoute(ResumenSubRoute.AGENTE) },
                    onOpenScanner = onOpenScanner,
                    onGoToAlertas = onGoToAlertas
                )
            }
        }

        item(key = "res_kpis_row1") {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactResumenKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.CHIP,
                    iconTint = palette.blue,
                    titleCandidates = listOf(tr("HASHRATE"), tr("HASH TOTAL")),
                    value = if (r.hashrateTh > 0) "${String.format(Locale.US, "%.1f", r.hashrateTh)} TH/s"
                    else if (r.ksolTotal > 0) "${String.format(Locale.US, "%.1f", r.ksolTotal)} kSol/s"
                    else "0.0 TH/s",
                    sub = trf("%1\$d minando · %2\$d reposo", r.minando, r.sleep),
                    valueColor = palette.blue,
                    palette = palette,
                    onClick = onGoToMineros
                )
                CompactResumenKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.MINERS,
                    iconTint = if (r.offline > 0) palette.amber else palette.green,
                    titleCandidates = listOf(tr("FLOTA"), tr("EQUIPOS")),
                    value = "${r.online} / ${r.total}",
                    sub = if (r.offline > 0) trf("%1\$d sin conexión", r.offline) else tr("100% operativa"),
                    valueColor = if (r.offline > 0) palette.amber else palette.green,
                    palette = palette,
                    progressFraction = if (r.total > 0) r.online.toFloat() / r.total.toFloat() else 0f,
                    progressColor = if (r.offline > 0) palette.amber else palette.green,
                    onClick = onGoToMineros
                )
                val hottestMiner = dash.mineros.filter { it.online }.maxByOrNull { it.tempMax }
                val hottestIsHydro = hottestMiner?.let { isHydroMinerModel(it.modelo, it.algoritmo) } == true
                val tempCol = thermalTempColor(r.tempMax, hottestIsHydro, palette, online = dash.resumen.online > 0)
                val tempLbl = thermalStatusLabel(r.tempMax, hottestIsHydro)
                CompactResumenKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.THERMO,
                    iconTint = tempCol,
                    titleCandidates = listOf(tr("TEMP. MÁX"), tr("TEMP")),
                    value = "${r.tempMax}°C",
                    sub = tempLbl,
                    valueColor = tempCol,
                    palette = palette,
                    progressFraction = (r.tempMax / 100f).coerceIn(0f, 1f),
                    progressColor = tempCol
                )
            }
        }

        item(key = "res_kpis_row2") {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactResumenKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.ZAP,
                    iconTint = palette.cyan,
                    titleCandidates = listOf(tr("CONSUMO")),
                    value = "${r.consumoKw} kW",
                    sub = if (r.efiMedia > 0) "${r.efiMedia} J/TH" else tr("Potencia activa"),
                    valueColor = palette.cyan,
                    palette = palette
                )
                val btcStr = if (btc.precioBtc > 1000) "$${String.format(Locale.US, "%,.0f", btc.precioBtc)}" else "..."
                CompactResumenKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.BITCOIN,
                    iconTint = palette.gold,
                    titleCandidates = listOf(tr("BTC / RED"), tr("BTC")),
                    value = btcStr,
                    sub = "${btc.dificultadT}T · ${btc.redEhs}E",
                    valueColor = palette.gold,
                    palette = palette
                )
                val hasTarifa = dash.usuario.tarifaKwh > 0.0
                val netDia = r.gananciaDiaUsd
                val ingDia = if (r.ingresoDiaUsd > 0.0) r.ingresoDiaUsd else netDia.coerceAtLeast(0.0)
                val ingMes = if (r.ingresoMesUsd > 0.0) r.ingresoMesUsd else (ingDia * 30.0)
                val showPositiveGross = !hasTarifa || netDia < 0.0
                val cardTitles = if (showPositiveGross) {
                    listOf(tr("PRODUCCIÓN / DÍA"), tr("INGRESO / DÍA"), tr("GANANCIA"))
                } else {
                    listOf(tr("GANANCIA / DÍA"), tr("GANANCIA"))
                }
                val cardVal = if (showPositiveGross) ingDia else netDia
                val cardSub = when {
                    hasTarifa && netDia < 0.0 -> trf("Neto: -\$%1\$s/d", String.format(Locale.US, "%.2f", abs(netDia)))
                    showPositiveGross -> "${tr("Mes est.:")} $${String.format(Locale.US, "%.0f", ingMes)}"
                    else -> "${tr("Mes est.:")} $${String.format(Locale.US, "%.0f", r.gananciaMesUsd)}"
                }
                CompactResumenKpiCard(
                    modifier = Modifier.weight(1f),
                    icon = MgIconType.CALC,
                    iconTint = palette.green,
                    titleCandidates = cardTitles,
                    value = "$${String.format(Locale.US, "%.2f", abs(cardVal))}",
                    sub = cardSub,
                    valueColor = palette.green,
                    palette = palette,
                    onClick = { onOpenSubRoute(ResumenSubRoute.CALCULADORA) }
                )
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
                        .clickable { onOpenSubRoute(ResumenSubRoute.AGENTE) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        MgVectorIcon(icon = MgIconType.SHIELD, tint = palette.amber, size = 15.dp)
                        Text(
                            text = if (!agentSnapshot.running) tr("Agente Local en Pausa · Abrir Agente")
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
                MinerProRowCard(
                    palette = palette,
                    isLightTheme = isLightTheme,
                    m = m,
                    sparklinePoints = sparkHistoryMap["${m.agentId}|${m.ip}"].orEmpty(),
                    selectionMode = false,
                    selected = false,
                    onClick = { onOpenMiner(m) },
                    onToggleSelect = {}
                )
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
                            val fechaCorta = ev.fecha.trim().let { if (it.length > 12) it.takeLast(8) else it }
                            Text(fechaCorta, color = palette.textMuted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
        }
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
    isLightTheme: Boolean = false,
    apiKey: String,
    dash: AppDashboardData,
    sparkHistoryMap: Map<String, List<Double>> = emptyMap(),
    refreshing: Boolean = false,
    topContentPadding: Dp = 8.dp,
    bottomContentPadding: Dp = 8.dp,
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
    onRequireAuth: ((String) -> Unit)? = null,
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
        if (apiKey.isEmpty()) {
            onRequireAuth?.invoke(mTr("Inicia sesión o crea tu cuenta gratis para enviar comandos masivos a tu flota."))
            return
        }
        if (sendingBulk || selectedIps.isEmpty()) return
        val selectedMiners = dash.mineros.filter { selectedIps.contains("${it.agentId}|${it.ip}") }
        val isDeleteAcc = (accion == "eliminar")
        val targetMiners = if (isDeleteAcc) selectedMiners else selectedMiners.filter { it.online }
        if (!isDeleteAcc && targetMiners.isEmpty()) {
            onShowToast(mTr("Todos los ASICs seleccionados están desconectados. Enciéndelos o revisa su cable Ethernet."))
            return
        }
        val ipList = targetMiners.map { it.ip }.ifEmpty { selectedIps.toList() }
        val itemsList = targetMiners.map { Triple(it.ip, it.agentId, it.farmId) }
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
        val selectedObjs = dash.mineros.filter { selectedIps.contains("${it.agentId}|${it.ip}") }
        val onlineSel = selectedObjs.count { it.online }
        val offSel = (selectedObjs.size - onlineSel).coerceAtLeast(0)
        val confirmBody = if (acc == "eliminar") {
            trf("Se aplicará '%1\$s' a %2\$d equipo(s) seleccionados.", acc, selectedIps.size)
        } else if (offSel > 0) {
            trf("Se aplicará '%1\$s' a %2\$d equipo(s) en línea.", acc, onlineSel) +
                "\n\n⚠️ " + trf("%1\$d ASIC(s) sin conexión se omitirán automáticamente.", offSel)
        } else {
            trf("Se aplicará '%1\$s' a %2\$d equipo(s) seleccionados.", acc, selectedIps.size)
        }
        AlertDialog(
            onDismissRequest = { pendingBulkConfirm = null },
            containerColor = palette.card,
            title = { Text(titulo, color = palette.textMain, fontWeight = FontWeight.Bold) },
            text = { Text(confirmBody, color = palette.textSec) },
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

    LaunchedEffect(searchVisible) {
        if (searchVisible) {
            listState.animateScrollToItem(0)
        }
    }

    MgPullToRefreshBox(
        refreshing = refreshing,
        onRefresh = onRefresh,
        palette = palette,
        topOffsetDp = topContentPadding,
        modifier = Modifier.fillMaxSize().imePadding()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = topContentPadding, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            item(key = "mineros_controls") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.topBar)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                            fun hasAnyOnlineSelected(): Boolean {
                                val anyOn = dash.mineros.any { selectedIps.contains("${it.agentId}|${it.ip}") && it.online }
                                if (!anyOn) {
                                    onShowToast(mTr("Todos los ASICs seleccionados están desconectados. Enciéndelos o revisa su cable Ethernet."))
                                }
                                return anyOn
                            }
                            FilterPill(tr("Pools"), selectedIps.isNotEmpty(), palette, palette.blue) {
                                if (apiKey.isEmpty()) onRequireAuth?.invoke(mTr("Inicia sesión para aplicar configuraciones de pools."))
                                else if (selectedIps.isNotEmpty() && hasAnyOnlineSelected()) showBulkPoolsModal = true
                            }
                            FilterPill(tr("Reiniciar"), selectedIps.isNotEmpty(), palette, palette.amber) {
                                if (apiKey.isEmpty()) onRequireAuth?.invoke(mTr("Inicia sesión para reiniciar ASICs."))
                                else if (selectedIps.isNotEmpty() && hasAnyOnlineSelected()) pendingBulkConfirm = "restart" to mTr("Reiniciar Seleccionados")
                            }
                            FilterPill(tr("Reposo"), selectedIps.isNotEmpty(), palette, palette.amber) {
                                if (apiKey.isEmpty()) onRequireAuth?.invoke(mTr("Inicia sesión para suspender equipos."))
                                else if (selectedIps.isNotEmpty() && hasAnyOnlineSelected()) pendingBulkConfirm = "sleep" to mTr("Poner en Reposo")
                            }
                            FilterPill(tr("Reanudar"), selectedIps.isNotEmpty(), palette, palette.green) {
                                if (apiKey.isEmpty()) onRequireAuth?.invoke(mTr("Inicia sesión para reanudar equipos."))
                                else if (selectedIps.isNotEmpty() && hasAnyOnlineSelected()) pendingBulkConfirm = "normal" to mTr("Reanudar Minado")
                            }
                            FilterPill("LED", selectedIps.isNotEmpty(), palette, palette.cyan) {
                                if (apiKey.isEmpty()) onRequireAuth?.invoke(mTr("Inicia sesión para activar el LED de tus ASICs."))
                                else if (selectedIps.isNotEmpty() && hasAnyOnlineSelected()) execBulk("blink_on")
                            }
                            FilterPill(tr("Quitar"), selectedIps.isNotEmpty(), palette, palette.red) {
                                if (apiKey.isEmpty()) onRequireAuth?.invoke(mTr("Inicia sesión para eliminar equipos del panel."))
                                else if (selectedIps.isNotEmpty()) pendingBulkConfirm = "eliminar" to mTr("Quitar del Panel")
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "mineros_empty") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(tr("No hay mineros que coincidan"), color = palette.textMuted, fontSize = 13.5.sp)
                    }
                }
            } else if (farmGroups.isNotEmpty()) {
                        farmGroups.forEach { fg ->
                            val isExp = forceAutoExpand || (expandedFarms[fg.key] ?: false)
                            val farmKeysSet = fg.miners.map { "${it.agentId}|${it.ip}" }.toSet()
                            val allFarmSelected = selectionMode && farmKeysSet.isNotEmpty() && farmKeysSet.all { it in selectedIps }

                            item(key = "mineros_farm_hdr_${fg.key}", contentType = "farm_hdr") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (!forceAutoExpand) {
                                                expandedFarms[fg.key] = !isExp
                                            }
                                        }
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (selectionMode) {
                                        Checkbox(
                                            checked = allFarmSelected,
                                            onCheckedChange = {
                                                selectedIps = if (allFarmSelected) selectedIps - farmKeysSet else selectedIps + farmKeysSet
                                            },
                                            modifier = Modifier.size(20.dp),
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = palette.green,
                                                checkmarkColor = Color(0xFF042F2E),
                                                uncheckedColor = palette.textMuted.copy(alpha = 0.75f)
                                            )
                                        )
                                    } else {
                                        Canvas(modifier = Modifier.size(9.dp)) {
                                            val p = Path()
                                            if (isExp) {
                                                p.moveTo(size.width * 0.1f, size.height * 0.25f)
                                                p.lineTo(size.width * 0.9f, size.height * 0.25f)
                                                p.lineTo(size.width * 0.5f, size.height * 0.80f)
                                            } else {
                                                p.moveTo(size.width * 0.25f, size.height * 0.1f)
                                                p.lineTo(size.width * 0.82f, size.height * 0.5f)
                                                p.lineTo(size.width * 0.25f, size.height * 0.9f)
                                            }
                                            p.close()
                                            drawPath(p, color = palette.textMain)
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        AutoSizeSingleLineText(
                                            text = "${fg.name} (${fg.miners.size})",
                                            color = palette.textMain,
                                            maxFontSize = 13.5.sp,
                                            minFontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${String.format(Locale.US, "%.1f", fg.hashrateTh)} TH/s",
                                            color = palette.cyan,
                                            fontSize = 10.8.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Text(
                                            text = "·",
                                            color = palette.textMuted,
                                            fontSize = 10.8.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${fg.onlineCount}/${fg.miners.size} ${tr("en línea")}",
                                            color = palette.textMuted,
                                            fontSize = 10.8.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        MgVectorIcon(
                                            icon = if (isExp) MgIconType.CHEVRON_DOWN else MgIconType.CHEVRON_UP,
                                            tint = palette.textMuted,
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
                                        isLightTheme = isLightTheme,
                                        m = m,
                                        sparklinePoints = sparkHistoryMap[selKey].orEmpty(),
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

@Composable
private fun MinerSparklineGraph(
    points: List<Double>,
    online: Boolean,
    lineColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier
) {
    if (!online) {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp)
                    .height(14.dp)
            ) {
                val yMid = size.height * 0.52f
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to lineColor.copy(alpha = 0.24f),
                        1.0f to Color.Transparent,
                        startY = yMid,
                        endY = size.height
                    ),
                    topLeft = Offset(0f, yMid),
                    size = Size(size.width, size.height - yMid)
                )
                drawLine(
                    color = lineColor.copy(alpha = 0.90f),
                    start = Offset(0f, yMid),
                    end = Offset(size.width, yMid),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            AutoSizeSingleLineText(
                text = tr("Sin responder en red local"),
                color = mutedColor,
                maxFontSize = 7.4.sp,
                minFontSize = 5.4.sp,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth()
            )
        }
        return
    }

    Canvas(
        modifier = modifier
            .padding(start = 4.dp)
            .height(28.dp)
    ) {
        val pts = if (points.size >= 2) points else listOf(points.firstOrNull() ?: 1.0, points.lastOrNull() ?: 1.0)
        val w = size.width
        val h = size.height
        val padTop = 3.dp.toPx()
        val padBot = 3.dp.toPx()
        val plotH = (h - padTop - padBot).coerceAtLeast(4f)

        val minV = pts.min()
        val maxV = pts.max()
        val avgV = pts.average().coerceAtLeast(1.0)
        val rawSpan = maxV - minV
        // Mantener escala proporcional al rendimiento real (ni plana ni ruido exagerado)
        val span = max(rawSpan, avgV * 0.042)
        val center = (minV + maxV) * 0.5
        val lo = center - span * 0.55
        val hi = center + span * 0.55
        val range = (hi - lo).coerceAtLeast(0.01)

        val coords = pts.mapIndexed { idx, v ->
            val x = if (pts.size <= 1) w else (idx.toFloat() / (pts.size - 1).toFloat()) * w
            val frac = ((v - lo) / range).toFloat().coerceIn(0f, 1f)
            val y = padTop + (1f - frac) * plotH
            Offset(x, y)
        }

        val linePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 1 until coords.size) {
                val p0 = coords[i - 1]
                val p1 = coords[i]
                val cx = (p0.x + p1.x) * 0.5f
                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
            }
        }
        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, h)
            lineTo(coords.first().x, h)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f)),
                startY = padTop,
                endY = h
            ),
            style = Fill
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(
                width = 1.9.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
private fun MinerProRowCard(
    palette: MgPalette,
    isLightTheme: Boolean = false,
    m: MineroItem,
    sparklinePoints: List<Double> = emptyList(),
    selectionMode: Boolean,
    selected: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
    onToggleSelect: () -> Unit
) {
    val isHydroM = remember(m.modelo, m.algoritmo, m.fans) { isHydroMinerModel(m.modelo, m.algoritmo, m.fans) }
    val isWarnTemp = remember(m) { isMinerThermalWarning(m) }
    val isCritTemp = remember(m) { isMinerThermalCritical(m) }
    val tempColorM = thermalTempColor(m.tempMax, isHydroM, palette, online = m.online)
    val greenAccent = if (isLightTheme) palette.green else Color(0xFF22C55E)
    val redAccent = if (isLightTheme) palette.red else Color(0xFFEF4444)
    val amberAccent = if (isLightTheme) palette.amber else Color(0xFFF59E0B)
    val cyanHrColor = if (isLightTheme) palette.blue else Color(0xFF38BDF8)

    val statusDotCol = when {
        !m.online -> redAccent
        m.esSleep -> amberAccent
        else -> greenAccent
    }
    val statusLbl = MgI18n.trMinerStateBadge(m.online, m.esSleep, LocalAppLang.current)

    val cardBg = when {
        !m.online -> if (isLightTheme) Color(0xFFFEF2F2) else Color(0xFF231317)
        else -> if (isLightTheme) palette.card else Color(0xFF121A24)
    }
    val cardBorder = when {
        selected -> palette.blue
        !m.online -> if (isLightTheme) Color(0xFFFCA5A5) else Color(0xFF5D292F)
        else -> if (isLightTheme) palette.border else Color(0xFF233041)
    }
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

    val effSparkPoints = remember(m.sparkline, sparklinePoints, m.hashrate30m, m.hashrate, m.online) {
        when {
            !m.online -> emptyList()
            m.sparkline.size >= 2 -> m.sparkline
            sparklinePoints.size >= 2 -> sparklinePoints
            m.hashrate > 0.0 -> {
                val basePrev = if (m.hashrate30m > 0.0) m.hashrate30m else m.hashrate
                listOf(basePrev, m.hashrate)
            }
            else -> listOf(0.0, 0.0)
        }
    }
    val sparkColor = when {
        !m.online -> redAccent
        isCritTemp || (m.hashrate <= 0.0 && !m.esSleep) -> redAccent
        isWarnTemp || m.esSleep || (m.hashrate30m > 0.0 && m.hashrate < m.hashrate30m * 0.88) -> amberAccent
        else -> greenAccent
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (compact) 11.dp else 12.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(if (compact) 11.dp else 12.dp))
            .clickable { onClick() }
            .padding(horizontal = if (compact) 11.dp else 12.dp, vertical = if (compact) 8.5.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.5.dp else 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 6.5.dp else 8.dp),
                modifier = Modifier.weight(1f).padding(end = 6.dp)
            ) {
                if (selectionMode) {
                    Checkbox(
                        checked = selected,
                        onCheckedChange = { onToggleSelect() },
                        modifier = Modifier.size(if (compact) 20.dp else 22.dp),
                        colors = CheckboxDefaults.colors(
                            checkedColor = palette.green,
                            checkmarkColor = Color(0xFF042F2E),
                            uncheckedColor = palette.textMuted.copy(alpha = 0.75f)
                        )
                    )
                } else {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(statusDotCol))
                }
                AutoSizeSingleLineAnnotatedText(
                    text = singleLineHeader,
                    maxFontSize = if (compact) 13.sp else 13.5.sp,
                    minFontSize = 9.sp,
                    modifier = Modifier.weight(1f)
                )
            }
            StatusPillBadge(statusLbl, statusDotCol, showDot = true)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1.06f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AutoSizeSingleLineText(
                    text = tr("HASHRATE"),
                    color = palette.textMuted,
                    maxFontSize = 8.2.sp,
                    minFontSize = 6.2.sp,
                    fontWeight = FontWeight.SemiBold
                )
                AutoSizeSingleLineText(
                    text = if (m.online) "${String.format(Locale.US, "%.1f", m.hashrate)} ${m.unidad}" else "0.0 ${m.unidad}",
                    color = if (m.online) cyanHrColor else palette.textMuted,
                    maxFontSize = 12.2.sp,
                    minFontSize = 8.6.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Column(modifier = Modifier.weight(0.76f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AutoSizeSingleLineText(
                    text = tr("TEMP"),
                    color = palette.textMuted,
                    maxFontSize = 8.2.sp,
                    minFontSize = 6.2.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (!m.online) {
                    AutoSizeSingleLineText(
                        text = "--°C",
                        color = palette.textMuted,
                        maxFontSize = 12.2.sp,
                        minFontSize = 8.6.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                } else if (isWarnTemp || isCritTemp || m.wdCuarentena) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(tempColorM.copy(alpha = 0.16f))
                            .border(0.9.dp, tempColorM.copy(alpha = 0.48f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Canvas(modifier = Modifier.size(9.5.dp)) {
                            val tri = Path().apply {
                                moveTo(size.width * 0.5f, size.height * 0.08f)
                                lineTo(size.width * 0.94f, size.height * 0.92f)
                                lineTo(size.width * 0.06f, size.height * 0.92f)
                                close()
                            }
                            drawPath(tri, color = tempColorM)
                        }
                        AutoSizeSingleLineText(
                            text = "${m.tempMax}°C",
                            color = tempColorM,
                            maxFontSize = 11.2.sp,
                            minFontSize = 8.2.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                } else {
                    AutoSizeSingleLineText(
                        text = "${m.tempMax}°C",
                        color = greenAccent,
                        maxFontSize = 12.2.sp,
                        minFontSize = 8.6.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            Column(modifier = Modifier.weight(0.84f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AutoSizeSingleLineText(
                    text = tr("CONSUMO"),
                    color = palette.textMuted,
                    maxFontSize = 8.2.sp,
                    minFontSize = 6.2.sp,
                    fontWeight = FontWeight.SemiBold
                )
                AutoSizeSingleLineText(
                    text = if (m.online && m.consumoKw > 0) "${String.format(Locale.US, "%.2f", m.consumoKw)} kW" else "0.00 kW",
                    color = if (m.online) palette.textMain else palette.textMuted,
                    maxFontSize = 11.8.sp,
                    minFontSize = 8.4.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Column(modifier = Modifier.weight(0.82f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val showMinerGross = m.online && m.gananciaDiaUsd < 0.0 && m.ingresoDiaUsd > 0.0
                val shownProfit = if (showMinerGross) m.ingresoDiaUsd else m.gananciaDiaUsd
                AutoSizeSingleLineText(
                    text = if (showMinerGross) tr("PRODUCCIÓN") else tr("GANANCIA"),
                    color = palette.textMuted,
                    maxFontSize = 8.2.sp,
                    minFontSize = 6.2.sp,
                    fontWeight = FontWeight.SemiBold
                )
                val profitTxt = when {
                    !m.online -> "$0.00"
                    shownProfit < 0.0 -> "-$${String.format(Locale.US, "%.2f", abs(shownProfit))}/d"
                    else -> "$${String.format(Locale.US, "%.2f", shownProfit)}/d"
                }
                val profitCol = when {
                    !m.online -> palette.textMuted
                    shownProfit < 0.0 -> redAccent
                    else -> palette.textMain
                }
                AutoSizeSingleLineText(
                    text = profitTxt,
                    color = profitCol,
                    maxFontSize = 11.8.sp,
                    minFontSize = 8.4.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
            }
            MinerSparklineGraph(
                points = effSparkPoints,
                online = m.online,
                lineColor = sparkColor,
                mutedColor = palette.textMuted,
                modifier = Modifier.weight(1.12f)
            )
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
    minerosList: List<MineroItem>,
    supportModeUser: String? = null,
    topContentPadding: Dp = 14.dp,
    bottomContentPadding: Dp = 14.dp,
    showInlineHeader: Boolean = true,
    onOpenConfiguracion: () -> Unit,
    onSaved: () -> Unit,
    onCredentialsUpdated: (String?, String?) -> Unit,
    onOpenMiner: (MineroItem) -> Unit,
    onEnterSupportMode: (String, String) -> Unit = { _, _ -> },
    onExitSupportMode: () -> Unit = {},
    onLogout: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val activeLang = LocalAppLang.current
    var activeModule by remember { mutableStateOf<CuentaModuleType?>(null) }
    var legalDocIsPrivacy by remember { mutableStateOf<Boolean?>(null) }
    val esTecnico = remember(usuario.rol) { usuario.rol.equals("tecnico", ignoreCase = true) }
    val esAdminReal = remember(usuario.esAdmin, usuario.username, esTecnico) {
        !esTecnico && (usuario.esAdmin || usuario.username.equals("Admin", ignoreCase = true))
    }
    val isSystemAdminAccount = usuario.username.equals("Admin", ignoreCase = true)

    // Modales directos de Perfil y Seguridad (Nombre, Correo, Contraseña, Eliminar cuenta)
    var showEditNameModal by remember { mutableStateOf(false) }
    var editNameTxt by remember(usuario.username) { mutableStateOf(usuario.username) }
    var busyEditName by remember { mutableStateOf(false) }
    var errEditName by remember { mutableStateOf<String?>(null) }

    var showEditEmailModal by remember { mutableStateOf(false) }
    var showVerifyEmailModal by remember { mutableStateOf(false) }
    var editEmailTxt by remember(usuario.email) { mutableStateOf(usuario.email) }
    var editEmailPassTxt by remember { mutableStateOf("") }
    var showEditEmailPass by remember { mutableStateOf(false) }
    var busyEditEmail by remember { mutableStateOf(false) }
    var errEditEmail by remember { mutableStateOf<String?>(null) }
    val editEmailPassFocus = remember { FocusRequester() }

    var showEditPassModal by remember { mutableStateOf(false) }
    var curPassTxt by remember { mutableStateOf("") }
    var newPassTxt by remember { mutableStateOf("") }
    var confPassTxt by remember { mutableStateOf("") }
    var showPwdFields by remember { mutableStateOf(false) }
    var busyEditPass by remember { mutableStateOf(false) }
    var errEditPass by remember { mutableStateOf<String?>(null) }
    val newPassFocus = remember { FocusRequester() }
    val confPassFocus = remember { FocusRequester() }

    var showDeleteAccountModal by remember { mutableStateOf(false) }
    var deletePassTxt by remember { mutableStateOf("") }
    var showDeletePass by remember { mutableStateOf(false) }
    var deletingAccount by remember { mutableStateOf(false) }
    var errDeleteAccount by remember { mutableStateOf<String?>(null) }

    if (showEditNameModal) {
        fun submitNameChange() {
            val clean = editNameTxt.trim()
            if (clean.length < 3 || clean.length > 30 || clean.contains(' ')) {
                errEditName = mTr("El usuario debe tener entre 3 y 30 caracteres sin espacios.")
                return
            }
            if (clean == usuario.username) {
                errEditName = mTr("El nombre de usuario no tuvo cambios.")
                return
            }
            scope.launch {
                busyEditName = true
                errEditName = null
                val res = AppApiClient.postSeguridadAction(
                    apiKey,
                    JSONObject().put("accion", "cambiar_username").put("nuevo_username", clean)
                )
                busyEditName = false
                if (res.ok && res.data != null) {
                    val nu = res.data.optString("username", clean)
                    onCredentialsUpdated(nu, null)
                    onSaved()
                    showEditNameModal = false
                    onShowToast(res.data.optString("msg", mTr("Usuario actualizado")))
                } else {
                    errEditName = mTr(res.errorMsg ?: "Error actualizando usuario")
                }
            }
        }
        AlertDialog(
            onDismissRequest = { if (!busyEditName) showEditNameModal = false },
            containerColor = palette.card,
            title = { Text(tr("Cambiar Nombre de usuario"), color = palette.textMain, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = tr("Se actualizará tu identificador en el inicio de sesión y en toda tu flota."),
                        color = palette.textSec,
                        fontSize = 12.sp
                    )
                    ProInputField(
                        value = editNameTxt,
                        onValueChange = {
                            editNameTxt = it.replace(" ", "").replace("\r", "").replace("\n", "")
                            if (errEditName != null) errEditName = null
                        },
                        placeholder = tr("Ej: carlos_minero"),
                        label = tr("Nuevo nombre de usuario"),
                        keyboardType = KeyboardType.Ascii,
                        autoCorrect = false,
                        imeAction = ImeAction.Done,
                        onDone = { submitNameChange() },
                        palette = palette
                    )
                    errEditName?.let { Text(it, color = palette.red, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !busyEditName,
                    onClick = { submitNameChange() },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                ) {
                    Text(if (busyEditName) tr("Guardando...") else tr("Guardar"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(enabled = !busyEditName, onClick = { showEditNameModal = false }) {
                    Text(tr("Cancelar"), color = palette.textMuted)
                }
            }
        )
    }

    if (showEditEmailModal) {
        fun submitEmailChange() {
            val cleanEm = editEmailTxt.trim().lowercase()
            val curPw = editEmailPassTxt.replace("\r", "").replace("\n", "")
            if (!cleanEm.contains("@") || !cleanEm.contains(".")) {
                errEditEmail = mTr("Ingresa un correo electrónico válido.")
                return
            }
            if (curPw.isEmpty()) {
                errEditEmail = mTr("Ingresa tu contraseña actual para autorizar el cambio.")
                return
            }
            scope.launch {
                busyEditEmail = true
                errEditEmail = null
                val res = AppApiClient.postSeguridadAction(
                    apiKey,
                    JSONObject()
                        .put("accion", "cambiar_email")
                        .put("nuevo_email", cleanEm)
                        .put("actual_pass", curPw)
                )
                busyEditEmail = false
                if (res.ok) {
                    val reqVerif = res.data?.optBoolean("requiere_verificacion", false) == true
                    editEmailPassTxt = ""
                    showEditEmailModal = false
                    onSaved()
                    onShowToast(res.data?.optString("msg") ?: mTr("Correo actualizado correctamente"))
                    if (reqVerif) showVerifyEmailModal = true
                } else {
                    errEditEmail = mTr(res.errorMsg ?: "No se pudo actualizar el correo")
                }
            }
        }
        AlertDialog(
            onDismissRequest = { if (!busyEditEmail) showEditEmailModal = false },
            containerColor = palette.card,
            title = { Text(tr("Correo electrónico"), color = palette.textMain, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (usuario.email.isNotBlank()) trf("Correo actual: %1\$s", usuario.email)
                        else tr("Agrega un correo electrónico para recuperación y avisos de seguridad."),
                        color = palette.textSec,
                        fontSize = 12.sp
                    )
                    ProInputField(
                        value = editEmailTxt,
                        onValueChange = {
                            editEmailTxt = it.replace(" ", "").replace("\r", "").replace("\n", "")
                            if (errEditEmail != null) errEditEmail = null
                        },
                        placeholder = "tu@correo.com",
                        label = tr("Nuevo correo electrónico"),
                        keyboardType = KeyboardType.Email,
                        autoCorrect = false,
                        imeAction = ImeAction.Next,
                        onNext = { editEmailPassFocus.requestFocus() },
                        palette = palette
                    )
                    ProInputField(
                        value = editEmailPassTxt,
                        onValueChange = {
                            editEmailPassTxt = it.replace("\r", "").replace("\n", "")
                            if (errEditEmail != null) errEditEmail = null
                        },
                        placeholder = tr("Tu contraseña actual"),
                        label = tr("Contraseña actual"),
                        isPassword = !showEditEmailPass,
                        keyboardType = KeyboardType.Password,
                        autoCorrect = false,
                        imeAction = ImeAction.Done,
                        focusRequester = editEmailPassFocus,
                        onDone = { submitEmailChange() },
                        palette = palette,
                        trailingContent = {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showEditEmailPass = !showEditEmailPass }
                                    .padding(2.dp)
                            ) {
                                MgVectorIcon(
                                    icon = if (showEditEmailPass) MgIconType.EYE_OFF else MgIconType.EYE,
                                    tint = palette.cyan,
                                    size = 15.dp
                                )
                            }
                        }
                    )
                    errEditEmail?.let { Text(it, color = palette.red, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !busyEditEmail,
                    onClick = { submitEmailChange() },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                ) {
                    Text(if (busyEditEmail) tr("Guardando...") else tr("Actualizar Correo"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(enabled = !busyEditEmail, onClick = { showEditEmailModal = false }) {
                    Text(tr("Cancelar"), color = palette.textMuted)
                }
            }
        )
    }

    if (showEditPassModal) {
        fun submitPasswordChange() {
            val cP = curPassTxt.replace("\r", "").replace("\n", "")
            val nP = newPassTxt.replace("\r", "").replace("\n", "")
            val fP = confPassTxt.replace("\r", "").replace("\n", "")
            if (cP.isEmpty() || nP.length < 6 || nP != fP) {
                errEditPass = mTr("Verifica tu clave actual y que las nuevas coincidan (min. 6)")
                return
            }
            scope.launch {
                busyEditPass = true
                errEditPass = null
                val res = AppApiClient.postSeguridadAction(
                    apiKey,
                    JSONObject()
                        .put("accion", "cambiar_password")
                        .put("actual_pass", cP)
                        .put("nueva_pass", nP)
                        .put("confirm_pass", fP)
                )
                busyEditPass = false
                if (res.ok) {
                    curPassTxt = ""; newPassTxt = ""; confPassTxt = ""
                    showEditPassModal = false
                    onShowToast(res.data?.optString("msg") ?: mTr("Contraseña cambiada"))
                } else {
                    errEditPass = mTr(res.errorMsg ?: "Error actualizando contraseña")
                }
            }
        }
        AlertDialog(
            onDismissRequest = { if (!busyEditPass) showEditPassModal = false },
            containerColor = palette.card,
            title = { Text(tr("Cambiar Contraseña"), color = palette.textMain, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    ProInputField(
                        value = curPassTxt,
                        onValueChange = {
                            curPassTxt = it.replace("\r", "").replace("\n", "")
                            if (errEditPass != null) errEditPass = null
                        },
                        placeholder = tr("Tu clave actual"),
                        label = tr("Contraseña actual"),
                        isPassword = !showPwdFields,
                        keyboardType = KeyboardType.Password,
                        autoCorrect = false,
                        imeAction = ImeAction.Next,
                        onNext = { newPassFocus.requestFocus() },
                        palette = palette,
                        trailingContent = {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showPwdFields = !showPwdFields }
                                    .padding(2.dp)
                            ) {
                                MgVectorIcon(icon = if (showPwdFields) MgIconType.EYE_OFF else MgIconType.EYE, tint = palette.cyan, size = 15.dp)
                            }
                        }
                    )
                    ProInputField(
                        value = newPassTxt,
                        onValueChange = {
                            newPassTxt = it.replace("\r", "").replace("\n", "")
                            if (errEditPass != null) errEditPass = null
                        },
                        placeholder = tr("Mínimo 6 caracteres"),
                        label = tr("Nueva contraseña"),
                        isPassword = !showPwdFields,
                        keyboardType = KeyboardType.Password,
                        autoCorrect = false,
                        imeAction = ImeAction.Next,
                        focusRequester = newPassFocus,
                        onNext = { confPassFocus.requestFocus() },
                        palette = palette
                    )
                    ProInputField(
                        value = confPassTxt,
                        onValueChange = {
                            confPassTxt = it.replace("\r", "").replace("\n", "")
                            if (errEditPass != null) errEditPass = null
                        },
                        placeholder = tr("Repite la nueva contraseña"),
                        label = tr("Confirmar nueva contraseña"),
                        isPassword = !showPwdFields,
                        isError = confPassTxt.isNotEmpty() && confPassTxt != newPassTxt,
                        keyboardType = KeyboardType.Password,
                        autoCorrect = false,
                        imeAction = ImeAction.Done,
                        focusRequester = confPassFocus,
                        onDone = { submitPasswordChange() },
                        palette = palette
                    )
                    errEditPass?.let { Text(it, color = palette.red, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !busyEditPass,
                    onClick = { submitPasswordChange() },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                ) {
                    Text(if (busyEditPass) tr("Guardando...") else tr("Actualizar Contraseña"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(enabled = !busyEditPass, onClick = { showEditPassModal = false }) {
                    Text(tr("Cancelar"), color = palette.textMuted)
                }
            }
        )
    }

    if (showDeleteAccountModal) {
        fun submitDeleteAccount() {
            val cleanPw = deletePassTxt.replace("\r", "").replace("\n", "")
            if (deletingAccount || cleanPw.isBlank()) {
                if (cleanPw.isBlank()) errDeleteAccount = mTr("Ingresa tu contraseña actual")
                return
            }
            scope.launch {
                deletingAccount = true
                errDeleteAccount = null
                val res = AppApiClient.deleteAccount(apiKey, cleanPw)
                deletingAccount = false
                if (res.ok) {
                    showDeleteAccountModal = false
                    onShowToast(mTr(res.data ?: "Cuenta eliminada permanentemente"))
                    onLogout()
                } else {
                    errDeleteAccount = mTr(res.errorMsg ?: "No se pudo eliminar la cuenta")
                }
            }
        }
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
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                    ProInputField(
                        value = deletePassTxt,
                        onValueChange = {
                            deletePassTxt = it.replace("\r", "").replace("\n", "")
                            if (errDeleteAccount != null) errDeleteAccount = null
                        },
                        placeholder = tr("Tu contraseña actual"),
                        label = tr("Confirma con tu contraseña"),
                        isPassword = !showDeletePass,
                        keyboardType = KeyboardType.Password,
                        autoCorrect = false,
                        imeAction = ImeAction.Done,
                        onDone = { submitDeleteAccount() },
                        palette = palette,
                        trailingContent = {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showDeletePass = !showDeletePass }
                                    .padding(2.dp)
                            ) {
                                MgVectorIcon(icon = if (showDeletePass) MgIconType.EYE_OFF else MgIconType.EYE, tint = palette.cyan, size = 15.dp)
                            }
                        }
                    )
                    errDeleteAccount?.let { Text(it, color = palette.red, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
                }
            },
            confirmButton = {
                Button(
                    onClick = { submitDeleteAccount() },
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

    if (showVerifyEmailModal && usuario.email.isNotBlank()) {
        EmailVerifyOtpDialog(
            palette = palette,
            apiKey = apiKey,
            email = usuario.email,
            onDismiss = { showVerifyEmailModal = false },
            onVerified = { onSaved() },
            onShowToast = onShowToast
        )
    }

    activeModule?.let { modType ->
        CuentaModuleHostDialog(
            module = modType,
            palette = palette,
            apiKey = apiKey,
            usuario = usuario,
            dashMiners = minerosList,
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

    val safeUser = usuario.username.ifEmpty { tr("Cuenta") }
    val avatarInitial = safeUser.firstOrNull()?.uppercaseChar()?.toString() ?: "U"
    val roleLabel = when {
        esAdminReal -> tr("Administrador")
        esTecnico -> tr("Técnico")
        else -> tr("Propietario")
    }
    val themeSummary = when (themeMode) {
        "auto" -> if (isLightTheme) tr("Auto (Claro)") else tr("Auto (Oscuro)")
        "light" -> tr("Claro")
        else -> tr("Oscuro")
    }
    val langSummary = if (langMode == "auto") "${tr("Auto")} (${MgI18n.resolveSystemLang(ctx).nativeName})" else activeLang.nativeName
    val tarifaSummary = remember(usuario.tarifaKwh) {
        String.format(Locale.US, "%.4f", usuario.tarifaKwh).trimEnd('0').trimEnd('.').ifEmpty { "0" }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 14.dp, end = 14.dp, top = topContentPadding, bottom = bottomContentPadding),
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

        if (showInlineHeader) {
            PageHeaderBanner(
                icon = MgIconType.USER,
                title = "@$safeUser",
                subtitle = usuario.email.ifBlank { roleLabel },
                badgeText = roleLabel,
                badgeColor = palette.cyan,
                palette = palette
            )
        }

        // 1. Tarjeta de Identidad y Perfil (Estilo Binance / Coinbase / Material 3)
        SectionCard(palette = palette) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(palette.blue.copy(alpha = 0.28f), palette.cyan.copy(alpha = 0.18f))
                            )
                        )
                        .border(1.2.dp, palette.cyan.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = avatarInitial,
                        color = palette.cyan,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "@$safeUser",
                        color = palette.textMain,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = usuario.email.ifBlank { tr("Sin correo electrónico vinculado") },
                        color = if (usuario.email.isNotBlank()) palette.textSec else palette.amber,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 2.dp)) {
                        StatusPillBadge(roleLabel, palette.cyan, showDot = false)
                        if (!esTecnico) {
                            StatusPillBadge(
                                text = if (usuario.totpActivo) tr("2FA Activa") else tr("2FA Inactiva"),
                                color = if (usuario.totpActivo) palette.green else palette.amber,
                                showDot = true
                            )
                        }
                    }
                }
            }
        }

        // 2. Datos de Acceso y Credenciales ("Quién eres")
        SectionCard(palette = palette) {
            Text(tr("CUENTA Y CREDENCIALES"), color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            if (esTecnico) {
                Text(
                    text = tr("Subcuenta de técnico operativo. Nombre, correo y eliminación son administrados por tu propietario."),
                    color = palette.textMuted,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp
                )
            } else {
                CuentaActionRow(
                    icon = MgIconType.USER,
                    tint = palette.cyan,
                    title = tr("Nombre de usuario"),
                    valueText = if (isSystemAdminAccount) "@$safeUser · ${tr("Protegido")}" else "@$safeUser",
                    palette = palette
                ) {
                    if (isSystemAdminAccount) {
                        onShowToast(mTr("La cuenta principal Admin está protegida contra cambios de nombre."))
                    } else {
                        editNameTxt = usuario.username
                        errEditName = null
                        showEditNameModal = true
                    }
                }

                CuentaActionRow(
                    icon = MgIconType.GLOBE,
                    tint = palette.green,
                    title = tr("Correo electrónico"),
                    valueText = usuario.email.ifBlank { tr("Agregar") },
                    valueColor = when {
                        usuario.email.isBlank() -> palette.amber
                        !usuario.emailVerificado && usuario.emailEnvioActivo -> palette.amber
                        else -> palette.textSec
                    },
                    palette = palette
                ) {
                    editEmailTxt = usuario.email
                    editEmailPassTxt = ""
                    showEditEmailPass = false
                    errEditEmail = null
                    showEditEmailModal = true
                }

                if (usuario.email.isNotBlank() && !usuario.emailVerificado && usuario.emailEnvioActivo) {
                    CuentaActionRow(
                        icon = MgIconType.SHIELD_CHECK,
                        tint = palette.amber,
                        title = tr("Verificar correo actual"),
                        valueText = tr("Opcional · 6 dígitos"),
                        valueColor = palette.amber,
                        palette = palette
                    ) {
                        showVerifyEmailModal = true
                    }
                }

                CuentaActionRow(
                    icon = MgIconType.LOCK,
                    tint = palette.blue,
                    title = tr("Contraseña"),
                    valueText = "••••••••",
                    palette = palette
                ) {
                    curPassTxt = ""; newPassTxt = ""; confPassTxt = ""
                    showPwdFields = false
                    errEditPass = null
                    showEditPassModal = true
                }

                CuentaActionRow(
                    icon = MgIconType.SHIELD_CHECK,
                    tint = palette.purple,
                    title = tr("Seguridad 2FA, API Key y Dispositivos"),
                    valueText = if (usuario.totpActivo) tr("2FA Activa") else tr("Configurar"),
                    valueColor = if (usuario.totpActivo) palette.green else palette.cyan,
                    palette = palette
                ) {
                    activeModule = CuentaModuleType.SEGURIDAD
                }
            }
        }

        // 3. Configuración de la App ("Cómo funciona la app" - acceso directo y por ⚙️ arriba)
        SectionCard(palette = palette) {
            Text(tr("CONFIGURACIÓN"), color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            CuentaModuleCardRow(
                icon = MgIconType.SETTINGS,
                tint = palette.cyan,
                title = tr("Configuración y Preferencias"),
                subtitle = if (!esTecnico) "$themeSummary · $langSummary · $$tarifaSummary/kWh" else "$themeSummary · $langSummary",
                palette = palette
            ) {
                onOpenConfiguracion()
            }
        }

        // 4. Gestión de Equipo (solo herramientas que NO están en los 8 iconos de Resumen)
        if (!esTecnico) {
            SectionCard(palette = palette) {
                Text(tr("ADMINISTRACIÓN"), color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                data class AccountModuleItem(val moduleType: CuentaModuleType, val tint: Color)
                val itemsNative = buildList {
                    add(AccountModuleItem(CuentaModuleType.TECNICOS, palette.amber))
                    add(AccountModuleItem(CuentaModuleType.FIRMWARE, palette.blue))
                    if (esAdminReal) {
                        add(AccountModuleItem(CuentaModuleType.ADMIN, palette.red))
                    }
                }
                itemsNative.forEach { mod ->
                    CuentaModuleCardRow(
                        icon = mod.moduleType.icon,
                        tint = mod.tint,
                        title = tr(mod.moduleType.title),
                        subtitle = tr(mod.moduleType.subtitle),
                        palette = palette
                    ) {
                        activeModule = mod.moduleType
                    }
                }
            }
        }

        // 5. Legal y Privacidad
        SectionCard(palette = palette) {
            Text(tr("LEGAL Y PRIVACIDAD"), color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            CuentaActionRow(
                icon = MgIconType.SHIELD_CHECK,
                tint = palette.cyan,
                title = tr("Política de Privacidad"),
                valueText = "",
                palette = palette
            ) {
                legalDocIsPrivacy = true
            }
            CuentaActionRow(
                icon = MgIconType.CHIP_SPEC,
                tint = palette.textSec,
                title = tr("Términos de Uso"),
                valueText = "",
                palette = palette
            ) {
                legalDocIsPrivacy = false
            }
        }

        // 6. Sesión y Eliminación de Cuenta (Zona de Peligro - Cumplimiento Google Play)
        OutlinedButton(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(tr("Cerrar sesión"), color = palette.red, fontWeight = FontWeight.Bold)
        }

        if (!esTecnico && !isSystemAdminAccount) {
            SectionCard(
                palette = palette,
                borderColor = palette.red.copy(alpha = 0.38f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.red.copy(alpha = 0.14f))
                            .border(1.dp, palette.red.copy(alpha = 0.35f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        MgVectorIcon(icon = MgIconType.TRASH, tint = palette.red, size = 16.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("Eliminar cuenta y datos"), color = palette.red, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = tr("Borrado permanente de tu usuario, granjas, ASICs e historial."),
                            color = palette.textMuted,
                            fontSize = 10.8.sp,
                            lineHeight = 14.sp
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        deletePassTxt = ""
                        showDeletePass = false
                        errDeleteAccount = null
                        showDeleteAccountModal = true
                    },
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                    shape = RoundedCornerShape(9.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, palette.red.copy(alpha = 0.45f))
                ) {
                    Text(tr("Eliminar mi cuenta permanentemente"), color = palette.red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CuentaActionRow(
    icon: MgIconType,
    tint: Color,
    title: String,
    valueText: String,
    palette: MgPalette,
    valueColor: Color = palette.textMuted,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(palette.well)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(9.dp))
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MgVectorIcon(icon = icon, tint = tint, size = 16.dp)
        Text(
            text = title,
            color = palette.textMain,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (valueText.isNotEmpty()) {
            Text(
                text = valueText,
                color = valueColor,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 145.dp)
            )
        }
        MgVectorIcon(icon = MgIconType.CHEVRON_RIGHT, tint = palette.cyan, size = 14.dp)
    }
}

@Composable
private fun CuentaModuleCardRow(
    icon: MgIconType,
    tint: Color,
    title: String,
    subtitle: String,
    palette: MgPalette,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.well)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(tint.copy(alpha = 0.14f))
                .border(1.dp, tint.copy(alpha = 0.30f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            MgVectorIcon(icon = icon, tint = tint, size = 15.dp)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.textMain, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = palette.textMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        MgVectorIcon(icon = MgIconType.CHEVRON_RIGHT, tint = palette.cyan, size = 15.dp)
    }
}

// MinerDetailNativeScreen movido a MinerDetailNativeScreen.kt para paridad 100% con la web móvil.
