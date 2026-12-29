package com.teamposhan.biomed.ui.stimulus

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.teamposhan.biomed.R
import com.teamposhan.biomed.domain.attention.NameVoice
import com.teamposhan.biomed.gaze.Scene
import com.teamposhan.biomed.text.Words

/**
 * Plays each scene's sounds at their moments. Everything is in the app, so it works offline.
 *
 * All of them are recordings of real things that small children know: a duck, a bird, a splash,
 * a baby laughing (tools/sounds). What the friends say was spoken for the app (tools/voices).
 */
class Sounds(context: Context, language: String = Words.language) {
    private val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val said = lines[language] ?: lines.getValue("en")
    private val ids = (figures + others + said + rest).associateWith { pool.load(context, it, 1) }
    private var name = 0
    private var playing = ArrayList<Int>()
    private var scene: Scene? = null
    private var startedAt = Long.MIN_VALUE
    private var next = 0
    private var cues: List<Pair<Long, Int>> = emptyList()

    /** The voice that calls this child. */
    fun learn(context: Context, voice: NameVoice?) {
        name = when (voice) {
            null -> 0
            is NameVoice.InApp -> runCatching { context.assets.openFd(voice.path).use { pool.load(it, 1) } }.getOrDefault(0)
            is NameVoice.Own -> pool.load(voice.file.path, 1)
            is NameVoice.Phone -> pool.load(voice.file.path, 1)
        }
    }

    /** Call on every drawn frame: starts whatever has come due since the last one. */
    fun follow(now: Scene?, sceneStart: Long, tMs: Long) {
        if (now !== scene || sceneStart != startedAt) {
            playing.forEach(pool::stop)
            playing.clear()
            scene = now
            startedAt = sceneStart
            next = 0
            cues = now?.let { cuesFor(it, said) }.orEmpty()
        }
        while (next < cues.size && tMs >= cues[next].first) play(cues[next++].second)
    }

    fun play(sound: Int, volume: Float = 1f) {
        val id = if (sound == NAME) name.takeIf { it != 0 } else ids[sound]
        val stream = pool.play(id ?: return, volume, volume, 1, 0, 1f)
        if (stream != 0) playing += stream
    }

    fun close() = pool.release()

    companion object {
        /** Not a sound of the app but the child's name. */
        const val NAME = -1

        /** In the order of [Figures.Kind]: each figure is heard as well as seen. */
        private val figures = listOf(R.raw.snd_butterfly, R.raw.snd_fish, R.raw.snd_duck, R.raw.snd_bird, R.raw.snd_ball, R.raw.snd_gaju)
        private val others = listOf(R.raw.snd_laugh, R.raw.snd_squeak, R.raw.snd_bell)
        private val rest = listOf(R.raw.snd_glide, R.raw.snd_choice, R.raw.snd_dance, R.raw.snd_cue, R.raw.snd_reward, R.raw.snd_pop)
        private val lines = mapOf(
            "en" to listOf(R.raw.line_en_0, R.raw.line_en_1, R.raw.line_en_2, R.raw.line_en_3, R.raw.line_en_4, R.raw.line_en_5),
            "hi" to listOf(R.raw.line_hi_0, R.raw.line_hi_1, R.raw.line_hi_2, R.raw.line_hi_3, R.raw.line_hi_4, R.raw.line_hi_5),
            "te" to listOf(R.raw.line_te_0, R.raw.line_te_1, R.raw.line_te_2, R.raw.line_te_3, R.raw.line_te_4, R.raw.line_te_5),
        )

        /** Moments from the start of the scene, in order. A quiet scene has none, on purpose. */
        fun cuesFor(scene: Scene, said: List<Int> = lines.getValue("en")): List<Pair<Long, Int>> = when (scene) {
            is Scene.Point -> listOf(0L to figures[scene.id.mod(6)])
            is Scene.Getter -> {
                val other = others[scene.look.mod(3)]
                val called = listOf(NAME, NAME)
                fun at(from: Long, what: List<Int>) = what.mapIndexed { i, s -> from + i * 1_200L to s }
                listOf(0L to figures[(scene.look + 2).mod(6)]) +
                    at(Scene.Getter.CALLS_AT_MS, if (scene.callsName) called else listOf(other)) +
                    at(Scene.Getter.AGAIN_AT_MS, if (scene.callsName) listOf(other) else if (scene.knowsName) called else listOf(others[(scene.look + 1).mod(3)]))
            }
            is Scene.Glide -> listOf(0L to R.raw.snd_glide)
            is Scene.Choice -> listOf(0L to R.raw.snd_choice)
            is Scene.Talk -> (0 until scene.turns).map { n -> Scene.Talk.LEAD_MS + n * Scene.Talk.TURN_MS to said[n.mod(said.size)] }
            is Scene.Cue -> listOf(0L to R.raw.snd_cue, Scene.Cue.REWARD_AT_MS to if (scene.toy % 2 == 0) R.raw.snd_ball else R.raw.snd_duck)
            is Scene.Shift -> listOf(Scene.Shift.APPEARS_AT_MS to R.raw.snd_bird)
            is Scene.Dance -> listOf(0L to R.raw.snd_dance)
            is Scene.NameCall -> emptyList()
        }
    }
}
