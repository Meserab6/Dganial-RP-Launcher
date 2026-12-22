package com.dganialrp.launcher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import kotlinx.coroutines.delay
import android.graphics.BitmapFactory
import java.net.URL
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import java.security.MessageDigest
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import java.util.UUID
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private var NeonPurple by mutableStateOf(Color(0xFFB44CFF))
private var NeonBlue by mutableStateOf(Color(0xFF6677FF))
private var NeonCyan by mutableStateOf(Color(0xFF35E7FF))
private var LightAppearanceEnabled by mutableStateOf(false)
private var UiTextPrimary by mutableStateOf(Color.White)
private var UiAccentText by mutableStateOf(Color(0xFF35E7FF))
private var TextMuted by mutableStateOf(Color(0xFF9BA8C8))
private var PanelSurface by mutableStateOf(Color(0xE9111529))
private var Panel = Color(0xF0101424)

private fun applyAccentPalette(index: Int) {
    val colors = listOf(Color(0xFFB44CFF), Color(0xFF35A7FF), Color(0xFFFF4F9A), Color(0xFF25CFA5), Color(0xFFFFA52F))
    val color = colors[index.coerceIn(0, colors.lastIndex)]
    NeonPurple = color
    NeonBlue = color.copy(red = (color.red * 0.72f).coerceIn(0f, 1f), green = (color.green * 0.82f).coerceIn(0f, 1f), blue = (color.blue * 1.08f).coerceIn(0f, 1f))
    NeonCyan = if (index == 0) Color(0xFF35E7FF) else color.copy(alpha = 0.92f)
}

private fun applyAppearanceTheme(light: Boolean) {
    LightAppearanceEnabled = light
    UiTextPrimary = if (light) Color(0xFF182033) else Color.White
    UiAccentText = if (light) Color(0xFF006B80) else NeonCyan
    TextMuted = if (light) Color(0xFF46536A) else Color(0xFF9BA8C8)
    PanelSurface = if (light) Color(0xF7FFFFFF) else Color(0xE9111529)
    Panel = if (light) Color(0xFFF9FAFE) else Color(0xF0101424)
}

