package com.lumenchord.pianoweave.midi;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiInputPort;
import android.media.midi.MidiManager;
import android.os.Handler;
import android.os.Looper;

/**
 * Test-only: plays bytes into a test keyboard, as if its keys were pressed, so the app on screen hears them
 * ({@code am broadcast -n <test package>/...LoopbackSendReceiver --es product "Test Keyboard" --es hex "90 3C 64"}).
 */
public class LoopbackSendReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String product = intent.getStringExtra("product");
        String[] hex = intent.getStringExtra("hex").trim().split("\\s+");
        byte[] bytes = new byte[hex.length];
        for (int i = 0; i < hex.length; i++) bytes[i] = (byte) Integer.parseInt(hex[i], 16);
        PendingResult pending = goAsync();
        MidiManager manager = (MidiManager) context.getSystemService(Context.MIDI_SERVICE);
        for (MidiDeviceInfo info : manager.getDevices()) {
            if (!(product == null ? "Test Keyboard" : product).equals(info.getProperties().getString(MidiDeviceInfo.PROPERTY_PRODUCT))) continue;
            manager.openDevice(info, device -> {
                try {
                    MidiInputPort port = device.openInputPort(1);
                    port.send(bytes, 0, bytes.length);
                    port.close();
                    device.close();
                } catch (Exception ignored) {
                }
                pending.finish();
            }, new Handler(Looper.getMainLooper()));
            return;
        }
        pending.finish();
    }
}
