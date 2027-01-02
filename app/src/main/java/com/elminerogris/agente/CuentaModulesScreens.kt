package com.elminerogris.agente

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class CuentaModuleType(val title: String, val subtitle: String, val icon: MgIconType) {
    SEGURIDAD("Seguridad y 2FA", "Contraseña, 2FA TOTP, API Key y dispositivos", MgIconType.LOCK),
    HOSTING("Enlaces de Hosting", "Enlaces de solo lectura y subcuentas cliente", MgIconType.EXTERNAL),
    RACKS("Racks y Posiciones", "Mapa físico interactivo de estantes ASIC", MgIconType.SERVER_RACKS),
    FIRMWARE("Firmware OTA", "Repositorio e instalación masiva remota", MgIconType.CHIP),
    TECNICOS("Técnicos y Permisos", "Subcuentas operativas con acceso limitado", MgIconType.USER),
    ADMIN("Panel Administrador", "Usuarios, planes, saldos y mantenimiento", MgIconType.SLIDERS)
}

private fun decodeBase64QrBitmap(rawB64: String?): ImageBitmap? {
    val clean = rawB64.orEmpty().substringAfter("base64,", rawB64.orEmpty()).trim()
    if (clean.isEmpty()) return null
    return try {
        val bytes = Base64.decode(clean, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

private fun jsonArrayToStrings(arr: JSONArray?): List<String> {
    if (arr == null) return emptyList()
    return buildList {
        for (i in 0 until arr.length()) {
            val s = arr.optString(i, "").trim()
            if (s.isNotEmpty()) add(s)
        }
    }
}

@Composable
internal fun ModuleTopBar(
    title: String,
    subtitle: String,
    icon: MgIconType,
    accent: Color,
    palette: MgPalette,
    onBack: () -> Unit,
    onRefresh: (() -> Unit)? = null,
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxWidth().background(palette.card)) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.well)
                .border(1.dp, palette.cyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                .clickable { onBack() },
            contentAlignment = Alignment.Center
        ) {
            MgVectorIcon(icon = MgIconType.BACK, tint = palette.cyan, size = 16.dp)
        }
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            MgVectorIcon(icon = icon, tint = accent, size = 15.dp)
        }
        Column(modifier = Modifier.weight(1f)) {
            AutoSizeSingleLineText(title, palette.textMain, maxFontSize = 14.5.sp, minFontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (subtitle.isNotEmpty()) {
                AutoSizeSingleLineText(subtitle, palette.textMuted, maxFontSize = 10.sp, minFontSize = 8.2.sp)
            }
        }
        if (trailingContent != null || onRefresh != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                trailingContent?.invoke(this)
                if (onRefresh != null) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .widthIn(min = 34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.well)
                            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                            .clickable { onRefresh() }
                            .padding(horizontal = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MgVectorIcon(icon = MgIconType.REFRESH, tint = palette.cyan, size = 15.dp)
                    }
                }
            }
        }
    }
    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))
    }
}