class MainActivity : ComponentActivity() {
    @Suppress("DEPRECATION")
    private fun enterImmersiveMode() {
        window.decorView.systemUiVisibility = (
            android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or android.view.View.SYSTEM_UI_FLAG_FULLSCREEN
                or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersiveMode()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enterImmersiveMode()
        val prefs = getSharedPreferences("dganial_auth", Context.MODE_PRIVATE)
        setContent { DganialLauncher(prefs) }
    }
}

private const val PASSWORD_HASH_VERSION = "pbkdf2_sha256_v1"
private const val PASSWORD_HASH_ITERATIONS = 120_000

private fun legacyHash(password: String, salt: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest((salt + password).toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
}

private fun hash(password: String, salt: String): String {
    val spec = PBEKeySpec(password.toCharArray(), salt.toByteArray(Charsets.UTF_8), PASSWORD_HASH_ITERATIONS, 256)
    return try {
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        bytes.joinToString("") { "%02x".format(it) }
    } finally {
        spec.clearPassword()
    }
}

private fun validUser(prefs: android.content.SharedPreferences, username: String, password: String): Boolean {
    val salt = prefs.getString("user_${username}_salt", null) ?: return false
    val expected = prefs.getString("user_${username}_hash", null) ?: return false
    val version = prefs.getString("user_${username}_hash_version", null)
    val candidate = if (version == PASSWORD_HASH_VERSION) hash(password, salt) else legacyHash(password, salt)
    val valid = MessageDigest.isEqual(expected.toByteArray(Charsets.UTF_8), candidate.toByteArray(Charsets.UTF_8))
    if (valid && version != PASSWORD_HASH_VERSION) {
        prefs.edit()
            .putString("user_${username}_hash", hash(password, salt))
            .putString("user_${username}_hash_version", PASSWORD_HASH_VERSION)
            .apply()
    }
    return valid
}

@Composable
private fun DganialLauncher(prefs: android.content.SharedPreferences) {
    var username by remember { mutableStateOf(prefs.getString("logged_in_user", "") ?: "") }
    var avatarUri by remember(username) { mutableStateOf(prefs.getString("avatar_uri_$username", null)) }
    var password by remember { mutableStateOf("") }
    var loggedIn by remember { mutableStateOf(username.isNotBlank() && prefs.contains("user_${username}_salt")) }
    var serverSelected by rememberSaveable { mutableStateOf(true) }
    var authScreen by rememberSaveable { mutableStateOf("welcome") }
    var error by remember { mutableStateOf("") }
    var authBusy by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf("home") }
    var customKeyboard by remember { mutableStateOf(prefs.getBoolean("custom_keyboard", true)) }
    fun setCustomKeyboard(enabled: Boolean) { customKeyboard = enabled; prefs.edit().putBoolean("custom_keyboard", enabled).apply() }
    val context = LocalContext.current
    val launcherScope = rememberCoroutineScope()
    val installedPackageInfo = remember {
        try { context.packageManager.getPackageInfo(context.packageName, 0) } catch (_: Exception) { null }
    }
    val installedLauncherBuild = remember(installedPackageInfo) {
        try {
            if (Build.VERSION.SDK_INT >= 28) installedPackageInfo?.longVersionCode ?: 0L
            else {
                @Suppress("DEPRECATION")
                installedPackageInfo?.versionCode?.toLong() ?: 0L
            }
        } catch (_: Exception) { 0L }
    }
    val installedAppVersion = installedPackageInfo?.versionName?.takeIf { it.isNotBlank() } ?: "—"
    var availableLauncherUpdate by remember { mutableStateOf<Long?>(null) }
    var updateCheckCompleted by remember { mutableStateOf(false) }
    var updateCheckError by remember { mutableStateOf("") }
    var updateDownloadBusy by remember { mutableStateOf(false) }
    var updateDownloadMessage by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            val updateCheck = withContext(Dispatchers.IO) {
                val apiVersion = runCatching {
                    val connection = (URL("https://api.github.com/repos/Meserab6/Dganial-RP-Launcher/releases/latest").openConnection() as java.net.HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 8000
                        readTimeout = 10000
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("User-Agent", "Dganial-RP-Launcher")
                        setRequestProperty("Cache-Control", "no-cache")
                        useCaches = false
                    }
                    try {
                        if (connection.responseCode !in 200..299) error("GitHub API HTTP ${connection.responseCode}")
                        val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                        release.optString("tag_name").removePrefix("launcher-").toLongOrNull()
                            ?: error("GitHub API returned an invalid release tag")
                    } finally {
                        connection.disconnect()
                    }
                }.getOrNull()

                if (apiVersion != null) {
                    Triple(true, apiVersion, "")
                } else {
                    val fallback = runCatching {
                        val connection = (URL("https://github.com/Meserab6/Dganial-RP-Launcher/releases/latest").openConnection() as java.net.HttpURLConnection).apply {
                            requestMethod = "GET"
                            connectTimeout = 8000
                            readTimeout = 10000
                            instanceFollowRedirects = true
                            setRequestProperty("User-Agent", "Dganial-RP-Launcher")
                            setRequestProperty("Cache-Control", "no-cache")
                            useCaches = false
                        }
                        try {
                            if (connection.responseCode !in 200..299) error("GitHub releases HTTP ${connection.responseCode}")
                            val finalPath = connection.url.path
                            val page = connection.inputStream.bufferedReader().use { it.readText() }
                            val tag = Regex("/releases/tag/launcher-(\\d+)").find(finalPath)
                                ?: Regex("/releases/tag/launcher-(\\d+)").find(page)
                            tag?.groupValues?.get(1)?.toLongOrNull()
                                ?: error("Could not read latest release tag")
                        } finally {
                            connection.disconnect()
                        }
                    }.getOrNull()
                    if (fallback != null) Triple(true, fallback, "")
                    else Triple(false, null, "Не удалось связаться с сервером обновлений. Повторяем проверку автоматически.")
                }
            }
            if (updateCheck.first) {
                availableLauncherUpdate = updateCheck.second?.takeIf { it > installedLauncherBuild }
                updateCheckError = ""
            } else {
                updateCheckError = updateCheck.third
            }
            updateCheckCompleted = true
            delay(30 * 1000L)
        }
    }
    fun installLauncherUpdate() {
        if (updateDownloadBusy) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            updateDownloadMessage = "Разреши установку приложений для Dganial RP и нажми «Обновить» ещё раз."
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            return
        }
        updateDownloadBusy = true
        updateDownloadMessage = "Скачиваем обновление…"
        launcherScope.launch {
            try {
                val apkFile = withContext(Dispatchers.IO) {
                    val target = File(context.cacheDir, "updates/Dganial-RP.apk")
                    target.parentFile?.mkdirs()
                    val connection = (URL("https://github.com/Meserab6/Dganial-RP-Launcher/releases/latest/download/Dganial-RP.apk").openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 15000
                        readTimeout = 30000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "Dganial-RP-Launcher")
                        useCaches = false
                    }
                    try {
                        if (connection.responseCode !in 200..299) error("Сервер вернул код ${connection.responseCode}")
                        connection.inputStream.use { input -> target.outputStream().use { output -> input.copyTo(output) } }
                        if (target.length() < 1_000_000L) error("Файл обновления загружен не полностью")
                    } finally {
                        connection.disconnect()
                    }
                    target
                }
                val apkUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
                val installIntent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                    data = apkUri
                    flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
                    putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                }
                context.startActivity(installIntent)
                updateDownloadMessage = "Подтверди установку в системном окне Android."
            } catch (e: Exception) {
                updateDownloadMessage = "Не удалось обновить: ${e.message ?: "ошибка загрузки"}"
            } finally {
                updateDownloadBusy = false
            }
        }
    }
    var pendingAvatarUri by remember { mutableStateOf<Uri?>(null) }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && username.isNotBlank()) pendingAvatarUri = uri
    }
    pendingAvatarUri?.let { sourceUri ->
        AvatarCropDialog(
            sourceUri = sourceUri,
            onCancel = { pendingAvatarUri = null },
            onConfirm = { croppedBitmap ->
                val selectedUsername = username
                launcherScope.launch {
                    val savedUri = saveAvatarToAppStorage(context, croppedBitmap, selectedUsername)
                    if (savedUri != null) {
                        prefs.edit().putString("avatar_uri_$selectedUsername", savedUri).apply()
                        avatarUri = savedUri
                        page = "home"
                    }
                    pendingAvatarUri = null
                }
            }
        )
    }
    val background = Brush.linearGradient(
        colors = listOf(Color(0xFF090D12), Color(0xFF151D26), Color(0xFF20163A))
    )

    MaterialTheme(colorScheme = if (LightAppearanceEnabled) lightColorScheme(
        primary = NeonPurple,
        secondary = NeonCyan,
        background = Color(0xFFE8EDF6),
        surface = Panel
    ) else darkColorScheme(
        primary = NeonPurple,
        secondary = NeonCyan,
        background = Color(0xFF090D12),
        surface = Panel
    )) {
        Box(Modifier.fillMaxSize().background(background)) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
            if (!serverSelected && loggedIn) {
                ServerSelectionScreen(
                    onSelectServer = {
                        prefs.edit().putString("selected_server_id", "origins_01").putString("selected_server_name", "Истоки").apply()
                        serverSelected = true
                        page = "play"
                    }
                )
            } else if (!loggedIn) {
                LoginScreen(
                    screen = authScreen,
                    customKeyboard = customKeyboard,
                    username = username,
                    onUsernameChange = { username = it; error = "" },
                    password = password,
                    onPasswordChange = { password = it; error = "" },
                    error = error,
                    busy = authBusy,
                    onChoose = { authScreen = it; error = "" },
                    onBack = { authScreen = "welcome"; error = "" },
                    onLogin = {
                        if (username.isBlank() || password.isBlank()) {
                            error = "Заполни никнейм и пароль"
                        } else if (!authBusy) {
                            val loginName = username.trim()
                            val loginPassword = password
                            authBusy = true
                            launcherScope.launch {
                                val isValid = withContext(Dispatchers.Default) { validUser(prefs, loginName, loginPassword) }
                                authBusy = false
                                if (isValid) {
                                    username = loginName
                                    prefs.edit().putString("logged_in_user", username).apply()
                                    password = ""
                                    loggedIn = true
                                    page = "home"
                                    error = ""
                                } else {
                                    error = "Неверный никнейм или пароль"
                                }
                            }
                        }
                    },
                    onRegister = { newName, newPassword ->
                        val cleanName = newName.trim()
                        when {
                            !cleanName.matches(Regex("[A-Za-z0-9_]{3,20}")) -> "Ник: 3–20 символов, латиница, цифры или _"
                            newPassword.length < 6 -> "Пароль должен содержать минимум 6 символов"
                            prefs.contains("user_${cleanName}_salt") -> "Этот ник уже занят"
                            authBusy -> "Подожди, создаём профиль"
                            else -> {
                                authBusy = true
                                launcherScope.launch {
                                    val salt = UUID.randomUUID().toString()
                                    val passwordHash = withContext(Dispatchers.Default) { hash(newPassword, salt) }
                                    prefs.edit()
                                        .putString("user_${cleanName}_salt", salt)
                                        .putString("user_${cleanName}_hash", passwordHash)
                                        .putString("user_${cleanName}_hash_version", PASSWORD_HASH_VERSION)
                                        .apply()
                                    username = cleanName
                                    prefs.edit().putString("logged_in_user", cleanName).apply()
                                    password = ""
                                    authBusy = false
                                    loggedIn = true
                                    page = "home"
                                    error = ""
                                }
                                ""
                            }
                        }
                    }
                )
            } else {
                MainScreen(
                    username = username,
                    page = page,
                    customKeyboard = customKeyboard,
                    appVersion = installedAppVersion,
                    onCustomKeyboardChange = ::setCustomKeyboard,
                    avatarUri = avatarUri,
                    accountCount = prefs.all.keys.count { it.startsWith("user_") && it.endsWith("_salt") },
                    onPickAvatar = { avatarPicker.launch(arrayOf("image/*")) },
                    onChangePassword = { current, next ->
                        when {
                            !validUser(prefs, username, current) -> "Текущий пароль указан неверно"
                            next.length < 6 -> "Новый пароль должен содержать минимум 6 символов"                            else -> {
                                val salt = UUID.randomUUID().toString()
                                prefs.edit()
                                    .putString("user_${username}_salt", salt)
                                    .putString("user_${username}_hash", hash(next, salt))
                                    .putString("user_${username}_hash_version", PASSWORD_HASH_VERSION)
                                    .apply()
                                ""
                            }
                        }
                    },
                    onDeleteAccount = {
                        val avatarValue = prefs.getString("avatar_uri_$username", null)
                        try {
                            val avatarUri = avatarValue?.let { Uri.parse(it) }
                            if (avatarUri?.scheme == "file") avatarUri.path?.let { File(it).delete() }
                        } catch (_: Exception) { }
                        val editor = prefs.edit()
                        prefs.all.keys.filter { it.startsWith("user_${username}_") || it == "avatar_uri_$username" }.forEach { editor.remove(it) }
                        editor.remove("logged_in_user").apply()
                        loggedIn = false
                        username = ""
                        password = ""
                        page = "home"
                    },
                    onPage = { target -> if (target == "play") { serverSelected = false } else page = target },
                    onLogout = {
                        loggedIn = false
                        prefs.edit().remove("logged_in_user").apply()
                        username = ""
                        password = ""
                        page = "home"
                    },
                    availableUpdate = availableLauncherUpdate,
                    updateCheckCompleted = updateCheckCompleted,
                    updateCheckError = updateCheckError,
                    updateDownloadBusy = updateDownloadBusy,
                    updateDownloadMessage = updateDownloadMessage,
                    onInstallUpdate = { installLauncherUpdate() }
                )
            }
                }
            }
            AnimatedVisibility(
                visible = availableLauncherUpdate != null,
                enter = slideInVertically(initialOffsetY = { -it }, animationSpec = tween(320)) + fadeIn(animationSpec = tween(220)),
                exit = slideOutVertically(targetOffsetY = { -it }, animationSpec = tween(220)) + fadeOut(animationSpec = tween(180)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                availableLauncherUpdate?.let { buildNumber ->
                    LauncherUpdateBanner(buildNumber, updateDownloadBusy, updateDownloadMessage, ::installLauncherUpdate)
                }
            }
            AnimatedVisibility(
                visible = updateCheckError.isNotBlank() && availableLauncherUpdate == null,
                enter = fadeIn(animationSpec = tween(220)),
                exit = fadeOut(animationSpec = tween(180)),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xF02B2630)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFB74D))
                ) {
                    Text(
                        text = updateCheckError,
                        color = Color(0xFFFFD180),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LauncherUpdateBanner(buildNumber: Long, downloading: Boolean, status: String, onDownload: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xF01B2B3A)),
        border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan.copy(alpha = 0.75f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("ДОСТУПНО ОБНОВЛЕНИЕ", color = UiAccentText, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Text("Новая версия · 0.4.$buildNumber", color = UiTextPrimary, fontSize = 11.sp, maxLines = 1)
            }
            Button(
                onClick = onDownload,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NeonPurple),
                shape = RoundedCornerShape(9.dp)
            ) {
                Text(if (downloading) "ЗАГРУЗКА…" else "ОБНОВИТЬ", color = UiTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
        }
        if (status.isNotBlank()) {
            Text(status, modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp), color = TextMuted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun ServerSelectionScreen(onSelectServer: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        CrmpBackground(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color(0xC9090D12)))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxHeight < 440.dp || maxWidth < 900.dp
            Column(
                Modifier.fillMaxSize().padding(horizontal = if (compact) 18.dp else 42.dp, vertical = if (compact) 12.dp else 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("DGANIAL", color = UiTextPrimary, fontSize = if (compact) 25.sp else 34.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                Text("ВЫБОР ИГРОВОГО СЕРВЕРА", color = UiAccentText, fontSize = if (compact) 11.sp else 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Spacer(Modifier.height(if (compact) 16.dp else 24.dp))
                Card(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = PanelSurface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan.copy(alpha = 0.7f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(if (compact) 16.dp else 22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("01", color = NeonCyan, fontSize = if (compact) 24.sp else 30.sp, fontWeight = FontWeight.Black)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("🌅 ИСТОКИ", color = UiTextPrimary, fontSize = if (compact) 19.sp else 23.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                                Text("DGANIAL RP • ПЕРВЫЙ СЕРВЕР", color = UiAccentText, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            }
                            Surface(shape = RoundedCornerShape(20.dp), color = Color(0x3325CFA5)) {
                                Text("ОТКРЫТ", modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = Color(0xFF72E6B8), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text("Первый мир Dganial RP. Начни свою историю с нуля.", color = TextMuted, fontSize = if (compact) 11.sp else 12.sp)
                        Text("Игровое подключение и серверная часть находятся в разработке.", color = TextMuted.copy(alpha = 0.8f), fontSize = 9.sp)
                        Spacer(Modifier.height(5.dp))
                        Button(
                            onClick = onSelectServer,
                            modifier = Modifier.fillMaxWidth().height(if (compact) 44.dp else 50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                        ) {
                            Text("ВЫБРАТЬ «ИСТОКИ»", fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("ПОСЛЕ ВЫБОРА — ВХОД ИЛИ РЕГИСТРАЦИЯ АККАУНТА", color = TextMuted, fontSize = 9.sp, textAlign = TextAlign.Center, letterSpacing = 0.5.sp)
            }
        }
    }
}

@Composable
private fun LoginScreen(
    screen: String,
    customKeyboard: Boolean,
    username: String,
    onUsernameChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    error: String,
    busy: Boolean,
    onChoose: (String) -> Unit,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onRegister: (String, String) -> String
) {
    var confirmPassword by remember { mutableStateOf("") }
    val authScrollState = rememberScrollState()
    val authScope = rememberCoroutineScope()
    val authDensity = LocalDensity.current
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var localRegisterError by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize()) {
        CrmpBackground(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Color(0xC9090D12)))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Phone landscape can be wide in dp but still too short for the two-column layout.
            val compactLayout = maxWidth < 900.dp || maxHeight < 440.dp
            val authCardMaxHeight = minOf(290.dp, (maxHeight - 20.dp).coerceAtLeast(220.dp))
            val authCardWidth = minOf(410.dp, (maxWidth - 28.dp).coerceAtLeast(180.dp))
            Row(
                Modifier.fillMaxSize().padding(
                    horizontal = if (compactLayout) 14.dp else 26.dp,
                    vertical = if (compactLayout) 10.dp else 18.dp
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (compactLayout) Arrangement.Center else Arrangement.spacedBy(24.dp)
            ) {
                if (!compactLayout) {
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("DGANIAL", color = UiTextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                            Text("ROLE PLAY  /  MOBILE WORLD", color = UiAccentText, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.2.sp)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text("ТВОЙ ГОРОД.", color = UiTextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
                            Text("ТВОЯ ИСТОРИЯ.", color = UiAccentText, fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
                            Text("Создай персонажа, найди своё место в городе и начни путь с нуля.", color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.size(7.dp).background(NeonCyan, RoundedCornerShape(50)))
                                Text("ПРОЕКТ В РАЗРАБОТКЕ", color = UiAccentText, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                            }
                        }
                        Text("DGANIAL RP  •  OFFICIAL LAUNCHER  •  v0.4.x", color = TextMuted.copy(alpha = 0.75f), fontSize = 10.sp, letterSpacing = 1.sp)
                    }
                }
                AnimatedVisibility(
                    modifier = if (compactLayout) Modifier.width(authCardWidth) else Modifier.weight(1f),
                    visible = true,
                    enter = fadeIn(tween(520)) +
                        slideInVertically(initialOffsetY = { it / 12 }, animationSpec = tween(520)) +
                        scaleIn(initialScale = 0.96f, animationSpec = tween(520))
                ) {
            Card(
                modifier = Modifier.fillMaxWidth().widthIn(min = 180.dp, max = 410.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = PanelSurface),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF394653)),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
            ) {
                Column(
                    Modifier
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                        .heightIn(max = authCardMaxHeight)
                        .verticalScroll(authScrollState),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text("АККАУНТ ИГРОКА", color = UiAccentText, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                    Spacer(Modifier.height(5.dp))
                    // Keep one auth layout active at a time to prevent form controls overlapping.
                    when (screen) {
                        "welcome" -> {
                            Text("Добро пожаловать", color = UiTextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Black)
                            Text("Войди в профиль или создай новый аккаунт.", color = TextMuted, fontSize = 11.sp)
                            Spacer(Modifier.height(20.dp))
                            Button(
                                onClick = { onChoose("login") },
                                modifier = Modifier.fillMaxWidth().height(47.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                            ) { Text("ВОЙТИ В АККАУНТ", fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp) }
                            Spacer(Modifier.height(9.dp))
                            OutlinedButton(
                                onClick = { onChoose("register") },
                                modifier = Modifier.fillMaxWidth().height(47.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan)
                            ) { Text("СОЗДАТЬ АККАУНТ", fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp) }
                            Spacer(Modifier.height(9.dp))
                            SocialAuthPlaceholder()
                        }
                        else -> {
                            Text(if (screen == "login") "С возвращением" else "Новый персонаж", color = UiTextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Black)
                            Text(if (screen == "login") "Введи данные своего профиля." else "Заполни данные для регистрации.", color = TextMuted, fontSize = 11.sp)
                            Spacer(Modifier.height(13.dp))
                            DganialInputField(
                                value = username, onValueChange = { onUsernameChange(it); localRegisterError = "" },
                                label = "Никнейм", placeholder = "Например, Nick_Name",
                                customKeyboard = customKeyboard, password = false,
                                keyboardType = KeyboardType.Ascii,
                                onKeyboardShown = {
                                    authScope.launch {
                                        kotlinx.coroutines.delay(220)
                                        authScrollState.animateScrollBy(with(authDensity) { 35.dp.toPx() })
                                    }
                                }
                            )
                            Text("3–20 символов • латиница, цифры и _", color = TextMuted, fontSize = 9.sp)
                            Spacer(Modifier.height(8.dp))
                            DganialInputField(
                                value = password, onValueChange = { onPasswordChange(it); localRegisterError = "" },
                                label = "Пароль", customKeyboard = customKeyboard, password = true,
                                visible = passwordVisible,
                                onToggleVisibility = { passwordVisible = !passwordVisible },
                                onKeyboardShown = {
                                    authScope.launch {
                                        kotlinx.coroutines.delay(220)
                                        authScrollState.animateScrollBy(with(authDensity) { 75.dp.toPx() })
                                    }
                                }
                            )
                            if (screen == "register") {
                                PasswordStrengthIndicator(password)
                                Spacer(Modifier.height(8.dp))
                                DganialInputField(
                                    value = confirmPassword, onValueChange = { confirmPassword = it; localRegisterError = "" },
                                    label = "Повтори пароль", customKeyboard = customKeyboard, password = true,
                                    visible = confirmPasswordVisible,
                                    onToggleVisibility = { confirmPasswordVisible = !confirmPasswordVisible },
                                    onKeyboardShown = {
                                    authScope.launch {
                                        kotlinx.coroutines.delay(220)
                                        authScrollState.animateScrollBy(with(authDensity) { 115.dp.toPx() })
                                    }
                                }
                                )
                            }
                            if (error.isNotEmpty() || localRegisterError.isNotEmpty()) {
                                Spacer(Modifier.height(7.dp))
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(9.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF351B2A)),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x99FF788B))
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("!", color = Color(0xFFFF9AAA), fontWeight = FontWeight.Black, fontSize = 14.sp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(localRegisterError.ifEmpty { error }, color = Color(0xFFFFB7C2), fontSize = 10.sp, lineHeight = 13.sp)
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    if (screen == "login") onLogin()
                                    else if (password != confirmPassword) localRegisterError = "Пароли не совпадают"
                                    else { localRegisterError = onRegister(username, password) }
                                },
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                enabled = !busy,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                            ) { Text(if (busy) "ПОДОЖДИ…" else if (screen == "login") "ВОЙТИ" else "ЗАРЕГИСТРИРОВАТЬСЯ", fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp) }
                            Spacer(Modifier.height(5.dp))
                            SocialAuthPlaceholder()
                            TextButton(
                                onClick = {
                                    localRegisterError = ""
                                    confirmPassword = ""
                                    onChoose(if (screen == "login") "register" else "login")
                                },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text(
                                    if (screen == "login") "НЕТ АККАУНТА? СОЗДАТЬ" else "УЖЕ ЕСТЬ АККАУНТ? ВОЙТИ",
                                    color = UiAccentText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                            TextButton(onClick = {
                                localRegisterError = ""
                                confirmPassword = ""
                                onBack()
                            }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                Text("←  К ВЫБОРУ", color = TextMuted, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text("ЗАЩИЩЁННЫЙ ЛОКАЛЬНЫЙ ПРОФИЛЬ", color = TextMuted.copy(alpha = 0.7f), fontSize = 10.sp, letterSpacing = 0.8.sp)
                }
            }
                }
            }
        }
    }
}

@Composable
private fun PasswordStrengthIndicator(password: String) {
    val score = listOf(
        password.length >= 8,
        password.any { it.isLowerCase() } && password.any { it.isUpperCase() },
        password.any { it.isDigit() },
        password.any { !it.isLetterOrDigit() }
    ).count { it }
    val label = when {
        password.isEmpty() -> "Используй от 8 символов для надёжного пароля"
        score <= 1 -> "Слабый пароль"
        score == 2 -> "Средний пароль"
        score == 3 -> "Хороший пароль"
        else -> "Надёжный пароль"
    }
    val tint = when {
        score <= 1 -> Color(0xFFFF788B)
        score == 2 -> Color(0xFFFFC56B)
        score == 3 -> NeonCyan
        else -> Color(0xFF75E6A5)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(4) { index ->
                Box(
                    Modifier.weight(1f).height(4.dp)
                        .background(if (index < score) tint else Color(0xFF394653), RoundedCornerShape(50))
                )
            }
        }
        Text(label, color = if (password.isEmpty()) TextMuted else tint, fontSize = 9.sp)
    }
}

@Composable
private fun SocialAuthPlaceholder() {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("ИЛИ ЧЕРЕЗ СОЦСЕТЬ", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = { },
                enabled = false,
                modifier = Modifier.weight(1f).height(32.dp),
                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                shape = RoundedCornerShape(8.dp)
            ) { Text("Google · скоро", fontSize = 10.sp) }
            OutlinedButton(
                onClick = { },
                enabled = false,
                modifier = Modifier.weight(1f).height(32.dp),
                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                shape = RoundedCornerShape(8.dp)
            ) { Text("Apple ID · скоро", fontSize = 10.sp) }
        }
        Text("Потребуется подключение защищённой серверной авторизации.", color = TextMuted, fontSize = 11.sp, lineHeight = 9.sp)
    }
}

@Composable
private fun GameBackdrop() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color(0xFF090D12), Color(0xFF17152F), Color(0xFF0B1016))
            )
        )
        drawCircle(Color(0xFFB44CFF).copy(alpha = 0.10f), radius = size.minDimension * 0.34f, center = Offset(size.width * 0.78f, size.height * 0.28f))
        drawCircle(Color(0xFF536CFF).copy(alpha = 0.08f), radius = size.minDimension * 0.28f, center = Offset(size.width * 0.2f, size.height * 0.42f))
        val base = size.height * 0.76f
        val widths = listOf(0.055f, 0.075f, 0.045f, 0.09f, 0.06f, 0.08f, 0.05f, 0.075f, 0.055f, 0.085f, 0.05f)
        val heights = listOf(0.23f, 0.34f, 0.19f, 0.42f, 0.29f, 0.37f, 0.22f, 0.32f, 0.25f, 0.39f, 0.2f)
        var x = 0f
        widths.forEachIndexed { index, width ->
            val w = size.width * width
            val h = size.height * heights[index]
            drawRect(Color(0xFF17152F), Offset(x, base - h), Size(w, h))
            val cols = (w / 13f).toInt().coerceAtLeast(1)
            val rows = (h / 19f).toInt().coerceAtLeast(1)
            for (row in 0 until rows) for (col in 0 until cols) {                val wx = x + 5f + col * 12f
                val wy = base - h + 8f + row * 17f
                drawRect(Color(0xFF35E7FF).copy(alpha = 0.13f), Offset(wx, wy), Size(3.5f, 5f))
            }
            x += w + size.width * 0.012f
        }
        val road = Path().apply {
            moveTo(size.width * 0.39f, base)
            lineTo(size.width * 0.61f, base)
            lineTo(size.width * 0.94f, size.height)
            lineTo(size.width * 0.06f, size.height)
            close()
        }
        drawPath(road, Color(0xFF0A0E13))
        drawLine(Color(0xFFB44CFF).copy(alpha = 0.28f), Offset(size.width * 0.39f, base), Offset(size.width * 0.06f, size.height), strokeWidth = 2f)
        drawLine(Color(0xFF536CFF).copy(alpha = 0.22f), Offset(size.width * 0.61f, base), Offset(size.width * 0.94f, size.height), strokeWidth = 2f)
        drawLine(UiTextPrimary.copy(alpha = 0.22f), Offset(size.width * 0.5f, base + 8f), Offset(size.width * 0.5f, size.height), strokeWidth = 2f)
    }
}


@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun DganialInputField(
    value: String, onValueChange: (String) -> Unit, label: String,
    customKeyboard: Boolean, password: Boolean, placeholder: String = "",
    keyboardType: KeyboardType = if (password) KeyboardType.Password else KeyboardType.Text,
    visible: Boolean = false, onToggleVisibility: (() -> Unit)? = null,
    onKeyboardShown: (() -> Unit)? = null
) {
    var fieldValue by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value)) }
    var textLayoutResult by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    var focused by remember { mutableStateOf(false) }
    val caretTransition = rememberInfiniteTransition(label = "input-caret")
    val caretAlpha by caretTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 560, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "input-caret-blink"
    )
    var keyboardVisible by remember { mutableStateOf(false) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val fieldScope = rememberCoroutineScope()
    val fieldInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val fieldPressed by fieldInteraction.collectIsPressedAsState()
    LaunchedEffect(fieldPressed, focused, customKeyboard) {
        if (fieldPressed && focused && customKeyboard) keyboardVisible = true
    }
    LaunchedEffect(keyboardVisible, customKeyboard) {
        if (keyboardVisible && customKeyboard) {
            kotlinx.coroutines.delay(180)
            bringIntoViewRequester.bringIntoView()
            onKeyboardShown?.invoke()
        }
    }
    var russian by remember { mutableStateOf(true) }
    var shifted by remember { mutableStateOf(false) }
    var symbols by remember { mutableStateOf(false) }
    val screenConfiguration = androidx.compose.ui.platform.LocalConfiguration.current
    // Keep the custom keyboard compact on every form factor. Width gives tablet
    // keys room to spread horizontally; height is capped so the input stays visible.
    val keyboardKeyHeight = minOf(
        screenConfiguration.screenWidthDp / 18f,
        screenConfiguration.screenHeightDp / 24f
    ).coerceIn(34f, 46f).dp
    LaunchedEffect(value) {
        if (value != fieldValue.text) fieldValue = fieldValue.copy(text = value, selection = androidx.compose.ui.text.TextRange(value.length))
    }
    fun insert(text: String) {
        val left = minOf(fieldValue.selection.start, fieldValue.selection.end)
        val right = maxOf(fieldValue.selection.start, fieldValue.selection.end)
        val updated = fieldValue.text.replaceRange(left, right, text)
        fieldValue = androidx.compose.ui.text.input.TextFieldValue(updated, androidx.compose.ui.text.TextRange(left + text.length))
        onValueChange(updated)
    }
    fun backspace() {
        val left = minOf(fieldValue.selection.start, fieldValue.selection.end)
        val right = maxOf(fieldValue.selection.start, fieldValue.selection.end)
        if (left != right) {
            val updated = fieldValue.text.removeRange(left, right)
            fieldValue = androidx.compose.ui.text.input.TextFieldValue(updated, androidx.compose.ui.text.TextRange(left))
            onValueChange(updated)
        } else if (left > 0) {
            val updated = fieldValue.text.removeRange(left - 1, left)
            fieldValue = androidx.compose.ui.text.input.TextFieldValue(updated, androidx.compose.ui.text.TextRange(left - 1))
            onValueChange(updated)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = if (focused) NeonCyan else TextMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        Row(
            Modifier.fillMaxWidth()
                .height(52.dp)
                .border(
                    androidx.compose.foundation.BorderStroke(1.dp, if (focused) NeonCyan else Color(0xFF5966A8)),
                    RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.foundation.text.BasicTextField(
                value = fieldValue,
                onValueChange = { fieldValue = it; onValueChange(it.text) },
                // A read-only focused field keeps the caret/selection but prevents
                // Android IME from opening alongside the in-app keyboard.
                readOnly = customKeyboard,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = UiTextPrimary, fontSize = 14.sp),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, showKeyboardOnFocus = !customKeyboard),
                visualTransformation = if (password && !visible) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                // Draw our own cursor for the custom keyboard; the system caret can disappear on read-only fields.
                cursorBrush = androidx.compose.ui.graphics.SolidColor(if (customKeyboard) Color.Transparent else NeonCyan),
                onTextLayout = { textLayoutResult = it },
                interactionSource = fieldInteraction,
                modifier = Modifier.weight(1f)
                    .bringIntoViewRequester(bringIntoViewRequester)
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused && customKeyboard) keyboardVisible = true
                        if (!it.isFocused) keyboardVisible = false
                    }
                    .clickable(
                        indication = null,
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    ) {
                        focused = true
                        if (customKeyboard) keyboardVisible = true
                    },
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (fieldValue.text.isEmpty() && placeholder.isNotEmpty()) {
                            Text(placeholder, color = TextMuted, fontSize = 13.sp)
                        }
                        innerTextField()
                        if (customKeyboard && focused && keyboardVisible) {
                            Canvas(Modifier.matchParentSize()) {
                                val layout = textLayoutResult
                                if (layout != null) {
                                    val cursorOffset = fieldValue.selection.end.coerceIn(0, layout.layoutInput.text.length)
                                    val cursorRect = layout.getCursorRect(cursorOffset)
                                    drawLine(
                                        color = UiAccentText.copy(alpha = caretAlpha),
                                        start = Offset(cursorRect.left, cursorRect.top),
                                        end = Offset(cursorRect.left, cursorRect.bottom),
                                        strokeWidth = 2.dp.toPx()
                                    )
                                }
                            }
                        }
                    }
                }
            )
            if (onToggleVisibility != null) {
                TextButton(onClick = onToggleVisibility, contentPadding = PaddingValues(0.dp)) {
                    Text(if (visible) "СКРЫТЬ" else "ПОКАЗАТЬ", color = UiAccentText, fontSize = 9.sp)
                }
            }
        }
        if (customKeyboard && keyboardVisible) {
            val popupBottomPaddingPx = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.roundToPx() }
            val rows = if (symbols) listOf("1234567890", "@#$%&*-+()", "/:;!?.,'") else if (russian)
                listOf("йцукенгшщзх", "фывапролджэ", "ячсмитьбю")
            else listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
            androidx.compose.ui.window.Popup(
                popupPositionProvider = object : androidx.compose.ui.window.PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: androidx.compose.ui.unit.IntRect,
                        windowSize: androidx.compose.ui.unit.IntSize,
                        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                        popupContentSize: androidx.compose.ui.unit.IntSize
                    ): androidx.compose.ui.unit.IntOffset {
                        return androidx.compose.ui.unit.IntOffset(
                            (windowSize.width - popupContentSize.width) / 2,
                            (windowSize.height - popupContentSize.height - popupBottomPaddingPx).coerceAtLeast(0)
                        )
                    }
                },
                onDismissRequest = { keyboardVisible = false },
                properties = androidx.compose.ui.window.PopupProperties(
                    focusable = false,
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false
                )
            ) {
                Box(
                    Modifier.fillMaxSize().clickable(
                        indication = null,
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    ) { keyboardVisible = false },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Column(
                        Modifier.fillMaxWidth(0.94f).widthIn(max = 900.dp).padding(bottom = 10.dp)
                            .background(PanelSurface, RoundedCornerShape(12.dp)).padding(horizontal = 6.dp, vertical = 7.dp)
                            .clickable(
                                indication = null,
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            ) {},
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("DGANIAL KEYBOARD", color = UiAccentText, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            KeyboardKey(if (russian) "🇷🇺" else "🇬🇧", true, Modifier.width(42.dp), keyboardKeyHeight) { russian = !russian; symbols = false }
                            KeyboardKey("⌄", true, Modifier.width(38.dp), keyboardKeyHeight) { keyboardVisible = false }
                        }
                        rows.forEachIndexed { index, row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (index == 2 && !symbols) KeyboardKey(if (shifted) "⇧" else "↑", true, Modifier.weight(1.15f), keyboardKeyHeight) { shifted = !shifted }
                                row.forEach { char ->
                                    val key = if (shifted && !symbols) char.uppercaseChar().toString() else char.toString()
                                    KeyboardKey(key, false, Modifier.weight(1f), keyboardKeyHeight) { insert(key); if (shifted) shifted = false }
                                }
                                if (index == 2) KeyboardKey("⌫", true, Modifier.weight(1.25f), keyboardKeyHeight, ::backspace)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            KeyboardKey(if (symbols) "АБВ" else "?123", true, Modifier.weight(1.25f), keyboardKeyHeight) { symbols = !symbols }
                            KeyboardKey("ПРОБЕЛ", false, Modifier.weight(4f), keyboardKeyHeight) { insert(" ") }
                            KeyboardKey("↵", true, Modifier.weight(1.25f), keyboardKeyHeight) { keyboardVisible = false }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardKey(label: String, accent: Boolean, modifier: Modifier = Modifier, keyHeight: androidx.compose.ui.unit.Dp = 38.dp, onClick: () -> Unit) {
    Box(modifier.height(keyHeight).background(if (accent) Color(0xFF352752) else Color(0xFF202B40), RoundedCornerShape(6.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = if (accent) NeonCyan else UiTextPrimary, fontSize = (keyHeight.value * if (label.length > 1) 0.27f else 0.38f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun neonFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = NeonCyan,
    unfocusedBorderColor = Color(0xFF5966A8),
    focusedLabelColor = NeonCyan,
    cursorColor = NeonCyan,
    focusedTextColor = UiTextPrimary,
    unfocusedTextColor = UiTextPrimary
)

@Composable
private fun CrmpBackground(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val appearancePrefs = remember { context.getSharedPreferences("dganial_settings", Context.MODE_PRIVATE) }
    var glowIntensity by remember { mutableFloatStateOf(appearancePrefs.getFloat("glow_intensity", 1f)) }
    var backgroundMotionSpeed by remember { mutableFloatStateOf(appearancePrefs.getFloat("background_motion_speed", 1f)) }
    var animationMode by remember { mutableStateOf(appearancePrefs.getString("animation_mode", "full") ?: "full") }
    val effectiveMotionSpeed = if (animationMode == "off") 0.0001f else backgroundMotionSpeed
    DisposableEffect(appearancePrefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            when (key) {
                "glow_intensity" -> glowIntensity = prefs.getFloat("glow_intensity", 1f)
                "background_motion_speed" -> backgroundMotionSpeed = prefs.getFloat("background_motion_speed", 1f)
                "animation_mode" -> animationMode = prefs.getString("animation_mode", "full") ?: "full"
            }
        }
        appearancePrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { appearancePrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var gameImage by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(Unit) {
        if (gameImage == null) {
            gameImage = withContext(Dispatchers.IO) {
                try {
                    val resourceId = R.drawable.dganial_background_clean
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeResource(context.resources, resourceId, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1000) sample *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeResource(context.resources, resourceId, options)?.asImageBitmap()
                } catch (_: Exception) {
                    null
                }
            }
        }
    }
    val ambientMotion = rememberInfiniteTransition(label = "dganial_ambient")
    val imageZoom by ambientMotion.animateFloat(
        initialValue = 1f,
        targetValue = 1.045f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = (14000f / effectiveMotionSpeed).toInt().coerceAtLeast(1000), easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "background_zoom"
    )
    val glowPulse by ambientMotion.animateFloat(
        initialValue = 0.10f,
        targetValue = 0.23f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = (3600f / effectiveMotionSpeed).toInt().coerceAtLeast(500), easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "neon_pulse"
    )
    val lightSweep by ambientMotion.animateFloat(
        initialValue = -0.25f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = (10500f / effectiveMotionSpeed).toInt().coerceAtLeast(1000), easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "light_sweep"
    )
    Box(modifier.background(Color(0xFF080B12))) {
        if (gameImage != null) {
            Image(
                bitmap = gameImage!!,
                contentDescription = "Фоновый игровой скриншот Dganial RP",
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = imageZoom
                    scaleY = imageZoom
                },
                contentScale = ContentScale.Crop
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            val glowRadius = size.minDimension * 0.32f
            drawCircle(
                color = NeonPurple.copy(alpha = (glowPulse * glowIntensity).coerceIn(0f, 0.65f)),
                radius = glowRadius,
                center = Offset(size.width * (0.72f - lightSweep * 0.10f), size.height * 0.28f)
            )
            drawCircle(
                color = UiAccentText.copy(alpha = (glowPulse * 0.42f * glowIntensity).coerceIn(0f, 0.5f)),
                radius = glowRadius * 0.72f,
                center = Offset(size.width * (0.18f + lightSweep * 0.08f), size.height * 0.72f)
            )
            val sweepX = size.width * lightSweep
            drawLine(
                color = UiAccentText.copy(alpha = (0.10f * glowIntensity).coerceIn(0f, 0.25f)),
                start = Offset(sweepX - size.width * 0.16f, 0f),
                end = Offset(sweepX + size.width * 0.16f, size.height),
                strokeWidth = size.width * 0.035f
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to Color(0xF5080A10),
                    0.34f to Color(0xC9080A10),
                    0.68f to Color(0x65080A10),
                    1f to Color(0x35080A10)
                )
            )
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x77050910),
                    0.42f to Color.Transparent,
                    1f to Color(0xD9080A10)
                )
            )
        )
    }
}
@Composable
private fun MainScreen(username: String, page: String, customKeyboard: Boolean, appVersion: String, onCustomKeyboardChange: (Boolean) -> Unit, avatarUri: String?, accountCount: Int, onPickAvatar: () -> Unit, onChangePassword: (String, String) -> String, onDeleteAccount: () -> Unit, onPage: (String) -> Unit, onLogout: () -> Unit, availableUpdate: Long?, updateCheckCompleted: Boolean, updateCheckError: String, updateDownloadBusy: Boolean, updateDownloadMessage: String, onInstallUpdate: () -> Unit) {
    var sectionPanel by remember { mutableStateOf<String?>(null) }
    val homeConfiguration = LocalConfiguration.current
    val homeWidthDp = homeConfiguration.screenWidthDp
    val homeHeightDp = homeConfiguration.screenHeightDp
    // Landscape phones are often wide in dp but short; account for both axes.
    val compactDevice = homeWidthDp < 900 && homeHeightDp < 500
    val narrowDevice = homeWidthDp < 700
    val appearanceContext = LocalContext.current
    val appearancePrefs = remember { appearanceContext.getSharedPreferences("dganial_settings", Context.MODE_PRIVATE) }
    applyAccentPalette(appearancePrefs.getInt("accent_color", 0))
    var lightAppearance by remember { mutableStateOf(appearancePrefs.getBoolean("light_theme", false)) }
    DisposableEffect(appearancePrefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == "light_theme") lightAppearance = prefs.getBoolean("light_theme", false)
        }
        appearancePrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { appearancePrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    applyAppearanceTheme(lightAppearance)
    Box(Modifier.fillMaxSize()) {
        // Один и тот же игровой фон и анимация в обеих темах.
        CrmpBackground(Modifier.fillMaxSize())
        if (lightAppearance) {
            // Лёгкое осветление фонового изображения, не заменяя его.
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.12f)))
        }
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val mode = appearancePrefs.getString("animation_mode", if (appearancePrefs.getBoolean("reduce_animations", false)) "off" else "full") ?: "full"
                val speed = appearancePrefs.getFloat("transition_speed", 1f)
                val inDuration = when (mode) { "off" -> 1; "smooth" -> (340f / speed).toInt().coerceAtLeast(80); else -> (180f / speed).toInt().coerceAtLeast(40) }
                val outDuration = when (mode) { "off" -> 1; "smooth" -> (280f / speed).toInt().coerceAtLeast(80); else -> (140f / speed).toInt().coerceAtLeast(40) }
                fadeIn(tween(inDuration)) togetherWith fadeOut(tween(outDuration))
            },
            label = "launcher-page-transition"
        ) { animatedPage ->
        if (animatedPage != "home") {
            FullPageScreen(animatedPage, username, avatarUri, accountCount, customKeyboard, appVersion, onCustomKeyboardChange, onPickAvatar, onChangePassword, onDeleteAccount, onPage, onLogout, availableUpdate = availableUpdate, updateCheckCompleted = updateCheckCompleted, updateCheckError = updateCheckError, updateDownloadBusy = updateDownloadBusy, updateDownloadMessage = updateDownloadMessage, onInstallUpdate = onInstallUpdate)
        } else {
            Column(
                Modifier.fillMaxSize().padding(
                    horizontal = if (compactDevice) 12.dp else 22.dp,
                    vertical = if (compactDevice) 5.dp else 10.dp
                ),
                verticalArrangement = Arrangement.spacedBy(if (compactDevice) 5.dp else 9.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().height(if (compactDevice) 38.dp else 46.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            "DGANIAL",
                            color = UiTextPrimary,
                            fontSize = if (compactDevice) 16.sp else 18.sp,
                            lineHeight = if (compactDevice) 17.sp else 19.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 2.5.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            "ROLE PLAY",
                            color = if (LightAppearanceEnabled) Color(0xFF5941A8) else Color(0xFFB5A0FF),
                            fontSize = if (compactDevice) 8.sp else 10.sp,
                            lineHeight = if (compactDevice) 10.sp else 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Card(
                        onClick = { sectionPanel = "account" },
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = PanelSurface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x665E6D9A))
                    ) {
                        Row(
                            Modifier.padding(horizontal = if (compactDevice) 7.dp else 10.dp, vertical = if (compactDevice) 4.dp else 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ProfileAvatar(username, avatarUri, if (compactDevice) 24.dp else 29.dp)
                            Column(
                                modifier = Modifier.widthIn(max = if (compactDevice) 82.dp else 108.dp).height(if (compactDevice) 25.dp else 29.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    "АККАУНТ",
                                    color = TextMuted,
                                    fontSize = 8.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    username,
                                    color = UiTextPrimary,
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                            Text("›", color = UiAccentText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth().height(if (compactDevice) 25.dp else 32.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(if (compactDevice) 4.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("СОЦСЕТИ", color = TextMuted, fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp)
                    Spacer(Modifier.width(2.dp))
                    SocialLinkButton("VK")
                    SocialLinkButton("TELEGRAM")
                    SocialLinkButton("DISCORD")
                    SocialLinkButton("YOUTUBE")
                    SocialLinkButton("TWITCH")
                    SocialLinkButton("САЙТ")
                    SocialLinkButton("ФОРУМ")
                }

                val navItems = listOf(
                    "ГЛАВНАЯ" to "home",
                    "ПРОЕКТ" to "about",
                    "НОВОСТИ" to "news",
                    "АККАУНТ" to "account",
                    "НАСТРОЙКИ" to "settings"
                )
                Row(
                    Modifier.fillMaxWidth().height(if (compactDevice) 36.dp else 34.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (compactDevice) 4.dp else 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    navItems.forEach { item ->
                        Card(
                            onClick = { if (item.second == "home") { sectionPanel = null; onPage("home") } else sectionPanel = item.second },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = RoundedCornerShape(7.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (item.second == (sectionPanel ?: page)) { if (LightAppearanceEnabled) Color(0xFFE7DDFB) else Color(0xFF38205B) } else { if (LightAppearanceEnabled) Color(0xF2FFFFFF) else Color(0xA8171D2B) }
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (item.second == (sectionPanel ?: page)) NeonPurple.copy(alpha = 0.9f) else UiTextPrimary.copy(alpha = 0.07f)
                            )
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    item.first,
                                    color = if (item.second == (sectionPanel ?: page)) { if (LightAppearanceEnabled) Color(0xFF3B236E) else UiTextPrimary } else { if (LightAppearanceEnabled) Color(0xFF263247) else Color(0xFFB8BFCA) },
                                    fontSize = 8.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    fontWeight = if (item.second == (sectionPanel ?: page)) FontWeight.Black else FontWeight.Medium,
                                    letterSpacing = 0.1.sp
                                )
                            }
                        }
                    }
                }

                Row(
                    Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    Column(
                        Modifier.weight(1f).fillMaxHeight().padding(end = if (compactDevice) 0.dp else 4.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(Modifier.width(20.dp).height(2.dp).background(NeonCyan, RoundedCornerShape(2.dp)))
                            Text(
                                "МОБИЛЬНЫЙ ROLE PLAY",
                                color = if (LightAppearanceEnabled) Color(0xFF5941A8) else Color(0xFFB7A1FF),
                                fontSize = if (compactDevice) 8.sp else 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = if (compactDevice) 1.sp else 1.7.sp
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "ТВОЙ ГОРОД.",
                            color = UiTextPrimary,
                            fontSize = if (narrowDevice) 21.sp else if (compactDevice) 24.sp else 28.sp,
                            lineHeight = if (narrowDevice) 23.sp else if (compactDevice) 26.sp else 30.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.2.sp
                        )
                        Text(
                            "ТВОИ ПРАВИЛА.",
                            color = UiTextPrimary,
                            fontSize = if (narrowDevice) 19.sp else if (compactDevice) 21.sp else 24.sp,
                            lineHeight = if (narrowDevice) 21.sp else if (compactDevice) 23.sp else 27.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.1.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Создай персонажа и начни собственную историю в мире Dganial RP.",
                            color = if (LightAppearanceEnabled) Color(0xFF334155) else Color(0xFFD0D5DE),
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            maxLines = 2
                        )
                        Spacer(Modifier.height(if (compactDevice) 6.dp else 13.dp))
                        Button(
                            onClick = { onPage("play") },
                            modifier = Modifier.width(if (compactDevice) 154.dp else 174.dp).height(if (compactDevice) 36.dp else 41.dp),
                            shape = RoundedCornerShape(7.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7446D8)),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 5.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("▶", color = UiTextPrimary, fontSize = 11.sp)
                                Spacer(Modifier.width(9.dp))
                                Text("ВОЙТИ В ИГРУ", color = UiTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 0.9.sp)
                            }
                        }
                    }

                    Card(
                        modifier = Modifier.width(if (compactDevice) 148.dp else 174.dp),
                        shape = RoundedCornerShape(13.dp),
                        colors = CardDefaults.cardColors(containerColor = PanelSurface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x665C5C9B)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(if (compactDevice) 9.dp else 13.dp),
                            verticalArrangement = Arrangement.spacedBy(if (compactDevice) 5.dp else 8.dp)
                        ) {
                            Text("СТАТУС ПРОЕКТА", color = TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(7.dp).background(Color(0xFFFFB45C), RoundedCornerShape(50)))
                                Text("ПРЕДАЛЬФА", color = UiTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp)
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(UiTextPrimary.copy(alpha = 0.12f)))
                            Text("ИГРОВОЙ МИР", color = if (LightAppearanceEnabled) Color(0xFF58647A) else Color(0xFFB9C1CD), fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Text("В РАЗРАБОТКЕ", color = UiTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Black)
                            Text(
                                "Сервер и игровой клиент пока не подключены.",
                                color = if (LightAppearanceEnabled) Color(0xFF263247) else Color(0xFFD0D5DE),
                                fontSize = 10.sp,
                                lineHeight = 13.sp
                            )
                            Box(
                                Modifier.fillMaxWidth().background(Color(0x332D8C9C), RoundedCornerShape(7.dp)).padding(8.dp)
                            ) {
                                Text("ЛАУНЧЕР АКТИВЕН", color = UiAccentText, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 0.6.sp)
                            }
                        }
                    }
                }
            }
            }
        }
        AnimatedVisibility(
            visible = sectionPanel != null,
            enter = fadeIn(tween(160)) + slideInVertically(initialOffsetY = { it }, animationSpec = tween(320)),
            exit = fadeOut(tween(120)) + slideOutVertically(targetOffsetY = { it }, animationSpec = tween(220))
        ) {
            sectionPanel?.let { selectedSection ->
                LauncherSectionBottomSheet(
                    page = selectedSection, username = username, avatarUri = avatarUri,
                    accountCount = accountCount, customKeyboard = customKeyboard, appVersion = appVersion,
                    onCustomKeyboardChange = onCustomKeyboardChange, onPickAvatar = onPickAvatar,
                    onChangePassword = onChangePassword, onDeleteAccount = onDeleteAccount, onLogout = onLogout,
                    onPage = { next -> if (next == "home") sectionPanel = null else sectionPanel = next },
                    onDismiss = { sectionPanel = null }
                )
            }
        }
    }
}

@Composable
private fun LauncherSectionBottomSheet(
    page: String, username: String, avatarUri: String?, accountCount: Int,
    customKeyboard: Boolean, appVersion: String,
    onCustomKeyboardChange: (Boolean) -> Unit, onPickAvatar: () -> Unit,
    onChangePassword: (String, String) -> String, onDeleteAccount: () -> Unit,
    onLogout: () -> Unit, onPage: (String) -> Unit, onDismiss: () -> Unit
) {
    AnimatedVisibility(
        visible = true,
        enter = fadeIn(tween(160)) + slideInVertically(initialOffsetY = { it }),
        exit = fadeOut(tween(120)) + slideOutVertically(targetOffsetY = { it })
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Keep the launcher navigation row visible above the phone sheet.
            // Tablet sizing and placement stay exactly as in the expanded layout.
            val compactSheet = maxWidth < 900.dp && maxHeight < 500.dp
            val phoneTopInset = 124.dp
            val sheetMaxHeight = if (compactSheet) (maxHeight - phoneTopInset).coerceAtLeast(160.dp) else (maxHeight - 162.dp).coerceAtLeast(160.dp)
            val sheetTopInset = if (compactSheet) phoneTopInset else 140.dp
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().padding(top = sheetTopInset).background(Color(0x99040812)).clickable { onDismiss() })
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.98f).widthIn(max = 920.dp)
                        .heightIn(max = sheetMaxHeight)
                        .background(if (LightAppearanceEnabled) Color(0xFFFAFBFF) else Color(0xF00C111E), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                        .border(1.dp, if (LightAppearanceEnabled) Color(0xFFD3D9E5) else Color(0x665C5C9B), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                        .padding(horizontal = if (compactSheet) 8.dp else 10.dp, vertical = 8.dp)
                ) {
                Box(Modifier.align(Alignment.CenterHorizontally).width(42.dp).height(4.dp).background(Color(0xFF65708A), RoundedCornerShape(50.dp)))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (page) { "news" -> "НОВОСТИ"; "account" -> "МОЙ АККАУНТ"; "settings" -> "НАСТРОЙКИ"; "settings_appearance" -> "ВНЕШНИЙ ВИД"; "settings_notifications" -> "УВЕДОМЛЕНИЯ"; "settings_downloads" -> "ЗАГРУЗКА И ОБНОВЛЕНИЯ"; "settings_advanced" -> "ДОПОЛНИТЕЛЬНО"; "settings_about" -> "О ЛАУНЧЕРЕ"; else -> "О ПРОЕКТЕ" },
                        color = UiTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) { Text("ЗАКРЫТЬ  ×", color = UiAccentText, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                }
                Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp))) {
                    FullPageScreen(
                        page, username, avatarUri, accountCount, customKeyboard, appVersion,
                        onCustomKeyboardChange, onPickAvatar, onChangePassword, onDeleteAccount, onPage, onLogout,
                        showNavigation = false
                    )
                }
            }
        }
    }
}

    }

