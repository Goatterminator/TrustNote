package hu.trustnote.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import hu.trustnote.crypto.AuthType
import hu.trustnote.crypto.UnlockResult
import hu.trustnote.ui.Biometric
import hu.trustnote.ui.MainViewModel
import hu.trustnote.ui.findActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private var lastAutoPromptGeneration = -1

@Composable
fun LockScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val type = remember { vm.vault.authType }
    val noun = if (type == AuthType.PIN) "PIN-kód" else "Jelszó"
    val nounLower = if (type == AuthType.PIN) "PIN-kód" else "jelszó"
    val nounWith = if (type == AuthType.PIN) "PIN-kóddal" else "jelszóval"

    var secret by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var lockoutUntil by remember { mutableLongStateOf(vm.vault.lockoutUntil()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lockedOut = lockoutUntil > now

    LaunchedEffect(lockoutUntil) {
        while (lockoutUntil > System.currentTimeMillis()) {
            now = System.currentTimeMillis()
            delay(500)
        }
        now = System.currentTimeMillis()
    }

    fun promptBiometric() {
        val cipher = vm.biometricDecryptCipher()
        if (cipher == null) {
            error = "Az ujjlenyomat-kulcs érvénytelen lett (pl. új ujjlenyomatot vettél fel). " +
                "Lépj be $nounWith, majd kapcsold be újra a beállításokban."
            return
        }
        Biometric.authenticate(
            context.findActivity(), cipher,
            title = "TrustNote feloldása",
            subtitle = "Azonosítsd magad ujjlenyomattal",
            onSuccess = { c -> if (!vm.unlockWithBiometric(c)) error = "A feloldás nem sikerült." },
            onError = { error = it },
        )
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (vm.biometricEnabled && lastAutoPromptGeneration != vm.lockGeneration) {
            lastAutoPromptGeneration = vm.lockGeneration
            promptBiometric()
        }
    }

    fun submit() {
        if (busy || secret.isEmpty() || lockedOut) return
        busy = true
        val chars = secret.toCharArray()
        secret = ""
        scope.launch {
            try {
                when (val r = vm.unlock(chars)) {
                    UnlockResult.Success, UnlockResult.Wiped -> Unit
                    is UnlockResult.LockedOut -> lockoutUntil = r.untilMillis
                    is UnlockResult.WrongSecret -> {
                        error = buildString {
                            append("Hibás $nounLower.")
                            r.attemptsBeforeWipe?.let { append(" Még $it próbálkozás az önmegsemmisítésig!") }
                        }
                        lockoutUntil = vm.vault.lockoutUntil()
                        now = System.currentTimeMillis()
                    }
                }
            } catch (e: Exception) {
                error = "Hiba: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(16.dp))
        Text("TrustNote", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("A széf zárolva van", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(32.dp))

        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SecretField(
                secret, { secret = it; error = null }, type, noun,
                Modifier.fillMaxWidth(), onDone = ::submit, enabled = !busy && !lockedOut, isError = error != null,
            )
            if (lockedOut) {
                val s = ((lockoutUntil - now) / 1000).coerceAtLeast(0)
                Text(
                    "Túl sok hibás próbálkozás. Próbáld újra %d:%02d múlva.".format(s / 60, s % 60),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(onClick = ::submit, enabled = !busy && !lockedOut && secret.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else Text("Feloldás")
            }
            if (vm.biometricEnabled) {
                OutlinedButton(onClick = ::promptBiometric, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Filled.Fingerprint, null)
                    Spacer(Modifier.size(8.dp))
                    Text("Ujjlenyomat")
                }
            }
        }
    }
}
