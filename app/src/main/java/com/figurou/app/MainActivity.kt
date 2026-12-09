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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.figurou.app.ui.AudioScreen
import com.figurou.app.ui.AuroraBackground
import com.figurou.app.ui.BottomTabs
import com.figurou.app.ui.CreatorScreen
import com.figurou.app.ui.DownloadScreen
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

    // A barra de abas só aparece nas duas telas principais.
    val tab = when (vm.screen) {
        Screen.Home -> 0
        Screen.Audio -> 1
        Screen.Download -> 2
        else -> -1
    }
    val showTabs = tab >= 0

    AuroraBackground {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = vm.screen,
                    modifier = Modifier.fillMaxSize(),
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

                        Screen.Audio -> AudioScreen(vm.audio)

                        Screen.Download -> DownloadScreen(vm.download)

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
            if (showTabs) {
                BottomTabs(
                    current = tab,
                    enabled = !vm.audio.busy,
                    onSelect = {
                        vm.screen = when (it) {
                            1 -> Screen.Audio
                            2 -> Screen.Download
                            else -> Screen.Home
                        }
                    },
                )
            }
        }
    }
}
