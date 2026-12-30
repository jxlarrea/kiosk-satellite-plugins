# Music visualizers

A plugin can add music visualizers to Now Playing. Declare `visualizer`, publish one or more and they appear under **Media Player > Visualizer > Visualizer** after Halo and Ridge. The user picks one there, or holds the visualizer button on Now Playing.

KS measures the music, hands your view each frame as it is heard and tells it where to draw. KS still draws the title, the lyrics, the queue and the buttons on top.

```json
"capabilities": ["visualizer"]
```

Draw with an Android view or with a page. The [Visualizers example](../examples/visualizers) has one of each.

Requires a Kiosk Satellite release after 2026.12.44. Earlier versions refuse to install a plugin that declares `visualizer`.

## Draw with an Android view

```java
host.publishVisualizer("bars", "Bars",
    new VisualizerSpec().bands(32).thumbnail("bars.webp"),
    (context, theme) -> new BarsView(context));
```

`key` is lowercase letters, digits and underscores, at most 40 characters. `title` is the name in the picker. The factory runs each time Now Playing shows the visualizer.

Extend `VisualizerView`, a `FrameLayout`. Draw in `onDraw`, or add child views such as a `GLSurfaceView` or a `TextureView`. Every callback runs on the Android main thread:

| Callback | When |
| --- | --- |
| `onStage(stage)` | The space, the colors or the intensity changed. It comes before the first frame |
| `onTrack(track)` | The title, artist, album, cover or lyric line changed |
| `onPlaying(playing)` | The music started or paused |
| `onAudio(frame)` | A frame of sound, as it is heard. A frame that arrives while this still runs is skipped |
| `onDestroy()` | The view is gone. Stop animations and drop references |

```java
final class BarsView extends VisualizerView {
    private VisualizerStage stage;
    private final Paint paint = new Paint();
    private float bass;

    BarsView(Context context) { super(context); }

    @Override public void onStage(VisualizerStage stage) { this.stage = stage; }
    @Override public void onAudio(AudioFrame frame) { bass = frame.bass(); invalidate(); }

    @Override protected void onDraw(Canvas canvas) {
        if (stage == null) return;
        RectF focus = stage.focus();
        paint.setColor(stage.colors()[0]);
        canvas.drawCircle(focus.centerX(), focus.centerY(),
            focus.height() * (0.2f + 0.2f * bass * stage.intensity()), paint);
    }
}
```

The view is transparent over the blurred album art. Touches stay with KS.

## Draw with a page

```java
host.publishVisualizerAsset("wave", "Wave", "wave/index.html",
    new VisualizerSpec().drawsCover(true).waveform(true));
```

`entry` is an HTML file under `assets/`. The page can use canvas, WebGL and WebAssembly. Load everything from the package: the page has no network access.

KS adds `window.ksVisualizer` before the page's own scripts run. Set the handlers you need:

```js
ksVisualizer.onstage = (stage) => resize(stage.width, stage.height);
ksVisualizer.ontrack = (track) => { cover.src = track.cover || ''; };
ksVisualizer.onplaying = (playing) => { if (!playing) settle(); };
ksVisualizer.onaudio = (frame) => draw(frame);
```

A handler set late gets the last stage, track and playing state right away. `ksVisualizer.stage`, `track`, `playing` and `audio` hold the last value of each.

The fields have the names in the tables below. `focus` and `cover` are `{x, y, width, height}` in CSS pixels, `colors` are strings such as `#5fbeff` and `track.cover` is a data URL or null. The stage has `width` and `height` in place of `bounds`. A page gets no `timestampNanos`.

Every frame crosses into the page as text, so ask for no more bands than you draw and leave `waveform` and `fft` off unless you use them. On a slow device an Android view holds a higher frame rate.

## Options

`VisualizerSpec` says what the visualizer needs:

| Option | Default | What it does |
| --- | --- | --- |
| `drawsCover(true)` | off | You draw the album art, at `stage.cover()`. While it is off, KS shows a small cover next to the title |
| `bands(n)` | 64 | Spectrum bands per channel, 16 to 256 |
| `framesPerSecond(n)` | 60 | The most frames a second, 10 to 60 |
| `waveform(true)` | off | Fill in the waveform |
| `fft(true)` | off | Fill in the raw FFT |
| `thumbnail(path)` | none | A PNG, JPEG or WebP under `assets/` for the picker, at most 256 KB. 16:10 fits best. Without one the picker shows a plugin icon |

