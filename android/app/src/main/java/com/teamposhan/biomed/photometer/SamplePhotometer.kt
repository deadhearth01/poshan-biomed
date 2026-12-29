package com.teamposhan.biomed.photometer

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The photometer beside sample data: the real one, unless somebody chooses the made-up one.
 *
 * It used to be always the made-up one here, and it looked connected with the real device lying
 * switched off beside the phone.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SamplePhotometer(private val real: Photometer, private val made: Photometer) : Photometer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val now get() = if (practising.value) made else real

    override val canPractise = true
    override val practising = MutableStateFlow(false)
    override val link: StateFlow<Link> = practising.flatMapLatest { if (it) made.link else real.link }.stateIn(scope, SharingStarted.Eagerly, Link.Off())
    override val finished = MutableSharedFlow<List<UrineReading>>(extraBufferCapacity = 4)
    override val story get() = real.story
    override val known get() = !practising.value && real.known

    private var how = Triple<Lamp?, Boolean, Boolean>(null, true, false)

    init {
        scope.launch { real.finished.collect { if (!practising.value) finished.tryEmit(it) } }
        scope.launch { made.finished.collect { if (practising.value) finished.tryEmit(it) } }
    }

    override fun practise(on: Boolean) {
        if (practising.value == on) return
        now.watch(null)
        now.disconnect()
        practising.value = on
        now.watch(how.first, how.second, how.third)
        if (on) made.connect()
    }

    override fun connect() = now.connect()
    override fun disconnect() = now.disconnect()
    override fun start(task: Task) = now.start(task)
    override fun refresh() = now.refresh()
    override fun fetch(value: Value) = now.fetch(value)
    override fun watch(lamp: Lamp?, running: Boolean, keep: Boolean) { how = Triple(lamp, running, keep); now.watch(lamp, running, keep) }
    override fun missingPermissions(context: Context) = now.missingPermissions(context)
}
