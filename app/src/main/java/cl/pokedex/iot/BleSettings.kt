package cl.pokedex.iot

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun BleSettings(model: PokedexModel) {
    val context = LocalContext.current
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (BlePermissions.granted(context)) model.searchBle() else model.blePermissionDenied()
    }
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Pokédex por Bluetooth", style = MaterialTheme.typography.titleMedium)
        Text(model.bleStatus, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                if (BlePermissions.granted(context)) model.searchBle() else permissions.launch(BlePermissions.required())
            }, enabled = !model.bleScanning) { Text(if (model.bleScanning) "Buscando…" else "Buscar Pokédex") }
            TextButton(onClick = {
                if (BlePermissions.granted(context)) runCatching { enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                else permissions.launch(BlePermissions.required())
            }) { Text("Activar Bluetooth") }
        }
        if (model.bleScanning) TextButton(onClick = model::stopBleScan) { Text("Detener búsqueda") }
        model.bleDevices.forEach { peripheral ->
            OutlinedButton(onClick = { model.connectBle(peripheral) }, modifier = Modifier.fillMaxWidth()) {
                Text("${peripheral.name}\n${peripheral.address}")
            }
        }
        model.selectedBle?.let { peripheral ->
            Text("Seleccionada: ${peripheral.name}", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { model.connectBle(peripheral) }, enabled = !model.device.connected) { Text("Conectar / Reintentar") }
                TextButton(onClick = model::disconnectBle) { Text("Desconectar") }
            }
        }
        model.joystick?.let { reading ->
            Text("Joystick · X: ${reading.x} · Y: ${reading.y}\nBotón: ${if (reading.pressed) "pulsado" else "suelto"}")
        }
        if (model.device.connected && !model.device.simulated) {
            Text("Volumen en LCD: ${model.shared.volume}%", style = MaterialTheme.typography.bodySmall)
            Slider(model.shared.volume.toFloat(), { model.volume(it.toInt()) }, valueRange = 0f..100f)
        }
        Text("Para vincular por primera vez, mantén pulsado el joystick 3 segundos. Compara el código del celular con la LCD y confirma en ambos.", style = MaterialTheme.typography.bodySmall)
    }
}
