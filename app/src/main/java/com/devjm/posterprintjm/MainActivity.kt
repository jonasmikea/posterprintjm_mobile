package com.devjm.posterprintjm

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.devjm.posterprintjm.ui.PosterPrintScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Color(0xFF0273D4),
                    secondary = Color(0xFF635BFF),
                    background = Color(0xFFF3F7FD),
                    surface = Color(0xFFFFFFFF)
                )
            ) {
                PosterPrintScreen()
            }
        }
    }
}
