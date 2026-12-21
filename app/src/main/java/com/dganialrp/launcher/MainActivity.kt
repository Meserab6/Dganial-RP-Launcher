package com.dganialrp.launcher

import android.content.Context
import android.os.Bundle
import java.security.MessageDigest
import java.util.UUID
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val NeonPurple = Color(0xFFB44CFF)
private val NeonBlue = Color(0xFF6677FF)
private val NeonCyan = Color(0xFF35E7FF)
private val TextMuted = Color(0xFF9BA8C8)
private val Panel = Color(0xF0101424)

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
        seedTestAccount(prefs)
        setContent { DganialLauncher(prefs) }
    }
}

private fun hash(password: String, salt: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest((salt + password).toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
}

private fun seedTestAccount(prefs: android.content.SharedPreferences) {
    if (!prefs.getBoolean("seeded", false)) {
        val salt = "DganialRP-local-test-v1"
        prefs.edit()
            .putString("user_Meserab6_salt", salt)
            .putString("user_Meserab6_hash", hash("adm123123", salt))
            .putBoolean("seeded", true)
            .apply()
    }
}

private fun validUser(prefs: android.content.SharedPreferences, username: String, password: String): Boolean {
    val salt = prefs.getString("user_${username}_salt", null) ?: return false
    val expected = prefs.getString("user_${username}_hash", null) ?: return false
    return MessageDigest.isEqual(expected.toByteArray(), hash(password, salt).toByteArray())
}

@Composable
private fun DganialLauncher(prefs: android.content.SharedPreferences) {
    var username by remember { mutableStateOf(prefs.getString("logged_in_user", "") ?: "") }
    var password by remember { mutableStateOf("") }
    var loggedIn by remember { mutableStateOf(username.isNotBlank() && prefs.contains("user_${username}_salt")) }
    var authScreen by remember { mutableStateOf("welcome") }
    var error by remember { mutableStateOf("") }
    var page by remember { mutableStateOf("home") }
    val background = Brush.linearGradient(
        colors = listOf(Color(0xFF090D12), Color(0xFF151D26), Color(0xFF20163A))
    )

    MaterialTheme(colorScheme = darkColorScheme(
        primary = NeonPurple,
        secondary = NeonCyan,
        background = Color(0xFF090D12),
        surface = Panel
    )) {
        Box(Modifier.fillMaxSize().background(background)) {
            if (!loggedIn) {
                LoginScreen(
                    screen = authScreen,
                    username = username,
                    onUsernameChange = { username = it; error = "" },
                    password = password,
                    onPasswordChange = { password = it; error = "" },
                    error = error,
                    onChoose = { authScreen = it; error = "" },
                    onBack = { authScreen = "welcome"; error = "" },
                    onLogin = {
                        if (username.isBlank() || password.isBlank()) {
                            error = "Заполни никнейм и пароль"
                        } else if (validUser(prefs, username.trim(), password)) {
                            username = username.trim()
                            prefs.edit().putString("logged_in_user", username).apply()
                            loggedIn = true
                            page = "home"
                            error = ""
                        } else {
                            error = "Неверный никнейм или пароль"
                        }
                    },
                    onRegister = { newName, newPassword ->
                        val cleanName = newName.trim()
                        val result = when {
                            !cleanName.matches(Regex("[A-Za-z0-9_]{3,20}")) -> "Ник: 3–20 символов, латиница, цифры или _"
                            newPassword.length < 6 -> "Пароль должен содержать минимум 6 символов"
                            prefs.contains("user_${cleanName}_salt") -> "Этот ник уже занят"
                            else -> {
                                val salt = UUID.randomUUID().toString()
                                prefs.edit()
                                    .putString("user_${cleanName}_salt", salt)
                                    .putString("user_${cleanName}_hash", hash(newPassword, salt))
                                    .apply()
                                username = cleanName
                                prefs.edit().putString("logged_in_user", cleanName).apply()
                                password = ""
                                loggedIn = true
                                page = "home"
                                error = ""
                                ""
                            }
                        }
                        error = result
                        result
                    }
                )
            } else {
                MainScreen(
                    username = username,
                    page = page,
                    onPage = { page = it },
                    onLogout = {
                        loggedIn = false
                        prefs.edit().remove("logged_in_user").apply()
                        username = ""
                        password = ""
                        page = "home"
                    }
                )
            }
        }
    }
}

@Composable
private fun LoginScreen(
    screen: String,
    username: String,
    onUsernameChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    error: String,
    onChoose: (String) -> Unit,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onRegister: (String, String) -> String
) {
    var confirmPassword by remember { mutableStateOf("") }
    var localRegisterError by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize()) {
        GameBackdrop()
        Box(Modifier.fillMaxSize().background(Color(0xC9090D12)))
        Row(
            Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("DGANIAL", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                    Text("ROLE PLAY  /  MOBILE WORLD", color = NeonCyan, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.2.sp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("ТВОЙ ГОРОД.", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
                    Text("ТВОЯ ИСТОРИЯ.", color = NeonCyan, fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
                    Text("Создай персонажа, найди своё место в городе и начни путь с нуля.", color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(7.dp).background(NeonCyan, RoundedCornerShape(50)))
                        Text("ПРОЕКТ В РАЗРАБОТКЕ", color = NeonCyan, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                    }
                }
                Text("DGANIAL RP  •  OFFICIAL LAUNCHER  •  v0.4.x", color = TextMuted.copy(alpha = 0.75f), fontSize = 8.sp, letterSpacing = 1.sp)
            }
            Card(
                modifier = Modifier.widthIn(min = 310.dp, max = 410.dp).fillMaxWidth(0.44f),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xF018202A)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF394653)),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
            ) {
                Column(
                    Modifier
                        .padding(horizontal = 22.dp, vertical = 10.dp)
                        .heightIn(max = 290.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text("АККАУНТ ИГРОКА", color = NeonCyan, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                    Spacer(Modifier.height(5.dp))
                    when (screen) {
                        "welcome" -> {
                            Text("Добро пожаловать", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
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
                        }
                        else -> {
                            Text(if (screen == "login") "С возвращением" else "Новый персонаж", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black)
                            Text(if (screen == "login") "Введи данные своего профиля." else "Заполни данные для регистрации.", color = TextMuted, fontSize = 11.sp)
                            Spacer(Modifier.height(13.dp))
                            OutlinedTextField(
                                value = username, onValueChange = { onUsernameChange(it); localRegisterError = "" },
                                label = { Text("Никнейм") }, placeholder = { Text("Например, Meserab6") },
                                singleLine = true, modifier = Modifier.fillMaxWidth(), colors = neonFieldColors()
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = password, onValueChange = { onPasswordChange(it); localRegisterError = "" },
                                label = { Text("Пароль") }, singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(), colors = neonFieldColors()
                            )
                            if (screen == "register") {
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = confirmPassword, onValueChange = { confirmPassword = it; localRegisterError = "" },
                                    label = { Text("Повтори пароль") }, singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    modifier = Modifier.fillMaxWidth(), colors = neonFieldColors()
                                )
                            }
                            if (error.isNotEmpty() || localRegisterError.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(localRegisterError.ifEmpty { error }, color = Color(0xFFFF788B), fontSize = 10.sp)
                            }
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    if (screen == "login") onLogin()
                                    else if (password != confirmPassword) localRegisterError = "Пароли не совпадают"
                                    else { localRegisterError = ""; onRegister(username, password) }
                                },
                                modifier = Modifier.fillMaxWidth().height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                            ) { Text(if (screen == "login") "ВОЙТИ" else "ЗАРЕГИСТРИРОВАТЬСЯ", fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp) }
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
                                    color = NeonCyan,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp
                                )
                            }
                            TextButton(onClick = {
                                localRegisterError = ""
                                confirmPassword = ""
                                onBack()
                            }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                Text("←  К ВЫБОРУ", color = TextMuted, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text("ЗАЩИЩЁННЫЙ ЛОКАЛЬНЫЙ ПРОФИЛЬ", color = TextMuted.copy(alpha = 0.7f), fontSize = 8.sp, letterSpacing = 0.8.sp)
                }
            }
        }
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
            for (row in 0 until rows) for (col in 0 until cols) {
                val wx = x + 5f + col * 12f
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
        drawLine(Color.White.copy(alpha = 0.22f), Offset(size.width * 0.5f, base + 8f), Offset(size.width * 0.5f, size.height), strokeWidth = 2f)
    }
}

@Composable
private fun neonFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = NeonCyan,
    unfocusedBorderColor = Color(0xFF5966A8),
    focusedLabelColor = NeonCyan,
    cursorColor = NeonCyan,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White
)

@Composable
private fun MainScreen(username: String, page: String, onPage: (String) -> Unit, onLogout: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        GameBackdrop()
        Box(Modifier.fillMaxSize().background(Color(0xE9080B16)))
        if (page != "home") {
            FullPageScreen(page, username, { onPage("home") }, onLogout)
        } else {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Compact branded header
                Row(
                    Modifier.fillMaxWidth().height(43.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(36.dp).background(
                            Brush.linearGradient(listOf(Color(0xFF9B42FF), Color(0xFF28DDF2))),
                            RoundedCornerShape(11.dp)
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("D", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        Text("DGANIAL", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 2.8.sp)
                        Text("ROLE PLAY  •  MOBILE WORLD", color = NeonCyan, fontSize = 7.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.35.sp)
                    }
                    Spacer(Modifier.width(18.dp))
                    Box(
                        Modifier.background(Color(0x332DDBF4), RoundedCornerShape(20.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(6.dp).background(NeonCyan, RoundedCornerShape(50)))
                            Text("ПРЕДАЛЬФА", color = Color(0xFF9BEFFF), fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(username, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.size(31.dp).background(Color(0xFF25213F), RoundedCornerShape(50)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(username.take(1).uppercase(), color = NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(5.dp))
                    TextButton(onClick = onLogout, contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp)) {
                        Text("ВЫЙТИ", color = Color(0xFFFF70C8), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Narrow navigation rail
                    Column(
                        Modifier.width(132.dp).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text("НАВИГАЦИЯ", color = TextMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        LauncherNavItem("⌂", "Главная", true) { onPage("home") }
                        LauncherNavItem("▣", "О проекте") { onPage("about") }
                        LauncherNavItem("◉", "Новости") { onPage("news") }
                        LauncherNavItem("♙", "Аккаунт") { onPage("account") }
                        LauncherNavItem("⚙", "Настройки") { onPage("settings") }
                        Spacer(Modifier.weight(1f))
                        Text("BUILD 0.4.x", color = TextMuted.copy(alpha = 0.55f), fontSize = 7.sp, letterSpacing = 1.sp)
                    }

                    // Main feature panel — new composition, not just a recolor
                    Card(
                        Modifier.weight(1f).fillMaxHeight(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xEE111626)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x665E6D9B)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            Canvas(Modifier.fillMaxSize()) {
                                drawCircle(
                                    Brush.radialGradient(listOf(Color(0x665B35B8), Color.Transparent)),
                                    radius = size.minDimension * 0.78f,
                                    center = Offset(size.width * 0.86f, size.height * 0.12f)
                                )
                                drawCircle(
                                    Color(0x2228DDF2),
                                    radius = size.minDimension * 0.42f,
                                    center = Offset(size.width * 0.91f, size.height * 0.84f)
                                )
                                // Abstract skyline lines add depth without cartoon artwork.
                                for (i in 0..8) {
                                    val x = size.width * (0.48f + i * 0.065f)
                                    val h = size.height * (0.18f + ((i * 17) % 5) * 0.055f)
                                    drawRect(
                                        Color.White.copy(alpha = 0.035f),
                                        Offset(x, size.height - h),
                                        Size(size.width * 0.035f, h)
                                    )
                                }
                                drawLine(
                                    Color(0x6657DFF5),
                                    Offset(size.width * 0.52f, size.height * 0.82f),
                                    Offset(size.width, size.height * 0.82f),
                                    strokeWidth = 1.2f
                                )
                            }
                            Column(
                                Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 18.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("ТВОЯ ИСТОРИЯ НАЧИНАЕТСЯ ЗДЕСЬ", color = NeonCyan, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.65.sp)
                                    Spacer(Modifier.height(3.dp))
                                    Text("ГОРОД", color = Color.White, fontSize = 31.sp, fontWeight = FontWeight.Black, letterSpacing = 1.1.sp)
                                    Text("ТВОИХ ПРАВИЛ.", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 0.3.sp)
                                    Text(
                                        "Создай персонажа. Найди своё место. Напиши собственную историю.",
                                        color = Color(0xFFB7C2D8), fontSize = 9.sp, lineHeight = 14.sp
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text("DGANIAL ROLE PLAY", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                                        Text("СОБСТВЕННЫЙ МОБИЛЬНЫЙ RP-ПРОЕКТ", color = TextMuted, fontSize = 7.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)
                                    }
                                    Spacer(Modifier.weight(1f))
                                    Button(
                                        onClick = { onPage("play") },
                                        modifier = Modifier.width(142.dp).height(43.dp),
                                        shape = RoundedCornerShape(11.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8F3DDF)),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text("▶  В ИГРУ", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Right information column
                    Column(
                        Modifier.width(166.dp).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Card(
                            Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(13.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xEE121A29)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x5547D9EF))
                        ) {
                            Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("СТАТУС ПРОЕКТА", color = TextMuted, fontSize = 7.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.size(7.dp).background(NeonCyan, RoundedCornerShape(50)))
                                    Text("В РАЗРАБОТКЕ", color = Color(0xFF9BEFFF), fontSize = 9.sp, fontWeight = FontWeight.Black)
                                }
                                Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFF293348), RoundedCornerShape(4.dp))) {
                                    Box(Modifier.fillMaxWidth(0.28f).fillMaxHeight().background(NeonCyan, RoundedCornerShape(4.dp)))
                                }
                                Text("Игровой сервер готовится к запуску.", color = TextMuted, fontSize = 8.sp, lineHeight = 12.sp)
                            }
                        }
                        Card(
                            Modifier.weight(1f).fillMaxWidth(),
                            shape = RoundedCornerShape(13.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xEE121A29)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x334D5B78))
                        ) {
                            Column(Modifier.fillMaxSize().padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("ПРОФИЛЬ ИГРОКА", color = TextMuted, fontSize = 7.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                Box(
                                    Modifier.size(34.dp).background(
                                        Brush.linearGradient(listOf(Color(0xFF743CC5), Color(0xFF247E9B))),
                                        RoundedCornerShape(10.dp)
                                    ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(username.take(1).uppercase(), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black)
                                }
                                Text(username, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1)
                                Text("Локальный аккаунт", color = NeonCyan, fontSize = 8.sp)
                                Spacer(Modifier.weight(1f))
                                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.09f)))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("УРОВЕНЬ", color = TextMuted, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.weight(1f))
                                    Text("01", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("СОЦСЕТИ", color = TextMuted, fontSize = 7.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                            Spacer(Modifier.weight(1f))
                            SocialLinkButton("VK")
                            SocialLinkButton("TG")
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
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF6677FF))
    ) {
        Text(label, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp)
    }
}

@Composable
private fun FullPageScreen(page: String, username: String, onBack: () -> Unit, onLogout: () -> Unit) {
    val pageTitle = when (page) {
        "about" -> "О ПРОЕКТЕ"
        "news" -> "НОВОСТИ"
        "account" -> "МОЙ АККАУНТ"
        "play" -> "ИГРОВОЙ МИР"
        else -> "НАСТРОЙКИ"
    }
    Box(Modifier.fillMaxSize()) {
        GameBackdrop()
        Box(Modifier.fillMaxSize().background(Color(0xE9060815)))
        Column(Modifier.fillMaxSize().padding(horizontal = 25.dp, vertical = 17.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("DGANIAL", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                    Text("ROLE PLAY  /  MOBILE WORLD", color = NeonCyan, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                }
                Spacer(Modifier.weight(1f))
                Text(username, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                TextButton(onClick = onLogout) { Text("ВЫЙТИ", color = Color(0xFFFF5DBB), fontSize = 8.sp, fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.10f)))
            Spacer(Modifier.height(13.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onBack, shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFB44CFF))) {
                    Text("←  ГЛАВНАЯ", color = Color(0xFFFF5DBB), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(13.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("РАЗДЕЛ ЛАУНЧЕРА", color = TextMuted, fontSize = 7.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Text(pageTitle, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                }
            }
            Spacer(Modifier.height(20.dp))
            when (page) {
                "about" -> {
                    Text("СВОЙ МИР. СВОИ ПРАВИЛА.", color = NeonCyan, fontSize = 15.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(9.dp))
                    Text("Dganial RP — самостоятельная мобильная RP-вселенная. Собственный игровой мир, ролевая система, экономика и развитие проекта находятся в разработке.", color = Color(0xFFD8DDE4), fontSize = 12.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(17.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        InfoChip("КАРТА", "LARGE")
                        InfoChip("ГРАФИКА", "BALANCED")
                        InfoChip("КЛИЕНТ", "CUSTOM")
                    }
                }
                "news" -> {
                    Text("ПОСЛЕДНИЕ СОБЫТИЯ", color = NeonCyan, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(9.dp))
                    Text("Пока новостей нет. Здесь будут публикации о разработке, тестировании, обновлениях и запуске Dganial RP.", color = Color(0xFFD8DDE4), fontSize = 12.sp, lineHeight = 19.sp)
                }
                "account" -> {
                    Text("ПРОФИЛЬ ИГРОКА", color = NeonCyan, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(12.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xE9111529)), shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("НИКНЕЙМ", color = TextMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            Text(username, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Black)
                            Text("Статус: вход выполнен", color = NeonCyan, fontSize = 9.sp)
                            Text("Профиль пока хранится на этом устройстве.", color = TextMuted, fontSize = 9.sp)
                            Spacer(Modifier.height(4.dp))
                            OutlinedButton(onClick = onLogout, border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFB44CFF))) {
                                Text("ВЫЙТИ ИЗ АККАУНТА", color = Color(0xFFFF5DBB), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                "play" -> {
                    Text("ИГРОВОЙ СЕРВЕР", color = NeonCyan, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(9.dp))
                    Text("Игровой сервер и мобильный игровой клиент ещё не подключены. Сейчас работает оболочка лаунчера и локальный профиль. Запуск станет доступен после подключения игрового сервера.", color = Color(0xFFD8DDE4), fontSize = 12.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(15.dp))
                    InfoChip("СТАТУС", "В РАЗРАБОТКЕ")
                }
                else -> {
                    Text("ПАРАМЕТРЫ ПРИЛОЖЕНИЯ", color = NeonCyan, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(9.dp))
                    Text("ОРИЕНТАЦИЯ: альбомная\nВЕРСИЯ: 0.4.x\nДополнительные параметры появятся в следующих обновлениях.", color = Color(0xFFD8DDE4), fontSize = 12.sp, lineHeight = 19.sp)
                }
            }
        }
    }
}

@Composable
private fun InfoChip(label: String, value: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xE9111529)),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x66556CBB))) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, color = TextMuted, fontSize = 7.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            Text(value, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun LauncherNavItem(icon: String, title: String, selected: Boolean = false, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().height(39.dp), shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = if (selected) Color(0xFF35165D) else Color(0xB8181D25)),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) Color(0xFFB44CFF) else Color(0x223F4B59))) {
        Row(Modifier.fillMaxSize().padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(icon, color = if (selected) Color.White else NeonCyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(9.dp))
            Text(title, color = Color.White, fontSize = 9.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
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
        colors = CardDefaults.cardColors(containerColor = Color(0xE6192038)),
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
                color = Color.White,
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
                fontSize = 8.sp,
                lineHeight = 10.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
