package fr.camarade.light.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fr.camarade.light.tuya.Credentials
import fr.camarade.light.tuya.Region

private val STEPS = listOf(
    "Ajoute d'abord tes ampoules dans l'app Smart Life.",
    "Sur platform.tuya.com, crée un compte puis un projet Cloud (Smart Home), centre de données Europe centrale.",
    "Dans le projet : Devices, Link App Account, et scanne le QR code avec Smart Life.",
    "Copie ci-dessous l'Access ID et l'Access Secret affichés dans Overview.",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(
    credentials: Credentials?,
    syncing: Boolean,
    error: String?,
    onBack: (() -> Unit)?,
    onSync: (Credentials) -> Unit,
) {
    var accessId by rememberSaveable { mutableStateOf(credentials?.accessId.orEmpty()) }
    var secret by remember { mutableStateOf(credentials?.secret.orEmpty()) }
    var region by rememberSaveable { mutableStateOf(credentials?.region ?: Region.CentralEurope) }
    val links = LocalUriHandler.current

    Column(
        Modifier
            .fillMaxSize()
            .drawBehind { drawGlow(WarmWhite, 0.34f, Offset(size.width / 2, 110.dp.toPx()), size.width * 0.9f) }
            .windowInsetsPadding(WindowInsets.ime)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) {
            if (onBack != null) Puck("Retour", onBack, 48.dp) { Glyph(Icons.Back) }
            Canvas(Modifier.align(Alignment.TopCenter).size(150.dp)) { drawBulb(WarmWhite, 0.9f, size.width * 1.1f) }
        }
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            Text(
                if (onBack == null) "Relie tes ampoules" else "Compte Tuya",
                Modifier.fillMaxWidth().padding(top = 16.dp), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.displaySmall,
            )
            Text(
                "Tuya n'est contacté que pour récupérer les clés. Ensuite, le téléphone parle aux ampoules directement en Wi-Fi.",
                Modifier.padding(top = 10.dp, bottom = 22.dp), Muted, textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
            )
            Column(Modifier.glass(RoundedCornerShape(28.dp)).padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 6.dp)) {
            STEPS.forEachIndexed { i, step ->
                Row(Modifier.padding(bottom = 12.dp)) {
                    Text("${i + 1}", Modifier.width(24.dp), color = WarmWhite, style = MaterialTheme.typography.labelLarge)
                    Text(step, style = MaterialTheme.typography.bodyLarge)
                }
            }
            TextButton({ runCatching { links.openUri("https://platform.tuya.com") } }, Modifier.align(Alignment.CenterHorizontally)) {
                Text("Ouvrir platform.tuya.com", color = WarmWhite, style = MaterialTheme.typography.labelLarge)
            }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                accessId, { accessId = it.trim() }, Modifier.fillMaxWidth(), enabled = !syncing,
                label = { Text("Access ID") }, singleLine = true, shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                secret, { secret = it.trim() }, Modifier.fillMaxWidth(), enabled = !syncing,
                label = { Text("Access Secret") }, singleLine = true, shape = RoundedCornerShape(16.dp),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            )
            Text("Centre de données", Modifier.padding(top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Region.entries.forEach { r ->
                    val picked = r == region
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (picked) Ink else Matte)
                            .clickable(!syncing, role = Role.RadioButton) { region = r }
                            .semantics { selected = picked }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 16.dp),
                        Alignment.Center,
                    ) { Text(r.label, color = if (picked) Room else Ink, style = MaterialTheme.typography.bodyMedium) }
                }
            }
            if (error != null) {
                Text(error, Modifier.padding(top = 20.dp), color = Alert, style = MaterialTheme.typography.bodyLarge)
            }
            Button(
                onClick = { onSync(Credentials(accessId, secret, region)) },
                modifier = Modifier.padding(top = 20.dp, bottom = 24.dp).fillMaxWidth().height(56.dp),
                enabled = !syncing && accessId.isNotBlank() && secret.isNotBlank(),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(disabledContainerColor = Matte, disabledContentColor = Muted),
            ) {
                if (syncing) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = Muted, strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                }
                Text(if (syncing) "Récupération des clés…" else "Récupérer mes ampoules", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
