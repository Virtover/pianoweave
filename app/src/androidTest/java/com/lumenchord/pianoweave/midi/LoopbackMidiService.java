package com.lumenchord.pianoweave.midi;

import android.media.midi.MidiDeviceService;
import android.media.midi.MidiReceiver;

import java.io.IOException;

/**
 * Test-only virtual keyboard: bytes sent to either input port come straight out of its output port: the first is the
 * app's (it sends the song there), the second a test's, to press keys with while the app holds the first.
 * Written in Java because it runs in the test APK's own process, which has no Kotlin runtime.
 */
public class LoopbackMidiService extends MidiDeviceService {
    @Override
    public MidiReceiver[] onGetInputPortReceivers() {
        return new MidiReceiver[] { loop(), loop() };
    }

    private MidiReceiver loop() {
        return new MidiReceiver() {
            @Override
            public void onSend(byte[] msg, int offset, int count, long timestamp) throws IOException {
                MidiReceiver[] outputs = getOutputPortReceivers();
                if (outputs.length > 0) outputs[0].send(msg, offset, count, timestamp);
            }
        };
    }
}
