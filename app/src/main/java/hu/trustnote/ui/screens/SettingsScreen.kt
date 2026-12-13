package hu.trustnote.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import hu.trustnote.crypto.AuthType
import hu.trustnote.crypto.Vault
import hu.trustnote.ui.Biometric
import hu.trustnote.ui.MainViewModel
import hu.trustnote.ui.findActivity
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val bioAvailable = remember { Biometric.isAvailable(context) }
    var showChange by remember { mutableStateOf(false) }
    var showWipe by remember { mutableStateOf(false) }
    var confirmSelfDestruct by remember { mutableStateOf(false) }

    BackHandler { vm.backToList() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Beállítások") },
                navigationIcon = { IconButton(onClick = vm::backToList) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Vissza") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("Feloldás") {
                SettingRow(
                    Icons.Filled.Fingerprint, "Ujjlenyomat",
                    if (bioAvailable) "Feloldás erős biometrikus azonosítással" else "Ezen az eszközön nincs beállított erős biometria",
                ) {
                    Switch(
                        checked = vm.biometricEnabled,
                        enabled = bioAvailable,
                        onCheckedChange = { on ->
                            if (!on) vm.disableBiometric()
                            else runCatching { vm.biometricEncryptCipher() }.onSuccess { cipher ->
                                Biometric.authenticate(
                                    context.findActivity(), cipher,
                                    title = "Ujjlenyomat bekapcsolása",
                                    subtitle = "Érintsd meg az érzékelőt",
                                    onSuccess = { vm.enableBiometric(it) },
                                    onError = { vm.message = "Ujjlenyomat: $it" },
                                )
                            }.onFailure { vm.message = "Az ujjlenyomat most nem kapcsolható be." }
                        },
                    )
                }
                SettingRow(
                    Icons.Filled.Key,
                    if (vm.vault.authType == AuthType.PIN) "PIN-kód módosítása" else "Jelszó módosítása",
                    "PIN-kódra vagy jelszóra is válthatsz",
                    onClick = { showChange = true },
                )
            }

            Section("Védelem") {
                SettingRow(
                    Icons.Filled.LocalFireDepartment, "Önmegsemmisítés",
                    "${Vault.MAX_FAILS_BEFORE_WIPE} hibás PIN/jelszó után minden adat végleg törlődik",
                ) {
                    Switch(checked = vm.wipeOnFail, onCheckedChange = { on ->
                        if (on) confirmSelfDestruct = true else vm.updateWipeOnFail(false)
                    })
                }
                SettingRow(Icons.Filled.Lock, "Zárolás most", "Az app háttérbe kerülésekor és a képernyő kikapcsolásakor automatikusan zárol", onClick = vm::lock)
            }

            Section("Mi védi az adataidat?") {
                InfoLine("AES-256-GCM titkosítás minden jegyzetre és képre külön-külön")
                InfoLine("A kulcs a PIN-ből/jelszóból (PBKDF2) ÉS a telefon biztonsági chipjéből (Android Keystore) származik – a fájlok más eszközön használhatatlanok")
                InfoLine("Nincs internet-engedély: az app fizikailag nem tud hálózatra kapcsolódni")
                InfoLine("Nincs felhőmentés, nincs adatátvitel, nincs képernyőkép és képernyőfelvétel")
                InfoLine("A képekből törlődnek a metaadatok (GPS-hely, eszköz, dátum)")
                InfoLine("A billentyűzet inkognitó módban van a jegyzetekben")
                InfoLine("Növekvő várakozási idő hibás próbálkozások után")
            }

            Section("Veszélyzóna") {
                SettingRow(
                    Icons.Filled.DeleteForever, "Minden adat végleges törlése",
                    "A széf, a jegyzetek, a képek és a kulcsok megsemmisítése",
                    danger = true,
                    onClick = { showWipe = true },
                )
            }
            Text(
                "TrustNote 1.0.0",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(8.dp),
            )
        }
    }

    if (showChange) ChangeSecretDialog(vm) { showChange = false }
    if (showWipe) WipeDialog(vm) { showWipe = false }
    if (confirmSelfDestruct) {
        AlertDialog(
            onDismissRequest = { confirmSelfDestruct = false },
            title = { Text("Önmegsemmisítés bekapcsolása?") },
            text = { Text("Ha valaki (vagy te) ${Vault.MAX_FAILS_BEFORE_WIPE}-szer egymás után hibás PIN-t/jelszót ad meg, minden jegyzet visszavonhatatlanul törlődik.") },
            confirmButton = { TextButton(onClick = { vm.updateWipeOnFail(true); confirmSelfDestruct = false }) { Text("Bekapcsolás") } },
            dismissButton = { TextButton(onClick = { confirmSelfDestruct = false }) { Text("Mégse") } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        ) { Column(Modifier.padding(vertical = 4.dp)) { content() } }
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    danger: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (danger) color else MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.size(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = color, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) { Spacer(Modifier.size(8.dp)); trailing() }
    }
}

