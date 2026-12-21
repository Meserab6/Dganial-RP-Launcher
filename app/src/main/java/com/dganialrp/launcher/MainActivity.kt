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

private val NeonPurple = Color(0xFF9B6CFF)
private val NeonBlue = Color(0xFF43B7FF)
private val NeonCyan = Color(0xFF35D6D0)
private val TextMuted = Color(0xFF9DA8C4)
private val Panel = Color(0xE8171D32)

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
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loggedIn by remember { mutableStateOf(false) }
    var authScreen by remember { mutableStateOf("welcome") }
    var error by remember { mutableStateOf("") }
    var page by remember { mutableStateOf("home") }
    val background = Brush.linearGradient(
        colors = listOf(Color(0xFF080B16), Color(0xFF11152A), Color(0xFF160F2C))
    )

    MaterialTheme(colorScheme = darkColorScheme(
        primary = NeonPurple,
        secondary = NeonCyan,
        background = Color(0xFF080B16),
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
        Column(
            Modifier.fillMaxSize().padding(horizontal = 14.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Card(
                modifier = Modifier.widthIn(max = 510.dp).fillMaxWidth().padding(vertical = 14.dp),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xE9101426)),
                border = androidx.compose.foundation.BorderStroke(1.dp, NeonBlue.copy(alpha = 0.75f))
            ) {
                Column(
                    Modifier.padding(horizontal = 26.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("DGANIAL", fontSize = 36.sp, fontWeight = FontWeight.Black, color = Color.White, letterSpacing = 5.sp)
                    Text("ROLE PLAY", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NeonCyan, letterSpacing = 8.sp)
                    Spacer(Modifier.height(9.dp))
                    Text("ТВОЯ ИСТОРИЯ НАЧИНАЕТСЯ ЗДЕСЬ", color = TextMuted, fontSize = 10.sp, letterSpacing = 1.4.sp)
                    Spacer(Modifier.height(20.dp))
                    when (screen) {
                        "welcome" -> {
                            Text("ДОБРО ПОЖАЛОВАТЬ", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                            Text("Войди в свой профиль или создай новый аккаунт", color = TextMuted, fontSize = 12.sp)
                            Spacer(Modifier.height(20.dp))
                            Button(
                                onClick = { onChoose("login") },
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                            ) { Text("ВОЙТИ В АККАУНТ", fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp) }
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { onChoose("register") },
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                shape = RoundedCornerShape(13.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan)
                            ) { Text("СОЗДАТЬ НОВЫЙ АККАУНТ", fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp) }
                        }
                        else -> {
                            Text(
                                if (screen == "login") "ВХОД В АККАУНТ" else "РЕГИСТРАЦИЯ",
                                color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp
                            )
                            Text(
                                if (screen == "login") "Рады снова видеть тебя в Dganial RP" else "Придумай никнейм и пароль игрока",
                                color = TextMuted, fontSize = 12.sp
                            )
                            Spacer(Modifier.height(15.dp))
                            OutlinedTextField(
                                value = username,
                                onValueChange = onUsernameChange,
                                label = { Text("Никнейм") },
                                placeholder = { Text("Например, Meserab6") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                modifier = Modifier.fillMaxWidth(),
                                colors = neonFieldColors()
                            )
                            Spacer(Modifier.height(9.dp))
                            OutlinedTextField(
                                value = password,
                                onValueChange = onPasswordChange,
                                label = { Text("Пароль") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                colors = neonFieldColors()
                            )
                            if (screen == "register") {
                                Spacer(Modifier.height(9.dp))
                                OutlinedTextField(
                                    value = confirmPassword,
                                    onValueChange = { confirmPassword = it },
                                    label = { Text("Повтори пароль") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = neonFieldColors()
                                )
                            }
                            if (error.isNotEmpty() || localRegisterError.isNotEmpty()) {
                                Spacer(Modifier.height(7.dp))
                                Text(localRegisterError.ifEmpty { error }, color = Color(0xFFFF788B), fontSize = 11.sp)
                            }
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    if (screen == "login") onLogin()
                                    else if (password != confirmPassword) {
                                        localRegisterError = "Пароли не совпадают"
                                    } else {
                                        localRegisterError = ""
                                        onRegister(username, password)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(49.dp),
                                shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                            ) {
                                Text(if (screen == "login") "ВОЙТИ" else "СОЗДАТЬ АККАУНТ", fontWeight = FontWeight.ExtraBold, letterSpacing = 1.3.sp)
                            }
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = onBack) { Text("←  НАЗАД", color = NeonCyan, fontWeight = FontWeight.Bold) }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("DGANIAL RP  •  OFFICIAL LAUNCHER", color = TextMuted, fontSize = 9.sp, letterSpacing = 1.2.sp)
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
                listOf(Color(0xFF080B18), Color(0xFF17152F), Color(0xFF090D19))
            )
        )
        drawCircle(Color(0xFF5A3D9B).copy(alpha = 0.16f), radius = size.minDimension * 0.34f, center = Offset(size.width * 0.78f, size.height * 0.28f))
        drawCircle(Color(0xFF287CA8).copy(alpha = 0.12f), radius = size.minDimension * 0.28f, center = Offset(size.width * 0.2f, size.height * 0.42f))
        val base = size.height * 0.76f
        val widths = listOf(0.055f, 0.075f, 0.045f, 0.09f, 0.06f, 0.08f, 0.05f, 0.075f, 0.055f, 0.085f, 0.05f)
        val heights = listOf(0.23f, 0.34f, 0.19f, 0.42f, 0.29f, 0.37f, 0.22f, 0.32f, 0.25f, 0.39f, 0.2f)
        var x = 0f
        widths.forEachIndexed { index, width ->
            val w = size.width * width
            val h = size.height * heights[index]
            drawRect(Color(0xFF101A30), Offset(x, base - h), Size(w, h))
            val cols = (w / 13f).toInt().coerceAtLeast(1)
            val rows = (h / 19f).toInt().coerceAtLeast(1)
            for (row in 0 until rows) for (col in 0 until cols) {
                val wx = x + 5f + col * 12f
                val wy = base - h + 8f + row * 17f
                drawRect(Color(0xFF5AD9E8).copy(alpha = 0.24f), Offset(wx, wy), Size(3.5f, 5f))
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
        drawPath(road, Color(0xFF080B14))
        drawLine(Color(0xFF36CDE0).copy(alpha = 0.5f), Offset(size.width * 0.39f, base), Offset(size.width * 0.06f, size.height), strokeWidth = 2f)
        drawLine(Color(0xFF9B6CFF).copy(alpha = 0.5f), Offset(size.width * 0.61f, base), Offset(size.width * 0.94f, size.height), strokeWidth = 2f)
        drawLine(Color.White.copy(alpha = 0.22f), Offset(size.width * 0.5f, base + 8f), Offset(size.width * 0.5f, size.height), strokeWidth = 2f)
    }
}

@Composable
private fun neonFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = NeonCyan,
    unfocusedBorderColor = Color(0xFF454D6B),
    focusedLabelColor = NeonCyan,
    cursorColor = NeonCyan,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White
)

@Composable
private fun MainScreen(
    username: String,
    page: String,
    onPage: (String) -> Unit,
    onLogout: () -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        GameBackdrop()
        Box(Modifier.fillMaxSize().background(Color(0x88060A16)))
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("DGANIAL", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                    Text("ROLE PLAY  •  MOBILE WORLD", color = NeonCyan, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(username, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("●  АККАУНТ АКТИВЕН", color = NeonCyan, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(7.dp))
            if (page == "home") {
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1.05f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        MenuTile("🏙", "О ПРОЕКТЕ", "Мир Dganial RP", NeonBlue, Modifier.weight(1f)) { onPage("about") }
                        MenuTile("📢", "НОВОСТИ", "События проекта", NeonPurple, Modifier.weight(1f)) { onPage("news") }
                    }
                    Box(Modifier.weight(2.15f).fillMaxHeight()) {
                        HeroScene(Modifier.fillMaxSize())
                        Column(
                            Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("DGANIAL ROLE PLAY", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                            Text("ТВОЯ ИСТОРИЯ НАЧИНАЕТСЯ ЗДЕСЬ", color = NeonCyan, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        }
                    }
                    Column(Modifier.weight(1.05f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        MenuTile("👤", "МОЙ АККАУНТ", "Профиль игрока", NeonCyan, Modifier.weight(1f)) { onPage("account") }
                        MenuTile("⚙", "НАСТРОЙКИ", "Параметры игры", NeonPurple, Modifier.weight(1f)) { onPage("settings") }
                    }
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xE610172B)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonPurple.copy(alpha = 0.6f))
                ) {
                    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.Center) {
                        Text(
                            when (page) {
                                "about" -> "О ПРОЕКТЕ"
                                "news" -> "НОВОСТИ ПРОЕКТА"
                                "account" -> "МОЙ АККАУНТ"
                                else -> "НАСТРОЙКИ"
                            },
                            color = NeonCyan, fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            when (page) {
                                "about" -> "Dganial RP — самостоятельная мобильная RP-вселенная.\n\nНас ждут собственный игровой мир, ролевая система, экономика и развитие проекта. Сервер пока находится в разработке."
                                "news" -> "Пока новостей нет.\n\nЗдесь будут публиковаться объявления о разработке, тестировании и запуске Dganial RP."
                                "account" -> "ИГРОК: $username\n\nСТАТУС: выполнен локальный вход.\nПрофиль пока хранится на этом устройстве."
                                else -> "ОРИЕНТАЦИЯ: альбомная\nВЕРСИЯ: 0.4.0\n\nДополнительные параметры появятся в следующих обновлениях."
                            },
                            color = TextMuted, fontSize = 14.sp, lineHeight = 21.sp
                        )
                        Spacer(Modifier.height(15.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = { onPage("home") }, shape = RoundedCornerShape(11.dp)) {
                                Text("←  НАЗАД", color = NeonCyan, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = onLogout) { Text("ВЫЙТИ", color = Color(0xFFFF8795)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroScene(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // Ночной городской горизонт и свет от витрин.
        drawCircle(Color(0xFF3B3D92).copy(alpha = 0.23f), w * 0.34f, Offset(w * 0.52f, h * 0.32f))
        val skyline = listOf(0.08f, 0.17f, 0.11f, 0.21f, 0.13f, 0.18f, 0.1f, 0.2f)
        skyline.forEachIndexed { i, height ->
            val x = w * (i * 0.13f)
            drawRect(Color(0xFF111A30), Offset(x, h * (0.66f - height)), Size(w * 0.115f, h * height))
            for (r in 0..2) for (c in 0..1) {
                drawRect(Color(0xFF54CDE0).copy(alpha = 0.32f), Offset(x + w * (0.025f + c * 0.045f), h * (0.69f - height + r * 0.055f)), Size(w * 0.012f, h * 0.025f))
            }
        }
        // Асфальт и перспектива дороги.
        val ground = Path().apply {
            moveTo(0f, h * 0.68f); lineTo(w, h * 0.68f); lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(ground, Color(0xFF090E1B))
        drawLine(Color(0xFF39BFD5).copy(alpha = 0.5f), Offset(w * 0.18f, h * 0.72f), Offset(w * 0.03f, h), 2f)
        drawLine(Color(0xFF9B6CFF).copy(alpha = 0.55f), Offset(w * 0.82f, h * 0.72f), Offset(w * 0.97f, h), 2f)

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
        drawPath(car, Color(0xFF172A43))
        val windows = Path().apply {
            moveTo(w * 0.3f, h * 0.59f); lineTo(w * 0.42f, h * 0.56f)
            lineTo(w * 0.59f, h * 0.57f); lineTo(w * 0.68f, h * 0.65f)
            lineTo(w * 0.25f, h * 0.65f); close()
        }
        drawPath(windows, Color(0xFF263F5D))
        drawLine(Color(0xFF5BCFE8), Offset(w * 0.18f, h * 0.7f), Offset(w * 0.83f, h * 0.7f), 2.5f)
        drawRoundRect(Color(0xFFFF536D), Offset(w * 0.18f, h * 0.68f), Size(w * 0.07f, h * 0.025f), CornerRadius(5f))
        drawRoundRect(Color(0xFFFF536D), Offset(w * 0.76f, h * 0.68f), Size(w * 0.07f, h * 0.025f), CornerRadius(5f))
        drawCircle(Color(0xFF05070D), w * 0.055f, Offset(w * 0.31f, h * 0.77f))
        drawCircle(Color(0xFF05070D), w * 0.055f, Offset(w * 0.7f, h * 0.77f))
        drawCircle(Color(0xFF71849B), w * 0.026f, Offset(w * 0.31f, h * 0.77f))
        drawCircle(Color(0xFF71849B), w * 0.026f, Offset(w * 0.7f, h * 0.77f))

        // Персонаж-бандит на переднем плане: куртка, голова, руки и ноги.
        val cx = w * 0.51f
        drawCircle(Color(0xFFB88C70), w * 0.047f, Offset(cx, h * 0.37f))
        drawRoundRect(Color(0xFF151B2A), Offset(cx - w * 0.075f, h * 0.42f), Size(w * 0.15f, h * 0.22f), CornerRadius(w * 0.025f))
        drawRoundRect(Color(0xFFB88C70), Offset(cx - w * 0.11f, h * 0.44f), Size(w * 0.045f, h * 0.2f), CornerRadius(w * 0.02f))
        drawRoundRect(Color(0xFFB88C70), Offset(cx + w * 0.065f, h * 0.44f), Size(w * 0.045f, h * 0.2f), CornerRadius(w * 0.02f))
        drawRoundRect(Color(0xFF101522), Offset(cx - w * 0.067f, h * 0.61f), Size(w * 0.055f, h * 0.18f), CornerRadius(w * 0.015f))
        drawRoundRect(Color(0xFF101522), Offset(cx + w * 0.012f, h * 0.61f), Size(w * 0.055f, h * 0.18f), CornerRadius(w * 0.015f))
        drawRoundRect(Color(0xFF29354B), Offset(cx - w * 0.08f, h * 0.78f), Size(w * 0.08f, h * 0.035f), CornerRadius(6f))
        drawRoundRect(Color(0xFF29354B), Offset(cx + w * 0.005f, h * 0.78f), Size(w * 0.08f, h * 0.035f), CornerRadius(6f))
        // Капюшон и тень на лице.
        drawArc(Color(0xFF252E43), 180f, 180f, false, Offset(cx - w * 0.06f, h * 0.32f), Size(w * 0.12f, h * 0.1f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.018f))
        drawRect(Color(0xFF182033), Offset(cx - w * 0.035f, h * 0.375f), Size(w * 0.07f, h * 0.018f))
        // Неоновая подсветка сцены.
        drawLine(Color(0xFF35D6D0).copy(alpha = 0.6f), Offset(w * 0.12f, h * 0.84f), Offset(w * 0.88f, h * 0.84f), 1.5f)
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
