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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        // Затемняющая вуаль сохраняет читаемость поверх игрового фона.
        Box(Modifier.fillMaxSize().background(Color(0x99070B18)))
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("DGANIAL", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                    Text("ROLE PLAY  /  MOBILE PROJECT", color = NeonCyan, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                }
                Spacer(Modifier.weight(1f))
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xD91A2340)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonBlue.copy(alpha = 0.55f))
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalAlignment = Alignment.End) {
                        Text("ИГРОК: $username", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("АККАУНТ АКТИВЕН", color = NeonCyan, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                }
            }
            Spacer(Modifier.height(13.dp))
            if (page == "home") {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Card(
                        modifier = Modifier.weight(0.9f).fillMaxHeight(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xE610172B)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, NeonBlue.copy(alpha = 0.65f))
                    ) {
                        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.Center) {
                            Text("ТВОЙ МИР. ТВОЯ ИСТОРИЯ.", color = NeonCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                            Spacer(Modifier.height(8.dp))
                            Text("DGANIAL\nROLE PLAY", color = Color.White, fontSize = 29.sp, lineHeight = 32.sp, fontWeight = FontWeight.Black)
                            Spacer(Modifier.height(12.dp))
                            Text("Новая мобильная RP-вселенная уже создаётся.", color = TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
                            Spacer(Modifier.height(16.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).background(Color(0xFFFFC45C), RoundedCornerShape(50)))
                                Spacer(Modifier.width(8.dp))
                                Text("СЕРВЕР: В РАЗРАБОТКЕ", color = Color(0xFFFFC45C), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = { },
                                enabled = false,
                                modifier = Modifier.fillMaxWidth().height(43.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(disabledContainerColor = Color(0xFF34364C), disabledContentColor = TextMuted)
                            ) { Text("СКОРО ОТКРЫТИЕ", fontWeight = FontWeight.Bold, letterSpacing = 1.sp) }
                        }
                    }
                    Column(Modifier.weight(1.1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            MenuTile("01", "🏙️", "О ПРОЕКТЕ", "Узнать о мире Dganial", NeonBlue, Modifier.weight(1f)) { onPage("about") }
                            MenuTile("02", "📢", "НОВОСТИ", "События и обновления", NeonPurple, Modifier.weight(1f)) { onPage("news") }
                        }
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            MenuTile("03", "👤", "МОЙ АККАУНТ", "Профиль игрока", NeonCyan, Modifier.weight(1f)) { onPage("account") }
                            MenuTile("04", "⚙️", "НАСТРОЙКИ", "Параметры лаунчера", NeonPurple, Modifier.weight(1f)) { onPage("settings") }
                        }
                        OutlinedButton(
                            onClick = onLogout,
                            modifier = Modifier.fillMaxWidth().height(40.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF8795).copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF8795))
                        ) { Text("ВЫЙТИ ИЗ АККАУНТА", fontWeight = FontWeight.Bold, letterSpacing = 1.sp) }
                    }
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xE610172B)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonPurple.copy(alpha = 0.6f))
                ) {
                    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                        Text(
                            when (page) {
                                "about" -> "О ПРОЕКТЕ"
                                "news" -> "НОВОСТИ ПРОЕКТА"
                                "account" -> "МОЙ АККАУНТ"
                                else -> "НАСТРОЙКИ"
                            },
                            color = NeonCyan, fontSize = 21.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            when (page) {
                                "about" -> "Dganial RP — самостоятельная мобильная RP-вселенная.\n\nНас ждут собственный игровой мир, ролевая система, экономика и развитие проекта. Сервер пока находится в разработке."
                                "news" -> "Пока новостей нет.\n\nЗдесь будут публиковаться объявления о разработке, тестировании и запуске Dganial RP."
                                "account" -> "ИГРОК: $username\n\nСТАТУС: выполнен локальный вход.\nПрофиль пока хранится на этом устройстве."
                                else -> "ОРИЕНТАЦИЯ: альбомная\nВЕРСИЯ: 0.4.0\n\nДополнительные параметры появятся в следующих обновлениях."
                            },
                            color = TextMuted, fontSize = 15.sp, lineHeight = 23.sp
                        )
                        Spacer(Modifier.height(18.dp))
                        OutlinedButton(onClick = { onPage("home") }, shape = RoundedCornerShape(12.dp)) {
                            Text("←  НАЗАД В ГЛАВНОЕ МЕНЮ", color = NeonCyan, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("© DGANIAL RP  •  СОЗДАЁМ СВОЮ ИСТОРИЮ", color = Color(0xFF8994B3), fontSize = 9.sp, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun MenuTile(
    number: String,
    icon: String,
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxHeight(),
        shape = RoundedCornerShape(19.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xE6192038)),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.8f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp)
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 15.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(number, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Spacer(Modifier.weight(1f))
                Text("↗", color = accent.copy(alpha = 0.9f), fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(3.dp))
            Text(icon, fontSize = 29.sp)
            Spacer(Modifier.height(5.dp))
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.4.sp)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = TextMuted, fontSize = 10.sp, lineHeight = 13.sp)
        }
    }
}

