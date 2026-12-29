package com.teamposhan.biomed.photometer

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import java.util.UUID
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** The photometer as the screens see it: how it stands, what it has measured, and what it can be asked. */
interface Photometer {
    val link: StateFlow<Link>

    /** The readings of a sample with both lamps, once a measurement that was started here is complete. */
    val finished: SharedFlow<List<UrineReading>>

    fun connect()
    fun disconnect()

    /** Calibrates, or measures the sample, with both lamps; [Link.On.work] follows it. */
    fun start(task: Task)
}

/**
 * The photometer over Bluetooth Low Energy.
 *
 * Android does one thing at a time with such a device and drops whatever is asked in between,
 * so everything asked waits its turn. All of it happens on the main thread.
 */
@SuppressLint("MissingPermission") // asked for before connecting, and checked in connect()
class PhotometerLink(private val context: Context) : Photometer {
    override val link = MutableStateFlow<Link>(Link.Off())
    override val finished = MutableSharedFlow<List<UrineReading>>(extraBufferCapacity = 4)

    private val main = Handler(Looper.getMainLooper())
    private val adapter get() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    private val lab = Lab { SystemClock.elapsedRealtime() }
    private val waiting = ArrayDeque<String>()
    private var sending = false
    private var gatt: BluetoothGatt? = null
    private var scanning: ScanCallback? = null
    private var wanted = false
    private var triesLeft = 0

