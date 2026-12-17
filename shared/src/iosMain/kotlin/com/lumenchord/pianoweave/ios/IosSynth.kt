package com.lumenchord.pianoweave.ios

import com.lumenchord.pianoweave.audio.PianoSynth
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioEngineConfigurationChangeNotification
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioUnitSampler
import platform.AVFAudio.setActive
import platform.Foundation.NSBundle
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue

/**
 * The piano sound on iOS: Apple's sampler playing the same SoundFont as Android's FluidSynth ("Full Grand Piano.sf2",
 * copied into the app bundle by the Xcode project). Plays with the silent switch on, as an instrument should.
 */
@OptIn(ExperimentalForeignApi::class)
object IosSynth : PianoSynth {
    private const val SOUND_FONT = "Full Grand Piano"

    // Apple's sampler: melodic banks start at MSB 0x79 (kAUSampler_DefaultMelodicBankMSB); program 0 is the piano
    private const val MELODIC_BANK_MSB: UByte = 0x79u
    private const val CHANNEL: UByte = 0u

    // Leaves headroom for chords, as Android's master gain of 0.82 does
    private const val VOLUME = 0.82f

    private val engine = AVAudioEngine()
    private val sampler = AVAudioUnitSampler()
    private var isSetUp = false

    /** Sets up the sound once, and makes it the shared code's piano. */
    fun start() {
        if (isSetUp) return
        isSetUp = true
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryPlayback, error = null)
        session.setActive(true, error = null)
        engine.attachNode(sampler)
        engine.connect(sampler, to = engine.mainMixerNode, format = null)
        engine.mainMixerNode.outputVolume = VOLUME
        NSBundle.mainBundle.URLForResource(SOUND_FONT, withExtension = "sf2")?.let { url ->
            sampler.loadSoundBankInstrumentAtURL(url, program = 0u, bankMSB = MELODIC_BANK_MSB, bankLSB = 0u, error = null)
        }
        // A call, headphones out, another app's audio: the engine stops; it starts again when the piano is next played
        NSNotificationCenter.defaultCenter.addObserverForName(
            AVAudioEngineConfigurationChangeNotification, `object` = engine, queue = NSOperationQueue.mainQueue
        ) { _ -> ensureRunning() }
        ensureRunning()
        PianoSynth.current = this
    }

    /** Starts the engine again if the system stopped it. */
    fun ensureRunning() {
        if (!isSetUp || engine.running) return
        AVAudioSession.sharedInstance().setActive(true, error = null)
        engine.prepare()
        engine.startAndReturnError(null)
    }

    override fun noteOn(pitch: Int, velocity: Int) {
        if (pitch !in 0..127) return
        if (!engine.running) ensureRunning()
        sampler.startNote(pitch.toUByte(), withVelocity = velocity.coerceIn(1, 127).toUByte(), onChannel = CHANNEL)
    }

    override fun noteOff(pitch: Int) {
        if (pitch !in 0..127) return
        sampler.stopNote(pitch.toUByte(), onChannel = CHANNEL)
    }

    override fun stopAllNotes() {
        for (pitch in 0..127) sampler.stopNote(pitch.toUByte(), onChannel = CHANNEL)
    }
}
