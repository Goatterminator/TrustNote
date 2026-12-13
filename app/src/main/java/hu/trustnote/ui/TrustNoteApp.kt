package hu.trustnote.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import hu.trustnote.ui.screens.EditorScreen
import hu.trustnote.ui.screens.LockScreen
import hu.trustnote.ui.screens.NoteListScreen
import hu.trustnote.ui.screens.SettingsScreen
import hu.trustnote.ui.screens.SetupScreen

private enum class Top { SETUP, LOCKED, LIST, EDITOR, SETTINGS }

@Composable
fun TrustNoteApp(vm: MainViewModel) {
    val context = LocalContext.current
    LaunchedEffect(vm.message) {
        vm.consumeMessage()?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }

    val top = when {
        !vm.isSetUp -> Top.SETUP
        !vm.unlocked -> Top.LOCKED
        vm.screen == Screen.Editor && vm.draft != null -> Top.EDITOR
        vm.screen == Screen.Settings -> Top.SETTINGS
        else -> Top.LIST
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AnimatedContent(
            targetState = top,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "screen",
        ) { t ->
            when (t) {
                Top.SETUP -> SetupScreen(vm)
                Top.LOCKED -> LockScreen(vm)
                Top.LIST -> NoteListScreen(vm)
                Top.EDITOR -> EditorScreen(vm)
                Top.SETTINGS -> SettingsScreen(vm)
            }
        }
    }
}