@Composable
private fun MultiAsicPickerDialog(
    title: String,
    miners: List<Triple<String, String, String>>, // ip, nombre, modelo
    initialSelectedIps: Set<String>,
    palette: MgPalette,
    confirmLabel: String = "",
    farmQuickFilters: List<Pair<String, Set<String>>> = emptyList(),
    disabledIps: Set<String> = emptySet(),
    onDisabledTap: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    val effConfirmLabel = confirmLabel.ifEmpty { tr("Confirmar selección") }
    var q by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(initialSelectedIps) }
    val filtered = remember(miners, q) {
        val ql = q.trim().lowercase()
        if (ql.isEmpty()) miners
        else miners.filter { (ip, nom, mod) ->
            ip.lowercase().contains(ql) || nom.lowercase().contains(ql) || mod.lowercase().contains(ql)
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.84f),
            shape = RoundedCornerShape(14.dp),
            color = palette.card
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, color = palette.textMain, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold)
                        Text(trf("%1\$d equipo(s) seleccionados", selected.size), color = palette.cyan, fontSize = 11.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                    }
                    MgCloseIconButton(palette = palette, onClick = onDismiss, size = 32.dp)
                }
                ProInputField(value = q, onValueChange = { q = it }, placeholder = tr("Buscar ASIC por nombre, IP o modelo..."), palette = palette)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val selectableFiltered = remember(filtered, disabledIps) {
                        filtered.map { it.first }.filter { it !in disabledIps }
                    }
                    FilterPill(trf("Seleccionar visibles (%1\$d)", selectableFiltered.size), false, palette, palette.cyan) {
                        selected = selected + selectableFiltered
                    }
                    farmQuickFilters.forEach { (fLabel, fIps) ->
                        val fOnline = remember(fIps, disabledIps) { fIps - disabledIps }
                        val allInFarm = fOnline.isNotEmpty() && fOnline.all { it in selected }
                        FilterPill("$fLabel (${fOnline.size})", allInFarm, palette, palette.green) {
                            selected = if (allInFarm) selected - fOnline else selected + fOnline
                        }
                    }
                    FilterPill(trf("Limpiar (%1\$d)", selected.size), false, palette, palette.red) {
                        selected = emptySet()
                    }
                }
                LazyColumn(
                    state = rememberLazyListState(),
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(palette.well).border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp)),
                    contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.first }) { (ip, nom, mod) ->
                        val isDisabled = ip in disabledIps
                        val isSel = !isDisabled && selected.contains(ip)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (isDisabled) 0.54f else 1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) palette.blue.copy(alpha = 0.16f) else palette.card)
                                .border(1.dp, if (isSel) palette.cyan else palette.borderSubtle, RoundedCornerShape(8.dp))
                                .clickable {
                                    if (isDisabled) {
                                        onDisabledTap?.invoke(ip)
                                    } else {
                                        selected = if (isSel) selected - ip else selected + ip
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = isSel,
                                onCheckedChange = {
                                    if (isDisabled) {
                                        onDisabledTap?.invoke(ip)
                                    } else {
                                        selected = if (isSel) selected - ip else selected + ip
                                    }
                                },
                                modifier = Modifier.size(20.dp),
                                colors = CheckboxDefaults.colors(
                                    checkedColor = palette.green,
                                    checkmarkColor = Color(0xFF042F2E),
                                    uncheckedColor = palette.textMuted.copy(alpha = 0.75f),
                                    disabledCheckedColor = palette.green.copy(alpha = 0.4f),
                                    disabledUncheckedColor = palette.textMuted.copy(alpha = 0.35f)
                                )
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(nom.ifBlank { ip }, color = palette.textMain, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                    if (isDisabled) {
                                        Text(
                                            text = tr("Sin conexión"),
                                            color = palette.amber,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(palette.amber.copy(alpha = 0.15f))
                                                .border(0.7.dp, palette.amber.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Text("$ip · $mod", color = palette.textMuted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Button(
                    onClick = { onConfirm(selected.toList()) },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                ) {
                    Text("$effConfirmLabel (${selected.size})", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun CuentaModuleHostDialog(
    module: CuentaModuleType,
    palette: MgPalette,
    apiKey: String,
    usuario: UsuarioInfo,
    dashMiners: List<MineroItem> = emptyList(),
    onDismiss: () -> Unit,
    onDashboardRefresh: () -> Unit,
    onCredentialsRotated: (newUsername: String?, newApiKey: String?) -> Unit,
    onOpenMinerByIp: (String) -> Unit,
    onEnterSupportMode: (targetUser: String, targetApiKey: String) -> Unit = { _, _ -> },
    onShowToast: (String) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = palette.bg) {
            when (module) {
                CuentaModuleType.SEGURIDAD -> Seguridad2FaModuleScreen(
                    palette = palette,
                    apiKey = apiKey,
                    usuario = usuario,
                    onBack = onDismiss,
                    onCredentialsRotated = { u, k ->
                        onCredentialsRotated(u, k)
                        onDashboardRefresh()
                    },
                    onShowToast = onShowToast
                )
                CuentaModuleType.HOSTING -> HostingLinksModuleScreen(
                    palette = palette,
                    apiKey = apiKey,
                    dashMiners = dashMiners,
                    onBack = onDismiss,
                    onShowToast = onShowToast
                )
                CuentaModuleType.RACKS -> RacksModuleScreen(
                    palette = palette,
                    apiKey = apiKey,
                    dashMiners = dashMiners,
                    onBack = onDismiss,
                    onOpenMinerByIp = { ip ->
                        onDismiss()
                        onOpenMinerByIp(ip)
                    },
                    onShowToast = onShowToast
                )
                CuentaModuleType.FIRMWARE -> FirmwareOtaModuleScreen(
                    palette = palette,
                    apiKey = apiKey,
                    onBack = onDismiss,
                    onShowToast = onShowToast
                )
                CuentaModuleType.TECNICOS -> TecnicosModuleScreen(
                    palette = palette,
                    apiKey = apiKey,
                    onBack = onDismiss,
                    onShowToast = onShowToast
                )
                CuentaModuleType.ADMIN -> AdminPanelModuleScreen(
                    palette = palette,
                    apiKey = apiKey,
                    onBack = onDismiss,
                    onDashboardRefresh = onDashboardRefresh,
                    onEnterSupportMode = { tUser, tKey ->
                        onDismiss()
                        onEnterSupportMode(tUser, tKey)
                    },
                    onShowToast = onShowToast
                )
            }
        }
    }
}

// ==================== 1. SEGURIDAD Y 2FA NATIVO ====================
@Composable
private fun Seguridad2FaModuleScreen(
    palette: MgPalette,
    apiKey: String,
    usuario: UsuarioInfo,
    onBack: () -> Unit,
    onCredentialsRotated: (String?, String?) -> Unit,
    onShowToast: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var activeKey by remember(apiKey) { mutableStateOf(apiKey) }
    var loading by remember { mutableStateOf(true) }
    var secData by remember { mutableStateOf<JSONObject?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    var actPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confPass by remember { mutableStateOf("") }
    var busyPass by remember { mutableStateOf(false) }

    var newUsername by remember(usuario.username) { mutableStateOf(usuario.username) }
    var busyUser by remember { mutableStateOf(false) }

    var totpModalPayload by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) } // secret, qrB64, isActivating
    var totpCodeInput by remember { mutableStateOf("") }
    var busy2fa by remember { mutableStateOf(false) }

    var confirmRegenKey by remember { mutableStateOf(false) }
    var confirmRevokeAll by remember { mutableStateOf(false) }

    LaunchedEffect(activeKey, reloadNonce) {
        loading = true
        val res = AppApiClient.fetchSeguridad(activeKey)
        loading = false
        if (res.ok) secData = res.data
        else if (res.errorMsg != null) onShowToast(res.errorMsg)
    }

    val totpActive = secData?.optBoolean("totp_activo", usuario.totpActivo) ?: usuario.totpActivo
    val dispList = remember(secData) {
        val arr = secData?.optJSONArray("dispositivos") ?: JSONArray()
        List(arr.length()) { arr.optJSONObject(it) ?: JSONObject() }
    }
    val curUserDisplay = secData?.optString("username")?.ifBlank { usuario.username } ?: usuario.username

    if (confirmRegenKey) {
        AlertDialog(
            onDismissRequest = { confirmRegenKey = false },
            containerColor = palette.card,
            title = { Text(tr("Regenerar API Key"), color = palette.amber, fontWeight = FontWeight.Bold) },
            text = { Text(tr("La clave anterior dejará de funcionar en agentes externos o scripts. Esta sesión en tu teléfono se actualizará automáticamente."), color = palette.textSec, fontSize = 12.5.sp) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRegenKey = false
                    scope.launch {
                        val res = AppApiClient.postSeguridadAction(activeKey, JSONObject().put("accion", "regenerar_key"))
                        if (res.ok && res.data != null) {
                            val nk = res.data.optString("api_key", "")
                            if (nk.isNotEmpty()) {
                                activeKey = nk
                                onCredentialsRotated(null, nk)
                            }
                            onShowToast(res.data.optString("msg", mTr("API Key actualizada")))
                            reloadNonce++
                        } else {
                            onShowToast(res.errorMsg ?: mTr("Error regenerando API Key"))
                        }
                    }
                }) { Text(tr("Regenerar"), color = palette.amber, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRegenKey = false }) { Text(tr("Cancelar"), color = palette.textMuted) }
            }
        )
    }

    if (confirmRevokeAll) {
        AlertDialog(
            onDismissRequest = { confirmRevokeAll = false },
            containerColor = palette.card,
            title = { Text(tr("Revocar dispositivos"), color = palette.red, fontWeight = FontWeight.Bold) },
            text = { Text(tr("Se cerrará la confianza de todos los navegadores y equipos vinculados."), color = palette.textSec, fontSize = 12.5.sp) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRevokeAll = false
                    scope.launch {
                        val res = AppApiClient.postSeguridadAction(activeKey, JSONObject().put("accion", "revocar_todos_dispositivos"))
                        onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Revocados")) else (res.errorMsg ?: mTr("Error")))
                        if (res.ok) reloadNonce++
                    }
                }) { Text(tr("Revocar todos"), color = palette.red, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRevokeAll = false }) { Text(tr("Cancelar"), color = palette.textMuted) }
            }
        )
    }

    totpModalPayload?.let { (secCode, qrB64, isActivating) ->
        val qrBmp = remember(qrB64) { decodeBase64QrBitmap(qrB64) }
        AlertDialog(
            onDismissRequest = { if (!busy2fa) totpModalPayload = null },
            containerColor = palette.card,
            title = {
                Text(
                    if (isActivating) tr("Configurar Autenticador 2FA") else tr("Desactivar o Ver 2FA"),
                    color = palette.textMain,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (qrBmp != null) {
                        Image(
                            bitmap = qrBmp,
                            contentDescription = "QR 2FA",
                            modifier = Modifier.size(160.dp).clip(RoundedCornerShape(10.dp)).background(Color.White).padding(8.dp)
                        )
                    }
                    Text(tr("Escanea en Google Authenticator / Authy o copia la clave manual:"), color = palette.textSec, fontSize = 11.5.sp, textAlign = TextAlign.Center)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.well)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                            .clickable {
                                clipboard.setText(AnnotatedString(secCode))
                                onShowToast(mTr("Clave secreta 2FA copiada"))
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(secCode, color = palette.cyan, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        MgVectorIcon(icon = MgIconType.COPY, tint = palette.cyan, size = 14.dp)
                    }
                    ProInputField(
                        value = totpCodeInput,
                        onValueChange = { totpCodeInput = it.filter { c -> c.isDigit() }.take(6) },
                        placeholder = tr("Código de 6 dígitos"),
                        label = if (isActivating) tr("Confirma código 2FA") else tr("Código 2FA para desactivar"),
                        keyboardType = KeyboardType.Number,
                        palette = palette
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy2fa,
                    onClick = {
                        if (totpCodeInput.length != 6) {
                            onShowToast(mTr("Ingresa los 6 dígitos del autenticador"))
                            return@Button
                        }
                        scope.launch {
                            busy2fa = true
                            val acc = if (isActivating) "2fa_confirmar" else "2fa_desactivar"
                            val res = AppApiClient.postSeguridadAction(activeKey, JSONObject().put("accion", acc).put("codigo", totpCodeInput))
                            busy2fa = false
                            onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Actualizado")) else (res.errorMsg ?: mTr("Código incorrecto")))
                            if (res.ok) {
                                totpModalPayload = null
                                totpCodeInput = ""
                                reloadNonce++
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (isActivating) palette.green else palette.red)
                ) {
                    Text(if (busy2fa) "..." else if (isActivating) tr("Activar 2FA") else tr("Desactivar 2FA"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(enabled = !busy2fa, onClick = { totpModalPayload = null }) { Text(tr("Cerrar"), color = palette.textMuted) }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = tr("Seguridad y 2FA"),
            subtitle = trf("@%1\$s · Protección de cuenta", curUserDisplay),
            icon = MgIconType.LOCK,
            accent = palette.purple,
            palette = palette,
            onBack = onBack,
            onRefresh = { reloadNonce++ }
        )
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "sec_2fa") {
                SectionCard(palette, borderColor = if (totpActive) palette.green.copy(alpha = 0.45f) else palette.amber.copy(alpha = 0.45f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MgVectorIcon(icon = MgIconType.SHIELD_CHECK, tint = if (totpActive) palette.green else palette.amber, size = 18.dp)
                            Text(tr("AUTENTICACIÓN 2FA (TOTP)"), color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        StatusPillBadge(if (totpActive) tr("Activa") else tr("Inactiva"), if (totpActive) palette.green else palette.amber)
                    }
                    Text(
                        text = if (totpActive) tr("Tu cuenta exige código TOTP dinámico en inicios sensibles.")
                        else tr("Protege tu granja ante accesos no autorizados activando verificación en 2 pasos."),
                        color = palette.textSec,
                        fontSize = 11.5.sp
                    )
                    Button(
                        enabled = !loading && !busy2fa,
                        onClick = {
                            scope.launch {
                                busy2fa = true
                                val acc = if (totpActive) "2fa_ver" else "2fa_iniciar"
                                val res = AppApiClient.postSeguridadAction(activeKey, JSONObject().put("accion", acc))
                                busy2fa = false
                                if (res.ok && res.data != null) {
                                    totpCodeInput = ""
                                    totpModalPayload = Triple(
                                        res.data.optString("secret", ""),
                                        res.data.optString("qr_b64", ""),
                                        !totpActive
                                    )
                                } else {
                                    onShowToast(res.errorMsg ?: mTr("Error cargando 2FA"))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        shape = RoundedCornerShape(9.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = if (totpActive) palette.wellDeep else palette.green)
                    ) {
                        Text(
                            text = if (totpActive) tr("Ver QR / Desactivar 2FA") else tr("Activar Autenticación 2FA"),
                            color = if (totpActive) palette.cyan else Color(0xFF042F2E),
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            item(key = "sec_pass") {
                SectionCard(palette) {
                    Text(tr("CAMBIAR CONTRASEÑA"), color = palette.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    ProInputField(value = actPass, onValueChange = { actPass = it }, placeholder = tr("Tu clave actual"), label = tr("Contraseña actual"), isPassword = true, palette = palette)
                    ProInputField(value = newPass, onValueChange = { newPass = it }, placeholder = tr("Mínimo 6 caracteres"), label = tr("Nueva contraseña"), isPassword = true, palette = palette)
                    ProInputField(value = confPass, onValueChange = { confPass = it }, placeholder = tr("Repite la nueva contraseña"), label = tr("Confirmar nueva contraseña"), isPassword = true, palette = palette)
                    Button(
                        enabled = !busyPass,
                        onClick = {
                            if (actPass.isEmpty() || newPass.length < 6 || newPass != confPass) {
                                onShowToast(mTr("Verifica tu clave actual y que las nuevas coincidan (min. 6)"))
                                return@Button
                            }
                            scope.launch {
                                busyPass = true
                                val res = AppApiClient.postSeguridadAction(
                                    activeKey,
                                    JSONObject().put("accion", "cambiar_password").put("actual_pass", actPass).put("nueva_pass", newPass).put("confirm_pass", confPass)
                                )
                                busyPass = false
                                onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Contraseña cambiada")) else (res.errorMsg ?: mTr("Error")))
                                if (res.ok) {
                                    actPass = ""; newPass = ""; confPass = ""
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        shape = RoundedCornerShape(9.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                    ) {
                        Text(if (busyPass) tr("Guardando...") else tr("Actualizar Contraseña"), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            item(key = "sec_apikey") {
                SectionCard(palette) {
                    Text(tr("API KEY & IDENTIDAD"), color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    val ak = secData?.optString("api_key")?.ifBlank { activeKey } ?: activeKey
                    val akMask = secData?.optString("api_key_masked")?.ifBlank { "${ak.take(6)}••••${ak.takeLast(4)}" } ?: "••••••••"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(palette.well)
                            .clickable {
                                clipboard.setText(AnnotatedString(ak))
                                onShowToast(mTr("API Key copiada"))
                            }
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("Clave Privada API"), color = palette.textMuted, fontSize = 10.sp)
                            Text(akMask, color = palette.cyan, fontSize = 12.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        }
                        MgVectorIcon(icon = MgIconType.COPY, tint = palette.cyan, size = 15.dp)
                    }
                    OutlinedButton(
                        onClick = { confirmRegenKey = true },
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        Text(tr("Regenerar API Key"), color = palette.amber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    if (!curUserDisplay.equals("Admin", ignoreCase = true)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                            ProInputField(
                                modifier = Modifier.weight(1f),
                                value = newUsername,
                                onValueChange = { newUsername = it },
                                placeholder = tr("Usuario"),
                                label = tr("Nombre de usuario"),
                                palette = palette
                            )
                            Button(
                                enabled = !busyUser,
                                onClick = {
                                    scope.launch {
                                        busyUser = true
                                        val res = AppApiClient.postSeguridadAction(activeKey, JSONObject().put("accion", "cambiar_username").put("nuevo_username", newUsername.trim()))
                                        busyUser = false
                                        if (res.ok && res.data != null) {
                                            val nu = res.data.optString("username", newUsername.trim())
                                            onCredentialsRotated(nu, null)
                                            onShowToast(res.data.optString("msg", mTr("Usuario actualizado")))
                                            reloadNonce++
                                        } else {
                                            onShowToast(res.errorMsg ?: mTr("Error"))
                                        }
                                    }
                                },
                                modifier = Modifier.height(42.dp),
                                shape = RoundedCornerShape(9.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                            ) {
                                Text(if (busyUser) "..." else tr("Guardar"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            item(key = "sec_devices") {
                SectionCard(palette) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(trf("DISPOSITIVOS DE CONFIANZA (%1\$d)", dispList.size), color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        if (dispList.isNotEmpty()) {
                            Text(tr("Revocar todos"), color = palette.red, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { confirmRevokeAll = true })
                        }
                    }
                    if (dispList.isEmpty()) {
                        Text(tr("No hay dispositivos web guardados como confiables."), color = palette.textMuted, fontSize = 12.sp)
                    } else {
                        dispList.forEach { d ->
                            val dId = d.optInt("id", 0)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(palette.well)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(9.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(d.optString("dispositivo", tr("Dispositivo")), color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text("${d.optString("ip")} · ${d.optString("ubicacion")}", color = palette.textMuted, fontSize = 10.5.sp)
                                    Text(trf("Expira: %1\$s", d.optString("expira_en").take(10)), color = palette.cyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                                IconButton(onClick = {
                                    scope.launch {
                                        val res = AppApiClient.postSeguridadAction(activeKey, JSONObject().put("accion", "revocar_dispositivo").put("id", dId))
                                        onShowToast(if (res.ok) mTr("Dispositivo revocado") else (res.errorMsg ?: mTr("Error")))
                                        if (res.ok) reloadNonce++
                                    }
                                }) {
                                    MgVectorIcon(icon = MgIconType.TRASH, tint = palette.red, size = 16.dp)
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
fun HostingFullScreen(
    palette: MgPalette,
    apiKey: String,
    dashMiners: List<MineroItem>,
    onBack: () -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onOpenPlanes: (() -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize(), color = palette.bg) {
        HostingLinksModuleScreen(
            palette = palette,
            apiKey = apiKey,
            dashMiners = dashMiners,
            onBack = onBack,
            onRequireAuth = onRequireAuth,
            onOpenPlanes = onOpenPlanes,
            onShowToast = onShowToast
        )
    }
}

@Composable
fun RacksFullScreen(
    palette: MgPalette,
    apiKey: String,
    dashMiners: List<MineroItem>,
    onBack: () -> Unit,
    onOpenMinerByIp: (String) -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onOpenPlanes: (() -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize(), color = palette.bg) {
        RacksModuleScreen(
            palette = palette,
            apiKey = apiKey,
            dashMiners = dashMiners,
            onBack = onBack,
            onOpenMinerByIp = onOpenMinerByIp,
            onRequireAuth = onRequireAuth,
            onOpenPlanes = onOpenPlanes,
            onShowToast = onShowToast
        )
    }
}

// ==================== 2. ENLACES DE HOSTING Y CLIENTES NATIVO ====================
@Composable
private fun HostingLinksModuleScreen(
    palette: MgPalette,
    apiKey: String,
    dashMiners: List<MineroItem> = emptyList(),
    onBack: () -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onOpenPlanes: (() -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val isGuest = apiKey.isEmpty()
    var subTab by remember { mutableIntStateOf(0) } // 0=Enlaces públicos, 1=Clientes login
    var loading by remember { mutableStateOf(true) }
    var dataJson by remember { mutableStateOf<JSONObject?>(null) }
    var nonce by remember { mutableIntStateOf(0) }
    var showGuide by remember { mutableStateOf(false) }

    // Crear enlace público
    var showCreateLink by remember { mutableStateOf(false) }
    var linkTitle by remember { mutableStateOf("") }
    var linkIps by remember { mutableStateOf<List<String>>(emptyList()) }
    var showPickLinkMiners by remember { mutableStateOf(false) }

    // Crear cuenta cliente
    var showCreateClient by remember { mutableStateOf(false) }
    var cliUser by remember { mutableStateOf("") }
    var cliPass by remember { mutableStateOf("") }
    var cliDisplay by remember { mutableStateOf("") }
    var cliEmail by remember { mutableStateOf("") }
    var cliIps by remember { mutableStateOf<List<String>>(emptyList()) }
    var permLogs by remember { mutableStateOf(false) }
    var permRestart by remember { mutableStateOf(false) }
    var permPools by remember { mutableStateOf(false) }
    var permLed by remember { mutableStateOf(true) }
    var clientPresetIdx by remember { mutableIntStateOf(0) }
    var showPickClientMiners by remember { mutableStateOf(false) }
    var hostProGateMsg by remember { mutableStateOf<String?>(null) }

    val esProHosting = isGuest || (dataJson?.optBoolean("es_pro_avanzado", true) ?: true)

    hostProGateMsg?.let { gateMsg ->
        AlertDialog(
            onDismissRequest = { hostProGateMsg = null },
            containerColor = palette.card,
            title = { Text(tr("Función de Nivel Pro"), color = palette.gold, fontWeight = FontWeight.ExtraBold) },
            text = { Text(gateMsg, color = palette.textSec, fontSize = 13.sp, lineHeight = 18.sp) },
            confirmButton = {
                if (onOpenPlanes != null) {
                    TextButton(onClick = { hostProGateMsg = null; onOpenPlanes() }) {
                        Text(tr("Ver Nivel Pro"), color = palette.gold, fontWeight = FontWeight.ExtraBold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { hostProGateMsg = null }) {
                    Text(tr("Cerrar"), color = palette.textMuted)
                }
            }
        )
    }

    LaunchedEffect(apiKey, nonce) {
        if (isGuest) {
            dataJson = DemoFleetData.demoHostingJson(dashMiners)
            loading = false
            return@LaunchedEffect
        }
        loading = true
        val res = AppApiClient.fetchHosting(apiKey)
        loading = false
        if (res.ok) dataJson = res.data else if (res.errorMsg != null) onShowToast(res.errorMsg)
    }

    val minersAvailable = remember(dataJson) {
        val arr = dataJson?.optJSONArray("mineros") ?: JSONArray()
        List(arr.length()) {
            val o = arr.optJSONObject(it) ?: JSONObject()
            Triple(o.optString("ip"), o.optString("nombre"), o.optString("modelo"))
        }
    }
    val farmQuickFilters = remember(dashMiners, minersAvailable) {
        val availSet = minersAvailable.map { it.first }.toSet()
        dashMiners
            .filter { it.ip in availSet && it.granjaNombre.isNotBlank() }
            .groupBy { it.granjaNombre }
            .map { (gName, list) -> gName to list.map { it.ip }.toSet() }
    }
    val enlacesList = remember(dataJson) {
        val arr = dataJson?.optJSONArray("enlaces") ?: JSONArray()
        List(arr.length()) { arr.optJSONObject(it) ?: JSONObject() }
    }
    val cuentasList = remember(dataJson) {
        val arr = dataJson?.optJSONArray("cuentas") ?: JSONArray()
        List(arr.length()) { arr.optJSONObject(it) ?: JSONObject() }
    }
    val sharedAsicIpsCount = remember(enlacesList, cuentasList) {
        val uIps = mutableSetOf<String>()
        enlacesList.forEach { e ->
            val arr = e.optJSONArray("ips")
            if (arr != null) for (i in 0 until arr.length()) uIps.add(arr.optString(i))
        }
        cuentasList.forEach { c ->
            val arr = c.optJSONArray("ips")
            if (arr != null) for (i in 0 until arr.length()) uIps.add(arr.optString(i))
        }
        uIps.size
    }

    if (showPickLinkMiners) {
        MultiAsicPickerDialog(
            title = tr("ASICs para Enlace Público"),
            miners = minersAvailable,
            initialSelectedIps = linkIps.toSet(),
            palette = palette,
            farmQuickFilters = farmQuickFilters,
            onDismiss = { showPickLinkMiners = false },
            onConfirm = { picked ->
                linkIps = picked
                showPickLinkMiners = false
            }
        )
    }

    if (showPickClientMiners) {
        MultiAsicPickerDialog(
            title = tr("ASICs del Cliente Hosting"),
            miners = minersAvailable,
            initialSelectedIps = cliIps.toSet(),
            palette = palette,
            farmQuickFilters = farmQuickFilters,
            onDismiss = { showPickClientMiners = false },
            onConfirm = { picked ->
                cliIps = picked
                showPickClientMiners = false
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = tr("Enlaces de Hosting"),
            subtitle = tr("Solo lectura pública & cuentas cliente"),
            icon = MgIconType.EXTERNAL,
            accent = palette.green,
            palette = palette,
            onBack = onBack,
            onRefresh = { nonce++ }
        )

        // Resumen rápido + Guía para principiantes (Onboarding & Aversión a la pérdida)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!esProHosting) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.gold.copy(alpha = 0.12f))
                        .border(1.dp, palette.gold.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable { onOpenPlanes?.invoke() }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("★ Vista Previa Hosting (Pro)"), color = palette.gold, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = if (BuildConfig.ES_GOOGLE_PLAY) tr("Crear enlaces públicos y cuentas cliente requiere nivel Pro.") else tr("Disponible en Prueba Pro (7d) y Plan Pro (~\$0.22/día)."),
                            color = palette.textSec,
                            fontSize = 10.sp
                        )
                    }
                    if (onOpenPlanes != null) {
                        Text(
                            text = tr("Ver Pro"),
                            color = Color(0xFF05070C),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(palette.gold).padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.card)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                    .padding(vertical = 8.dp, horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${enlacesList.size}", color = palette.green, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                    Text(tr("Enlaces"), color = palette.textMuted, fontSize = 9.5.sp)
                }
                Box(modifier = Modifier.width(1.dp).height(24.dp).background(palette.borderSubtle))
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${cuentasList.size}", color = palette.cyan, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                    Text(tr("Clientes"), color = palette.textMuted, fontSize = 9.5.sp)
                }
                Box(modifier = Modifier.width(1.dp).height(24.dp).background(palette.borderSubtle))
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$sharedAsicIpsCount", color = palette.blue, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                    Text(tr("ASICs compartidos"), color = palette.textMuted, fontSize = 9.5.sp)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (showGuide) palette.blue.copy(alpha = 0.2f) else palette.well)
                        .border(1.dp, if (showGuide) palette.cyan else palette.borderSubtle, RoundedCornerShape(8.dp))
                        .clickable { showGuide = !showGuide }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(if (showGuide) tr("Ocultar guía") else tr("? Guía"), color = palette.cyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (showGuide) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.green.copy(alpha = 0.08f))
                        .border(1.dp, palette.green.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    MgVectorIcon(icon = MgIconType.SHIELD_CHECK, tint = palette.green, size = 16.dp)
                    Text(
                        text = tr("1. Selecciona solo los ASICs del cliente o inversionista. 2. Comparte un Enlace de Solo Lectura (sin clave, ideal WhatsApp) o créale una Cuenta Cliente con permisos limitados. Tus demás equipos y Pools quedan 100% ocultos."),
                        color = palette.textSec,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.card)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(0 to trf("Enlaces (%1\$d)", enlacesList.size), 1 to trf("Clientes (%1\$d)", cuentasList.size)).forEach { (idxT, lblT) ->
                val act = subTab == idxT
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (act) palette.blue else Color.Transparent)
                        .clickable { subTab = idxT }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(lblT, color = if (act) Color.White else palette.textMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (subTab == 0) {
                item(key = "host_new_link") {
                    SectionCard(palette) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showCreateLink = !showCreateLink },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tr("+ Nuevo Enlace de Solo Lectura"), color = palette.green, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            MgVectorIcon(icon = if (showCreateLink) MgIconType.CHEVRON_UP else MgIconType.CHEVRON_DOWN, tint = palette.green, size = 15.dp)
                        }
                        if (showCreateLink) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(tr("Inversionista"), tr("Socio"), tr("Cliente VIP"), tr("Auditoría")).forEach { presetNom ->
                                    FilterPill(presetNom, linkTitle == presetNom, palette, palette.green) { linkTitle = presetNom }
                                }
                            }
                            ProInputField(value = linkTitle, onValueChange = { linkTitle = it }, placeholder = tr("Ej: Cliente Inversionista A"), label = tr("Título del enlace"), palette = palette)
                            OutlinedButton(
                                onClick = { showPickLinkMiners = true },
                                modifier = Modifier.fillMaxWidth().height(40.dp),
                                shape = RoundedCornerShape(9.dp)
                            ) {
                                Text(trf("Seleccionar ASICs (%1\$d elegidos)", linkIps.size), color = palette.cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                text = tr("🔒 Seguro: quien abra este link solo verá el estado en vivo; no puede reiniciar ni cambiar pools."),
                                color = palette.textMuted,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp
                            )
                            Button(
                                onClick = {
                                    if (isGuest) {
                                        onRequireAuth?.invoke(mTr("Inicia sesión o crea tu cuenta para generar enlaces de hosting reales."))
                                        return@Button
                                    }
                                    if (linkIps.isEmpty()) {
                                        onShowToast(mTr("Selecciona al menos un ASIC"))
                                        return@Button
                                    }
                                    scope.launch {
                                        val arr = JSONArray().apply { linkIps.forEach { put(it) } }
                                        val res = AppApiClient.postHostingAction(
                                            apiKey,
                                            JSONObject().put("accion", "crear_enlace").put("titulo", linkTitle.ifBlank { "Cliente Hosting" }).put("ips", arr)
                                        )
                                        if (res.requiresPro) {
                                            hostProGateMsg = res.errorMsg ?: mTr("Crear enlaces de Hosting requiere Nivel Pro.")
                                        } else {
                                            onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Enlace creado")) else (res.errorMsg ?: mTr("Error")))
                                        }
                                        if (res.ok) {
                                            linkTitle = ""; linkIps = emptyList(); showCreateLink = false; nonce++
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(42.dp),
                                shape = RoundedCornerShape(9.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.green)
                            ) {
                                Text(tr("Generar Enlace Compartible"), color = Color(0xFF042F2E), fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
                if (enlacesList.isEmpty() && !loading) {
                    item(key = "host_links_empty") {
                        SectionCard(palette) {
                            Text(tr("Aún no creaste enlaces públicos de solo lectura."), color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(tr("Crea tu primer enlace arriba para que tu cliente o inversor vea el rendimiento real de sus ASICs 24/7 sin pedirte capturas."), color = palette.textMuted, fontSize = 11.5.sp, lineHeight = 16.sp)
                        }
                    }
                } else {
                    items(enlacesList, key = { "hl_${it.optInt("id")}" }) { e ->
                        val url = e.optString("url")
                        val tituloE = e.optString("titulo")
                        val ipsCnt = e.optJSONArray("ips")?.length() ?: 0
                        SectionCard(palette) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tituloE, color = palette.textMain, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("$ipsCnt ASICs · ${e.optString("fecha_creacion").take(10)}", color = palette.textMuted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                                }
                                StatusPillBadge(tr("Solo lectura"), palette.green)
                            }
                            Text(url, color = palette.cyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(url))
                                        onShowToast(mTr("Enlace copiado"))
                                    },
                                    modifier = Modifier.weight(0.85f).height(36.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp)
                                ) { Text(tr("Copiar"), color = palette.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = {
                                        val inviteTxt = mTrf("Monitoreo en vivo (%1\$s · %2\$d ASICs): %3\$s", tituloE, ipsCnt, url)
                                        val s = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, tituloE)
                                            putExtra(Intent.EXTRA_TEXT, inviteTxt)
                                        }
                                        ctx.startActivity(Intent.createChooser(s, mTr("Compartir enlace de hosting")))
                                    },
                                    modifier = Modifier.weight(1.15f).height(36.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp)
                                ) { Text(tr("Enviar Invitación"), color = palette.green, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                                IconButton(onClick = {
                                    if (isGuest) {
                                        onRequireAuth?.invoke(mTr("Inicia sesión para revocar enlaces de hosting."))
                                        return@IconButton
                                    }
                                    scope.launch {
                                        val res = AppApiClient.postHostingAction(apiKey, JSONObject().put("accion", "eliminar_enlace").put("enlace_id", e.optInt("id")))
                                        onShowToast(if (res.ok) mTr("Enlace revocado") else (res.errorMsg ?: mTr("Error")))
                                        if (res.ok) nonce++
                                    }
                                }) { MgVectorIcon(icon = MgIconType.TRASH, tint = palette.red, size = 16.dp) }
                            }
                        }
                    }
                }
            } else {
                item(key = "host_new_client") {
                    SectionCard(palette) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showCreateClient = !showCreateClient },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tr("+ Crear Cuenta de Cliente Hosting"), color = palette.cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            MgVectorIcon(icon = if (showCreateClient) MgIconType.CHEVRON_UP else MgIconType.CHEVRON_DOWN, tint = palette.cyan, size = 15.dp)
                        }
                        if (showCreateClient) {
                            ProInputField(value = cliUser, onValueChange = { cliUser = it }, placeholder = tr("cliente_vip"), label = tr("Usuario de acceso"), palette = palette)
                            ProInputField(value = cliPass, onValueChange = { cliPass = it }, placeholder = tr("Mín. 6 caracteres"), label = tr("Contraseña"), isPassword = true, palette = palette)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProInputField(modifier = Modifier.weight(1f), value = cliDisplay, onValueChange = { cliDisplay = it }, placeholder = tr("Nombre visible"), label = tr("Cliente"), palette = palette)
                                ProInputField(modifier = Modifier.weight(1f), value = cliEmail, onValueChange = { cliEmail = it }, placeholder = tr("correo@"), label = tr("Correo (opcional)"), palette = palette)
                            }
                            OutlinedButton(
                                onClick = { showPickClientMiners = true },
                                modifier = Modifier.fillMaxWidth().height(40.dp),
                                shape = RoundedCornerShape(9.dp)
                            ) {
                                Text(trf("Asignar ASICs (%1\$d elegidos)", cliIps.size), color = palette.cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            // Plantillas de permisos rápidas (Psicología anti-parálisis para novatos)
                            Text(tr("PERFIL DE PERMISOS RÁPIDO"), color = palette.textMuted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterPill(tr("Solo Ver + LED"), clientPresetIdx == 0, palette, palette.green) {
                                    clientPresetIdx = 0; permLed = true; permRestart = false; permLogs = false; permPools = false
                                }
                                FilterPill(tr("Operador Básico"), clientPresetIdx == 1, palette, palette.cyan) {
                                    clientPresetIdx = 1; permLed = true; permRestart = true; permLogs = true; permPools = false
                                }
                                FilterPill(tr("Socio Pools"), clientPresetIdx == 2, palette, palette.gold) {
                                    clientPresetIdx = 2; permLed = true; permRestart = true; permLogs = true; permPools = true
                                }
                            }
                            ProSwitchRow(tr("Permitir encender LED"), checked = permLed, palette = palette) { permLed = it; clientPresetIdx = -1 }
                            ProSwitchRow(tr("Permitir reiniciar ASICs"), checked = permRestart, palette = palette) { permRestart = it; clientPresetIdx = -1 }
                            ProSwitchRow(tr("Permitir ver registros"), checked = permLogs, palette = palette) { permLogs = it; clientPresetIdx = -1 }
                            ProSwitchRow(tr("Permitir cambiar Pools"), checked = permPools, palette = palette) { permPools = it; clientPresetIdx = -1 }
                            Button(
                                onClick = {
                                    if (isGuest) {
                                        onRequireAuth?.invoke(mTr("Inicia sesión para crear cuentas de clientes de hosting."))
                                        return@Button
                                    }
                                    if (cliUser.length < 3 || cliPass.length < 6 || cliIps.isEmpty()) {
                                        onShowToast(mTr("Completa usuario (>=3), clave (>=6) y selecciona ASICs"))
                                        return@Button
                                    }
                                    scope.launch {
                                        val arr = JSONArray().apply { cliIps.forEach { put(it) } }
                                        val pObj = JSONObject().put("ver_logs", permLogs).put("reiniciar", permRestart).put("cambiar_pools", permPools).put("blink_led", permLed)
                                        val res = AppApiClient.postHostingAction(
                                            apiKey,
                                            JSONObject().put("accion", "crear_cuenta").put("username", cliUser.trim()).put("password", cliPass)
                                                .put("nombre_display", cliDisplay.ifBlank { cliUser }).put("email", cliEmail).put("ips", arr).put("permisos", pObj)
                                        )
                                        if (res.requiresPro) {
                                            hostProGateMsg = res.errorMsg ?: mTr("Crear cuentas cliente de Hosting requiere Nivel Pro.")
                                        } else {
                                            onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Cuenta creada")) else (res.errorMsg ?: mTr("Error")))
                                        }
                                        if (res.ok) {
                                            cliUser = ""; cliPass = ""; cliDisplay = ""; cliEmail = ""; cliIps = emptyList(); showCreateClient = false; nonce++
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(42.dp),
                                shape = RoundedCornerShape(9.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                            ) { Text(tr("Crear Cuenta Hosting"), color = Color.White, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
                if (cuentasList.isEmpty() && !loading) {
                    item(key = "host_clients_empty") {
                        SectionCard(palette) {
                            Text(tr("No hay cuentas de clientes creadas aún."), color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(tr("Ideal si alojas máquinas de terceros: cada cliente inicia sesión con su usuario y ve únicamente los ASICs asignados."), color = palette.textMuted, fontSize = 11.5.sp, lineHeight = 16.sp)
                        }
                    }
                } else {
                    items(cuentasList, key = { "hc_${it.optInt("id")}" }) { c ->
                        val cid = c.optInt("id")
                        val act = c.optBoolean("activo", true)
                        val ipsC = c.optJSONArray("ips")?.length() ?: 0
                        val perms = c.optJSONObject("permisos") ?: JSONObject()
                        val permsLabel = buildList {
                            add(mTr("Estado"))
                            if (perms.optBoolean("blink_led")) add("LED")
                            if (perms.optBoolean("reiniciar")) add(mTr("Reiniciar"))
                            if (perms.optBoolean("cambiar_pools")) add("Pools")
                            if (perms.optBoolean("ver_logs")) add(mTr("Registros"))
                        }.joinToString(" · ")
                        SectionCard(palette) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${c.optString("nombre_display")} (@${c.optString("username")})", color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("$ipsC ASICs · $permsLabel", color = palette.textMuted, fontSize = 10.5.sp)
                                }
                                StatusPillBadge(if (act) tr("Activa") else tr("Suspendida"), if (act) palette.green else palette.red)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        if (isGuest) {
                                            onRequireAuth?.invoke(mTr("Inicia sesión para administrar cuentas de clientes."))
                                            return@OutlinedButton
                                        }
                                        scope.launch {
                                            val res = AppApiClient.postHostingAction(apiKey, JSONObject().put("accion", "toggle_cuenta").put("cuenta_id", cid))
                                            onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Actualizada")) else (res.errorMsg ?: mTr("Error")))
                                            if (res.ok) nonce++
                                        }
                                    },
                                    modifier = Modifier.weight(1f).height(36.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) { Text(if (act) tr("Suspender") else tr("Reactivar"), color = palette.amber, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = {
                                        val inviteCli = mTrf("Acceso Hosting MinerGris para %1\$s (@%2\$s) · %3\$d ASIC(s): https://elminerogris.com/hosting", c.optString("nombre_display"), c.optString("username"), ipsC)
                                        clipboard.setText(AnnotatedString(inviteCli))
                                        onShowToast(mTr("Invitación copiada"))
                                    },
                                    modifier = Modifier.weight(0.95f).height(36.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp)
                                ) { Text(tr("Copiar acceso"), color = palette.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                IconButton(onClick = {
                                    if (isGuest) {
                                        onRequireAuth?.invoke(mTr("Inicia sesión para eliminar cuentas de clientes."))
                                        return@IconButton
                                    }
                                    scope.launch {
                                        val res = AppApiClient.postHostingAction(apiKey, JSONObject().put("accion", "eliminar_cuenta").put("cuenta_id", cid))
                                        onShowToast(if (res.ok) mTr("Cliente eliminado") else (res.errorMsg ?: mTr("Error")))
                                        if (res.ok) nonce++
                                    }
                                }) { MgVectorIcon(icon = MgIconType.TRASH, tint = palette.red, size = 16.dp) }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== 3. RACKS Y POSICIONES NATIVO ====================
@Composable
private fun RacksModuleScreen(
    palette: MgPalette,
    apiKey: String,
    dashMiners: List<MineroItem> = emptyList(),
    onBack: () -> Unit,
    onOpenMinerByIp: (String) -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onOpenPlanes: (() -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val isGuest = apiKey.isEmpty()
    var loading by remember { mutableStateOf(true) }
    var autoFilling by remember { mutableStateOf(false) }
    var dataJson by remember { mutableStateOf<JSONObject?>(null) }
    var nonce by remember { mutableIntStateOf(0) }
    var selectedRackIdx by remember { mutableIntStateOf(0) }
    var showCreateRack by remember { mutableStateOf(false) }
    var newRackName by remember { mutableStateOf("") }
    var newRackRows by remember { mutableStateOf("4") }
    var newRackCols by remember { mutableStateOf("6") }
    var selectedCell by remember { mutableStateOf<Pair<Int, Int>?>(null) } // fila, col
    var assignFilter by remember { mutableStateOf("") }
    var rackProGateMsg by remember { mutableStateOf<String?>(null) }

    val esProRacks = isGuest || (dataJson?.optBoolean("es_pro_avanzado", true) ?: true)

    rackProGateMsg?.let { gateMsg ->
        AlertDialog(
            onDismissRequest = { rackProGateMsg = null },
            containerColor = palette.card,
            title = { Text(tr("Función de Nivel Pro"), color = palette.gold, fontWeight = FontWeight.ExtraBold) },
            text = { Text(gateMsg, color = palette.textSec, fontSize = 13.sp, lineHeight = 18.sp) },
            confirmButton = {
                if (onOpenPlanes != null) {
                    TextButton(onClick = { rackProGateMsg = null; onOpenPlanes() }) {
                        Text(tr("Ver Nivel Pro"), color = palette.gold, fontWeight = FontWeight.ExtraBold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { rackProGateMsg = null }) {
                    Text(tr("Cerrar"), color = palette.textMuted)
                }
            }
        )
    }

    LaunchedEffect(apiKey, nonce) {
        if (isGuest) {
            dataJson = DemoFleetData.demoRacksJson(dashMiners)
            loading = false
            return@LaunchedEffect
        }
        loading = true
        val res = AppApiClient.fetchRacks(apiKey)
        loading = false
        if (res.ok) dataJson = res.data else if (res.errorMsg != null) onShowToast(res.errorMsg)
    }

    val racksList = remember(dataJson) {
        val arr = dataJson?.optJSONArray("racks") ?: JSONArray()
        List(arr.length()) { arr.optJSONObject(it) ?: JSONObject() }
    }
    val minersList = remember(dataJson) {
        val arr = dataJson?.optJSONArray("mineros") ?: JSONArray()
        List(arr.length()) { arr.optJSONObject(it) ?: JSONObject() }
    }
    val dashByIp = remember(dashMiners) { dashMiners.associateBy { it.ip } }
    val currentRack = racksList.getOrNull(selectedRackIdx.coerceIn(0, (racksList.size - 1).coerceAtLeast(0)))
    val curRackName = currentRack?.optString("nombre").orEmpty()
    val curFilas = currentRack?.optInt("filas", 4) ?: 4
    val curCols = currentRack?.optInt("columnas", 6) ?: 6

    val cellMap = remember(minersList, curRackName) {
        buildMap {
            minersList.forEach { m ->
                if (m.optString("rack_nombre") == curRackName && m.optInt("rack_fila") > 0 && m.optInt("rack_col") > 0) {
                    put(m.optInt("rack_fila") to m.optInt("rack_col"), m)
                }
            }
        }
    }
    val unassignedMiners = remember(minersList) {
        minersList.filter { it.optString("rack_nombre").isBlank() }.sortedWith { a, b ->
            val pa = a.optString("ip").split('.').map { it.toIntOrNull() ?: 0 }
            val pb = b.optString("ip").split('.').map { it.toIntOrNull() ?: 0 }
            for (i in 0..3) {
                val da = pa.getOrElse(i) { 0 }; val db = pb.getOrElse(i) { 0 }
                if (da != db) return@sortedWith da - db
            }
            0
        }
    }
    val rackOnlineCnt = remember(cellMap) { cellMap.values.count { it.optBoolean("online") } }
    val rackWarnCnt = remember(cellMap) { cellMap.values.count { it.optBoolean("online") && it.optInt("temp") >= 70 } }
    val rackMaxTemp = remember(cellMap) { cellMap.values.filter { it.optBoolean("online") }.maxOfOrNull { it.optInt("temp") } ?: 0 }
    val rackPowerKw = remember(cellMap, dashByIp) {
        cellMap.values.filter { it.optBoolean("online") }.sumOf { m -> dashByIp[m.optString("ip")]?.consumoKw ?: 0.0 }
    }

    selectedCell?.let { (f, c) ->
        val existing = cellMap[f to c]
        val fq = assignFilter.trim().lowercase()
        val pickList = remember(unassignedMiners, fq) {
            if (fq.isEmpty()) unassignedMiners
            else unassignedMiners.filter {
                it.optString("nombre").lowercase().contains(fq) || it.optString("ip").lowercase().contains(fq)
            }
        }
        AlertDialog(
            onDismissRequest = { selectedCell = null },
            containerColor = palette.card,
            title = {
                Text(trf("%1\$s · Fila %2\$d / Col %3\$d", curRackName, f, c), color = palette.textMain, fontWeight = FontWeight.ExtraBold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (existing != null) {
                        val ipEx = existing.optString("ip")
                        val nomEx = existing.optString("nombre")
                        val onEx = existing.optBoolean("online")
                        val agIdEx = dashByIp[ipEx]?.agentId.orEmpty().ifEmpty { "default" }
                        SectionCard(palette) {
                            Text("$nomEx ($ipEx)", color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(existing.optString("modelo"), color = palette.textMuted, fontSize = 11.sp)
                            Text(
                                if (onEx) "${existing.optDouble("hashrate")} ${existing.optString("unidad")} · ${existing.optInt("temp")}°C" else tr("Sin conexión"),
                                color = if (onEx) palette.green else palette.red,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (onEx) {
                            OutlinedButton(
                                onClick = {
                                    if (isGuest) {
                                        onRequireAuth?.invoke(mTr("Inicia sesión para hacer parpadear el LED de tus equipos."))
                                        return@OutlinedButton
                                    }
                                    scope.launch {
                                        val res = AppApiClient.sendMinerCommand(apiKey, ipEx, "blink_on", agIdEx)
                                        onShowToast(if (res.ok) mTr("LED parpadeando para ubicar el equipo") else (res.errorMsg ?: mTr("Error")))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(38.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                MgVectorIcon(MgIconType.LED, tint = palette.gold, size = 14.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("Parpadear LED Físico"), color = palette.gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        Button(
                            onClick = {
                                selectedCell = null
                                onOpenMinerByIp(ipEx)
                            },
                            modifier = Modifier.fillMaxWidth().height(38.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                        ) { Text(tr("Abrir Telemetría del ASIC"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        OutlinedButton(
                            onClick = {
                                if (isGuest) {
                                    onRequireAuth?.invoke(mTr("Inicia sesión para modificar la distribución de tus racks."))
                                    return@OutlinedButton
                                }
                                scope.launch {
                                    val res = AppApiClient.postRacksAction(
                                        apiKey,
                                        JSONObject().put("accion", "asignar").put("ip", ipEx).put("rack_nombre", "").put("fila", 0).put("col", 0)
                                    )
                                    onShowToast(if (res.ok) mTr("Retirado del rack") else (res.errorMsg ?: mTr("Error")))
                                    selectedCell = null
                                    if (res.ok) nonce++
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(38.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) { Text(tr("Quitar de esta posición"), color = palette.red, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    } else {
                        Text(tr("Asignar ASIC disponible a esta celda:"), color = palette.textSec, fontSize = 11.5.sp)
                        ProInputField(value = assignFilter, onValueChange = { assignFilter = it }, placeholder = tr("Filtrar ASIC sin rack..."), palette = palette)
                        if (pickList.isEmpty()) {
                            Text(tr("Todos tus ASICs ya tienen posición asignada."), color = palette.textMuted, fontSize = 11.5.sp)
                        } else {
                            LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                items(pickList, key = { it.optString("ip") }) { m ->
                                    val ipM = m.optString("ip")
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(palette.well)
                                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(7.dp))
                                            .clickable {
                                                if (isGuest) {
                                                    onRequireAuth?.invoke(mTr("Inicia sesión para asignar tus ASICs a posiciones físicas."))
                                                    return@clickable
                                                }
                                                scope.launch {
                                                    val res = AppApiClient.postRacksAction(
                                                        apiKey,
                                                        JSONObject().put("accion", "asignar").put("ip", ipM).put("rack_nombre", curRackName).put("fila", f).put("col", c)
                                                    )
                                                    selectedCell = null
                                                    assignFilter = ""
                                                    if (res.requiresPro) {
                                                        rackProGateMsg = res.errorMsg ?: mTr("El Mapa Visual de Racks requiere Nivel Pro.")
                                                    } else {
                                                        onShowToast(if (res.ok) mTrf("ASIC ubicado en F%1\$d·C%2\$d", f, c) else (res.errorMsg ?: mTr("Error")))
                                                    }
                                                    if (res.ok) nonce++
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${m.optString("nombre")} ($ipM)", color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(tr("+ Ubicar"), color = palette.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { selectedCell = null }) { Text(tr("Cerrar"), color = palette.textMuted) } }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = tr("Racks y Posiciones"),
            subtitle = trf("%1\$d estante(s) · %2\$d sin asignar", racksList.size, unassignedMiners.size),
            icon = MgIconType.SERVER_RACKS,
            accent = palette.cyan,
            palette = palette,
            onBack = onBack,
            onRefresh = { nonce++ }
        )
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!esProRacks) {
                item(key = "rack_pro_preview") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.gold.copy(alpha = 0.12f))
                            .border(1.dp, palette.gold.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable { onOpenPlanes?.invoke() }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("★ Vista Previa Mapa de Racks (Pro)"), color = palette.gold, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = if (BuildConfig.ES_GOOGLE_PLAY) tr("Crear estantes o ubicar ASICs requiere nivel Pro.") else tr("Disponible en Prueba Pro (7d) y Plan Pro (~\$0.22/día)."),
                                color = palette.textSec,
                                fontSize = 10.sp
                            )
                        }
                        if (onOpenPlanes != null) {
                            Text(
                                text = tr("Ver Pro"),
                                color = Color(0xFF05070C),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(palette.gold).padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
            item(key = "rack_toolbar") {
                SectionCard(palette) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            racksList.forEachIndexed { idx, rk ->
                                FilterPill(rk.optString("nombre"), idx == selectedRackIdx, palette, palette.cyan) {
                                    selectedRackIdx = idx
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        FilterPill(if (showCreateRack) tr("Cerrar") else tr("+ Rack"), showCreateRack, palette, palette.green) {
                            showCreateRack = !showCreateRack
                        }
                    }
                    if (showCreateRack) {
                        Text(tr("TAMAÑOS RÁPIDOS DE ESTANTE"), color = palette.textMuted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                Triple(tr("Contenedor 2×6"), "2", "6"),
                                Triple(tr("Estante 4×6"), "4", "6"),
                                Triple(tr("Estante 6×8"), "6", "8"),
                                Triple(tr("Galpón 8×10"), "8", "10")
                            ).forEach { (presetLbl, rS, cS) ->
                                FilterPill(presetLbl, newRackRows == rS && newRackCols == cS, palette, palette.cyan) {
                                    newRackRows = rS; newRackCols = cS
                                }
                            }
                        }
                        ProInputField(value = newRackName, onValueChange = { newRackName = it }, placeholder = tr("Ej: Contenedor 1 - Rack A"), label = tr("Nombre del Rack"), palette = palette)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProInputField(modifier = Modifier.weight(1f), value = newRackRows, onValueChange = { newRackRows = it.filter(Char::isDigit).take(2) }, placeholder = "4", label = tr("Filas (1-12)"), keyboardType = KeyboardType.Number, palette = palette)
                            ProInputField(modifier = Modifier.weight(1f), value = newRackCols, onValueChange = { newRackCols = it.filter(Char::isDigit).take(2) }, placeholder = "6", label = tr("Columnas (1-16)"), keyboardType = KeyboardType.Number, palette = palette)
                        }
                        Button(
                            onClick = {
                                if (isGuest) {
                                    onRequireAuth?.invoke(mTr("Inicia sesión o crea tu cuenta gratis para crear racks reales."))
                                    return@Button
                                }
                                if (newRackName.isBlank()) {
                                    onShowToast(mTr("Ingresa un nombre para el rack"))
                                    return@Button
                                }
                                scope.launch {
                                    val res = AppApiClient.postRacksAction(
                                        apiKey,
                                        JSONObject().put("accion", "crear").put("nombre", newRackName.trim())
                                            .put("filas", newRackRows.toIntOrNull() ?: 4).put("columnas", newRackCols.toIntOrNull() ?: 6)
                                    )
                                    if (res.requiresPro) {
                                        rackProGateMsg = res.errorMsg ?: mTr("Crear racks físicos requiere Nivel Pro.")
                                    } else {
                                        onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Rack creado")) else (res.errorMsg ?: mTr("Error")))
                                    }
                                    if (res.ok) {
                                        newRackName = ""; showCreateRack = false; nonce++
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(40.dp),
                            shape = RoundedCornerShape(9.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.green)
                        ) { Text(tr("Crear / Actualizar Rack"), color = Color(0xFF042F2E), fontWeight = FontWeight.ExtraBold) }
                    }
                }
            }
            if (currentRack == null && !loading) {
                item(key = "rack_empty") {
                    SectionCard(palette) {
                        Text(tr("Crea tu mapa térmico físico en segundos"), color = palette.textMain, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
                        Text(tr("Toca '+ Rack' arriba, elige un formato prearmado (ej: Estante 4×6) y presiona 'Auto-Ubicar por IP' para ver la temperatura de cada equipo en su estante real."), color = palette.textMuted, fontSize = 11.5.sp, lineHeight = 16.sp)
                    }
                }
            } else if (currentRack != null) {
                item(key = "rack_heatmap_summary_$curRackName") {
                    SectionCard(palette) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(palette.well).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(tr("OCUPACIÓN"), color = palette.textMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                                Text("${cellMap.size}/${curFilas * curCols}", color = palette.cyan, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                            }
                            Column(modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(palette.well).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(tr("ACTIVOS"), color = palette.textMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                                Text("$rackOnlineCnt/${cellMap.size}", color = if (rackOnlineCnt == cellMap.size && cellMap.isNotEmpty()) palette.green else palette.amber, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                            }
                            Column(modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(palette.well).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(tr("POTENCIA"), color = palette.textMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                                Text("${String.format(Locale.US, "%.1f", rackPowerKw)} kW", color = palette.purple, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                            }
                            Column(modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(palette.well).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(tr("TEMP MÁX"), color = palette.textMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                                Text("${rackMaxTemp}°C", color = if (rackWarnCnt > 0) palette.amber else palette.green, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(palette.green))
                                Text(tr("Óptimo"), color = palette.textSec, fontSize = 10.sp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(palette.amber))
                                Text(tr("Caliente (≥70°)"), color = palette.textSec, fontSize = 10.sp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(palette.red))
                                Text(tr("Sin conexión"), color = palette.textSec, fontSize = 10.sp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(palette.textMuted))
                                Text(tr("Libre"), color = palette.textSec, fontSize = 10.sp)
                            }
                        }
                        if (unassignedMiners.isNotEmpty() && cellMap.size < curFilas * curCols) {
                            Button(
                                onClick = {
                                    if (isGuest) {
                                        onRequireAuth?.invoke(mTr("Inicia sesión para guardar ubicaciones automáticas de racks."))
                                        return@Button
                                    }
                                    if (autoFilling) return@Button
                                    val emptySlots = buildList {
                                        for (f in 1..curFilas) for (c in 1..curCols) if (cellMap[f to c] == null) add(f to c)
                                    }
                                    val countToPlace = minOf(unassignedMiners.size, emptySlots.size)
                                    if (countToPlace <= 0) return@Button
                                    scope.launch {
                                        autoFilling = true
                                        var placed = 0
                                        for (i in 0 until countToPlace) {
                                            val mIp = unassignedMiners[i].optString("ip")
                                            val (sf, sc) = emptySlots[i]
                                            val res = AppApiClient.postRacksAction(
                                                apiKey,
                                                JSONObject().put("accion", "asignar").put("ip", mIp).put("rack_nombre", curRackName).put("fila", sf).put("col", sc)
                                            )
                                            if (res.requiresPro) {
                                                autoFilling = false
                                                rackProGateMsg = res.errorMsg ?: mTr("El Mapa Visual de Racks requiere Nivel Pro.")
                                                return@launch
                                            }
                                            if (res.ok) placed++
                                        }
                                        autoFilling = false
                                        onShowToast(mTrf("%1\$d ASICs ubicados automáticamente por IP", placed))
                                        nonce++
                                    }
                                },
                                enabled = !autoFilling,
                                modifier = Modifier.fillMaxWidth().height(38.dp),
                                shape = RoundedCornerShape(9.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.cyan.copy(alpha = 0.18f))
                            ) {
                                Text(
                                    if (autoFilling) tr("Ubicando en celdas...") else trf("⚡ Auto-Ubicar %1\$d Libres por IP", minOf(unassignedMiners.size, (curFilas * curCols) - cellMap.size)),
                                    color = palette.cyan,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
                item(key = "rack_grid_$curRackName") {
                    SectionCard(palette) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(trf("%1\$s (%2\$d/%3\$d ocupados)", curRackName, cellMap.size, curFilas * curCols), color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                            Text(tr("Eliminar"), color = palette.red, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                                if (isGuest) {
                                    onRequireAuth?.invoke(mTr("Inicia sesión para eliminar racks."))
                                    return@clickable
                                }
                                scope.launch {
                                    val res = AppApiClient.postRacksAction(apiKey, JSONObject().put("accion", "eliminar").put("nombre", curRackName))
                                    onShowToast(if (res.ok) mTr("Rack eliminado") else (res.errorMsg ?: mTr("Error")))
                                    if (res.ok) { selectedRackIdx = 0; nonce++ }
                                }
                            })
                        }
                        Box(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                for (f in 1..curFilas) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        for (c in 1..curCols) {
                                            val mCell = cellMap[f to c]
                                            val cellCol = when {
                                                mCell == null -> palette.textMuted
                                                !mCell.optBoolean("online") -> palette.red
                                                mCell.optInt("temp") >= 78 -> palette.amber
                                                else -> palette.green
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .width(82.dp)
                                                    .height(54.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (mCell == null) palette.well else cellCol.copy(alpha = 0.14f))
                                                    .border(1.dp, if (mCell == null) palette.borderSubtle else cellCol.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                                                    .clickable { selectedCell = f to c }
                                                    .padding(4.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                if (mCell == null) {
                                                    Text("F$f·C$c", color = palette.textMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
                                                    Text(tr("+ Libre"), color = palette.cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                } else {
                                                    Text(mCell.optString("nombre"), color = palette.textMain, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    val cellHr = mCell.optDouble("hashrate").takeIf { !it.isNaN() }
                                                        ?: mCell.optDouble("hr").takeIf { !it.isNaN() }
                                                        ?: mCell.optDouble("th").takeIf { !it.isNaN() }
                                                        ?: 0.0
                                                    val hrTxt = if (cellHr >= 10.0) String.format(Locale.US, "%.1f", cellHr).removeSuffix(".0") else String.format(Locale.US, "%.1f", cellHr)
                                                    Text(
                                                        if (mCell.optBoolean("online")) "${hrTxt}T · ${mCell.optInt("temp")}°" else MgI18n.trShortOff(LocalAppLang.current),
                                                        color = cellCol,
                                                        fontSize = 9.2.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1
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
            }
        }
    }
}

// ==================== 4. FIRMWARE OTA NATIVO ====================
@Composable
private fun FirmwareOtaModuleScreen(
    palette: MgPalette,
    apiKey: String,
    onBack: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var dataJson by remember { mutableStateOf<JSONObject?>(null) }
    var nonce by remember { mutableIntStateOf(0) }
    var showUpload by remember { mutableStateOf(false) }
    var fwNom by remember { mutableStateOf("") }
    var fwMod by remember { mutableStateOf("") }
    var fwVer by remember { mutableStateOf("") }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedName by remember { mutableStateOf("") }
    var uploading by remember { mutableStateOf(false) }
    var flashingFwId by remember { mutableStateOf<Int?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pickedUri = uri
            var display = uri.lastPathSegment ?: "firmware.bin"
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) display = c.getString(idx)
            }
            pickedName = display
            if (fwNom.isBlank()) fwNom = display
        }
    }

    LaunchedEffect(apiKey, nonce) {
        loading = true
        val res = AppApiClient.fetchFirmware(apiKey)
        loading = false
        if (res.ok) dataJson = res.data else if (res.errorMsg != null) onShowToast(res.errorMsg)
    }

    val fws = remember(dataJson) {
        val arr = dataJson?.optJSONArray("firmwares") ?: JSONArray()
        List(arr.length()) { arr.optJSONObject(it) ?: JSONObject() }
    }
    val jobs = remember(dataJson) {
        val arr = dataJson?.optJSONArray("jobs") ?: JSONArray()
        List(arr.length()) { arr.optJSONObject(it) ?: JSONObject() }
    }
    val miners = remember(dataJson) {
        val arr = dataJson?.optJSONArray("mineros") ?: JSONArray()
        List(arr.length()) {
            val o = arr.optJSONObject(it) ?: JSONObject()
            Triple(o.optString("ip"), o.optString("nombre"), "${o.optString("modelo")} · ${o.optString("fw_tipo")}")
        }
    }
    val offlineMinerIps = remember(dataJson) {
        val arr = dataJson?.optJSONArray("mineros") ?: JSONArray()
        buildSet {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.has("online") && !o.optBoolean("online", true)) {
                    val ipStr = o.optString("ip")
                    if (ipStr.isNotEmpty()) add(ipStr)
                }
            }
        }
    }

    flashingFwId?.let { targetId ->
        MultiAsicPickerDialog(
            title = tr("Flashear Firmware OTA"),
            miners = miners,
            initialSelectedIps = emptySet(),
            palette = palette,
            confirmLabel = tr("Enviar Flasheo OTA"),
            disabledIps = offlineMinerIps,
            onDisabledTap = {
                onShowToast(mTr("Este ASIC está desconectado. Conéctalo a la red antes de flashear firmware OTA."))
            },
            onDismiss = { flashingFwId = null },
            onConfirm = { ips ->
                flashingFwId = null
                if (ips.isEmpty()) return@MultiAsicPickerDialog
                scope.launch {
                    val arr = JSONArray().apply { ips.forEach { put(it) } }
                    val res = AppApiClient.postFirmwareAction(apiKey, JSONObject().put("accion", "flashear").put("firmware_id", targetId).put("ips", arr))
                    onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Flasheo iniciado")) else (res.errorMsg ?: mTr("Error")))
                    if (res.ok) nonce++
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = tr("Firmware OTA"),
            subtitle = trf("%1\$d archivo(s) · %2\$d trabajo(s)", fws.size, jobs.size),
            icon = MgIconType.CHIP,
            accent = palette.blue,
            palette = palette,
            onBack = onBack,
            onRefresh = { nonce++ }
        )
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "fw_upload") {
                SectionCard(palette) {
                    Row(modifier = Modifier.fillMaxWidth().clickable { showUpload = !showUpload }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("+ Subir Firmware al Servidor"), color = palette.cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        MgVectorIcon(icon = if (showUpload) MgIconType.CHEVRON_UP else MgIconType.CHEVRON_DOWN, tint = palette.cyan, size = 15.dp)
                    }
                    if (showUpload) {
                        OutlinedButton(
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.fillMaxWidth().height(40.dp),
                            shape = RoundedCornerShape(9.dp)
                        ) { Text(if (pickedName.isBlank()) tr("Elegir archivo (.tar.gz / .img / .bin)") else trf("Archivo: %1\$s", pickedName), color = palette.cyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                        ProInputField(value = fwNom, onValueChange = { fwNom = it }, placeholder = tr("Nombre descriptivo"), label = tr("Nombre Firmware"), palette = palette)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProInputField(modifier = Modifier.weight(1f), value = fwMod, onValueChange = { fwMod = it }, placeholder = "S19 Pro / S21", label = tr("Modelo"), palette = palette)
                            ProInputField(modifier = Modifier.weight(1f), value = fwVer, onValueChange = { fwVer = it }, placeholder = "v2.4.1", label = tr("Versión"), palette = palette)
                        }
                        Button(
                            enabled = !uploading,
                            onClick = {
                                val u = pickedUri
                                if (u == null) { onShowToast(mTr("Selecciona un archivo primero")); return@Button }
                                scope.launch {
                                    uploading = true
                                    val res = AppApiClient.uploadFirmwareFile(apiKey, ctx.contentResolver, u, pickedName, fwNom, fwMod, fwVer)
                                    uploading = false
                                    onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Subido")) else (res.errorMsg ?: mTr("Error")))
                                    if (res.ok) {
                                        pickedUri = null; pickedName = ""; fwNom = ""; fwMod = ""; fwVer = ""; showUpload = false; nonce++
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                            shape = RoundedCornerShape(9.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                        ) { Text(if (uploading) tr("Subiendo...") else tr("Subir Firmware"), color = Color.White, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            items(fws, key = { "fw_${it.optInt("id")}" }) { fw ->
                val fwId = fw.optInt("id")
                SectionCard(palette) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(fw.optString("nombre"), color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                            Text("${fw.optString("modelo")} · v${fw.optString("version")} · ${fw.optDouble("tamano_mb")} MB", color = palette.textMuted, fontSize = 10.5.sp)
                        }
                        StatusPillBadge("SHA ${fw.optString("checksum").take(6)}", palette.cyan, showDot = false)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { flashingFwId = fwId },
                            modifier = Modifier.weight(1f).height(36.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                        ) { Text(tr("Flashear ASICs"), color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                        IconButton(onClick = {
                            scope.launch {
                                val res = AppApiClient.postFirmwareAction(apiKey, JSONObject().put("accion", "eliminar").put("firmware_id", fwId))
                                onShowToast(if (res.ok) mTr("Firmware eliminado") else (res.errorMsg ?: mTr("Error")))
                                if (res.ok) nonce++
                            }
                        }) { MgVectorIcon(icon = MgIconType.TRASH, tint = palette.red, size = 16.dp) }
                    }
                }
            }
            if (jobs.isNotEmpty()) {
                item(key = "fw_jobs_hdr") {
                    Text(tr("TRABAJOS OTA RECIENTES"), color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
                items(jobs, key = { "fwj_${it.optInt("id")}" }) { j ->
                    val st = j.optString("estado")
                    val stCol = when (st) {
                        "completado" -> palette.green
                        "error" -> palette.red
                        "en_progreso" -> palette.cyan
                        else -> palette.amber
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(palette.card)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(9.dp))
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${j.optString("ip")} · ${j.optString("fw_nombre")}", color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(j.optString("mensaje"), color = palette.textMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val stDisp = MgI18n.trOtaJobState(st, LocalAppLang.current)
                        StatusPillBadge("$stDisp ${j.optInt("progreso")}%", stCol, showDot = false)
                    }
                }
            }
        }
    }
}

// ==================== 5. TÉCNICOS Y PERMISOS NATIVO ====================
@Composable
private fun TecnicosModuleScreen(
    palette: MgPalette,
    apiKey: String,
    onBack: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var tecnicos by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var nonce by remember { mutableIntStateOf(0) }
    var uTec by remember { mutableStateOf("") }
    var pTec by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(apiKey, nonce) {
        loading = true
        val res = AppApiClient.fetchTecnicos(apiKey)
        loading = false
        if (res.ok && res.data != null) {
            val arr = res.data.optJSONArray("tecnicos") ?: JSONArray()
            tecnicos = List(arr.length()) { arr.optJSONObject(it) ?: JSONObject() }
        } else if (res.errorMsg != null) onShowToast(res.errorMsg)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = tr("Técnicos y Permisos"),
            subtitle = tr("Subcuentas operativas con acceso limitado"),
            icon = MgIconType.USER,
            accent = palette.amber,
            palette = palette,
            onBack = onBack,
            onRefresh = { nonce++ }
        )
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "tec_info") {
                SectionCard(palette, borderColor = palette.amber.copy(alpha = 0.4f)) {
                    Text(tr("ROL TÉCNICO DE CAMPO"), color = palette.amber, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        tr("Los técnicos pueden monitorear telemetría, encender LEDs, reiniciar y pausar equipos. NO pueden cambiar pools, contraseñas, tarifa, facturación ni eliminar granjas."),
                        color = palette.textSec,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp
                    )
                }
            }
            item(key = "tec_create") {
                SectionCard(palette) {
                    Text(tr("CREAR SUBCUENTA TÉCNICO"), color = palette.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    ProInputField(value = uTec, onValueChange = { uTec = it }, placeholder = tr("tecnico_nave1"), label = tr("Usuario (3-30 caracteres)"), palette = palette)
                    ProInputField(value = pTec, onValueChange = { pTec = it }, placeholder = tr("Mínimo 6 caracteres"), label = tr("Contraseña"), isPassword = true, palette = palette)
                    Button(
                        enabled = !busy,
                        onClick = {
                            if (uTec.trim().length < 3 || pTec.length < 6) {
                                onShowToast(mTr("Usuario >=3 chars y clave >=6 chars"))
                                return@Button
                            }
                            scope.launch {
                                busy = true
                                val res = AppApiClient.postTecnicosAction(apiKey, JSONObject().put("accion", "crear_tecnico").put("username", uTec.trim()).put("password", pTec))
                                busy = false
                                onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Técnico creado")) else (res.errorMsg ?: mTr("Error")))
                                if (res.ok) { uTec = ""; pTec = ""; nonce++ }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        shape = RoundedCornerShape(9.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                    ) { Text(if (busy) tr("Creando...") else tr("Crear Técnico"), color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
            if (tecnicos.isEmpty() && !loading) {
                item(key = "tec_empty") {
                    SectionCard(palette) { Text(tr("No tienes subcuentas técnicas creadas."), color = palette.textMuted, fontSize = 12.5.sp) }
                }
            } else {
                items(tecnicos, key = { "tc_${it.optInt("id")}" }) { t ->
                    val tid = t.optInt("id")
                    SectionCard(palette) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("@${t.optString("username")}", color = palette.textMain, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
                                Text(trf("Alta: %1\$s · Último acceso: %2\$s", t.optString("fecha_registro").ifBlank { "-" }, t.optString("ultima_conexion").ifBlank { tr("Nunca") }), color = palette.textMuted, fontSize = 10.5.sp)
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    val res = AppApiClient.postTecnicosAction(apiKey, JSONObject().put("accion", "eliminar_tecnico").put("tec_id", tid))
                                    onShowToast(if (res.ok) mTr("Técnico eliminado") else (res.errorMsg ?: mTr("Error")))
                                    if (res.ok) nonce++
                                }
                            }) { MgVectorIcon(icon = MgIconType.TRASH, tint = palette.red, size = 16.dp) }
                        }
                    }
                }
            }
        }
    }
}

// ==================== 6. PANEL ADMINISTRADOR NATIVO ====================
@Composable
private fun AdminPanelModuleScreen(
    palette: MgPalette,
    apiKey: String,
    onBack: () -> Unit,
    onDashboardRefresh: () -> Unit,
    onEnterSupportMode: (String, String) -> Unit,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var dataJson by remember { mutableStateOf<JSONObject?>(null) }
    var nonce by remember { mutableIntStateOf(0) }
    var userSearch by remember { mutableStateOf("") }
    var announcementTxt by remember { mutableStateOf("") }
    var editingUser by remember { mutableStateOf<JSONObject?>(null) }
    var enteringSupportUid by remember { mutableIntStateOf(0) }

    fun triggerSupportMode(uid: Int) {
        if (uid <= 0 || enteringSupportUid != 0) return
        enteringSupportUid = uid
        scope.launch {
            val res = AppApiClient.postAdminAction(apiKey, JSONObject().put("accion", "entrar_soporte").put("user_id", uid))
            enteringSupportUid = 0
            if (res.ok && res.data != null) {
                val tUser = res.data.optString("target_username", "")
                val tKey = res.data.optString("target_api_key", "")
                if (tUser.isNotEmpty() && tKey.isNotEmpty()) {
                    editingUser = null
                    onShowToast(res.data.optString("msg", mTrf("Modo Soporte: @%1\$s", tUser)))
                    onEnterSupportMode(tUser, tKey)
                } else {
                    onShowToast(mTr("Respuesta de soporte inválida"))
                }
            } else {
                onShowToast(res.errorMsg ?: mTr("No se pudo abrir Modo Soporte"))
            }
        }
    }

    LaunchedEffect(apiKey, nonce) {
        loading = true
        val res = AppApiClient.fetchAdmin(apiKey)
        loading = false
        if (res.ok && res.data != null) {
            dataJson = res.data
            announcementTxt = res.data.optString("anuncio_global", "")
        } else if (res.errorMsg != null) onShowToast(res.errorMsg)
    }

    val users = remember(dataJson, userSearch) {
        val arr = dataJson?.optJSONArray("usuarios") ?: JSONArray()
        val all = List(arr.length()) { arr.optJSONObject(it) ?: JSONObject() }
        val q = userSearch.trim().lowercase()
        if (q.isEmpty()) all else all.filter {
            it.optString("username").lowercase().contains(q) || it.optString("email").lowercase().contains(q)
        }
    }

    editingUser?.let { uObj ->
        val uid = uObj.optInt("id")
        val uNom = uObj.optString("username")
        var giftDays by remember { mutableStateOf("30") }
        var giftLimit by remember { mutableStateOf("20") }
        var saldoAmt by remember { mutableStateOf("10") }
        var editPlan by remember { mutableStateOf(uObj.optString("plan", "Gratis")) }
        var editSusp by remember { mutableStateOf(uObj.optBoolean("suspendido", false)) }

        AlertDialog(
            onDismissRequest = { editingUser = null },
            containerColor = palette.card,
            title = { Text(trf("Gestionar @%1\$s", uNom), color = palette.textMain, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!uNom.equals("Admin", ignoreCase = true)) {
                        Button(
                            enabled = enteringSupportUid != uid,
                            onClick = { triggerSupportMode(uid) },
                            modifier = Modifier.fillMaxWidth().height(40.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.cyan)
                        ) {
                            MgVectorIcon(icon = MgIconType.SHIELD_CHECK, tint = Color(0xFF042F2E), size = 15.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (enteringSupportUid == uid) tr("Abriendo soporte...") else tr("Entrar en Modo Soporte"),
                                color = Color(0xFF042F2E),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Text(tr("Regalar días Pro:"), color = palette.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProInputField(modifier = Modifier.weight(1f), value = giftDays, onValueChange = { giftDays = it.filter(Char::isDigit) }, placeholder = "30", label = tr("Días Pro"), keyboardType = KeyboardType.Number, palette = palette)
                        ProInputField(modifier = Modifier.weight(1f), value = giftLimit, onValueChange = { giftLimit = it.filter(Char::isDigit) }, placeholder = "20", label = tr("Lím. ASICs"), keyboardType = KeyboardType.Number, palette = palette)
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val res = AppApiClient.postAdminAction(
                                    apiKey,
                                    JSONObject().put("accion", "regalar_pro").put("user_id", uid)
                                        .put("dias_pro", giftDays.toIntOrNull() ?: 15).put("limite_mineros", giftLimit.toIntOrNull() ?: 20)
                                )
                                onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Regalo aplicado")) else (res.errorMsg ?: mTr("Error")))
                                if (res.ok) { editingUser = null; nonce++; onDashboardRefresh() }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.gold)
                    ) { Text(tr("Aplicar Regalo Pro"), color = Color(0xFF1F1200), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp) }

                    Text(
                        text = if (BuildConfig.ES_GOOGLE_PLAY) tr("Ajustar Saldo / Bonus:") else tr("Ajustar Saldo USDT / Bonus:"),
                        color = palette.green,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    ProInputField(
                        value = saldoAmt,
                        onValueChange = { saldoAmt = it },
                        placeholder = "10",
                        label = if (BuildConfig.ES_GOOGLE_PLAY) tr("Monto") else tr("Monto USDT"),
                        keyboardType = KeyboardType.Decimal,
                        palette = palette
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val res = AppApiClient.postAdminAction(apiKey, JSONObject().put("accion", "movimiento_saldo").put("user_id", uid).put("tipo_mov", "deposito").put("monto", saldoAmt.toDoubleOrNull() ?: 0.0))
                                    onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Saldo acreditado")) else (res.errorMsg ?: mTr("Error")))
                                    if (res.ok) { editingUser = null; nonce++ }
                                }
                            },
                            modifier = Modifier.weight(1f).height(36.dp)
                        ) { Text(tr("+ Saldo"), color = palette.green, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val res = AppApiClient.postAdminAction(apiKey, JSONObject().put("accion", "movimiento_saldo").put("user_id", uid).put("tipo_mov", "bonus").put("monto", saldoAmt.toDoubleOrNull() ?: 0.0))
                                    onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Bonus acreditado")) else (res.errorMsg ?: mTr("Error")))
                                    if (res.ok) { editingUser = null; nonce++ }
                                }
                            },
                            modifier = Modifier.weight(1f).height(36.dp)
                        ) { Text(tr("+ Bonus"), color = palette.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterPill(tr("Plan Gratis"), editPlan == "Gratis", palette, palette.cyan) { editPlan = "Gratis" }
                        FilterPill(tr("Plan Pro"), editPlan == "Pro", palette, palette.gold) { editPlan = "Pro" }
                    }
                    ProSwitchRow(tr("Cuenta suspendida"), checked = editSusp, palette = palette) { editSusp = it }
                    Button(
                        onClick = {
                            scope.launch {
                                val res = AppApiClient.postAdminAction(apiKey, JSONObject().put("accion", "editar_usuario").put("user_id", uid).put("plan", editPlan).put("suspendido", editSusp))
                                onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Actualizado")) else (res.errorMsg ?: mTr("Error")))
                                if (res.ok) { editingUser = null; nonce++; onDashboardRefresh() }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                    ) { Text(tr("Guardar Estado / Plan"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { editingUser = null }) { Text(tr("Cerrar"), color = palette.textMuted) } }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = tr("Panel Administrador"),
            subtitle = tr("Sistema global · Control maestro"),
            icon = MgIconType.SLIDERS,
            accent = palette.red,
            palette = palette,
            onBack = onBack,
            onRefresh = { nonce++ }
        )
        LazyColumn(
            state = rememberLazyListState(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "adm_kpis") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatusPillBadge(trf("Usuarios: %1\$d", dataJson?.optInt("total_usuarios") ?: 0), palette.cyan, false)
                    StatusPillBadge(trf("Pro: %1\$d", dataJson?.optInt("total_pro") ?: 0), palette.green, false)
                    StatusPillBadge(trf("ASICs BD: %1\$d", dataJson?.optInt("total_mineros") ?: 0), palette.blue, false)
                }
            }
            item(key = "adm_tools") {
                SectionCard(palette) {
                    Text(tr("ANUNCIO GLOBAL Y MANTENIMIENTO"), color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    ProInputField(value = announcementTxt, onValueChange = { announcementTxt = it }, placeholder = tr("Mensaje visible en el panel (vacío = ocultar)"), label = tr("Aviso Global"), palette = palette)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val res = AppApiClient.postAdminAction(apiKey, JSONObject().put("accion", "guardar_anuncio").put("anuncio_global", announcementTxt))
                                    onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Actualizado")) else (res.errorMsg ?: mTr("Error")))
                                }
                            },
                            modifier = Modifier.weight(1f).height(38.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                        ) { Text(tr("Publicar Anuncio"), color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val res = AppApiClient.postAdminAction(apiKey, JSONObject().put("accion", "limpiar_bd_manual").put("dias_retencion", 30))
                                    onShowToast(if (res.ok) (res.data?.optString("msg") ?: mTr("Limpieza completada")) else (res.errorMsg ?: mTr("Error")))
                                }
                            },
                            modifier = Modifier.weight(1f).height(38.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) { Text(tr("Limpiar BD >30d"), color = palette.amber, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            item(key = "adm_search") {
                ProInputField(value = userSearch, onValueChange = { userSearch = it }, placeholder = trf("Buscar usuario o correo (%1\$d)...", users.size), palette = palette)
            }
            items(users, key = { "au_${it.optInt("id")}" }) { u ->
                val isProU = u.optString("plan") == "Pro"
                val suspU = u.optBoolean("suspendido")
                val uRowId = u.optInt("id")
                val uRowNom = u.optString("username")
                val isSelfAdmin = uRowNom.equals("Admin", ignoreCase = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.card)
                        .border(1.dp, if (suspU) palette.red.copy(alpha = 0.5f) else palette.borderSubtle, RoundedCornerShape(10.dp))
                        .clickable { editingUser = u }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("@$uRowNom (${u.optInt("mineros")} ASICs)", color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("${u.optString("email").ifBlank { tr("Sin correo") }} · $${String.format(Locale.US, "%.2f", u.optDouble("saldo"))}", color = palette.textMuted, fontSize = 10.5.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!isSelfAdmin) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.cyan.copy(alpha = 0.14f))
                                    .border(1.dp, palette.cyan.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                    .clickable(enabled = enteringSupportUid != uRowId) { triggerSupportMode(uRowId) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (enteringSupportUid == uRowId) "..." else tr("Soporte"),
                                    color = palette.cyan,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                        StatusPillBadge(if (suspU) tr("Susp.") else MgI18n.trPlanName(u.optString("plan"), LocalAppLang.current), if (suspU) palette.red else if (isProU) palette.green else palette.cyan)
                    }
                }
            }
        }
    }
}

// ==================== 7. DOCUMENTOS LEGALES Y AUTH NATIVOS ====================
@Composable
fun NativeLegalDocumentDialog(
    isPrivacy: Boolean,
    palette: MgPalette,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.84f), shape = RoundedCornerShape(14.dp), color = palette.card) {
            Column(modifier = Modifier.fillMaxSize()) {
                ModuleTopBar(
                    title = if (isPrivacy) tr("Política de Privacidad") else tr("Términos de Uso"),
                    subtitle = tr("Gris Systems · Última actualización Nov 2026"),
                    icon = MgIconType.SHIELD_CHECK,
                    accent = palette.cyan,
                    palette = palette,
                    onBack = onDismiss
                )
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isPrivacy) {
                        LegalSection(palette, tr("Compromiso de seguridad"), tr("El Minero Gris nunca solicita ni almacena claves privadas de billeteras cripto, frases semilla ni modifica tus pools sin tu orden explícita."))
                        LegalSection(palette, tr("1. Información que recopilamos"), tr("• Cuenta: usuario, correo opcional, contraseña cifrada y API Key privada.\n• Telemetría ASIC: hashrate, temperaturas, ventiladores, consumo, pools e IP local.\n• Agente: tipo de dispositivo, IP local y estado de batería.\n• Ubicación opcional: solo si activas GPS para clima de granja."))
                        LegalSection(palette, tr("2. Cómo funciona el Túnel"), tr("La app solo abre conexiones salientes cifradas (HTTPS/WSS). No requiere abrir puertos en tu router."))
                        LegalSection(palette, tr("3. Eliminación de cuenta"), tr("Puedes eliminar permanentemente tu cuenta y datos desde Cuenta > Zona de Peligro > Eliminar cuenta y datos o escribiendo a soporte@elminerogris.com."))
                    } else {
                        LegalSection(palette, tr("1. Descripción del servicio"), tr("El Minero Gris es una plataforma de monitoreo y gestión remota ASIC (Antminer, WhatsMiner y otros firmwares) con plan base y niveles escalables."))
                        LegalSection(palette, tr("2. Responsabilidad del usuario"), tr("Eres responsable de tu clave y API Key. El Watchdog y corte térmico son herramientas de apoyo; la seguridad eléctrica y ventilación siguen bajo tu cuidado."))
                        LegalSection(palette, tr("3. Disponibilidad"), tr("Trabajamos para mantener la plataforma 24/7, aunque interrupciones eléctricas locales o de ISP están fuera de nuestro control."))
                        LegalSection(palette, tr("4. Soporte y contacto"), tr("Desarrollado por Gris Systems. Contacto oficial: soporte@elminerogris.com."))
                    }
                }
            }
        }
    }
}

@Composable
private fun LegalSection(palette: MgPalette, title: String, body: String) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(palette.well).border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, color = palette.cyan, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
        Text(body, color = palette.textSec, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

@Composable
fun NativeRegisterDialog(
    palette: MgPalette,
    onDismiss: () -> Unit,
    onSuccess: (JSONObject) -> Unit,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var u by remember { mutableStateOf("") }
    var em by remember { mutableStateOf("") }
    var p by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = palette.card,
        title = { Text(tr("Crear Cuenta en MinerGris"), color = palette.textMain, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                ProInputField(value = u, onValueChange = { u = it }, placeholder = tr("tu_granja (sin espacios)"), label = tr("Nombre de usuario"), palette = palette)
                ProInputField(value = em, onValueChange = { em = it }, placeholder = tr("correo@ejemplo.com"), label = tr("Correo electrónico"), keyboardType = KeyboardType.Email, palette = palette)
                ProInputField(value = p, onValueChange = { p = it }, placeholder = tr("Mínimo 6 caracteres"), label = tr("Contraseña"), isPassword = true, palette = palette)
                if (err != null) Text(err!!, color = palette.red, fontSize = 11.5.sp)
            }
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = {
                    if (u.trim().length < 3 || em.isBlank() || p.length < 6) {
                        err = mTr("Completa usuario (>=3), correo y clave (>=6).")
                        return@Button
                    }
                    scope.launch {
                        busy = true; err = null
                        val res = AppApiClient.registerUser(u, em, p)
                        busy = false
                        if (res.ok && res.data != null) {
                            onShowToast(res.data.optString("msg", mTr("¡Cuenta creada!")))
                            onDismiss()
                            onSuccess(res.data)
                        } else {
                            err = res.errorMsg ?: mTr("No se pudo crear la cuenta")
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
            ) { Text(if (busy) tr("Creando...") else tr("Crear Cuenta"), color = Color.White, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(tr("Cancelar"), color = palette.textMuted) } }
    )
}

@Composable
fun NativeRecoverDialog(
    palette: MgPalette,
    onDismiss: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(1) }
    var u by remember { mutableStateOf("") }
    var destinoHint by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = palette.card,
        title = { Text(tr("Recuperar Acceso"), color = palette.textMain, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (step == 1) {
                    Text(tr("Enviaremos un código de 6 dígitos a tu correo verificado o bot de Telegram vinculado."), color = palette.textSec, fontSize = 12.sp)
                    ProInputField(value = u, onValueChange = { u = it }, placeholder = tr("Usuario o correo"), label = tr("Cuenta a recuperar"), palette = palette)
                } else {
                    Text(
                        text = trf("Ingresa el código de 6 dígitos enviado a %1\$s y define tu nueva contraseña.", destinoHint.ifBlank { "Telegram" }),
                        color = palette.green,
                        fontSize = 12.sp
                    )
                    ProInputField(value = code, onValueChange = { code = it.filter(Char::isDigit).take(6) }, placeholder = tr("6 dígitos"), label = tr("Código de 6 dígitos"), keyboardType = KeyboardType.Number, palette = palette)
                    ProInputField(value = p1, onValueChange = { p1 = it }, placeholder = tr("Nueva clave (>=6)"), label = tr("Nueva contraseña"), isPassword = true, palette = palette)
                    ProInputField(value = p2, onValueChange = { p2 = it }, placeholder = tr("Repite nueva clave"), label = tr("Confirmar clave"), isPassword = true, palette = palette)
                }
                if (err != null) Text(err!!, color = palette.red, fontSize = 11.5.sp)
            }
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = {
                    scope.launch {
                        busy = true; err = null
                        if (step == 1) {
                            val res = AppApiClient.recoverPasswordRequest(u)
                            busy = false
                            if (res.ok) {
                                destinoHint = res.data?.optString("destino", "")?.ifBlank { "Telegram" } ?: "Telegram"
                                step = 2
                            } else {
                                err = res.errorMsg ?: mTr("No se pudo solicitar el código")
                            }
                        } else {
                            val res = AppApiClient.recoverPasswordVerify(u, code, p1, p2)
                            busy = false
                            if (res.ok) {
                                onShowToast(res.data?.optString("msg") ?: mTr("Contraseña actualizada"))
                                onDismiss()
                            } else {
                                err = res.errorMsg ?: mTr("Código o contraseña inválidos")
                            }
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
            ) { Text(if (busy) "..." else if (step == 1) tr("Enviar Código") else tr("Restablecer Clave"), color = Color.White, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(tr("Cerrar"), color = palette.textMuted) } }
    )
}

@Composable
fun EmailVerifyOtpDialog(
    palette: MgPalette,
    apiKey: String,
    email: String,
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var cooldown by remember { mutableIntStateOf(0) }
    var err by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(cooldown) {
        if (cooldown > 0) {
            kotlinx.coroutines.delay(1000L)
            cooldown -= 1
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy && !sending) onDismiss() },
        containerColor = palette.card,
        title = { Text(tr("Verificar Correo Electrónico"), color = palette.textMain, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = trf("Ingresa el código opcional de 6 dígitos enviado a %1\$s para activar recuperación de clave por email.", email),
                    color = palette.textSec,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
                ProInputField(
                    value = code,
                    onValueChange = {
                        code = it.filter(Char::isDigit).take(6)
                        if (err != null) err = null
                    },
                    placeholder = "••••••",
                    label = tr("Código (6 dígitos)"),
                    keyboardType = KeyboardType.Number,
                    autoCorrect = false,
                    imeAction = ImeAction.Done,
                    palette = palette
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        enabled = !sending && !busy && cooldown == 0,
                        onClick = {
                            scope.launch {
                                sending = true
                                err = null
                                val res = AppApiClient.sendEmailVerificationCode(apiKey)
                                sending = false
                                if (res.ok) {
                                    if (res.data?.optBoolean("email_verificado", false) == true) {
                                        onShowToast(res.data.optString("msg", mTr("Correo verificado correctamente")))
                                        onVerified()
                                        onDismiss()
                                    } else {
                                        cooldown = 60
                                        onShowToast(res.data?.optString("msg", mTr("Código de 6 dígitos enviado")) ?: mTr("Código de 6 dígitos enviado"))
                                    }
                                } else {
                                    err = res.errorMsg ?: mTr("No se pudo enviar el código")
                                }
                            }
                        }
                    ) {
                        Text(
                            text = when {
                                sending -> "..."
                                cooldown > 0 -> trf("Reenviar (%1\$ds)", cooldown)
                                else -> tr("Reenviar código")
                            },
                            color = if (cooldown > 0) palette.textMuted else palette.cyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    TextButton(enabled = !busy && !sending, onClick = onDismiss) {
                        Text(tr("Verificar después"), color = palette.textMuted, fontSize = 12.sp)
                    }
                }
                err?.let { Text(it, color = palette.red, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && !sending && code.length == 6,
                onClick = {
                    scope.launch {
                        busy = true
                        err = null
                        val res = AppApiClient.verifyEmailCode(apiKey, code)
                        busy = false
                        if (res.ok) {
                            onShowToast(res.data?.optString("msg") ?: mTr("Correo verificado correctamente"))
                            onVerified()
                            onDismiss()
                        } else {
                            err = res.errorMsg ?: mTr("Código incorrecto o expirado")
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.green)
            ) {
                Text(if (busy) "..." else tr("Verificar Código"), color = Color(0xFF042F2E), fontWeight = FontWeight.ExtraBold)
            }
        }
    )
}

// ==================== 8. CONFIGURACIÓN DE LA APP (SEPARADA DE PERFIL) ====================
@Composable
fun ConfiguracionFullScreen(
    palette: MgPalette,
    isLightTheme: Boolean,
    themeMode: String,
    langMode: String,
    apiKey: String,
    usuario: UsuarioInfo,
    isGuest: Boolean = false,
    onBack: () -> Unit,
    onSetThemeMode: (String) -> Unit,
    onSetLangMode: (String) -> Unit,
    onSaved: () -> Unit,
    onCheckUpdate: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val esTecnico = remember(usuario.rol) { usuario.rol.equals("tecnico", ignoreCase = true) }
    val initTarifaStr = remember(usuario.tarifaKwh) {
        String.format(Locale.US, "%.4f", usuario.tarifaKwh).trimEnd('0').trimEnd('.').ifEmpty { "0" }
    }
    val initPoolStr = remember(usuario.comisionPool) {
        String.format(Locale.US, "%.2f", usuario.comisionPool).trimEnd('0').trimEnd('.').ifEmpty { "0" }
    }
    val initMinerUserStr = remember(usuario.minerUser) { usuario.minerUser.ifEmpty { "root" } }
    var tarifaTxt by remember(initTarifaStr) { mutableStateOf(initTarifaStr) }
    var poolTxt by remember(initPoolStr) { mutableStateOf(initPoolStr) }
    var minerUserTxt by remember(initMinerUserStr) { mutableStateOf(initMinerUserStr) }
    var minerPassTxt by remember { mutableStateOf("") }
    var showMinerPass by remember { mutableStateOf(false) }
    var savingParams by remember { mutableStateOf(false) }
    val paramsDirty = remember(tarifaTxt, poolTxt, minerUserTxt, minerPassTxt, initTarifaStr, initPoolStr, initMinerUserStr) {
        tarifaTxt.trim() != initTarifaStr.trim() ||
            poolTxt.trim() != initPoolStr.trim() ||
            minerUserTxt.trim() != initMinerUserStr.trim() ||
            minerPassTxt.isNotEmpty()
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        ModuleTopBar(
            title = tr("Configuración"),
            subtitle = tr("Apariencia, idioma y preferencias ASIC"),
            icon = MgIconType.SETTINGS,
            accent = palette.cyan,
            palette = palette,
            onBack = onBack
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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

            if (!isGuest && !esTecnico) {
                SectionCard(palette = palette) {
                    Text(tr("PARÁMETROS DE FLOTA & ACCESO ASIC"), color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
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
                            isPassword = !showMinerPass,
                            keyboardType = KeyboardType.Password,
                            palette = palette,
                            trailingContent = {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { showMinerPass = !showMinerPass }
                                        .padding(2.dp)
                                ) {
                                    MgVectorIcon(
                                        icon = if (showMinerPass) MgIconType.EYE_OFF else MgIconType.EYE,
                                        tint = palette.cyan,
                                        size = 15.dp
                                    )
                                }
                            }
                        )
                    }
                    Button(
                        onClick = {
                            if (savingParams || !paramsDirty) return@Button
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
                                if (res.ok) {
                                    minerPassTxt = ""
                                    onSaved()
                                }
                            }
                        },
                        enabled = !savingParams && paramsDirty,
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        shape = RoundedCornerShape(9.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (paramsDirty) palette.blue else palette.well,
                            disabledContainerColor = palette.well
                        )
                    ) {
                        val fgParams = if (paramsDirty && !savingParams) Color.White else palette.textMuted
                        MgVectorIcon(icon = MgIconType.SAVE, tint = fgParams, size = 14.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (savingParams) tr("Guardando...") else tr("Guardar Parámetros"), color = fgParams, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            SectionCard(palette = palette) {
                Text(tr("VERSIÓN Y ACTUALIZACIONES"), color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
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
            }
        }
    }
}
