package hu.trustnote.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import hu.trustnote.crypto.AuthType
import hu.trustnote.ui.Biometric
import hu.trustnote.ui.MainViewModel
import hu.trustnote.ui.findActivity
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bioAvailable = remember { Biometric.isAvailable(context) }

    var type by remember { mutableStateOf(AuthType.PIN) }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var useBio by remember { mutableStateOf(bioAvailable) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun submit() {
        if (busy) return
        error = validateSecret(type, first, second)
        if (error != null) return
        busy = true
        val secret = first.toCharArray()
        first = ""; second = ""
        scope.launch {
            try {
                vm.create(secret, type)
                if (useBio) {
                    val activity = context.findActivity()
                    runCatching { vm.biometricEncryptCipher() }.onSuccess { cipher ->
                        Biometric.authenticate(
                            activity, cipher,
                            title = "Ujjlenyomat beállítása",
                            subtitle = "Érintsd meg az érzékelőt a TrustNote-hoz",
                            onSuccess = { vm.enableBiometric(it) },
                            onError = { vm.message = "Ujjlenyomat: $it" },
                        )
                    }.onFailure { vm.message = "Az ujjlenyomat most nem állítható be." }
                }
            } catch (e: Exception) {
                error = "Hiba a széf létrehozásakor: ${e.message}"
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
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Shield, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(16.dp))
        Text("TrustNote", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Titkosított jegyzetek és képek.\nNincs internet, nincs felhő – csak te férsz hozzá.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))

        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Mivel szeretnéd védeni?", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                AuthType.entries.forEachIndexed { i, t ->
                    SegmentedButton(
                        selected = type == t,
                        onClick = { type = t; first = ""; second = ""; error = null },
                        shape = SegmentedButtonDefaults.itemShape(i, AuthType.entries.size),
                    ) { Text(if (t == AuthType.PIN) "PIN-kód" else "Jelszó") }
                }
            }
            val noun = if (type == AuthType.PIN) "PIN-kód" else "Jelszó"
            SecretField(first, { first = it; error = null }, type, noun, Modifier.fillMaxWidth(), imeAction = ImeAction.Next, enabled = !busy)
            SecretField(second, { second = it; error = null }, type, "$noun még egyszer", Modifier.fillMaxWidth(), onDone = ::submit, enabled = !busy, isError = error != null)

            if (bioAvailable) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = useBio, onCheckedChange = { useBio = it })
                    Icon(Icons.Filled.Fingerprint, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.size(8.dp))
                    Text("Feloldás ujjlenyomattal is")
                }
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(onClick = ::submit, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else Text("Széf létrehozása")
            }

            Text(
                "Fontos: a ${if (type == AuthType.PIN) "PIN-kód" else "jelszó"} nem állítható vissza. Ha elfelejted, a jegyzeteid senki által – a fejlesztő által sem – " +
                    "nem nyithatók meg többé.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
