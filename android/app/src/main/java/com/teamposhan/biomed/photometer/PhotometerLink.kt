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
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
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

    /** Measures again and again with [lamp] for as long as somebody watches; null ends it. [Link.On.live] has the readings. */
    fun watch(lamp: Lamp?) = Unit

    /** Empties the live graph and measures anew from the start. */
    fun refresh() = Unit

    /** What Android wants to be allowed before this can connect; none if it is, or for a device that is not real. */
    fun missingPermissions(context: Context): Array<String> = emptyArray()

    /** It has been connected before, so it may be looked for without being asked. */
    val known: Boolean get() = false

    /** The last steps of connecting, for whoever has to find out why it does not work. */
    val story: StateFlow<List<String>> get() = NO_STORY

    /** With sample data only: a device that is not there can answer instead, when nobody has a real one at hand. */
    val canPractise: Boolean get() = false
    val practising: StateFlow<Boolean> get() = NEVER
    fun practise(on: Boolean) = Unit

    private companion object {
        val NO_STORY = MutableStateFlow(emptyList<String>())
        val NEVER = MutableStateFlow(false)
    }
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
    override val story = MutableStateFlow(emptyList<String>())
    private val memory = context.getSharedPreferences("photometer", Context.MODE_PRIVATE)
    override val known get() = memory.getBoolean("known", false)
    override fun missingPermissions(context: Context) = permissions.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }.toTypedArray()

    /** Also in the phone's log, under "Photometer". Says nothing about the child. */
    private fun note(what: String) {
        Log.i("Photometer", what)
        story.value = (story.value + what).takeLast(14)
    }

    private val main = Handler(Looper.getMainLooper())
    private val adapter get() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    private val lab = Lab { SystemClock.elapsedRealtime() }
    private val waiting = ArrayDeque<String>()
    private var sending = false
    private var gatt: BluetoothGatt? = null
    private var scanning: ScanCallback? = null
    private var wanted = false
    private var triesLeft = 0
    private var freshened = false

    override fun connect() {
        if (link.value is Link.On || link.value is Link.Searching) return
        when {
            !context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) || adapter == null -> link.value = Link.Off(Link.Problem.NOT_SUPPORTED)
            !allowed(context) -> link.value = Link.Off(Link.Problem.NO_PERMISSION)
            adapter?.isEnabled != true -> link.value = Link.Off(Link.Problem.BLUETOOTH_OFF)
            // Up to Android 11 a search finds nothing, and says nothing, while Location is off.
            Build.VERSION.SDK_INT < 31 && !LocationManagerCompat.isLocationEnabled(context.getSystemService(Context.LOCATION_SERVICE) as LocationManager) -> link.value = Link.Off(Link.Problem.LOCATION_OFF)
            else -> { wanted = true; triesLeft = 3; story.value = emptyList(); note("Android ${Build.VERSION.RELEASE}, ${Build.MODEL}"); search() }
        }
        (link.value as? Link.Off)?.problem?.let { note("cannot begin: $it") }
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

    override fun watch(lamp: Lamp?) = begin(lab.watch(lamp))
    override fun refresh() = begin(lab.refresh())
    private fun begin(first: String?) { show(); if (first != null) ask(first) }

    private fun ask(command: String) {
        waiting += command
        next()
        watch()
    }

    /** Longer than the slowest measurement, which picks its gain first and takes about two seconds. */
    private val tooLong = Runnable { note("no answer to a measurement"); val again = lab.silent(); show(); if (again != null) ask(again) }

    private fun watch() {
        main.removeCallbacks(tooLong)
        if (lab.waiting) main.postDelayed(tooLong, SILENCE_MS)
    }

    private fun show() { lab.link()?.let { link.value = it } }

    // ---- finding it ----

    /**
     * Looks at everything that sends nearby and picks the photometer out here. Leaving the
     * picking to the phone's Bluetooth chip is quicker, but some chips miss long service numbers
     * and then find nothing at all.
     */
    private fun search() {
        link.value = Link.Searching
        val scanner = adapter?.bluetoothLeScanner ?: return end(Link.Problem.BLUETOOTH_OFF)
        val others = HashSet<String>()
        val found = object : ScanCallback() {
            override fun onScanResult(type: Int, result: ScanResult) { main.post { look(result) } }
            override fun onBatchScanResults(results: List<ScanResult>) { main.post { results.forEach(::look) } }
            private fun look(result: ScanResult) {
                if (scanning !== this) return
                val sent = result.scanRecord
                val name = sent?.deviceName ?: runCatching { result.device.name }.getOrNull()
                if (sent?.serviceUuids?.any { it.uuid == SERVICE } == true || name == NAME) {
                    note("found $name, ${result.rssi} dBm")
                    stopSearching()
                    // Some phones fail to connect while the search is still winding down.
                    main.postDelayed({ if (wanted && gatt == null) open(result.device) }, 250)
                } else others += result.device.address
            }
            override fun onScanFailed(code: Int) { main.post { if (scanning === this) { note("search refused, code $code"); end(Link.Problem.NOT_FOUND) } } }
        }
        scanning = found
        val asked = runCatching { scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), found) }
        asked.exceptionOrNull()?.let { note("search not possible: ${it.javaClass.simpleName}"); return end(Link.Problem.NO_PERMISSION) }
        note("searching")
        main.postDelayed({ if (scanning === found) { note("not found among ${others.size} devices nearby"); end(Link.Problem.NOT_FOUND) } }, SEARCH_MS)
    }

    private fun stopSearching() {
        val s = scanning ?: return
        scanning = null
        runCatching { adapter?.bluetoothLeScanner?.stopScan(s) }
    }

    private fun open(device: BluetoothDevice) {
        note("connecting")
        freshened = false
        val opened = runCatching { device.connectGatt(context, false, Answers(), BluetoothDevice.TRANSPORT_LE) }.getOrNull() ?: return end(Link.Problem.LOST)
        gatt = opened
        main.postDelayed({ if (gatt === opened && link.value is Link.Searching) { note("no answer"); failed() } }, OPEN_MS)
    }

    /** Lost, or it never came about: tried again a few times, because the first try often fails on Android. */
    private fun failed() {
        if (link.value !is Link.Searching && link.value !is Link.On) return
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
        // Refused only for the moment, while something else is on its way.
        if (!sent) { sending = false; waiting.addFirst(command); main.postDelayed(::next, 100) }
    }

    private fun heard(bytes: ByteArray) {
        val state = DeviceState.decode(bytes) ?: return
        val first = link.value !is Link.On
        val answer = lab.heard(state)
        show()
        if (answer.finished.isNotEmpty()) finished.tryEmit(answer.finished.map { it.copy(at = System.currentTimeMillis()) })
        if (answer.next != null) ask(answer.next!!) else watch()
        if (first) {
            triesLeft = 3
            memory.edit().putBoolean("known", true).apply()
            note("ready, sensor ${if (state.sensorOk) "answers" else "missing"}, ${state.nm.joinToString(" and ")} nm")
        }
    }

    /** Android's own way to do this is hidden, and asked for by name it may be gone one day: then it is simply not done. */
    private fun forget(g: BluetoothGatt) = runCatching { g.javaClass.getMethod("refresh").invoke(g) as? Boolean }.getOrNull() == true

    private inner class Answers : BluetoothGattCallback() {
        private fun mine(g: BluetoothGatt, act: () -> Unit) { main.post { if (gatt === g) act() } }

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, state: Int) = mine(g) {
            if (state == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                note("connected")
                main.postDelayed({ if (gatt === g && !g.discoverServices()) { note("services not asked"); failed() } }, 300)
            } else if (state == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) { note("disconnected, code $status"); failed() }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = mine(g) {
            val state = g.getService(SERVICE)?.getCharacteristic(STATE)
            val switch = state?.getDescriptor(NOTIFY)
            if (state == null || switch == null) {
                note("services ${g.services.size}, code $status, ${if (state == null) "without the photometer's" else "without messages"}")
                // Android remembers what a device offered before. After new code was put on it, that is out of date.
                if (!freshened && forget(g)) { freshened = true; main.postDelayed({ if (gatt === g) g.discoverServices() }, 600) } else failed()
                return@mine
            }
            g.setCharacteristicNotification(state, true)
            val asked = if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(switch, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
            else @Suppress("DEPRECATION") run { switch.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(switch) }
            if (!asked) { note("messages not switched on"); failed() }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) = mine(g) {
            if (status != BluetoothGatt.GATT_SUCCESS) { note("messages refused, code $status"); failed() } else g.readCharacteristic(g.getService(SERVICE).getCharacteristic(STATE))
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
        private const val NAME = "Photometer"
        private val SERVICE = UUID.fromString("7d0a0001-5b1e-4c6f-9a37-2f1c8e515590")
        private val COMMAND = UUID.fromString("7d0a0002-5b1e-4c6f-9a37-2f1c8e515590")
        private val STATE = UUID.fromString("7d0a0003-5b1e-4c6f-9a37-2f1c8e515590")
        private val NOTIFY = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val SEARCH_MS = 15_000L
        private const val OPEN_MS = 12_000L
        private const val SILENCE_MS = 10_000L

        @Volatile private var one: PhotometerLink? = null

        /** One for the whole app: two would take the device from one another, for it speaks to one at a time. */
        fun of(context: Context) = one ?: synchronized(this) { one ?: PhotometerLink(context.applicationContext).also { one = it } }

        /** What Android wants the family to allow before anything can be found nearby. */
        val permissions: Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

        fun allowed(context: Context) = permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }
}
