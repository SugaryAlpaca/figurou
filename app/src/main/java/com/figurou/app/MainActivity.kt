package com.figurou.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.figurou.app.ui.AuroraBackground
import com.figurou.app.ui.CreatorScreen
import com.figurou.app.ui.FigurouTheme
import com.figurou.app.ui.HomeScreen
import com.figurou.app.ui.PackScreen

class MainActivity : ComponentActivity() {

    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            FigurouTheme {
                App(vm)
            }
        }
    }
}

@Composable
fun App(vm: AppViewModel) {
    val packs by vm.packs.collectAsState()

    BackHandler(enabled = vm.screen != Screen.Home) {
        val s = vm.screen
        vm.screen = if (s is Screen.Create && s.packId != null) Screen.Pack(s.packId) else Screen.Home
    }

    AuroraBackground {
        AnimatedContent(
            targetState = vm.screen,
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) },
            label = "nav",
        ) { s ->
            when (s) {
                Screen.Home -> HomeScreen(
                    packs = packs,
                    fileOf = vm::fileOf,
                    onMode = { vm.screen = Screen.Create(it) },
                    onPack = { vm.screen = Screen.Pack(it) },
                )

                is Screen.Create -> CreatorScreen(
                    vm = vm,
                    mode = s.mode,
                    packId = s.packId,
                    onBack = { vm.screen = if (s.packId != null) Screen.Pack(s.packId) else Screen.Home },
                    onSaved = { vm.screen = Screen.Pack(it) },
                )

                is Screen.Pack -> PackScreen(
                    vm = vm,
                    packId = s.id,
                    onBack = { vm.screen = Screen.Home },
                    onAdd = { vm.screen = Screen.Create(it, s.id) },
                )
            }
        }
    }
}
