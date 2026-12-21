package com.dganialrp.launcher

import android.content.Context
import android.os.Bundle
import java.security.MessageDigest
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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

private val Purple = Color(0xFF9B6CFF)
private val Cyan = Color(0xFF35D6D0)
private val Muted = Color(0xFFB8BED3)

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
    var username by remember { mutableStateOf("Meserab6") }
    var password by remember { mutableStateOf("") }
    var loggedIn by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var page by remember { mutableStateOf("home") }
    val bg = Brush.verticalGradient(listOf(Color(0xFF101426), Color(0xFF070910), Color(0xFF15102A)))

    MaterialTheme(colorScheme = darkColorScheme(primary = Purple, secondary = Cyan, background = Color(0xFF070910), surface = Color(0xFF171B2D))) {
        Column(
            Modifier.fillMaxSize().background(bg).padding(horizontal = 32.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("DGANIAL", fontSize = 34.sp, fontWeight = FontWeight.Black, color = Color.White)
            Text("ROLE PLAY", fontSize = 14.sp, letterSpacing = 6.sp, color = Cyan)
            Spacer(Modifier.height(22.dp))
            if (!loggedIn) {
                Text("Вход в аккаунт", fontSize = 23.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(username, { username = it; error = "" }, label = { Text("Никнейм") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text), modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(password, { password = it; error = "" }, label = { Text("Пароль") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth())
                if (error.isNotEmpty()) Text(error, color = Color(0xFFFF7B85), fontSize = 13.sp)
                Spacer(Modifier.height(16.dp))
                Button(onClick = {
                    if (validUser(prefs, username.trim(), password)) { loggedIn = true; page = "home"; error = "" }
                    else error = "Неверный никнейм или пароль"
                }, modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Text("ВОЙТИ", modifier = Modifier.padding(vertical = 6.dp), fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(8.dp))
                Text("Тестовый аккаунт подготовлен для проверки.", color = Muted, fontSize = 12.sp)
            } else {
                Text("Добро пожаловать, $username!", fontSize = 23.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(18.dp))
                when (page) {
                    "about" -> InfoPage("О проекте", "Dganial RP — мобильный RP-проект.\n\nНаша цель — создать самостоятельный игровой мир с ролевым взаимодействием, собственной экономикой и удобным мобильным лаунчером.\n\nПроект находится в разработке. Игровой сервер пока не подключён.")
                    "news" -> InfoPage("Новости проекта", "Пока новостей нет.\n\nЗдесь будут появляться объявления о разработке, тестировании и запуске Dganial RP.")
                    "account" -> InfoPage("Мой аккаунт", "Никнейм: $username\n\nСтатус: тестовый локальный вход\n\nДанные этого тестового аккаунта хранятся только на данном устройстве.")
                    "settings" -> InfoPage("Настройки", "Ориентация: альбомная\nВерсия лаунчера: 0.3.0\n\nДополнительные настройки появятся в следующих обновлениях.")
                    else -> {
                        Text("ГЛАВНОЕ МЕНЮ", color = Cyan, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Spacer(Modifier.height(16.dp))
                        MenuButton("О ПРОЕКТЕ") { page = "about" }
                        MenuButton("НОВОСТИ") { page = "news" }
                        MenuButton("МОЙ АККАУНТ") { page = "account" }
                        MenuButton("НАСТРОЙКИ") { page = "settings" }
                        MenuButton("ВЫЙТИ ИЗ АККАУНТА") { loggedIn = false; password = ""; page = "home" }
                    }
                }
                if (page != "home") {
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = { page = "home" }, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("НАЗАД В МЕНЮ") }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Dganial RP • Launcher 0.3.0", color = Color(0xFF777F99), fontSize = 11.sp)
        }
    }
}

@Composable
private fun MenuButton(label: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF24233D))) {
        Text(label, modifier = Modifier.padding(vertical = 5.dp), color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun InfoPage(title: String, body: String) {
    Card(modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xCC171B2D)), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(22.dp)) {
            Text(title, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = Cyan)
            Spacer(Modifier.height(14.dp))
            Text(body, fontSize = 16.sp, color = Muted, lineHeight = 24.sp)
        }
    }
}