## The stage

Now Playing has several layouts and runs on screens from a small Echo Show to a large tablet. Center on `focus()` and draw out to the edges of `bounds()`, and one drawing works in all of them.

| Field | Value |
| --- | --- |
| `bounds()` | The whole view |
| `focus()` | The part no title, button or lyric covers |
| `cover()` | Where the album art goes with `drawsCover`, otherwise null |
| `layout()` | `vertical`, `horizontal` or `art_only` |
| `panel()` | `lyrics`, `queue` or null |
| `colors()` | Four colors, brightest first, from the album art or the color the user picked |
| `intensity()` | The **Intensity** setting from 0.5 to 2. The frames do not include it, so multiply your movement by it |

With text to the right of the focus, KS fades your drawing out before the text starts. A visualizer with `drawsCover` gets no fade. Its focus is the space around the album art, so end your drawing there.

## The sound

Each `AudioFrame` describes the sound being heard at that moment, before the volume and ducking. A quiet volume does not make the visualizer smaller.

| Field | Value |
| --- | --- |
| `loudness()` | How loud it is next to the rest of the song, 0 to 1 |
| `bass()`, `mid()`, `treble()` | Each range of both channels, 0 to 1 |
| `spectrumLeft()`, `spectrumRight()` | The bands from low to high, 0 to 1. Leveled automatically, so quiet and loud songs fill the same range |
| `onset()` | The last hit: 1 as it lands, falling to 0 |
| `beat()` | True on the first frame of a beat |
| `downbeat()` | True on a beat that sounds like the first of its bar. A best guess |
| `beatPhase()` | 0 to 1 between beats |
| `bpm()` | The tempo, 0 while it is unknown |
| `rmsLeft()`, `rmsRight()`, `peakLeft()`, `peakRight()` | Plain levels, 0 to 1 |
| `waveformLeft()`, `waveformRight()` | The last 1,024 samples from -1 to 1. Needs `waveform(true)` |
| `fftLeft()`, `fftRight()` | 1,024 magnitudes from 0 Hz to half of `sampleRate()`, 1 for a full scale tone. Needs `fft(true)` |
| `sampleRate()` | The rate of the waveform |
| `gain()` | What the levels, the waveform and the FFT were multiplied by: 1 for playback, the automatic boost for the microphone |
| `source()` | `playback` or `microphone` |
| `timestampNanos()` | When this sound is heard, on the `System.nanoTime()` clock |

The arrays are reused for the next frame. Copy what you keep.

Frames stop shortly after the music does. Let the drawing settle by itself then, and stop calling `invalidate()` once nothing moves.

### Music on another speaker

KS cannot measure music that plays on another speaker. With **Listen with the microphone** on, it follows the music in the room and `source()` is `microphone`. Quiet music is boosted automatically. With it off, Now Playing shows the album art and no visualizer.

A microphone frame has no waveform and no FFT unless the plugin also declares `microphone`. Both channels hold the same sound.

## Use the sound elsewhere

Declare `playback.audio` to get the same frames outside Now Playing, for a light strip or an overlay. It covers the music this kiosk plays itself: its Sendspin speaker, AirPlay and plugin players. It never includes the microphone.

```java
Map<String, Object> options = new HashMap<>();
options.put("bands", 32);
options.put("fps", 30);
host.openPlaybackAudio(options, frame -> strip.show(frame.bass(), frame.beat()));
```

The options are `bands`, `fps`, `waveform` and `fft`, with the same defaults as `VisualizerSpec`. Frames arrive on an audio thread of the plugin's own. Call `host.closePlaybackAudio()` when you no longer need them: KS measures nothing while nobody listens.

## Limits

- Up to 8 visualizers per plugin.
- `host.removeVisualizer(key)` takes one away. Now Playing shows Halo if it was picked, and comes back to yours when you publish it again.
- An exception in a callback stops the plugin, as anywhere else in the SDK.
- Neither capability works for a plugin without code.
