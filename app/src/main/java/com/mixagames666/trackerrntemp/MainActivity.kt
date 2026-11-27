package com.mixagames666.trackerrntemp

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.mixagames666.trackerrntemp.ui.AppRoot
import com.mixagames666.trackerrntemp.ui.navigation.QuickAction

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        // Barras de estado y navegación transparentes (StatusBar translucent de App.tsx).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        // Si la actividad se recrea (savedInstanceState != null) el intent original ya se atendió.
        if (savedInstanceState == null) QuickAction.request(intent.getStringExtra(QuickAction.EXTRA))
        val container = (application as TrackerApp).container
        setContent { AppRoot(container) }
    }

    // launchMode singleTask: con la app abierta, el widget entrega el intent aquí.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        QuickAction.request(intent.getStringExtra(QuickAction.EXTRA))
    }
}
