package com.elminerogris.agente

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun AuthGateDialog(
    palette: MgPalette,
    isLightTheme: Boolean,
    themeMode: String,
    langMode: String,
    reasonNotice: String?,
    onSetThemeMode: (String) -> Unit,
    onSetLangMode: (String) -> Unit,
    onDismiss: () -> Unit,
    onLoginSuccess: (JSONObject) -> Unit,
    onShowToast: (String) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = palette.bg) {
            AuthPortalScreen(
                palette = palette,
                isLightTheme = isLightTheme,
                themeMode = themeMode,
                langMode = langMode,
                contextNotice = reasonNotice,
                embeddedInCuentaTab = false,
                onSetThemeMode = onSetThemeMode,
                onSetLangMode = onSetLangMode,
                onContinueAsGuest = onDismiss,
                onLoginSuccess = { resObj ->
                    onDismiss()
                    onLoginSuccess(resObj)
                },
                onShowToast = onShowToast
            )
        }
    }
}

@Composable
fun AuthPortalScreen(
    palette: MgPalette,
    isLightTheme: Boolean = false,
    themeMode: String = "auto",
    langMode: String = "auto",
    contextNotice: String? = null,
    embeddedInCuentaTab: Boolean = false,
    topPaddingExtra: Dp = 0.dp,
    bottomPaddingExtra: Dp = 0.dp,
    onSetThemeMode: (String) -> Unit = {},
    onSetLangMode: (String) -> Unit = {},
    onCheckUpdate: (() -> Unit)? = null,
    onContinueAsGuest: (() -> Unit)? = null,
    onLoginSuccess: (JSONObject) -> Unit,
    onShowToast: (String) -> Unit
) {
    var authTab by remember { mutableIntStateOf(0) } // 0 = Iniciar Sesión, 1 = Crear Cuenta
    var userOrEmail by remember { mutableStateOf("") }
    var regUsername by remember { mutableStateOf("") }
    var regEmail by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var passConfirm by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var rememberMe by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // 2FA TOTP step
    var requires2fa by remember { mutableStateOf(false) }
    var code2fa by remember { mutableStateOf("") }

    var showRecoverModal by remember { mutableStateOf(false) }
    var legalDocIsPrivacy by remember { mutableStateOf<Boolean?>(null) }
    val loginPassFocus = remember { FocusRequester() }
    val regEmailFocus = remember { FocusRequester() }
    val regPassFocus = remember { FocusRequester() }
    val regConfirmFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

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

    fun submitLogin(otp: String = "") {
        val uClean = userOrEmail.trim()
        val pClean = pass.replace("\r", "").replace("\n", "")
        if (uClean.isEmpty() || pClean.isEmpty()) {
            errorMsg = mTr("Ingresa tu usuario/correo y contraseña")
            return
        }
        if (requires2fa && otp.length < 6) {
            errorMsg = mTr("Ingresa el código 2FA de 6 dígitos.")
            return
        }
        loading = true
        errorMsg = null
        scope.launch {
            val res = AppApiClient.login(uClean, pClean, otp)
            loading = false
            if (res.ok && res.data != null) {
                requires2fa = false
                code2fa = ""
                onLoginSuccess(res.data)
            } else if (res.requires2fa) {
                val firstPrompt = !requires2fa
                requires2fa = true
                errorMsg = if (firstPrompt) null else mTr(res.errorMsg ?: "Código 2FA incorrecto")
            } else {
                errorMsg = mTr(res.errorMsg ?: "Credenciales incorrectas")
            }
        }
    }

    fun submitRegister() {
        val u = regUsername.trim()
        val em = regEmail.trim()
        if (u.length < 3 || u.contains(" ")) {
            errorMsg = mTr("El usuario debe tener entre 3 y 30 caracteres sin espacios.")
            return
        }
        if (!em.contains("@") || !em.contains(".")) {
            errorMsg = mTr("Ingresa un correo electrónico válido.")
            return
        }
        if (pass.length < 6) {
            errorMsg = mTr("La contraseña debe tener al menos 6 caracteres.")
            return
        }
        if (pass != passConfirm) {
            errorMsg = mTr("Las contraseñas no coinciden.")
            return
        }
        loading = true
        errorMsg = null
        scope.launch {
            val res = AppApiClient.registerUser(u, em, pass)
            loading = false
            if (res.ok && res.data != null) {
                onShowToast(res.data.optString("msg", mTr("¡Cuenta creada! Bienvenido a MinerGris.")))
                onLoginSuccess(res.data)
            } else {
                errorMsg = res.errorMsg ?: mTr("No se pudo crear la cuenta")
            }
        }
    }

    val passStrength = remember(pass) {
        if (pass.isEmpty()) 0
        else {
            var s = 0
            if (pass.length >= 6) s++
            if (pass.length >= 10) s++
            if (pass.any { it.isUpperCase() } && pass.any { it.isDigit() }) s++
            if (pass.any { !it.isLetterOrDigit() }) s++
            s
        }
    }

    val nextTheme = when (themeMode) {
        "auto" -> "dark"
        "dark" -> "light"
        else -> "auto"
    }
    val themeShortLbl = when (themeMode) {
        "auto" -> tr("Auto")
        "light" -> tr("Claro")
        else -> tr("Oscuro")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Fondo cuadriculado + halo radial idéntico a login.html web
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF3366FF).copy(alpha = if (isLightTheme) 0.10f else 0.18f), Color.Transparent),
                    center = Offset(size.width * 0.5f, 0f),
                    radius = size.width * 0.95f
                ),
                radius = size.width * 0.95f,
                center = Offset(size.width * 0.5f, 0f)
            )
            val stepPx = 34.dp.toPx()
            val gridCol = palette.borderSubtle.copy(alpha = if (isLightTheme) 0.45f else 0.30f)
            var x = 0f
            while (x < size.width) {
                drawLine(gridCol, Offset(x, 0f), Offset(x, size.height), strokeWidth = 0.7f)
                x += stepPx
            }
            var y = 0f
            while (y < size.height) {
                drawLine(gridCol, Offset(0f, y), Offset(size.width, y), strokeWidth = 0.7f)
                y += stepPx
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .then(if (bottomPaddingExtra == 0.dp) Modifier.navigationBarsPadding() else Modifier)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 18.dp,
                    end = 18.dp,
                    top = 14.dp + topPaddingExtra,
                    bottom = 14.dp + bottomPaddingExtra
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Barra superior: Seguir explorando (si aplica) + Selector Tema y 16 Idiomas
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onContinueAsGuest != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(palette.card)
                            .border(1.dp, palette.cyan.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                            .clickable { onContinueAsGuest() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        MgVectorIcon(icon = MgIconType.BACK, tint = palette.cyan, size = 13.dp)
                        AutoSizeSingleLineText(
                            text = tr("Explorar app"),
                            color = palette.cyan,
                            maxFontSize = 11.sp,
                            minFontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.green.copy(alpha = 0.12f))
                            .border(1.dp, palette.green.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(palette.green))
                        Text(tr("Modo Demo"), color = palette.green, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(palette.well)
                            .border(1.dp, palette.border, RoundedCornerShape(9.dp))
                            .clickable { onSetThemeMode(nextTheme) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MgVectorIcon(
                            icon = if (isLightTheme) MgIconType.SUN else MgIconType.MOON,
                            tint = if (themeMode == "auto") palette.cyan else palette.gold,
                            size = 13.dp
                        )
                        Text(themeShortLbl, color = palette.textSec, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    LanguagePickerDropdownChip(palette = palette, langMode = langMode, onSelectLangMode = onSetLangMode)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Hero Marca circular uniforme sin bordes recortados
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .shadow(
                        elevation = 14.dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = Color(0xFF3366FF),
                        spotColor = Color(0xFF38BDF8)
                    )
                    .clip(CircleShape)
                    .background(palette.card)
                    .border(1.2.dp, Color(0xFF38BDF8).copy(alpha = 0.42f), CircleShape)
                    .padding(11.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo_minergris),
                    contentDescription = "El Minero Gris",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = palette.textMain, fontWeight = FontWeight.ExtraBold)) {
                        append("El Minero ")
                    }
                    withStyle(SpanStyle(color = palette.cyan, fontWeight = FontWeight.Bold)) {
                        append("Gris")
                    }
                },
                fontSize = 24.sp,
                letterSpacing = (-0.4).sp
            )
            Text(
                text = tr("Plataforma de Telemetría y Control ASIC"),
                color = palette.textMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(7.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.card.copy(alpha = 0.85f))
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(999.dp))
                    .padding(horizontal = 11.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Antminer · WhatsMiner · Avalon · Braiins / VNISH",
                    color = palette.cyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
            }

            if (!contextNotice.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.blue.copy(alpha = 0.14f))
                        .border(1.dp, palette.cyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.LOCK, tint = palette.cyan, size = 16.dp)
                    Text(
                        text = contextNotice,
                        color = palette.textMain,
                        fontSize = 11.8.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 15.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Tarjeta principal de autenticación (.login-card web parity)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.card)
                    .border(
                        width = 1.2.dp,
                        color = if (authTab == 1 && !requires2fa) palette.green.copy(alpha = 0.45f) else Color(0xFF38BDF8).copy(alpha = 0.32f),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (requires2fa) {
                    // Paso 2FA (TOTP 6 dígitos)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.cyan.copy(alpha = 0.12f))
                                .border(1.dp, palette.cyan.copy(alpha = 0.38f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            MgVectorIcon(icon = MgIconType.SHIELD_CHECK, tint = palette.cyan, size = 24.dp)
                        }
                        Text(tr("Verificación en Dos Pasos (2FA)"), color = palette.textMain, fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = tr("Ingresa el código temporal de 6 dígitos generado en Google Authenticator o Authy."),
                            color = palette.textMuted,
                            fontSize = 11.5.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 15.sp
                        )
                    }

                    ProInputField(
                        value = code2fa,
                        onValueChange = { code2fa = it.filter(Char::isDigit).take(6) },
                        placeholder = "••••••",
                        label = tr("CÓDIGO DE SEGURIDAD"),
                        palette = palette,
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                        onDone = { submitLogin(code2fa) },
                        leadingContent = {
                            MgVectorIcon(icon = MgIconType.SHIELD, tint = palette.cyan, size = 15.dp)
                        }
                    )

                    if (errorMsg != null) {
                        AuthErrorBanner(errorMsg!!, palette)
                    }

                    ProMetallicButton(
                        text = if (loading) tr("Verificando...") else tr("Verificar e Ingresar"),
                        onClick = { submitLogin(code2fa) },
                        palette = palette,
                        loading = loading,
                        enabled = !loading
                    )

                    TextButton(
                        onClick = {
                            requires2fa = false
                            code2fa = ""
                            errorMsg = null
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(tr("← Volver al inicio de sesión"), color = palette.textMuted, fontSize = 12.sp)
                    }
                } else {
                    // Pestañas Segmented Pill: Iniciar Sesión | Crear Cuenta
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.wellDeep)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val isLogin = authTab == 0
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    if (isLogin) Brush.horizontalGradient(listOf(palette.blue.copy(alpha = 0.28f), palette.cyan.copy(alpha = 0.14f)))
                                    else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isLogin) palette.blue else Color.Transparent,
                                    shape = RoundedCornerShape(7.dp)
                                )
                                .clickable {
                                    authTab = 0
                                    errorMsg = null
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AutoSizeSingleLineText(
                                text = tr("Iniciar Sesión"),
                                color = if (isLogin) palette.cyan else palette.textMuted,
                                maxFontSize = 12.5.sp,
                                minFontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        val isReg = authTab == 1
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    if (isReg) Brush.horizontalGradient(listOf(palette.green.copy(alpha = 0.22f), palette.green.copy(alpha = 0.08f)))
                                    else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isReg) palette.green.copy(alpha = 0.65f) else Color.Transparent,
                                    shape = RoundedCornerShape(7.dp)
                                )
                                .clickable {
                                    authTab = 1
                                    errorMsg = null
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            AutoSizeSingleLineText(
                                text = tr("Crear Cuenta"),
                                color = if (isReg) palette.green else palette.textMuted,
                                maxFontSize = 12.5.sp,
                                minFontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (authTab == 0) {
                        // TAB 0: INICIAR SESIÓN
                        ProInputField(
                            value = userOrEmail,
                            onValueChange = {
                                userOrEmail = it.replace("\r", "").replace("\n", "")
                                if (errorMsg != null) errorMsg = null
                            },
                            placeholder = tr("Usuario o tu@correo.com"),
                            label = tr("USUARIO O CORREO ELECTRÓNICO"),
                            palette = palette,
                            keyboardType = KeyboardType.Email,
                            autoCorrect = false,
                            capitalization = KeyboardCapitalization.None,
                            imeAction = ImeAction.Next,
                            onNext = { loginPassFocus.requestFocus() },
                            leadingContent = {
                                MgVectorIcon(icon = MgIconType.USER, tint = palette.cyan, size = 15.dp)
                            }
                        )

                        ProInputField(
                            value = pass,
                            onValueChange = {
                                pass = it.replace("\r", "").replace("\n", "")
                                if (errorMsg != null) errorMsg = null
                            },
                            placeholder = "••••••••",
                            label = tr("CONTRASEÑA"),
                            palette = palette,
                            isPassword = !showPass,
                            keyboardType = KeyboardType.Password,
                            autoCorrect = false,
                            capitalization = KeyboardCapitalization.None,
                            imeAction = ImeAction.Done,
                            focusRequester = loginPassFocus,
                            onDone = { submitLogin() },
                            leadingContent = {
                                MgVectorIcon(icon = MgIconType.LOCK, tint = palette.cyan, size = 15.dp)
                            },
                            trailingContent = {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { showPass = !showPass }
                                        .padding(2.dp)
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
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { rememberMe = !rememberMe }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Checkbox(
                                    checked = rememberMe,
                                    onCheckedChange = { rememberMe = it },
                                    modifier = Modifier.size(18.dp),
                                    colors = CheckboxDefaults.colors(checkedColor = palette.blue)
                                )
                                Text(tr("Sesión segura"), color = palette.textMuted, fontSize = 11.5.sp)
                            }
                            Text(
                                text = tr("¿Olvidaste tu clave?"),
                                color = palette.cyan,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { showRecoverModal = true }
                            )
                        }

                        if (errorMsg != null) {
                            AuthErrorBanner(errorMsg!!, palette)
                        }

                        ProMetallicButton(
                            text = if (loading) tr("Autenticando...") else tr("Ingresar al Panel"),
                            onClick = { submitLogin() },
                            palette = palette,
                            loading = loading,
                            enabled = !loading
                        )
                    } else {
                        // TAB 1: CREAR CUENTA (PARIDAD WEB + FORTALEZA DE CLAVE)
                        ProInputField(
                            value = regUsername,
                            onValueChange = { regUsername = it.replace(" ", "").replace("\r", "").replace("\n", "") },
                            placeholder = tr("Ej: carlos_minero"),
                            label = tr("NOMBRE DE USUARIO"),
                            palette = palette,
                            keyboardType = KeyboardType.Ascii,
                            autoCorrect = false,
                            imeAction = ImeAction.Next,
                            onNext = { regEmailFocus.requestFocus() },
                            leadingContent = {
                                MgVectorIcon(icon = MgIconType.USER, tint = palette.green, size = 15.dp)
                            }
                        )

                        ProInputField(
                            value = regEmail,
                            onValueChange = { regEmail = it.trim().replace("\r", "").replace("\n", "") },
                            placeholder = "tu@correo.com",
                            label = tr("CORREO ELECTRÓNICO"),
                            palette = palette,
                            keyboardType = KeyboardType.Email,
                            autoCorrect = false,
                            imeAction = ImeAction.Next,
                            focusRequester = regEmailFocus,
                            onNext = { regPassFocus.requestFocus() },
                            leadingContent = {
                                MgVectorIcon(icon = MgIconType.GLOBE, tint = palette.green, size = 15.dp)
                            }
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            ProInputField(
                                value = pass,
                                onValueChange = { pass = it.replace("\r", "").replace("\n", "") },
                                placeholder = tr("Mínimo 6 caracteres"),
                                label = tr("CONTRASEÑA"),
                                palette = palette,
                                isPassword = !showPass,
                                keyboardType = KeyboardType.Password,
                                autoCorrect = false,
                                imeAction = ImeAction.Next,
                                focusRequester = regPassFocus,
                                onNext = { regConfirmFocus.requestFocus() },
                                leadingContent = {
                                    MgVectorIcon(icon = MgIconType.LOCK, tint = palette.green, size = 15.dp)
                                },
                                trailingContent = {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { showPass = !showPass }
                                            .padding(2.dp)
                                    ) {
                                        MgVectorIcon(
                                            icon = if (showPass) MgIconType.EYE_OFF else MgIconType.EYE,
                                            tint = palette.cyan,
                                            size = 16.dp
                                        )
                                    }
                                }
                            )
                            if (pass.isNotEmpty()) {
                                val (frac, sCol, sTxt) = when {
                                    passStrength <= 1 -> Triple(0.30f, palette.red, tr("Seguridad: Débil"))
                                    passStrength == 2 -> Triple(0.65f, palette.amber, tr("Seguridad: Media"))
                                    else -> Triple(1.0f, palette.green, tr("Seguridad: Fuerte"))
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(palette.borderSubtle)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(frac)
                                            .fillMaxHeight()
                                            .background(sCol)
                                    )
                                }
                                Text(
                                    text = sTxt,
                                    color = sCol,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        ProInputField(
                            value = passConfirm,
                            onValueChange = { passConfirm = it.replace("\r", "").replace("\n", "") },
                            placeholder = tr("Repite tu contraseña"),
                            label = tr("CONFIRMAR CONTRASEÑA"),
                            palette = palette,
                            isPassword = !showPass,
                            keyboardType = KeyboardType.Password,
                            autoCorrect = false,
                            isError = passConfirm.isNotEmpty() && passConfirm != pass,
                            imeAction = ImeAction.Done,
                            focusRequester = regConfirmFocus,
                            onDone = { submitRegister() },
                            leadingContent = {
                                MgVectorIcon(icon = MgIconType.SHIELD_CHECK, tint = palette.green, size = 15.dp)
                            }
                        )

                        if (errorMsg != null) {
                            AuthErrorBanner(errorMsg!!, palette)
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(palette.green.copy(alpha = 0.11f))
                                .border(1.dp, palette.green.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (BuildConfig.ES_GOOGLE_PLAY) {
                                    tr("★ Incluye 7 días Nivel Pro gratis al registrarte")
                                } else {
                                    tr("★ Activa 7 días Nivel Pro (20 ASICs) por \$0")
                                },
                                color = palette.green,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(listOf(Color(0xFF00E676), Color(0xFF00C853)))
                                )
                                .border(1.dp, Color(0xFF69F0AE), RoundedCornerShape(999.dp))
                                .clickable(enabled = !loading) { submitRegister() },
                            contentAlignment = Alignment.Center
                        ) {
                            if (loading) {
                                CircularProgressIndicator(color = Color(0xFF07120C), modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text(
                                    text = if (BuildConfig.ES_GOOGLE_PLAY) {
                                        tr("Crear Cuenta (7 días Pro gratis)")
                                    } else {
                                        tr("Probar Pro 7 días por \$0")
                                    },
                                    color = Color(0xFF07120C),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    if (onContinueAsGuest != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f).height(1.dp).background(palette.borderSubtle))
                            Text(tr("o"), color = palette.textMuted, fontSize = 11.sp)
                            Box(modifier = Modifier.weight(1f).height(1.dp).background(palette.borderSubtle))
                        }

                        OutlinedButton(
                            onClick = onContinueAsGuest,
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                            shape = RoundedCornerShape(999.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, palette.cyan.copy(alpha = 0.45f))
                        ) {
                            AutoSizeSingleLineText(
                                text = tr("Explorar app sin iniciar sesión →"),
                                color = palette.cyan,
                                maxFontSize = 12.5.sp,
                                minFontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Pie cifrado nube web parity
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(palette.green))
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = tr("Conexión Cifrada · Nube Activa"),
                            color = palette.textMuted,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            if (embeddedInCuentaTab && onCheckUpdate != null) {
                Spacer(modifier = Modifier.height(12.dp))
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
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = tr("Política de Privacidad"),
                    color = palette.textMuted,
                    fontSize = 11.5.sp,
                    modifier = Modifier.clickable { legalDocIsPrivacy = true }
                )
                Text("·", color = palette.textMuted, fontSize = 11.5.sp)
                Text(
                    text = tr("Términos de Uso"),
                    color = palette.textMuted,
                    fontSize = 11.5.sp,
                    modifier = Modifier.clickable { legalDocIsPrivacy = false }
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun AuthErrorBanner(msg: String, palette: MgPalette) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(palette.red.copy(alpha = 0.12f))
            .border(1.dp, palette.red.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MgVectorIcon(icon = MgIconType.ALERT_TRIANGLE, tint = palette.red, size = 15.dp)
        Text(
            text = msg,
            color = palette.red,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 16.sp
        )
    }
}
