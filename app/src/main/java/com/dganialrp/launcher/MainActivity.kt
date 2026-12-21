package com.dganialrp.launcher

import android.content.Context
import android.os.Bundle
import java.security.MessageDigest
import java.security.SecureRandom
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
    val key = "user_${username}_hash"
    val salt = prefs.getString("user_${username}_salt", null) ?: return false
    val expected = prefs.getString(key, null) ?: return false
    return MessageDigest.isEqual(expected.toByteArray(), hash(password, salt).toByteArray())
}

@Composable
private fun DganialLauncher(prefs: android.content.SharedPreferences) {
    var username by remember { mutableStateOf("Meserab6") }
    var password by remember { mutableStateOf("") }
    var loggedIn by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val bg = Brush.verticalGradient(listOf(Color(0xFF101426), Color(0xFF070910), Color(0xFF15102A)))

    MaterialTheme(colorScheme = darkColorScheme(primary = Purple, secondary = Cyan, background = Color(0xFF070910), surface = Color(0xFF171B2D))) {
        Surface(Modifier.fillMaxSize(), color = Color.Transparent) {
            Column(
                Modifier.fillMaxSize().background(bg).padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("DGANIAL", fontSize = 38.sp, fontWeight = FontWeight.Black, color = Color.White)
                Text("ROLE PLAY", fontSize = 16.sp, letterSpacing = 6.sp, color = Cyan)
                Spacer(Modifier.height(30.dp))
                if (loggedIn) {
                    Text("Добро пожаловать, $username!", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text("Авторизация на этом устройстве выполнена.", color = Color(0xFFB8BED3))
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = { loggedIn = false; password = "" }, colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
                        Text("ВЫЙТИ")
                    }
                } else {
                    Text("Вход в аккаунт", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(18.dp))
                    OutlinedTextField(
                        value = username, onValueChange = { username = it; error = "" },
                        label = { Text("Никнейм") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = password, onValueChange = { password = it; error = "" },
                        label = { Text("Пароль") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (error.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(error, color = Color(0xFFFF7B85), fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = {
                            if (validUser(prefs, username.trim(), password)) {
                                loggedIn = true
                                error = ""
                            } else error = "Неверный никнейм или пароль"
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7950D8))
                    ) { Text("ВОЙТИ", modifier = Modifier.padding(vertical = 7.dp), fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.height(12.dp))
                    Text("Тестовый аккаунт уже подготовлен на этом устройстве.", color = Color(0xFF9AA3BD), fontSize = 12.sp)
                }
                Spacer(Modifier.height(24.dp))
                Text("Dganial RP • Тестовая авторизация", color = Color(0xFF777F99), fontSize = 12.sp)
            }
        }
    }
}
