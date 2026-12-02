package cl.pokedex.iot

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.*
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid

data class BlePeripheral(val address: String, val name: String)

object BlePermissions {
    fun required(): Array<String> = if (Build.VERSION.SDK_INT >= 31)
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    fun granted(context: Context) = required().all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
}

@SuppressLint("MissingPermission")
class PokedexBleScanner(private val context: Context, private val results: (List<BlePeripheral>) -> Unit,
                        private val status: (String, Boolean) -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var scanner: BluetoothLeScanner? = null
    private var callback: ScanCallback? = null
    fun start() {
        stop()
        if (!BlePermissions.granted(context)) { status("Permite el acceso a Bluetooth para buscar tu Pokédex.", false); return }
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter?.isEnabled != true) { status("Activa Bluetooth en el celular y vuelve a buscar.", false); return }
        val location = context.getSystemService(LocationManager::class.java)
        val locationEnabled = if (Build.VERSION.SDK_INT >= 28) location.isLocationEnabled
            else location.isProviderEnabled(LocationManager.GPS_PROVIDER) || location.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        if (Build.VERSION.SDK_INT < 31 && !locationEnabled) {
            status("En esta versión de Android debes activar Ubicación para buscar por BLE.", false); return
        }
        val found = linkedMapOf<String, BlePeripheral>()
        results(emptyList())
        val next = object : ScanCallback() {
            override fun onScanResult(type: Int, result: ScanResult) { handler.post {
                if (callback !== this) return@post
                val d = result.device
                found[d.address] = BlePeripheral(d.address, result.scanRecord?.deviceName ?: "Pokédex BLE")
                results(found.values.toList())
            } }
            override fun onScanFailed(errorCode: Int) { handler.post {
                if (callback === this) { stop(); status("No se pudo buscar ($errorCode). Activa Bluetooth e inténtalo otra vez.", false) }
            } }
        }
        try {
            scanner = adapter.bluetoothLeScanner ?: error("No hay escáner BLE.")
            callback = next
            scanner!!.startScan(listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(BleProtocol.SERVICE)).build()),
                ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), next)
            status("Buscando Pokédex cercanas…", true)
            handler.postDelayed({ if (callback === next) {
                stop(); status(if (found.isEmpty()) "No se encontró una Pokédex. Comprueba que el programa BLE esté cargado." else "Selecciona tu Pokédex.", false)
            } }, 12_000)
        } catch (_: Exception) { stop(); status("No se pudo iniciar la búsqueda. Revisa Bluetooth y sus permisos.", false) }
    }
    fun stop() {
        callback?.let { runCatching { scanner?.stopScan(it) } }
        callback = null; scanner = null; handler.removeCallbacksAndMessages(null)
    }
}

