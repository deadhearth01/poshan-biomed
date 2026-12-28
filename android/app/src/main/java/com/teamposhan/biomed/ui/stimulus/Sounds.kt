package com.teamposhan.biomed.ui.stimulus

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.teamposhan.biomed.R
import com.teamposhan.biomed.gaze.Scene
import com.teamposhan.biomed.gaze.Side

/** Plays each scene's sounds at their moments. Everything is in the app, so it works offline. */
class Sounds(context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val ids = ALL.associateWith { pool.load(context, it, 1) }
    private var playing = ArrayList<Int>()
    private var scene: Scene? = null
    private var startedAt = Long.MIN_VALUE
    private var next = 0
    private var cues: List<Pair<Long, Int>> = emptyList()

    /** Call on every drawn frame: starts whatever has come due since the last one. */
    fun follow(now: Scene?, sceneStart: Long, tMs: Long) {
        if (now !== scene || sceneStart != startedAt) {
            playing.forEach(pool::stop)
            playing.clear()
            scene = now
            startedAt = sceneStart
            next = 0
            cues = now?.let(::cuesFor).orEmpty()
        }
        while (next < cues.size && tMs >= cues[next].first) play(cues[next++].second)
    }

    fun play(sound: Int, volume: Float = 1f) {
        val stream = pool.play(ids[sound] ?: return, volume, volume, 1, 0, 1f)
        if (stream != 0) playing += stream
    }

    fun close() = pool.release()

    companion object {
        private val getters = listOf(R.raw.snd_getter_0, R.raw.snd_getter_1, R.raw.snd_getter_2, R.raw.snd_getter_3, R.raw.snd_getter_4, R.raw.snd_getter_5)
        private val left = listOf(R.raw.snd_talk_left_0, R.raw.snd_talk_left_1, R.raw.snd_talk_left_2)
        private val right = listOf(R.raw.snd_talk_right_0, R.raw.snd_talk_right_1, R.raw.snd_talk_right_2)
        private val ALL = getters + left + right + listOf(
            R.raw.snd_glide, R.raw.snd_choice, R.raw.snd_dance, R.raw.snd_cue, R.raw.snd_reward, R.raw.snd_shift, R.raw.snd_pop,
        )

        /** Moments from the start of the scene, in order. A quiet scene has none, on purpose. */
        fun cuesFor(scene: Scene): List<Pair<Long, Int>> = when (scene) {
            is Scene.Point -> listOf(0L to getters[scene.id.mod(6)])
            // Again if the child has still not looked.
            is Scene.Getter -> listOf(0L to getters[(scene.look + 2).mod(6)], 2_200L to getters[(scene.look + 4).mod(6)], 4_400L to getters[(scene.look + 5).mod(6)])
            is Scene.Glide -> listOf(0L to R.raw.snd_glide)
            is Scene.Choice -> listOf(0L to R.raw.snd_choice)
            is Scene.Talk -> (0 until scene.turns).map { n ->
                val at = Scene.Talk.LEAD_MS + n * Scene.Talk.TURN_MS
                at to (if (scene.speakerAt(at) == Side.LEFT) left else right)[(n / 2).mod(3)]
            }
            is Scene.Cue -> listOf(0L to R.raw.snd_cue, Scene.Cue.REWARD_AT_MS to R.raw.snd_reward)
            is Scene.Shift -> listOf(Scene.Shift.APPEARS_AT_MS to R.raw.snd_shift)
            is Scene.Dance -> listOf(0L to R.raw.snd_dance)
            is Scene.NameCall, is Scene.Bubbles -> emptyList()
        }
    }
}