@Composable
private fun InfoLine(text: String) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Icon(Icons.Filled.VerifiedUser, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(12.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChangeSecretDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val oldType = remember { vm.vault.authType }
    var old by remember { mutableStateOf("") }
    var newType by remember { mutableStateOf(oldType) }
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun submit() {
        if (busy) return
        if (old.isEmpty()) { error = "Add meg a jelenlegit."; return }
        error = validateSecret(newType, a, b)
        if (error != null) return
        busy = true
        scope.launch {
            val ok = vm.changeSecret(old.toCharArray(), a.toCharArray(), newType)
            busy = false
            if (ok) { vm.message = "Sikeresen módosítva."; onDismiss() }
            else error = "A jelenlegi ${if (oldType == AuthType.PIN) "PIN-kód" else "jelszó"} hibás."
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Feloldás módosítása") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SecretField(old, { old = it; error = null }, oldType, if (oldType == AuthType.PIN) "Jelenlegi PIN" else "Jelenlegi jelszó", Modifier.fillMaxWidth(), imeAction = ImeAction.Next)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    AuthType.entries.forEachIndexed { i, t ->
                        SegmentedButton(
                            selected = newType == t,
                            onClick = { newType = t; a = ""; b = "" },
                            shape = SegmentedButtonDefaults.itemShape(i, AuthType.entries.size),
                        ) { Text(if (t == AuthType.PIN) "PIN" else "Jelszó") }
                    }
                }
                SecretField(a, { a = it; error = null }, newType, "Új", Modifier.fillMaxWidth(), imeAction = ImeAction.Next)
                SecretField(b, { b = it; error = null }, newType, "Új még egyszer", Modifier.fillMaxWidth(), onDone = ::submit)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = ::submit, enabled = !busy) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Mentés")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Mégse") } },
    )
}

@Composable
private fun WipeDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val type = remember { vm.vault.authType }
    var secret by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun submit() {
        if (busy || secret.isEmpty()) return
        busy = true
        scope.launch {
            val ok = vm.wipeAll(secret.toCharArray())
            busy = false
            if (!ok) { error = "Hibás ${if (type == AuthType.PIN) "PIN-kód" else "jelszó"}."; secret = "" }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Icon(Icons.Filled.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Minden adat törlése") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Ez nem vonható vissza. Minden jegyzet és kép végleg elvész. A megerősítéshez add meg a ${if (type == AuthType.PIN) "PIN-kódot" else "jelszót"}.")
                SecretField(secret, { secret = it; error = null }, type, if (type == AuthType.PIN) "PIN-kód" else "Jelszó", Modifier.fillMaxWidth(), onDone = ::submit, isError = error != null)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = ::submit, enabled = !busy && secret.isNotEmpty()) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text("Végleges törlés", color = if (secret.isNotEmpty()) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Mégse") } },
    )
}
