package com.dganialrp.launcher

import android.content.Context
import android.os.Bundle
import java.security.MessageDigest
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
                    username = username,
                    onUsernameChange = { username = it; error = "" },
                    password = password,
                    onPasswordChange = { password = it; error = "" },
                    error = error,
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
    username: String,
    onUsernameChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    error: String,
    onLogin: () -> Unit
) {
    Box(Modifier.fillMaxSize().padding(horizontal = 12.dp).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Card(
            modifier = Modifier.widthIn(max = 470.dp).fillMaxWidth().padding(vertical = 10.dp),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = Panel),
            border = androidx.compose.foundation.BorderStroke(1.dp, NeonPurple.copy(alpha = 0.65f))
        ) {
            Column(
                Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("DGANIAL", fontSize = 34.sp, fontWeight = FontWeight.Black, color = Color.White, letterSpacing = 4.sp)
                Text("ROLE PLAY", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NeonCyan, letterSpacing = 7.sp)
                Spacer(Modifier.height(18.dp))
                Text("АВТОРИЗАЦИЯ", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Введи данные своего аккаунта", color = TextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = username,
                    onValueChange = onUsernameChange,
                    label = { Text("Никнейм") },
                    placeholder = { Text("Введи свой ник") },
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
                if (error.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(error, color = Color(0xFFFF788B), fontSize = 12.sp)
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onLogin,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                ) {
                    Text("ВОЙТИ В АККАУНТ", fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                }
                Spacer(Modifier.height(8.dp))
                Text("DGANIAL RP  •  LAUNCHER", color = TextMuted, fontSize = 10.sp, letterSpacing = 1.5.sp)
            }
        }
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
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("DGANIAL", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Text("ROLE PLAY  /  MOBILE PROJECT", color = NeonCyan, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text("ИГРОК: $username", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("LAUNCHER 0.4.0", color = TextMuted, fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        if (page == "home") {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Card(
                    modifier = Modifier.weight(0.9f).fillMaxHeight(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Panel),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonBlue.copy(alpha = 0.45f))
                ) {
                    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.Center) {
                        Text("ТВОЙ МИР. ТВОЯ ИСТОРИЯ.", color = NeonCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("DGANIAL\nROLE PLAY", color = Color.White, fontSize = 27.sp, lineHeight = 30.sp, fontWeight = FontWeight.Black)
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
                Column(Modifier.weight(1.1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MenuTile("01", "О ПРОЕКТЕ", "Узнать о мире Dganial", NeonBlue, Modifier.weight(1f)) { onPage("about") }
                        MenuTile("02", "НОВОСТИ", "События и обновления", NeonPurple, Modifier.weight(1f)) { onPage("news") }
                    }
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MenuTile("03", "МОЙ АККАУНТ", "Профиль игрока", NeonCyan, Modifier.weight(1f)) { onPage("account") }
                        MenuTile("04", "НАСТРОЙКИ", "Параметры лаунчера", NeonPurple, Modifier.weight(1f)) { onPage("settings") }
                    }
                    OutlinedButton(
                        onClick = onLogout,
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF8795))
                    ) { Text("ВЫЙТИ ИЗ АККАУНТА", fontWeight = FontWeight.Bold, letterSpacing = 1.sp) }
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth().weight(1f),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Panel),
                border = androidx.compose.foundation.BorderStroke(1.dp, NeonPurple.copy(alpha = 0.5f))
            ) {
                Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                    Text(
                        when (page) {
                            "about" -> "О ПРОЕКТЕ"
                            "news" -> "НОВОСТИ ПРОЕКТА"
                            "account" -> "МОЙ АККАУНТ"
                            else -> "НАСТРОЙКИ"
                        },
                        color = NeonCyan,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        when (page) {
                            "about" -> "Dganial RP — самостоятельная мобильная RP-вселенная.\n\nНас ждут собственный игровой мир, ролевая система, экономика и развитие проекта. Сервер пока находится в разработке."
                            "news" -> "Пока новостей нет.\n\nЗдесь будут публиковаться объявления о разработке, тестировании и запуске Dganial RP."
                            "account" -> "ИГРОК: $username\n\nСТАТУС: выполнен локальный вход.\nПрофиль пока хранится на этом устройстве."
                            else -> "ОРИЕНТАЦИЯ: альбомная\nВЕРСИЯ: 0.4.0\n\nДополнительные параметры появятся в следующих обновлениях."
                        },
                        color = TextMuted,
                        fontSize = 15.sp,
                        lineHeight = 23.sp
                    )
                    Spacer(Modifier.height(18.dp))
                    OutlinedButton(onClick = { onPage("home") }, shape = RoundedCornerShape(12.dp)) {
                        Text("←  НАЗАД В ГЛАВНОЕ МЕНЮ", color = NeonCyan, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text("© DGANIAL RP  •  СОЗДАЁМ СВОЮ ИСТОРИЮ", color = Color(0xFF68728F), fontSize = 9.sp, letterSpacing = 1.sp)
    }
}

@Composable
private fun MenuTile(
    number: String,
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxHeight(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.6f))
    ) {
        Column(
            Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(number, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
            Spacer(Modifier.height(7.dp))
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = TextMuted, fontSize = 10.sp, lineHeight = 13.sp)
        }
    }
}
