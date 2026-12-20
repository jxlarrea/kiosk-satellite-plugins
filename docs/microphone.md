# Microphone

The `microphone` capability delivers 16 kHz mono PCM frames from Kiosk Satellite's shared microphone capture. Plugins can detect narrow-band tones and alarm patterns (such as smoke alarms, carbon monoxide alarms or appliance beeps), run custom sound classifiers or draw live audio visualizers without opening a second `AudioRecord` or interrupting voice turns.

It shares the single capture with wake word detection, Voice Satellite conversations, clap gestures, adaptive volume and the RTSP stream. Multiple plugins can listen at the same time.

```json
"capabilities": ["microphone"]
```

No other capability is required. Set `minAppVersion` to `2026.12.28` or a newer release. Kiosk Satellite releases up to 2026.12.27 and Community Plugins refuse a manifest that declares `microphone` with an older `minAppVersion`. The capability works on headless devices such as an Echo Dot too.

## Listen to the microphone

`host.openMicrophone(options, listener)` delivers frames until the plugin calls `host.closeMicrophone()`, the optional timeout expires or the plugin stops.

```java
Map<String, Object> options = new HashMap<>();
options.put("passive", true);
host.openMicrophone(options, new PluginHost.MicrophoneListener() {
    @Override public void onFrame(MicrophoneFrame frame) {
        short[] samples = frame.samples();
        // Inspect the audio samples here.
    }
    @Override public void onClosed(String reason) {
        host.log("Microphone closed: " + reason);
    }
});
```

| Option | Contract |
| --- | --- |
| `passive` | `false` when left out. With `true`, the plugin listens as a read-only tap whenever wake word detection, clap detection, adaptive volume, RTSP audio, intercom or another plugin already holds the microphone open and never opens the microphone or prompts for the Android microphone permission on its own. With `false`, Kiosk Satellite holds the shared capture open for the plugin even on a kiosk where Voice Satellite is off |
| `timeoutSeconds` | `0` to `3600`. `0` when left out, which keeps the stream open with no time limit. A value from `1` to `3600` closes the stream with `timeout` when the time is up |

Call `openMicrophone` again to change the options or restart the timeout. That replaces the plugin's own claim in place without calling `onClosed`.

Frames arrive one at a time on a microphone thread that belongs to the plugin, in chunks of about 80 ms (`1280` samples at `16000` Hz). A frame that arrives while `onFrame` still runs is skipped for that plugin without blocking capture or other plugins. Keep heavy work fast or hand off state changes to your own worker. Throwing an exception from `onFrame` or `onClosed` disables the plugin like any failed callback.

| `MicrophoneFrame` | Contract |
| --- | --- |
| `sampleRate()` | Sample rate in Hz (`16000`) |
| `channels()` | Channel count (`1`, mono) |
| `sampleCount()` | Number of samples per channel in this frame (typically `1280` for an 80 ms chunk) |
| `timestampNanos()` | Capture time of the first sample on the `System.nanoTime()` clock, matching `AudioOutput.getTimestamp` |
| `data()` | A `byte[]` copy owned by the plugin, holding signed 16-bit little-endian PCM (`sampleCount * 2` bytes) |
| `samples()` | Unpacks `data()` into a new `short[]` of signed 16-bit samples from `-32768` to `32767` |

Frames arrive after Kiosk Satellite's software echo cancellation, noise suppression and microphone gain have run, so the kiosk's own speech and music playback are already attenuated when software echo cancellation is active. Frames continue through native Voice Satellite turns without taking the audio stream away from the assistant.

## Mute and pauses

Frame delivery pauses automatically while:

- Voice Satellite's microphone is muted (from Home Assistant, Quick Controls, a hardware privacy button or `setWakeWordMuted`).
- A web page holds exclusive microphone capture through `getUserMedia`.
- Battery Saver pauses background audio while the screen is off on battery power.

While paused, Kiosk Satellite drops any active plugin hold on the shared capture so Android can close the hardware microphone or hand it to the web page. Delivery resumes automatically once the mute, browser capture or Battery Saver pause ends without closing the listener.

## Close reasons

`host.closeMicrophone()` stops delivery and calls `onClosed("closed")`. Disabling or stopping the plugin closes the claim without calling the listener.

| Reason | Meaning |
| --- | --- |
| `closed` | The plugin called `closeMicrophone()` |
| `timeout` | `timeoutSeconds` elapsed |
| `permission` | `passive` was `false` and the Android microphone permission was denied or revoked |
| `no_microphone` | The device has no built-in microphone feature and no connected audio input |
| `microphone_failed` | Android could not initialize audio capture. The plugin can try `openMicrophone` again later |

## Tone detection example

A Goertzel filter checks the energy at one target frequency (such as a 3375 Hz smoke alarm or a 2000 Hz oven beep) in a few lines of arithmetic per sample, with no FFT library. Slicing each 80 ms `MicrophoneFrame` into 32 ms (`512`-sample) windows gives ~31 Hz bin spacing and 32 ms timing resolution for beep patterns:

```java
static double goertzelDbfs(short[] samples, int offset, int length, int sampleRate, double targetHz) {
    int k = (int) Math.round(length * targetHz / sampleRate);
    double omega = 2.0 * Math.PI * k / length;
    double coeff = 2.0 * Math.cos(omega);
    double s1 = 0.0;
    double s2 = 0.0;
    for (int i = 0; i < length; i++) {
        double x = samples[offset + i] / 32768.0;
        double s0 = x + coeff * s1 - s2;
        s2 = s1;
        s1 = s0;
    }
    double power = (s1 * s1 + s2 * s2 - coeff * s1 * s2) / ((double) length * length / 4.0);
    return power <= 1e-12 ? -120.0 : 10.0 * Math.log10(power);
}
```

Pair detections with `publishBinarySensor` (under `entities`), `fireTrigger` (for user-mapped gesture actions) or `haCall` (under `ha`) to expose alarm and appliance alerts to Home Assistant and the kiosk.
