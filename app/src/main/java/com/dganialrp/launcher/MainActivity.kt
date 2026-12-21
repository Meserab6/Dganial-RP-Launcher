package com.dganialrp.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DganialLauncher() }
    }
}

@Composable
private fun DganialLauncher() {
    val background = Brush.verticalGradient(
        listOf(Color(0xFF101426), Color(0xFF070910), Color(0xFF15102A))
    )
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF9B6CFF),
            secondary = Color(0xFF35D6D0),
            background = Color(0xFF070910),
            surface = Color(0xFF171B2D)
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.Transparent) {
            Column(
                modifier = Modifier.fillMaxSize().background(background).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("DGANIAL", fontSize = 38.sp, fontWeight = FontWeight.Black, color = Color.White)
                Text("ROLE PLAY", fontSize = 16.sp, letterSpacing = 6.sp, color = Color(0xFF35D6D0))
                Spacer(Modifier.height(42.dp))
                Text("Добро пожаловать", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.height(8.dp))
                Text("Твой путь в мире Dganial RP начинается здесь.", color = Color(0xFFB8BED3))
                Spacer(Modifier.height(32.dp))
                Button(
                    onClick = { },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7950D8))
                ) {
                    Text("СКОРО ОТКРЫТИЕ", modifier = Modifier.padding(vertical = 8.dp), fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(18.dp))
                Text("Лаунчер • Версия 0.1.0 • Прототип", color = Color(0xFF777F99), fontSize = 12.sp)
            }
        }
    }
}