/** Asynchronous GATT operations serialized on the main handler; never sleeps or waits on the UI thread. */
@SuppressLint("MissingPermission")
@Suppress("DEPRECATION") // Legacy GATT overloads remain necessary for Android 8–12.
class BleArduinoChannel(private val context: Context, private val address: String,
                        private val status: (String) -> Unit) : ArduinoChannel {
    override val connectionTimeoutMs = 90_000L
    private val handler = Handler(Looper.getMainLooper())
    private var gatt: BluetoothGatt? = null
    private var receive: ((ByteArray) -> Unit)? = null
    private var lost: (() -> Unit)? = null
    private var rx: BluetoothGattCharacteristic? = null
    private var tx: BluetoothGattCharacteristic? = null
    private var ready = false
    private var writing = false
    private var phase = "closed"
    private var watchdog: Runnable? = null
    private val queue = BleWriteQueue()
    private var receiverRegistered = false

    private fun timeout(milliseconds: Long, message: String) {
        watchdog?.let(handler::removeCallbacks)
        watchdog = Runnable { fail(message) }.also { handler.postDelayed(it, milliseconds) }
    }
    private fun fail(message: String) {
        if (phase == "closed") return
        val callback = lost
        close(); status(message); callback?.invoke()
    }
    private val bondReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            @Suppress("DEPRECATION") val d = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
            if (d.address != address || phase != "bond") return
            when (d.bondState) {
                BluetoothDevice.BOND_BONDED -> gatt?.let(::discover)
                BluetoothDevice.BOND_NONE -> fail("Vinculación cancelada. Abre la vinculación en la placa y vuelve a intentar.")
            }
        }
    }
    override fun open(bytes: (ByteArray) -> Unit, disconnected: () -> Unit) {
        close(); receive = bytes; lost = disconnected; phase = "connect"
        if (!BlePermissions.granted(context)) { fail("Faltan permisos de Bluetooth."); return }
        try {
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            check(adapter?.isEnabled == true)
            val filter = IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            // Bluetooth broadcasts originate in a privileged process outside this app's UID.
            if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(bondReceiver, filter, Context.RECEIVER_EXPORTED)
            else @Suppress("DEPRECATION") context.registerReceiver(bondReceiver, filter)
            receiverRegistered = true
            status("Conectando a la Pokédex…")
            timeout(20_000, "La Pokédex no respondió. Comprueba alimentación y distancia.")
            gatt = adapter!!.getRemoteDevice(address).connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            if (gatt == null) fail("Android no pudo abrir la conexión BLE.")
        } catch (_: Exception) { fail("No se pudo conectar. Revisa Bluetooth, permisos y dispositivo.") }
    }
    private fun discover(g: BluetoothGatt) {
        phase = "services"; status("Comprobando servicios de la Pokédex…")
        timeout(12_000, "No se pudieron descubrir los servicios BLE.")
        if (!g.discoverServices()) fail("No se pudo consultar el servicio de la Pokédex.")
    }
    private fun current(g: BluetoothGatt, action: () -> Unit) { handler.post {
        if (gatt === g && phase != "closed") {
            try { action() } catch (_: Exception) { fail("Falló el enlace BLE. Comprueba los permisos y vuelve a intentar.") }
        }
    } }
    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, result: Int, newState: Int) = current(g) {
            if (result != BluetoothGatt.GATT_SUCCESS || newState == BluetoothProfile.STATE_DISCONNECTED) {
                fail("Se perdió la conexión BLE ($result).")
            } else if (newState == BluetoothProfile.STATE_CONNECTED) {
                if (g.device.bondState == BluetoothDevice.BOND_BONDED) discover(g)
                else {
                    phase = "bond"; status("Compara el código en el celular y la LCD. Confirma en ambos con el botón del joystick.")
                    timeout(60_000, "No se completó la vinculación. Comprueba el código y vuelve a intentar.")
                    if (g.device.bondState == BluetoothDevice.BOND_NONE && !g.device.createBond()) fail("No se pudo iniciar la vinculación.")
                }
            }
        }
        override fun onServicesDiscovered(g: BluetoothGatt, result: Int) = current(g) {
            if (phase != "services") return@current
            val service = g.getService(BleProtocol.SERVICE)
            rx = service?.getCharacteristic(BleProtocol.RX); tx = service?.getCharacteristic(BleProtocol.TX)
            val auth = service?.getCharacteristic(BleProtocol.AUTH)
            if (result != BluetoothGatt.GATT_SUCCESS || rx == null || tx == null || auth == null ||
                rx!!.properties and BluetoothGattCharacteristic.PROPERTY_WRITE == 0 ||
                tx!!.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY == 0) {
                fail("El dispositivo no tiene el firmware Pokédex compatible."); return@current
            }
            // This read requires link encryption in the firmware, including after reconnection.
            phase = "auth"; timeout(30_000, "No se pudo verificar el enlace cifrado. Si borraste la placa, olvida su vínculo en Android y vuelve a vincular.")
            if (!g.readCharacteristic(auth)) fail("No se pudo verificar la vinculación BLE.")
        }
        private fun authenticated(g: BluetoothGatt, value: ByteArray, result: Int) = current(g) {
            if (phase != "auth") return@current
            if (result != BluetoothGatt.GATT_SUCCESS || !value.contentEquals(byteArrayOf(1)) || g.device.bondState != BluetoothDevice.BOND_BONDED) {
                fail("No se pudo verificar el enlace cifrado. Revisa la vinculación."); return@current
            }
            val descriptor = tx?.getDescriptor(BleProtocol.CCC)
            if (descriptor == null || !g.setCharacteristicNotification(tx, true)) { fail("No se pudieron habilitar las lecturas BLE."); return@current }
            phase = "subscribe"; timeout(10_000, "La Pokédex no habilitó las notificaciones.")
            val ok = if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
                else { descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(descriptor) }
            if (!ok) fail("No se pudo solicitar la recepción de datos.")
        }
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, result: Int) {
            if (c.uuid == BleProtocol.AUTH) authenticated(g, value.copyOf(), result)
        }
        @Deprecated("Android < 13 callback")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, result: Int) {
            @Suppress("DEPRECATION") if (Build.VERSION.SDK_INT < 33 && c.uuid == BleProtocol.AUTH) authenticated(g, c.value?.copyOf() ?: byteArrayOf(), result)
        }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, result: Int) = current(g) {
            if (phase != "subscribe" || d.uuid != BleProtocol.CCC) return@current
            if (result != BluetoothGatt.GATT_SUCCESS) { fail("No se pudieron activar las notificaciones BLE."); return@current }
            watchdog?.let(handler::removeCallbacks); watchdog = null
            ready = true; phase = "ready"; status("BLE vinculado. Esperando confirmación de la placa…")
        }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            val copy = value.copyOf(); current(g) { if (ready && c.uuid == BleProtocol.TX) receive?.invoke(copy) }
        }
        @Deprecated("Android < 13 callback")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION") val copy = c.value?.copyOf() ?: byteArrayOf()
            if (Build.VERSION.SDK_INT < 33) current(g) { if (ready && c.uuid == BleProtocol.TX) receive?.invoke(copy) }
        }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, result: Int) = current(g) {
            if (c.uuid != BleProtocol.RX || !writing) return@current
            if (result != BluetoothGatt.GATT_SUCCESS) { fail("La placa rechazó un dato BLE ($result)."); return@current }
            watchdog?.let(handler::removeCallbacks); watchdog = null
            queue.acknowledge(); writing = false; pump()
        }
    }
    override fun write(bytes: ByteArray) {
        check(ready) { "La conexión BLE aún no está lista." }
        queue.add(bytes); pump()
    }
    private fun pump() {
        if (!ready || writing) return
        val bytes = queue.peek() ?: return
        val g = gatt ?: return; val c = rx ?: return
        writing = true; timeout(8_000, "La placa dejó de confirmar los datos enviados.")
        val ok = if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
            else { c.value = bytes; c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; g.writeCharacteristic(c) }
        if (!ok) fail("Android no pudo enviar datos a la placa.")
    }
    override fun close() {
        phase = "closed"; ready = false; writing = false; handler.removeCallbacksAndMessages(null); watchdog = null
        queue.clear(); receive = null; lost = null; rx = null; tx = null
        val old = gatt; gatt = null
        if (old != null) { runCatching { old.disconnect() }; runCatching { old.close() } }
        if (receiverRegistered) { runCatching { context.unregisterReceiver(bondReceiver) }; receiverRegistered = false }
    }
}