@Composable
private fun ProjectBottomSheet(visible: Boolean, onDismiss: () -> Unit) {
    val screenHeight = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(160)) + slideInVertically(initialOffsetY = { it }),
        exit = fadeOut(tween(120)) + slideOutVertically(targetOffsetY = { it })
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Color(0x99040812)).clickable { onDismiss() })
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.98f).widthIn(max = 920.dp)
                    .heightIn(max = screenHeight * 0.76f)
                    .background(if (LightAppearanceEnabled) Color(0xFFFAFBFF) else Color(0xF00C111E), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .border(1.dp, if (LightAppearanceEnabled) Color(0xFFD3D9E5) else Color(0x665C5C9B), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).width(42.dp).height(4.dp).background(Color(0xFF65708A), RoundedCornerShape(50.dp)))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("РАЗДЕЛ ЛАУНЧЕРА", color = TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                        Text("О ПРОЕКТЕ", color = UiTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 0.7.sp)
                    }
                    TextButton(onClick = onDismiss) { Text("ЗАКРЫТЬ  ×", color = UiAccentText, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                    Card(Modifier.weight(1.25f), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = PanelSurface), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x665C5C9B))) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("О ПРОЕКТЕ", color = UiAccentText, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                            Text("СВОЙ МИР. СВОИ ПРАВИЛА.", color = UiTextPrimary, fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black)
                            Text("Dganial RP — проект мобильной ролевой игры. Мы готовим собственный игровой мир, в котором развитие персонажа и решения игрока станут основой истории.", color = if (LightAppearanceEnabled) Color(0xFF263247) else Color(0xFFD8DDE4), fontSize = 11.sp, lineHeight = 15.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                InfoChip("КАРТА", "LARGE")
                                InfoChip("ГРАФИКА", "BALANCED")
                                InfoChip("КЛИЕНТ", "CUSTOM")
                            }
                        }
                    }
                    Column(Modifier.weight(0.9f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = PanelSurface), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x665C5C9B))) {
                            Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("ТЕКУЩИЙ ЭТАП", color = TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.size(7.dp).background(Color(0xFFFFB45C), RoundedCornerShape(50)))
                                    Text("ПРЕДАЛЬФА", color = UiTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Black)
                                }
                                Text("Разрабатывается", color = if (LightAppearanceEnabled) Color(0xFF344054) else Color(0xFFD8DDE4), fontSize = 10.sp)
                            }
                        }
                        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = PanelSurface), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x3355DDEB))) {
                            Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("УЖЕ РАБОТАЕТ", color = UiAccentText, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                                Text("• Лаунчер и навигация", color = UiTextPrimary, fontSize = 10.sp)
                                Text("• Локальный аккаунт", color = UiTextPrimary, fontSize = 10.sp)
                                Text("• Настройки профиля", color = UiTextPrimary, fontSize = 10.sp)
                            }
                        }
                        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = PanelSurface), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x3355DDEB))) {
                            Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("ДАЛЬШЕ ПО ПЛАНУ", color = if (LightAppearanceEnabled) Color(0xFF5941A8) else Color(0xFFB7A1FF), fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                                Text("• Игровой клиент", color = UiTextPrimary, fontSize = 10.sp)
                                Text("• Серверная часть", color = UiTextPrimary, fontSize = 10.sp)
                                Text("• Тестирование", color = UiTextPrimary, fontSize = 10.sp)
                                Text("Эти функции ещё не подключены.", color = TextMuted, fontSize = 9.sp, lineHeight = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SocialLinkButton(label: String) {
    OutlinedButton(
        onClick = { },
        enabled = false,
        modifier = Modifier.height(32.dp),
        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (LightAppearanceEnabled) Color(0xFF6670A8) else Color(0xFF6677FF)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (LightAppearanceEnabled) Color(0xFF293B67) else Color(0xFFB8C6FF), disabledContentColor = if (LightAppearanceEnabled) Color(0xFF293B67) else Color(0xFFB8C6FF))
    ) {
        Text(label, color = if (LightAppearanceEnabled) Color(0xFF293B67) else Color(0xFFB8C6FF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp)
    }
}

private suspend fun saveAvatarToAppStorage(context: Context, bitmap: android.graphics.Bitmap, username: String): String? = withContext(Dispatchers.IO) {
    try {
        val safeName = username.replace(Regex("[^A-Za-z0-9_]"), "_")
        val target = File(context.filesDir, "avatar_${safeName}_${System.currentTimeMillis()}.jpg")
        target.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
        Uri.fromFile(target).toString()
    } catch (_: Exception) { null }
}

@Composable
private fun AvatarCropDialog(
    sourceUri: Uri,
    onCancel: () -> Unit,
    onConfirm: (android.graphics.Bitmap) -> Unit
) {
    val context = LocalContext.current
    var sourceBitmap by remember(sourceUri) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var zoom by remember(sourceUri) { mutableFloatStateOf(1f) }
    var pan by remember(sourceUri) { mutableStateOf(Offset.Zero) }
    var previewSidePx by remember(sourceUri) { mutableFloatStateOf(480f) }
    LaunchedEffect(sourceUri) {
        sourceBitmap = withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(sourceUri)?.use { BitmapFactory.decodeStream(it) }
            } catch (_: Exception) { null }
        }
    }
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = PanelSurface,
        title = { Text("Настройка аватара", color = UiTextPrimary, fontWeight = FontWeight.Black) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Передвигай фото и меняй масштаб двумя пальцами. В круг попадёт аватар.", color = TextMuted, fontSize = 12.sp)
                val bmp = sourceBitmap
                if (bmp != null) {
                    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f).clip(androidx.compose.foundation.shape.CircleShape)) {
                        val side = constraints.maxWidth.toFloat()
                        val baseScale = maxOf(side / bmp.width, side / bmp.height)
                        Canvas(
                            Modifier.fillMaxSize().onSizeChanged { previewSidePx = it.width.toFloat() }
                                .pointerInput(bmp, zoom, pan) {
                                    detectTransformGestures { _, delta, scaleChange, _ ->
                                        zoom = (zoom * scaleChange).coerceIn(1f, 5f)
                                        pan = Offset(
                                            (pan.x + delta.x).coerceIn(-side * 2f, side * 2f),
                                            (pan.y + delta.y).coerceIn(-side * 2f, side * 2f)
                                        )
                                    }
                                }
                        ) {
                            val w = bmp.width * baseScale * zoom
                            val h = bmp.height * baseScale * zoom
                            drawImage(
                                bmp.asImageBitmap(),
                                dstOffset = IntOffset(((size.width - w) / 2f + pan.x).toInt(), ((size.height - h) / 2f + pan.y).toInt()),
                                dstSize = IntSize(w.toInt(), h.toInt())
                            )
                            drawCircle(UiTextPrimary.copy(alpha = 0.95f), radius = size.minDimension * 0.49f, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("МАСШТАБ", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 1f..5f, modifier = Modifier.weight(1f))
                    }
                } else {
                    Text("Не удалось открыть фотографию.", color = Color(0xFFFF9AAA))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = sourceBitmap != null,
                onClick = {
                    val bmp = sourceBitmap ?: return@TextButton
                    val side = previewSidePx
                    val baseScale = maxOf(side / bmp.width, side / bmp.height)
                    val scale = baseScale * zoom
                    val cropSize = (side / scale).toInt().coerceIn(1, minOf(bmp.width, bmp.height))
                    val centerX = (bmp.width / 2f - pan.x / scale).toInt()
                    val centerY = (bmp.height / 2f - pan.y / scale).toInt()
                    val left = (centerX - cropSize / 2).coerceIn(0, bmp.width - cropSize)
                    val top = (centerY - cropSize / 2).coerceIn(0, bmp.height - cropSize)
                    onConfirm(android.graphics.Bitmap.createBitmap(bmp, left, top, cropSize, cropSize))
                }
            ) { Text("СОХРАНИТЬ", color = UiAccentText, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("ОТМЕНА", color = TextMuted) } }
    )
}

@Composable
private fun ProfileAvatar(username: String, avatarUri: String?, size: androidx.compose.ui.unit.Dp = 64.dp) {
    val context = LocalContext.current
    var bitmap by remember(avatarUri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(avatarUri) {
        bitmap = null
        bitmap = if (avatarUri.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            try {
                val uri = Uri.parse(avatarUri)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options)?.asImageBitmap() }
            } catch (_: Exception) { null }
        }
    }
    Box(
        Modifier.size(size)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(Color(0xFF29213F)),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap!!,
                contentDescription = "Фото профиля",
                modifier = Modifier.fillMaxSize().clip(androidx.compose.foundation.shape.CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(username.firstOrNull()?.uppercase() ?: "D", color = UiTextPrimary, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Black)
        }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FullPageScreen(
    page: String,
    username: String,
    avatarUri: String?,
    accountCount: Int,
    customKeyboard: Boolean,
    appVersion: String,
    onCustomKeyboardChange: (Boolean) -> Unit,
    onPickAvatar: () -> Unit,
    onChangePassword: (String, String) -> String,
    onDeleteAccount: () -> Unit,
    onPage: (String) -> Unit,
    onLogout: () -> Unit,
    availableUpdate: Long? = null,
    updateCheckCompleted: Boolean = false,
    updateCheckError: String = "",
    updateDownloadBusy: Boolean = false,
    updateDownloadMessage: String = "",
    onInstallUpdate: () -> Unit = {},
    showNavigation: Boolean = true
) {
    val pageTitle = when (page) {
        "about" -> "О ПРОЕКТЕ"
        "news" -> "НОВОСТИ"
        "account" -> "МОЙ АККАУНТ"
        "play" -> "ВЫБОР ПЕРСОНАЖА"
        "settings" -> "НАСТРОЙКИ"
        "settings_appearance" -> "ВНЕШНИЙ ВИД"
        "settings_notifications" -> "УВЕДОМЛЕНИЯ"
        "settings_downloads" -> "ЗАГРУЗКА И ОБНОВЛЕНИЯ"
        "settings_advanced" -> "ДОПОЛНИТЕЛЬНО"
        "settings_about" -> "О ЛАУНЧЕРЕ"
        else -> "РАЗДЕЛ ЛАУНЧЕРА"
    }
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var repeatPassword by remember { mutableStateOf("") }
    var currentPasswordVisible by remember { mutableStateOf(false) }
    var newPasswordVisible by remember { mutableStateOf(false) }
    var repeatPasswordVisible by remember { mutableStateOf(false) }
    var securityMessage by remember { mutableStateOf("") }
    var changingPassword by remember { mutableStateOf(false) }
    val passwordScope = rememberCoroutineScope()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val pageScrollState = rememberScrollState()
    val pageScope = rememberCoroutineScope()
    val pageDensity = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    // In landscape mode, compact phones can still have limited dp width.
    // Switch stacked layouts before cards and labels become cramped.
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    // A phone in landscape can exceed 720dp width while still having little vertical room.
    val compactWidth = screenWidthDp < 900 || screenHeightDp < 500
    val pageHorizontalPadding = when {
        screenWidthDp < 360 -> 10.dp
        screenWidthDp < 600 -> 14.dp
        screenWidthDp < 840 -> 14.dp
        else -> 24.dp
    }
    val settingsContext = LocalContext.current
    val settingsPrefs = remember { settingsContext.getSharedPreferences("dganial_settings", Context.MODE_PRIVATE) }
    var diagnosticsEnabled by remember { mutableStateOf(settingsPrefs.getBoolean("diagnostics_enabled", false)) }
    var newsNotifications by remember { mutableStateOf(settingsPrefs.getBoolean("notifications_news", true)) }
    var updateNotifications by remember { mutableStateOf(settingsPrefs.getBoolean("notifications_updates", true)) }
    var reduceAnimations by remember { mutableStateOf(settingsPrefs.getBoolean("reduce_animations", false)) }
    var glowIntensity by remember { mutableFloatStateOf(settingsPrefs.getFloat("glow_intensity", 1f)) }
    var backgroundMotionSpeed by remember { mutableFloatStateOf(settingsPrefs.getFloat("background_motion_speed", 1f)) }
    var transitionSpeed by remember { mutableFloatStateOf(settingsPrefs.getFloat("transition_speed", 1f)) }
    var lightTheme by remember { mutableStateOf(settingsPrefs.getBoolean("light_theme", false)) }
    var selectedAccent by remember { mutableIntStateOf(settingsPrefs.getInt("accent_color", 0)) }
    applyAccentPalette(selectedAccent)
    var animationMode by remember { mutableStateOf(settingsPrefs.getString("animation_mode", "full") ?: "full") }
    var showDiagnostics by remember { mutableStateOf(false) }
    var cleanupMessage by remember { mutableStateOf("") }
    if (page == "play") {
        val characterContext = LocalContext.current
        val characterPrefs = remember { characterContext.getSharedPreferences("dganial_characters", Context.MODE_PRIVATE) }
        val characterKey = "slots_$username"
        val slots = remember(username) {
            val saved = runCatching { org.json.JSONArray(characterPrefs.getString(characterKey, "[]") ?: "[]") }.getOrElse { org.json.JSONArray() }
            mutableStateListOf<String?>().apply {
                repeat(3) { index -> add(if (index < saved.length() && !saved.isNull(index)) saved.optString(index) else null) }
            }
        }
        var creatingSlot by remember { mutableIntStateOf(-1) }
        var firstName by remember { mutableStateOf("") }
        var lastName by remember { mutableStateOf("") }
        var gender by remember { mutableStateOf("Мужской") }
        var formError by remember { mutableStateOf("") }
        var selectedCharacter by remember { mutableIntStateOf(-1) }
        fun persistSlots() {
            val json = org.json.JSONArray()
            slots.forEach { value -> if (value == null) json.put(org.json.JSONObject.NULL) else json.put(value) }
            characterPrefs.edit().putString(characterKey, json.toString()).apply()
        }
        Box(Modifier.fillMaxSize().background(Color(0xFF080B18))) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = pageHorizontalPadding, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onPage("home") }) {
                        Text("← НАЗАД", color = UiTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.weight(1f))
                    Text("3 СЛОТА ПЕРСОНАЖЕЙ", color = UiAccentText, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                }
                Text("Выбери свою историю", color = UiTextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Text("Создай до трёх персонажей. Данные сохраняются в профиле аккаунта.", color = TextMuted, fontSize = 11.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { index ->
                        val character = slots[index]
                        Card(
                            onClick = {
                                if (character == null) {
                                    creatingSlot = index
                                    firstName = ""
                                    lastName = ""
                                    gender = "Мужской"
                                    formError = ""
                                } else selectedCharacter = index
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 132.dp),
                            shape = RoundedCornerShape(13.dp),
                            colors = CardDefaults.cardColors(containerColor = if (character == null) Color(0xCC151B2B) else Color(0xE91B2440)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (character == null) Color(0x665C6A8A) else NeonPurple.copy(alpha = 0.8f))
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                if (character == null) {
                                    Text("+", color = NeonCyan, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Light)
                                    Text("СОЗДАТЬ", color = UiTextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                                    Text("Слот ${index + 1}", color = TextMuted, fontSize = 9.sp)
                                } else {
                                    Text("◆", color = NeonCyan, fontSize = 24.sp)
                                    Text(character.replace("_", "\\n"), color = UiTextPrimary, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 2)
                                    Text("УРОВЕНЬ 1", color = UiAccentText, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                    Text("0 минут", color = TextMuted, fontSize = 8.sp)
                                }
                            }
                        }
                    }
                }
                if (selectedCharacter >= 0 && slots[selectedCharacter] != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xCC151B2B)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, NeonPurple.copy(alpha = 0.55f))
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(slots[selectedCharacter] ?: "", color = UiTextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Black)
                            Text("ПОЛ: ${characterPrefs.getString("gender_${username}_$selectedCharacter", "Не указан")}", color = TextMuted, fontSize = 10.sp)
                            Text("УРОВЕНЬ: 1     ВРЕМЯ В ИГРЕ: 0 МИНУТ", color = UiAccentText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("Фракция: пока нет данных", color = TextMuted, fontSize = 10.sp)
                            Text("Недвижимость: пока нет данных", color = TextMuted, fontSize = 10.sp)
                            Text("Транспорт: пока нет данных", color = TextMuted, fontSize = 10.sp)
                            Button(onClick = { selectedCharacter = -1 }, modifier = Modifier.fillMaxWidth()) { Text("ЗАКРЫТЬ") }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Text("Уровень, игровое время, фракция, транспорт и недвижимость подготовлены как отдельные поля для будущей синхронизации с сервером.", color = TextMuted, fontSize = 9.sp, lineHeight = 13.sp)
            }
            if (creatingSlot >= 0) {
                AlertDialog(
                    onDismissRequest = { creatingSlot = -1 },
                    title = { Text("Создание персонажа") },
                    text = {
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Text("Слот ${creatingSlot + 1} · введи имя и фамилию латиницей.", fontSize = 11.sp, color = TextMuted)
                            OutlinedTextField(
                                value = firstName,
                                onValueChange = { firstName = it.filter { ch -> ch.isLetter() && ch.code < 128 }.take(20); formError = "" },
                                label = { Text("Имя") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = lastName,
                                onValueChange = { lastName = it.filter { ch -> ch.isLetter() && ch.code < 128 }.take(20); formError = "" },
                                label = { Text("Фамилия") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                            )
                            Text("ПОЛ ПЕРСОНАЖА", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = UiAccentText)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Мужской" to "♂", "Женский" to "♀").forEach { option ->
                                    val chosen = gender == option.first
                                    Button(
                                        onClick = { gender = option.first },
                                        modifier = Modifier.weight(1f).height(48.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (chosen) NeonPurple else PanelSurface,
                                            contentColor = UiTextPrimary
                                        ),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, if (chosen) NeonCyan else Color(0xFF5966A8))
                                    ) {
                                        Text("${option.second}  ${option.first}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (formError.isNotBlank()) Text(formError, color = Color(0xFFFF788B), fontSize = 10.sp)
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            val valid = Regex("[A-Za-z]{2,20}")
                            if (!valid.matches(firstName) || !valid.matches(lastName)) {
                                formError = "Имя и фамилия: 2–20 английских букв."
                            } else {
                                slots[creatingSlot] = "${firstName}_${lastName}"
                                characterPrefs.edit().putString("gender_${username}_$creatingSlot", gender).apply()
                                persistSlots()
                                selectedCharacter = creatingSlot
                                creatingSlot = -1
                            }
                        }) { Text("СОЗДАТЬ") }
                    },
                    dismissButton = { TextButton(onClick = { creatingSlot = -1 }) { Text("ОТМЕНА") } }
                )
            }
        }
        return
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(if (LightAppearanceEnabled) Color.Transparent else Color(0x55060815)))
        Column(Modifier.fillMaxSize().padding(horizontal = pageHorizontalPadding, vertical = if (compactWidth) 8.dp else 13.dp).verticalScroll(pageScrollState)) {
            if (showNavigation) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("DGANIAL", color = UiTextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                    Text("ROLE PLAY  /  MOBILE WORLD", color = UiAccentText, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                }
                Spacer(Modifier.weight(1f))
                ProfileAvatar(username, avatarUri, 31.dp)
                Spacer(Modifier.width(8.dp))
                Text(username, color = UiTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
            }
            Spacer(Modifier.height(9.dp))
            Row(
                Modifier.fillMaxWidth().height(34.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    "ГЛАВНАЯ" to "home",
                    "ПРОЕКТ" to "about",
                    "НОВОСТИ" to "news",
                    "АККАУНТ" to "account",
                    "НАСТРОЙКИ" to "settings"
                ).forEach { item ->
                    Card(
                        onClick = { onPage(item.second) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        shape = RoundedCornerShape(7.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (item.second == page || (item.second == "settings" && page.startsWith("settings_"))) { if (LightAppearanceEnabled) Color(0xFFE7DDFB) else Color(0xFF38205B) } else { if (LightAppearanceEnabled) Color(0xF2FFFFFF) else Color(0xA8171D2B) }
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (item.second == page || (item.second == "settings" && page.startsWith("settings_"))) NeonPurple.copy(alpha = 0.9f) else UiTextPrimary.copy(alpha = 0.07f)
                        )
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(item.first, color = if (item.second == page || (item.second == "settings" && page.startsWith("settings_"))) { if (LightAppearanceEnabled) Color(0xFF3B236E) else UiTextPrimary } else { if (LightAppearanceEnabled) Color(0xFF263247) else Color(0xFFB8BFCA) },
                                fontSize = 8.sp, maxLines = 1, softWrap = false,
                                fontWeight = if (item.second == page || (item.second == "settings" && page.startsWith("settings_"))) FontWeight.Black else FontWeight.Medium)
                        }
                    }
                }
            }
            }
            Spacer(Modifier.height(9.dp))
            if (page.startsWith("settings_")) {
                TextButton(onClick = { onPage("settings") }, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)) {
                    Text("← ВСЕ НАСТРОЙКИ", color = UiAccentText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("РАЗДЕЛ ЛАУНЧЕРА", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text(pageTitle, color = UiTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 0.7.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            when (page) {
                "account" -> {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(13.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(Modifier.fillMaxWidth(if (compactWidth) 1f else 0.58f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Card(colors = CardDefaults.cardColors(containerColor = PanelSurface), shape = RoundedCornerShape(13.dp)) {
                                Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                                    ProfileAvatar(username, avatarUri, 68.dp)
                                    Spacer(Modifier.width(13.dp))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text("ПРОФИЛЬ ИГРОКА", color = UiAccentText, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                        Text(username, color = UiTextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Black)
                                        Text("Локальный аккаунт • вход выполнен", color = TextMuted, fontSize = 11.sp)
                                        TextButton(onClick = onPickAvatar, contentPadding = PaddingValues(0.dp)) {
                                            Text("ИЗМЕНИТЬ ФОТО", color = UiAccentText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                            Card(colors = CardDefaults.cardColors(containerColor = PanelSurface), shape = RoundedCornerShape(13.dp)) {
                                Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Text("СВЕДЕНИЯ ОБ АККАУНТЕ", color = UiAccentText, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Статус профиля", color = TextMuted, fontSize = 11.sp)
                                        Text("АКТИВЕН", color = UiAccentText, fontSize = 9.sp, fontWeight = FontWeight.Black)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Тип аккаунта", color = TextMuted, fontSize = 11.sp)
                                        Text("ЛОКАЛЬНЫЙ", color = UiTextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Аккаунтов на этом устройстве", color = TextMuted, fontSize = 11.sp)
                                        Text(accountCount.toString(), color = UiTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Игровых персонажей", color = TextMuted, fontSize = 11.sp)
                                        Text("0 — сервер не подключён", color = UiTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text("Глобальное количество игровых аккаунтов появится после подключения сервера.", color = TextMuted, fontSize = 10.sp, lineHeight = 11.sp)
                                }
                            }
                            Card(colors = CardDefaults.cardColors(containerColor = PanelSurface), shape = RoundedCornerShape(13.dp)) {
                                Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text("БЕЗОПАСНОСТЬ", color = UiAccentText, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                Text("Смена пароля", color = UiTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                DganialInputField(currentPassword, { currentPassword = it; securityMessage = "" }, "Текущий пароль", customKeyboard, password = true, visible = currentPasswordVisible, onToggleVisibility = { currentPasswordVisible = !currentPasswordVisible }, onKeyboardShown = {
                                    pageScope.launch {
                                        kotlinx.coroutines.delay(180)
                                        pageScrollState.animateScrollBy(with(pageDensity) { 176.dp.toPx() })
                                    }
                                })
                                DganialInputField(newPassword, { newPassword = it; securityMessage = "" }, "Новый пароль", customKeyboard, password = true, visible = newPasswordVisible, onToggleVisibility = { newPasswordVisible = !newPasswordVisible }, onKeyboardShown = {
                                    pageScope.launch {
                                        kotlinx.coroutines.delay(180)
                                        pageScrollState.animateScrollBy(with(pageDensity) { 176.dp.toPx() })
                                    }
                                })
                                PasswordStrengthIndicator(newPassword)
                                DganialInputField(repeatPassword, { repeatPassword = it; securityMessage = "" }, "Повтори новый пароль", customKeyboard, password = true, visible = repeatPasswordVisible, onToggleVisibility = { repeatPasswordVisible = !repeatPasswordVisible }, onKeyboardShown = {
                                    pageScope.launch {
                                        kotlinx.coroutines.delay(180)
                                        pageScrollState.animateScrollBy(with(pageDensity) { 176.dp.toPx() })
                                    }
                                })
                                if (repeatPassword.isNotEmpty()) {
                                    Text(
                                        if (newPassword == repeatPassword) "Пароли совпадают" else "Пароли пока не совпадают",
                                        color = if (newPassword == repeatPassword) NeonCyan else Color(0xFFFF8AA4),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Button(onClick = {
                                    if (currentPassword.isBlank() || newPassword.isBlank() || repeatPassword.isBlank()) {
                                        securityMessage = "Заполни все поля пароля"
                                    } else if (newPassword.length < 6) {
                                        securityMessage = "Новый пароль должен содержать минимум 6 символов"
                                    } else if (newPassword != repeatPassword) {
                                        securityMessage = "Новые пароли не совпадают"
                                    } else if (changingPassword) {
                                        securityMessage = "Подожди, проверяем пароль"
                                    } else {
                                        changingPassword = true
                                        securityMessage = "Проверяем данные…"
                                        passwordScope.launch {
                                            val result = withContext(Dispatchers.Default) { onChangePassword(currentPassword, newPassword) }
                                            changingPassword = false
                                            if (result.isEmpty()) {
                                                currentPassword = ""; newPassword = ""; repeatPassword = ""
                                                securityMessage = "Пароль успешно изменён на этом устройстве"
                                            } else {
                                                securityMessage = result
                                            }
                                        }
                                    }
                                }, enabled = !changingPassword, modifier = Modifier.height(40.dp), colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)) {
                                    Text(if (changingPassword) "ПРОВЕРКА…" else "СОХРАНИТЬ НОВЫЙ ПАРОЛЬ", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                                if (securityMessage.isNotEmpty()) Text(securityMessage, color = if (securityMessage.startsWith("Пароль успешно")) NeonCyan else Color(0xFFFF8AA4), fontSize = 10.sp)

                                }
                            }
                        }
                        Column(Modifier.fillMaxWidth(if (compactWidth) 1f else 0.38f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Card(colors = CardDefaults.cardColors(containerColor = PanelSurface), shape = RoundedCornerShape(13.dp)) {
                                Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("ПРИВЯЗКИ", color = UiAccentText, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                    Text("Google и Apple ID", color = UiTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("Подключение станет доступно после настройки серверной авторизации.", color = TextMuted, fontSize = 10.sp, lineHeight = 11.sp)
                                }
                            }
                            OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth(), border = androidx.compose.foundation.BorderStroke(1.dp, NeonPurple)) {
                                Text("ВЫЙТИ ИЗ АККАУНТА", color = if (LightAppearanceEnabled) Color(0xFF3B236E) else UiTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = { showDeleteConfirm = true }, modifier = Modifier.fillMaxWidth(), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF6688))) {
                                Text("УДАЛИТЬ АККАУНТ", color = if (LightAppearanceEnabled) Color(0xFFB42345) else Color(0xFFFF8AA4), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (showDeleteConfirm) {
                        AlertDialog(
                            onDismissRequest = { showDeleteConfirm = false },
                            title = { Text("Удалить локальный аккаунт?") },
                            text = { Text("Профиль и сохранённый пароль будут удалены с этого устройства. Это не удаляет глобальный игровой аккаунт на сервере.") },
                            confirmButton = {
                                TextButton(onClick = { showDeleteConfirm = false; onDeleteAccount() }) {
                                    Text("УДАЛИТЬ", color = Color(0xFFFF6688))
                                }
                            },
                            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("ОТМЕНА") } }
                        )
                    }
                }
                "settings" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (compactWidth) {
                            MenuTile("🎨", "ВНЕШНИЙ ВИД", "Тема, цвета и анимация", NeonPurple, Modifier.fillMaxWidth().heightIn(min = 84.dp)) { onPage("settings_appearance") }
                            MenuTile("🔔", "УВЕДОМЛЕНИЯ", "Новости и оповещения", NeonBlue, Modifier.fillMaxWidth().heightIn(min = 84.dp)) { onPage("settings_notifications") }
                            MenuTile("⬇️", "ЗАГРУЗКА", "Обновления и версия", NeonCyan, Modifier.fillMaxWidth().heightIn(min = 84.dp)) { onPage("settings_downloads") }
                            MenuTile("🛠️", "ДОПОЛНИТЕЛЬНО", "Клавиатура и инструменты", Color(0xFFFFB45C), Modifier.fillMaxWidth().heightIn(min = 84.dp)) { onPage("settings_advanced") }
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MenuTile("🎨", "ВНЕШНИЙ ВИД", "Тема, цвета и анимация", NeonPurple, Modifier.weight(1f).heightIn(min = 104.dp)) { onPage("settings_appearance") }
                                MenuTile("🔔", "УВЕДОМЛЕНИЯ", "Новости и оповещения", NeonBlue, Modifier.weight(1f).heightIn(min = 104.dp)) { onPage("settings_notifications") }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MenuTile("⬇️", "ЗАГРУЗКА", "Обновления и версия", NeonCyan, Modifier.weight(1f).heightIn(min = 104.dp)) { onPage("settings_downloads") }
                                MenuTile("🛠️", "ДОПОЛНИТЕЛЬНО", "Клавиатура и инструменты", Color(0xFFFFB45C), Modifier.weight(1f).heightIn(min = 104.dp)) { onPage("settings_advanced") }
                            }
                        }
                        MenuTile("ℹ️", "О ЛАУНЧЕРЕ", "Версия приложения и информация", NeonPurple, Modifier.fillMaxWidth().heightIn(min = if (compactWidth) 72.dp else 84.dp)) { onPage("settings_about") }
                    }
                }
                "settings_appearance" -> {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = PanelSurface), shape = RoundedCornerShape(13.dp)) {
                        Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text("ПЕРСОНАЛИЗАЦИЯ", color = UiAccentText, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                Text("ТЕМА ИНТЕРФЕЙСА", color = UiTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    listOf("ТЁМНАЯ" to false, "СВЕТЛАЯ" to true).forEach { (label, light) ->
                                        val selected = lightTheme == light
                                        Card(onClick = {
                                            lightTheme = light
                                            settingsPrefs.edit().putBoolean("light_theme", light).apply()
                                        }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp),
                                            colors = CardDefaults.cardColors(containerColor = if (selected) { if (LightAppearanceEnabled) Color(0xFFE7DDFB) else NeonPurple.copy(alpha = 0.35f) } else { if (LightAppearanceEnabled) Color(0xFFF0F3F9) else Color(0x661A2030) }),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) NeonCyan else UiTextPrimary.copy(alpha = 0.16f))) {
                                            Box(Modifier.fillMaxWidth().padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                                                Text(label, color = UiTextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                                Divider(color = UiTextPrimary.copy(alpha = 0.10f))
                                Text("ЦВЕТ ИНТЕРФЕЙСА", color = UiTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                val accentNames = listOf("ФИОЛЕТОВЫЙ", "СИНИЙ", "РОЗОВЫЙ", "БИРЮЗОВЫЙ", "ОРАНЖЕВЫЙ")
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    val accentOptions = listOf(Color(0xFFB44CFF), Color(0xFF35A7FF), Color(0xFFFF4F9A), Color(0xFF25CFA5), Color(0xFFFFA52F))
                                    accentOptions.forEachIndexed { index, color ->
                                        Box(Modifier.weight(1f).height(30.dp).background(color, RoundedCornerShape(7.dp)).border(2.dp, if (selectedAccent == index) UiTextPrimary else Color.Transparent, RoundedCornerShape(7.dp)).clickable {
                                            selectedAccent = index
                                            applyAccentPalette(index)
                                            settingsPrefs.edit().putInt("accent_color", index).apply()
                                        })
                                    }
                                }
                                Text(accentNames[selectedAccent.coerceIn(0, 4)], color = UiAccentText, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                Divider(color = UiTextPrimary.copy(alpha = 0.10f))
                                Text("АНИМАЦИЯ ИНТЕРФЕЙСА", color = UiTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    listOf("full" to "Полная", "smooth" to "Плавная", "off" to "Без анимации").forEach { (mode, label) ->
                                        Row(Modifier.fillMaxWidth().clickable {
                                            animationMode = mode
                                            reduceAnimations = mode == "off"
                                            settingsPrefs.edit().putString("animation_mode", mode).putBoolean("reduce_animations", mode == "off").apply()
                                        }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                            RadioButton(selected = animationMode == mode, onClick = {
                                                animationMode = mode
                                                reduceAnimations = mode == "off"
                                                settingsPrefs.edit().putString("animation_mode", mode).putBoolean("reduce_animations", mode == "off").apply()
                                            }, colors = RadioButtonDefaults.colors(selectedColor = NeonCyan))
                                            Text(label, color = UiTextPrimary, fontSize = 9.sp)
                                        }
                                    }
                                }
                                Divider(color = UiTextPrimary.copy(alpha = 0.10f))
                                Text("ИНТЕНСИВНОСТЬ НЕОНА", color = UiTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Slider(
                                        value = glowIntensity,
                                        onValueChange = {
                                            glowIntensity = it
                                            settingsPrefs.edit().putFloat("glow_intensity", it).apply()
                                        },
                                        valueRange = 0.3f..1.8f,
                                        modifier = Modifier.weight(1f),
                                        colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonPurple)
                                    )
                                    Text("${(glowIntensity * 100).toInt()}%", color = UiAccentText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                                Text("СКОРОСТЬ ФОНОВОЙ АНИМАЦИИ", color = UiTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Slider(
                                        value = backgroundMotionSpeed,
                                        onValueChange = {
                                            backgroundMotionSpeed = it
                                            settingsPrefs.edit().putFloat("background_motion_speed", it).apply()
                                        },
                                        valueRange = 0.5f..2f,
                                        modifier = Modifier.weight(1f),
                                        colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonPurple)
                                    )
                                    Text("${(backgroundMotionSpeed * 100).toInt()}%", color = UiAccentText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                                Text("СКОРОСТЬ ПЕРЕХОДОВ МЕЖДУ ЭКРАНАМИ", color = UiTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Slider(
                                        value = transitionSpeed,
                                        onValueChange = {
                                            transitionSpeed = it
                                            settingsPrefs.edit().putFloat("transition_speed", it).apply()
                                        },
                                        valueRange = 0.5f..2f,
                                        modifier = Modifier.weight(1f),
                                        colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonPurple)
                                    )
                                    Text("${(transitionSpeed * 100).toInt()}%", color = UiAccentText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                                Divider(color = UiTextPrimary.copy(alpha = 0.10f))

                        }
                    }
                }
                "settings_notifications" -> {
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = PanelSurface), shape = RoundedCornerShape(13.dp)) {
                        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("УПРАВЛЕНИЕ УВЕДОМЛЕНИЯМИ", color = UiAccentText, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Новости проекта", color = UiTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text("Оповещения о новостях и событиях Dganial RP", color = TextMuted, fontSize = 10.sp, lineHeight = 13.sp)
                                }
                                Switch(
                                    checked = newsNotifications,
                                    onCheckedChange = { settingsPrefs.edit().putBoolean("notifications_news", it).apply(); newsNotifications = it },
                                    colors = SwitchDefaults.colors(checkedThumbColor = NeonCyan, checkedTrackColor = NeonPurple)
                                )
                            }
                            Divider(color = UiTextPrimary.copy(alpha = 0.10f))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Обновления лаунчера", color = UiTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text("Сообщать о новых версиях приложения", color = TextMuted, fontSize = 10.sp, lineHeight = 13.sp)
                                }
                                Switch(
                                    checked = updateNotifications,
                                    onCheckedChange = { settingsPrefs.edit().putBoolean("notifications_updates", it).apply(); updateNotifications = it },
                                    colors = SwitchDefaults.colors(checkedThumbColor = NeonCyan, checkedTrackColor = NeonPurple)
                                )
                            }
                            Text("Настройки сохраняются на устройстве. Доставка push-уведомлений появится после подключения серверной системы оповещений.", color = TextMuted, fontSize = 10.sp, lineHeight = 14.sp)
                        }
                    }
                }
                "settings_downloads" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = PanelSurface), shape = RoundedCornerShape(13.dp)) {
                            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                Text("ВЕРСИЯ И ОБНОВЛЕНИЯ", color = UiAccentText, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Установленная версия", color = TextMuted, fontSize = 11.sp)
                                    Text(appVersion, color = UiTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                when {
                                    updateCheckError.isNotBlank() -> Text("Проверка обновлений: $updateCheckError", color = Color(0xFFFF8AA4), fontSize = 10.sp, lineHeight = 13.sp)
                                    !updateCheckCompleted -> Text("Проверяем наличие обновлений…", color = TextMuted, fontSize = 10.sp)
                                    availableUpdate != null -> Text("Доступна новая сборка №$availableUpdate", color = UiAccentText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    else -> Text("Установлена актуальная версия лаунчера.", color = UiAccentText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                if (availableUpdate != null) {
                                    Button(
                                        onClick = onInstallUpdate,
                                        enabled = !updateDownloadBusy,
                                        modifier = Modifier.fillMaxWidth().height(42.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                                    ) {
                                        Text(if (updateDownloadBusy) "ЗАГРУЗКА…" else "УСТАНОВИТЬ ОБНОВЛЕНИЕ", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (updateDownloadMessage.isNotBlank()) Text(updateDownloadMessage, color = UiAccentText, fontSize = 10.sp, lineHeight = 13.sp)
                            }
                        }
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = PanelSurface), shape = RoundedCornerShape(13.dp)) {
                            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("ЗАГРУЗКА ИГРОВОГО КЛИЕНТА", color = UiAccentText, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                Text("Игровой клиент пока не опубликован. Когда загрузка станет доступна, здесь появятся размер файла, ход загрузки и управление установкой.", color = TextMuted, fontSize = 10.sp, lineHeight = 14.sp)
                            }
                        }
                    }
                }
                "settings_advanced" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = PanelSurface), shape = RoundedCornerShape(13.dp)) {
                            Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("КЛАВИАТУРА", color = UiAccentText, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(if (customKeyboard) "DGANIAL KEYBOARD" else "КЛАВИАТУРА ТЕЛЕФОНА", color = UiTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        Text("Работает только внутри лаунчера. В других приложениях останется клавиатура телефона.", color = TextMuted, fontSize = 9.sp, lineHeight = 12.sp)
                                    }
                                    Switch(checked = customKeyboard, onCheckedChange = onCustomKeyboardChange,
                                        colors = SwitchDefaults.colors(checkedThumbColor = NeonCyan, checkedTrackColor = NeonPurple))
                                }
                                Divider(color = UiTextPrimary.copy(alpha = 0.10f))

                            }
                        }
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = PanelSurface), shape = RoundedCornerShape(13.dp)) {
                            Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("ЛАБОРАТОРИЯ", color = if (LightAppearanceEnabled) Color(0xFF5941A8) else Color(0xFFB7A1FF), fontSize = 11.sp, fontWeight = FontWeight.Black)
                                Text("Дополнительные инструменты лаунчера", color = TextMuted, fontSize = 10.sp, lineHeight = 12.sp)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Режим диагностики", color = UiTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        Text("Показывать техническую информацию", color = TextMuted, fontSize = 9.sp, lineHeight = 11.sp)
                                    }
                                    Switch(
                                        checked = diagnosticsEnabled,
                                        onCheckedChange = {
                                            diagnosticsEnabled = it
                                            settingsPrefs.edit().putBoolean("diagnostics_enabled", it).apply()
                                        },
                                        colors = SwitchDefaults.colors(checkedThumbColor = NeonCyan, checkedTrackColor = NeonPurple)
                                    )
                                }
                                if (diagnosticsEnabled) {
                                    OutlinedButton(
                                        onClick = { showDiagnostics = true },
                                        modifier = Modifier.fillMaxWidth(),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan)
                                    ) {
                                        Text("ОТКРЫТЬ ДИАГНОСТИКУ", color = UiAccentText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        val updatesDir = File(settingsContext.cacheDir, "updates")
                                        val removed = if (updatesDir.exists()) (updatesDir.listFiles()?.sumOf { it.length() } ?: 0L).also { updatesDir.deleteRecursively() } else 0L
                                        cleanupMessage = if (removed > 0L) "Временные файлы обновлений очищены." else "Временных файлов для очистки нет."
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x665C6C88))
                                ) {
                                    Text("ОЧИСТИТЬ ВРЕМЕННЫЕ ФАЙЛЫ", color = UiTextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                                if (cleanupMessage.isNotBlank()) {
                                    Text(cleanupMessage, color = UiAccentText, fontSize = 9.sp, lineHeight = 11.sp)
                                }
                            }
                        }
                    if (showDiagnostics) {
                        AlertDialog(
                            onDismissRequest = { showDiagnostics = false },
                            title = { Text("Диагностика Dganial RP") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("Устройство: ${Build.MANUFACTURER} ${Build.MODEL}")
                                    Text("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                                    Text("Версия лаунчера: $appVersion")
                                    Text("Пакет: ${settingsContext.packageName}")
                                    Text("Профиль: локальный")
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = { showDiagnostics = false }) { Text("ЗАКРЫТЬ") }
                            }
                        )
                    }
                    }
                }
                "settings_about" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = PanelSurface), shape = RoundedCornerShape(13.dp)) {
                            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("DGANIAL RP LAUNCHER", color = UiAccentText, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                                Text("Версия приложения: $appVersion", color = UiTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("Официальный мобильный лаунчер проекта Dganial RP.", color = TextMuted, fontSize = 11.sp, lineHeight = 15.sp)
                                Text("Сборки и обновления публикуются через встроенную систему обновления лаунчера.", color = TextMuted, fontSize = 10.sp, lineHeight = 14.sp)
                            }
                        }
                    }
                }
                "about" -> {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Card(
                            Modifier.weight(1.25f),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = PanelSurface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x665C5C9B))
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(15.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("О ПРОЕКТЕ", color = UiAccentText, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
                                Text(
                                    "СВОЙ МИР. СВОИ ПРАВИЛА.",
                                    color = UiTextPrimary,
                                    fontSize = 18.sp,
                                    lineHeight = 21.sp,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    "Dganial RP — проект мобильной ролевой игры. Мы готовим собственный игровой мир, в котором развитие персонажа и решения игрока станут основой истории.",
                                    color = if (LightAppearanceEnabled) Color(0xFF344054) else Color(0xFFD8DDE4),
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    InfoChip("КАРТА", "LARGE")
                                    InfoChip("ГРАФИКА", "BALANCED")
                                    InfoChip("КЛИЕНТ", "CUSTOM")
                                }
                            }
                        }
                        Column(
                            Modifier.weight(0.9f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = PanelSurface),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x665C5C9B))
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("ТЕКУЩИЙ ЭТАП", color = TextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(Modifier.size(7.dp).background(Color(0xFFFFB45C), RoundedCornerShape(50)))
                                        Text("ПРЕДАЛЬФА", color = UiTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Black)
                                    }
                                    Text("Разрабатывается", color = if (LightAppearanceEnabled) Color(0xFF344054) else Color(0xFFD8DDE4), fontSize = 10.sp)
                                }
                            }
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = PanelSurface),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x3355DDEB))
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text("УЖЕ РАБОТАЕТ", color = UiAccentText, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                                    Text("• Лаунчер и навигация", color = UiTextPrimary, fontSize = 10.sp)
                                    Text("• Локальный аккаунт", color = UiTextPrimary, fontSize = 10.sp)
                                    Text("• Настройки профиля", color = UiTextPrimary, fontSize = 10.sp)
                                }
                            }
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = PanelSurface),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x3355DDEB))
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text("ДАЛЬШЕ ПО ПЛАНУ", color = if (LightAppearanceEnabled) Color(0xFF5941A8) else Color(0xFFB7A1FF), fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                                    Text("• Игровой клиент", color = UiTextPrimary, fontSize = 10.sp)
                                    Text("• Серверная часть", color = UiTextPrimary, fontSize = 10.sp)
                                    Text("• Тестирование", color = UiTextPrimary, fontSize = 10.sp)
                                    Text("Эти функции ещё не подключены.", color = TextMuted, fontSize = 9.sp, lineHeight = 11.sp)
                                }
                            }
                        }
                    }
                }
                "news" -> {
                    var selectedNewsSection by remember { mutableStateOf("history") }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("НОВОСТИ И РАЗВИТИЕ ПРОЕКТА", color = UiAccentText, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                            Text("История уже выпущенных изменений и дальнейшие планы Dganial RP.", color = TextMuted, fontSize = 10.sp, lineHeight = 14.sp)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { selectedNewsSection = "history" },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = if (selectedNewsSection == "history") NeonPurple else PanelSurface),
                                shape = RoundedCornerShape(9.dp)
                            ) {
                                Text("ИСТОРИЯ", color = UiTextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { selectedNewsSection = "roadmap" },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = if (selectedNewsSection == "roadmap") NeonPurple else PanelSurface),
                                shape = RoundedCornerShape(9.dp)
                            ) {
                                Text("ПЛАНЫ", color = UiTextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (selectedNewsSection == "history") {
                            val historyItems = listOf(
                                Triple("Лаунчер и навигация", "Создана основа мобильного лаунчера: главная страница, переходы между разделами и экран запуска проекта.", "ВЫПУЩЕНО"),
                                Triple("Локальный профиль", "Добавлены регистрация и вход на устройстве, профиль игрока, выбор аватара и базовые действия с аккаунтом.", "ВЫПУЩЕНО"),
                                Triple("Персонализация", "Добавлены светлая и тёмная темы, цветовые акценты, параметры анимации и настройки интерфейса.", "ВЫПУЩЕНО"),
                                Triple("Настройки и обновления", "Настройки разделены по категориям. В лаунчере есть проверка новой версии и установка обновления.", "ВЫПУЩЕНО")
                            )
                            historyItems.forEachIndexed { index, item ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(11.dp),
                                    colors = CardDefaults.cardColors(containerColor = PanelSurface),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan.copy(alpha = 0.30f))
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Text("0${index + 1}", color = NeonCyan, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                            Spacer(Modifier.width(8.dp))
                                            Text(item.first, color = UiTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            Spacer(Modifier.weight(1f))
                                            Text(item.third, color = UiAccentText, fontSize = 8.sp, fontWeight = FontWeight.Black)
                                        }
                                        Text(item.second, color = if (LightAppearanceEnabled) Color(0xFF344054) else Color(0xFFD0D5DE), fontSize = 10.sp, lineHeight = 14.sp)
                                    }
                                }
                            }
                        } else {
                            val roadmapItems = listOf(
                                Triple("Адаптивный интерфейс", "Единая компоновка для телефонов, планшетов, складных и широких экранов, с поддержкой портретной и альбомной ориентации.", "ЗАПЛАНИРОВАНО"),
                                Triple("Единый аккаунт", "Серверная регистрация по никнейму и паролю, необязательная привязка почты, восстановление доступа и синхронизация профиля между устройствами.", "ЗАПЛАНИРОВАНО"),
                                Triple("Сервер и онлайн", "Статус серверов, число игроков, игровые персонажи, статистика и сохранение прогресса.", "ЗАПЛАНИРОВАНО"),
                                Triple("Новости и администрация", "Онлайн-публикации, объявления, история уведомлений, push-уведомления и отдельная веб-панель управления.", "ЗАПЛАНИРОВАНО"),
                                Triple("Игровой клиент", "Собственный CRMP-клиент, карта Large с нуля и собственные игровые системы.", "ЗАПЛАНИРОВАНО")
                            )
                            roadmapItems.forEach { item ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(11.dp),
                                    colors = CardDefaults.cardColors(containerColor = PanelSurface),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonPurple.copy(alpha = 0.35f))
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Text(item.first, color = UiTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            Spacer(Modifier.weight(1f))
                                            Text(item.third, color = if (LightAppearanceEnabled) Color(0xFF5941A8) else Color(0xFFB7A1FF), fontSize = 8.sp, fontWeight = FontWeight.Black)
                                        }
                                        Text(item.second, color = if (LightAppearanceEnabled) Color(0xFF344054) else Color(0xFFD0D5DE), fontSize = 10.sp, lineHeight = 14.sp)
                                    }
                                }
                            }
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(11.dp),
                                colors = CardDefaults.cardColors(containerColor = PanelSurface),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x66FFA52F))
                            ) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("ПЛАТНЫЕ РАЗРАБОТКИ", color = Color(0xFFFFB45C), fontSize = 10.sp, fontWeight = FontWeight.Black)
                                    Text("Для отдельных платных направлений будет отдельная категория. Конкретные предложения появятся только после утверждения условий.", color = if (LightAppearanceEnabled) Color(0xFF344054) else Color(0xFFD0D5DE), fontSize = 10.sp, lineHeight = 14.sp)
                                }
                            }
                        }
                        Text("Пока это локальная версия раздела. После подключения серверной системы записи будут загружаться автоматически без обновления APK.", color = TextMuted, fontSize = 9.sp, lineHeight = 12.sp)
                    }
                }
                "play" -> {
                    Box(
                        Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = PanelSurface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x665C5C9B))
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(
                                    "СКОРО В ИГРЕ",
                                    color = UiAccentText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 1.5.sp
                                )
                                Text(
                                    "Скачивание пока недоступно",
                                    color = UiTextPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    "Игровой клиент ещё готовится. Мы сообщим, когда загрузка станет доступна.",
                                    color = if (LightAppearanceEnabled) Color(0xFF344054) else Color(0xFFD8DDE4),
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = { onPage("home") },
                                    modifier = Modifier.fillMaxWidth().height(44.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                                ) {
                                    Text("НАЗАД", color = UiTextPrimary, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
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
private fun NewsCard(
    modifier: Modifier = Modifier,
    number: String,
    category: String,
    title: String,
    description: String,
    status: String,
    accent: Color,
    selected: Boolean = false,
    onClick: () -> Unit = {}
) {
    Card(
        onClick = onClick,
        modifier = modifier.heightIn(min = 142.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = PanelSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) accent else accent.copy(alpha = 0.42f)),
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 5.dp else 1.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(number, color = accent, fontSize = 17.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.weight(1f))
                Text(category, color = TextMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)
            }
            Text(title, color = UiTextPrimary, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Black)
            Text(description, color = if (LightAppearanceEnabled) Color(0xFF344054) else Color(0xFFD0D5DE), fontSize = 9.sp, lineHeight = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(status, color = accent, fontSize = 8.sp, fontWeight = FontWeight.Black, letterSpacing = 0.7.sp)
        }
    }
}

@Composable
private fun InfoChip(label: String, value: String) {
    Card(colors = CardDefaults.cardColors(containerColor = PanelSurface),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x66556CBB))) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            Text(value, color = UiTextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun LauncherNavItem(icon: String, title: String, selected: Boolean = false, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().height(39.dp), shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = if (selected) NeonPurple.copy(alpha = 0.24f) else if (LightAppearanceEnabled) Color(0xFFE8EDF6) else Color(0xB8181D25)),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) NeonPurple else if (LightAppearanceEnabled) Color(0xFFB8C2D3) else Color(0x223F4B59))) {
        Row(Modifier.fillMaxSize().padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(icon, color = if (selected) UiTextPrimary else NeonCyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(9.dp))
            Text(title, color = UiTextPrimary, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
        }
    }
}