    override fun connect() {
        if (link.value is Link.On || link.value is Link.Searching) return
        when {
            !context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) || adapter == null -> link.value = Link.Off(Link.Problem.NOT_SUPPORTED)
            !allowed(context) -> link.value = Link.Off(Link.Problem.NO_PERMISSION)
            adapter?.isEnabled != true -> link.value = Link.Off(Link.Problem.BLUETOOTH_OFF)
            // Up to Android 11 a search finds nothing, and says nothing, while Location is off.
            Build.VERSION.SDK_INT < 31 && !LocationManagerCompat.isLocationEnabled(context.getSystemService(Context.LOCATION_SERVICE) as LocationManager) -> link.value = Link.Off(Link.Problem.LOCATION_OFF)
            else -> { wanted = true; triesLeft = 2; search() }
        }
    }

    override fun disconnect() {
        wanted = false
        end(null)
    }

    override fun start(task: Task) {
        if (link.value !is Link.On) return
        val first = lab.start(task)
        show()
        if (first != null) ask(first)
    }

    private fun ask(command: String) {
        waiting += command
        next()
        watch()
    }

    /** Longer than the slowest measurement, which picks its gain first and takes about two seconds. */
    private val tooLong = Runnable { lab.silent(); show() }

    private fun watch() {
        main.removeCallbacks(tooLong)
        if (lab.work != null) main.postDelayed(tooLong, SILENCE_MS)
    }

    private fun show() { lab.link()?.let { link.value = it } }

    // ---- finding it ----

    private fun search() {
        link.value = Link.Searching
        val scanner = adapter?.bluetoothLeScanner ?: return end(Link.Problem.BLUETOOTH_OFF)
        val found = object : ScanCallback() {
            override fun onScanResult(type: Int, result: ScanResult) { main.post { if (scanning === this) { stopSearching(); open(result.device) } } }
            override fun onScanFailed(code: Int) { main.post { if (scanning === this) end(Link.Problem.NOT_FOUND) } }
        }
        scanning = found
        val ok = runCatching {
            scanner.startScan(
                listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVICE)).build()),
                ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), found,
            )
        }.isSuccess
        if (!ok) return end(Link.Problem.NO_PERMISSION)
        main.postDelayed({ if (scanning === found) end(Link.Problem.NOT_FOUND) }, SEARCH_MS)
    }

    private fun stopSearching() {
        val s = scanning ?: return
        scanning = null
        runCatching { adapter?.bluetoothLeScanner?.stopScan(s) }
    }

    private fun open(device: BluetoothDevice) {
        val opened = runCatching { device.connectGatt(context, false, Answers(), BluetoothDevice.TRANSPORT_LE) }.getOrNull() ?: return end(Link.Problem.LOST)
        gatt = opened
        main.postDelayed({ if (gatt === opened && link.value is Link.Searching) failed() }, OPEN_MS)
    }

    /** Lost, or it never came about: tried again a few times, because the first try often fails on Android. */
    private fun failed() {
        val again = wanted && triesLeft > 0
        val hadIt = link.value is Link.On
        end(if (again) null else if (hadIt || wanted) Link.Problem.LOST else null)
        if (again) { triesLeft--; link.value = Link.Searching; main.postDelayed({ if (wanted && gatt == null && scanning == null) search() }, 700) }
    }

    private fun end(problem: Link.Problem?) {
        stopSearching()
        gatt?.let { g -> runCatching { g.disconnect() }; runCatching { g.close() } }
        gatt = null
        waiting.clear()
        sending = false
        main.removeCallbacks(tooLong)
        lab.ended()
        link.value = Link.Off(problem)
    }

    // ---- talking to it ----

    private fun next() {
        val g = gatt ?: return
        if (sending) return
        val command = waiting.removeFirstOrNull() ?: return
        val c = g.getService(SERVICE)?.getCharacteristic(COMMAND) ?: return
        sending = true
        val bytes = command.toByteArray()
        val sent = if (Build.VERSION.SDK_INT >= 33) g.writeCharacteristic(c, bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS else {
            @Suppress("DEPRECATION") run { c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; c.value = bytes; g.writeCharacteristic(c) }
        }
        if (!sent) { sending = false; main.postDelayed(::next, 100) }
    }

    private fun heard(bytes: ByteArray) {
        val state = DeviceState.decode(bytes) ?: return
        val first = link.value !is Link.On
        val answer = lab.heard(state)
        show()
        if (answer.finished.isNotEmpty()) finished.tryEmit(answer.finished.map { it.copy(at = System.currentTimeMillis()) })
        if (answer.next != null) ask(answer.next!!) else watch()
        if (first) {
            triesLeft = 2
            // Both lamps in turn, so that everything the device already knows is on the page.
            waiting += (Lamp.entries.filter { it != Lamp.GREEN } + Lamp.GREEN).map { it.select }
            next()
        }
    }

    private inner class Answers : BluetoothGattCallback() {
        private fun mine(g: BluetoothGatt, act: () -> Unit) { main.post { if (gatt === g) act() } }

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) = mine(g) {
            if (state == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) main.postDelayed({ if (gatt === g) g.discoverServices() }, 250)
            else if (state == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) failed()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = mine(g) {
            val state = g.getService(SERVICE)?.getCharacteristic(STATE) ?: return@mine failed()
            g.setCharacteristicNotification(state, true)
            val switch = state.getDescriptor(NOTIFY) ?: return@mine failed()
            if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(switch, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            else @Suppress("DEPRECATION") run { switch.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(switch) }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) = mine(g) {
            if (status != BluetoothGatt.GATT_SUCCESS) failed() else g.readCharacteristic(g.getService(SERVICE).getCharacteristic(STATE))
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) = mine(g) { sending = false; next() }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) = mine(g) { heard(value) }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) = mine(g) { heard(value) }

        // Before Android 13 the value came in the characteristic, where the next one may overwrite it.
        @Suppress("DEPRECATION") @Deprecated("Deprecated in Java")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { if (Build.VERSION.SDK_INT < 33) { val v = c.value?.copyOf() ?: return; mine(g) { heard(v) } } }
        @Suppress("DEPRECATION") @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) { if (Build.VERSION.SDK_INT < 33) { val v = c.value?.copyOf() ?: return; mine(g) { heard(v) } } }
    }

    companion object {
        private val SERVICE = UUID.fromString("7d0a0001-5b1e-4c6f-9a37-2f1c8e515590")
        private val COMMAND = UUID.fromString("7d0a0002-5b1e-4c6f-9a37-2f1c8e515590")
        private val STATE = UUID.fromString("7d0a0003-5b1e-4c6f-9a37-2f1c8e515590")
        private val NOTIFY = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val SEARCH_MS = 15_000L
        private const val OPEN_MS = 12_000L
        private const val SILENCE_MS = 10_000L

        /** What Android wants the family to allow before anything can be found nearby. */
        val permissions: Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

        fun allowed(context: Context) = permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }
}
