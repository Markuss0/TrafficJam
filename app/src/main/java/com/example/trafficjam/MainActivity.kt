package com.example.trafficjam

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.trafficjam.ui.home.HomeScreen
import com.example.trafficjam.ui.theme.TrafficJamTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TrafficJamTheme {
                HomeScreen()
            }
        }
    }
}
