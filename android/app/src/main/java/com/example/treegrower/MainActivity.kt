package com.example.treegrower

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.treegrower.ui.theme.TreeGrowerTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // The scene runs behind both system bars. The status bar icons are always light,
        // because they sit on the sky; the navigation bar follows the panel's light or dark theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        setContent {
            TreeGrowerTheme {

                // "tree" is your own tree and the game, "studio" is the free tree generator,
                // and "account" is signing in
                var screen by rememberSaveable { mutableStateOf("tree") }

                when (screen) {
                    "studio" -> {
                        BackHandler { screen = "tree" }
                        TreeScreen(onBack = { screen = "tree" })
                    }

                    "account" -> {
                        BackHandler { screen = "tree" }
                        AccountScreen(onBack = { screen = "tree" })
                    }

                    else -> GameScreen(
                        onOpenStudio = { screen = "studio" },
                        onOpenAccount = { screen = "account" }
                    )
                }
            }
        }
    }
}