@Composable
private fun HeroScene(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // Ночной городской горизонт и свет от витрин.
        drawCircle(Color(0xFFB44CFF).copy(alpha = 0.08f), w * 0.34f, Offset(w * 0.52f, h * 0.32f))
        val skyline = listOf(0.08f, 0.17f, 0.11f, 0.21f, 0.13f, 0.18f, 0.1f, 0.2f)
        skyline.forEachIndexed { i, height ->
            val x = w * (i * 0.13f)
            drawRect(Color(0xFF11152D), Offset(x, h * (0.66f - height)), Size(w * 0.115f, h * height))
            for (r in 0..2) for (c in 0..1) {
                drawRect(Color(0xFF35E7FF).copy(alpha = 0.12f), Offset(x + w * (0.025f + c * 0.045f), h * (0.69f - height + r * 0.055f)), Size(w * 0.012f, h * 0.025f))
            }
        }
        // Асфальт и перспектива дороги.
        val ground = Path().apply {
            moveTo(0f, h * 0.68f); lineTo(w, h * 0.68f); lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(ground, Color(0xFF090E1B))
        drawLine(Color(0xFFB44CFF).copy(alpha = 0.25f), Offset(w * 0.18f, h * 0.72f), Offset(w * 0.03f, h), 2f)
        drawLine(Color(0xFF536CFF).copy(alpha = 0.2f), Offset(w * 0.82f, h * 0.72f), Offset(w * 0.97f, h), 2f)

        // Спортивный седан на заднем плане — стилизованный, не фотография.
        val car = Path().apply {
            moveTo(w * 0.17f, h * 0.69f)
            lineTo(w * 0.25f, h * 0.59f)
            quadraticTo(w * 0.31f, h * 0.52f, w * 0.43f, h * 0.54f)
            lineTo(w * 0.62f, h * 0.55f)
            quadraticTo(w * 0.72f, h * 0.57f, w * 0.79f, h * 0.66f)
            lineTo(w * 0.85f, h * 0.7f)
            lineTo(w * 0.84f, h * 0.77f)
            lineTo(w * 0.16f, h * 0.77f)
            close()
        }
        drawPath(car, Color(0xFF171B3B))
        val windows = Path().apply {
            moveTo(w * 0.3f, h * 0.59f); lineTo(w * 0.42f, h * 0.56f)
            lineTo(w * 0.59f, h * 0.57f); lineTo(w * 0.68f, h * 0.65f)
            lineTo(w * 0.25f, h * 0.65f); close()
        }
        drawPath(windows, Color(0xFF25285C))
        drawLine(Color(0xFF35E7FF), Offset(w * 0.18f, h * 0.7f), Offset(w * 0.83f, h * 0.7f), 2.5f)
        drawRoundRect(Color(0xFFFF5DBB), Offset(w * 0.18f, h * 0.68f), Size(w * 0.07f, h * 0.025f), CornerRadius(5f))
        drawRoundRect(Color(0xFFFF5DBB), Offset(w * 0.76f, h * 0.68f), Size(w * 0.07f, h * 0.025f), CornerRadius(5f))
        drawCircle(Color(0xFF05070D), w * 0.055f, Offset(w * 0.31f, h * 0.77f))
        drawCircle(Color(0xFF05070D), w * 0.055f, Offset(w * 0.7f, h * 0.77f))
        drawCircle(Color(0xFF697BBD), w * 0.026f, Offset(w * 0.31f, h * 0.77f))
        drawCircle(Color(0xFF697BBD), w * 0.026f, Offset(w * 0.7f, h * 0.77f))

        // Персонаж-бандит на переднем плане: куртка, голова, руки и ноги.
        val cx = w * 0.51f
        drawCircle(Color(0xFFB88C70), w * 0.047f, Offset(cx, h * 0.37f))
        drawRoundRect(Color(0xFF1D1839), Offset(cx - w * 0.075f, h * 0.42f), Size(w * 0.15f, h * 0.22f), CornerRadius(w * 0.025f))
        drawRoundRect(Color(0xFFB88C70), Offset(cx - w * 0.11f, h * 0.44f), Size(w * 0.045f, h * 0.2f), CornerRadius(w * 0.02f))
        drawRoundRect(Color(0xFFB88C70), Offset(cx + w * 0.065f, h * 0.44f), Size(w * 0.045f, h * 0.2f), CornerRadius(w * 0.02f))
        drawRoundRect(Color(0xFF101522), Offset(cx - w * 0.067f, h * 0.61f), Size(w * 0.055f, h * 0.18f), CornerRadius(w * 0.015f))
        drawRoundRect(Color(0xFF101522), Offset(cx + w * 0.012f, h * 0.61f), Size(w * 0.055f, h * 0.18f), CornerRadius(w * 0.015f))
        drawRoundRect(Color(0xFF303A6B), Offset(cx - w * 0.08f, h * 0.78f), Size(w * 0.08f, h * 0.035f), CornerRadius(6f))
        drawRoundRect(Color(0xFF303A6B), Offset(cx + w * 0.005f, h * 0.78f), Size(w * 0.08f, h * 0.035f), CornerRadius(6f))
        // Капюшон и тень на лице.
        drawArc(Color(0xFF30204E), 180f, 180f, false, Offset(cx - w * 0.06f, h * 0.32f), Size(w * 0.12f, h * 0.1f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.018f))
        drawRect(Color(0xFF201744), Offset(cx - w * 0.035f, h * 0.375f), Size(w * 0.07f, h * 0.018f))
        // Неоновая подсветка сцены.
        drawLine(Color(0xFFB44CFF).copy(alpha = 0.3f), Offset(w * 0.12f, h * 0.84f), Offset(w * 0.88f, h * 0.84f), 1.5f)
    }
}


@Composable
private fun MenuTile(
    icon: String,
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PanelSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.8f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 9.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(icon, fontSize = 21.sp)
            Spacer(Modifier.height(3.dp))
            Text(
                title,
                color = UiTextPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.1.sp,
                maxLines = 1,
                softWrap = false
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                color = TextMuted,
                fontSize = 10.sp,
                lineHeight = 10.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}