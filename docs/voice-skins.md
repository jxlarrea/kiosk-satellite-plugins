# Voice skins

A plugin can draw the Voice Satellite overlay itself. Declare `voice.skin` and the plugin appears under its own name in **Voice Satellite > Appearance > Assistant 1 skin** and **Assistant 2 skin**, after the built-in skins. While the user has it picked for the assistant answering and the plugin runs, KS draws none of its own overlay for a turn: no backdrop, art, activity bar or text. The plugin draws the turn in its own [native overlays](overlays.md) instead.

A skin draws two looks, one for each **Overlay mode** the user can pick: full screen and docked. Both follow the other [Appearance settings](#appearance-settings): Theme, Background, Text size and Reactive activity bar. KS draws neither under a plugin skin, so a skin that leaves one out shows nothing in that mode.

KS still shows rich results such as images, weather and videos over the plugin's full screen look, along with error toasts and timer pills. Double tap still dismisses the turn. If the plugin is disabled, stops or is uninstalled, KS draws the Kiosk Satellite skin until the plugin runs again. The user's pick stays saved.

## Capabilities

| Capability | What it gives the plugin |
| --- | --- |
| `voice.skin` | The plugin's entry in the skin lists. Requires `overlay` and `host.read` |
| `voice.text` | What the user said and the assistant answered, through `getVoiceText` and `voice.text`. Requires `host.read`. Optional for a skin |

A skin without `voice.text` can still draw the turn from its state and the voice level. `voice.text` also works without `voice.skin`, for a plugin that logs or shows the conversation somewhere else.

```json
"capabilities": ["overlay", "host.read", "voice.skin", "voice.text"]
```

## When to draw

Draw only while `getVoiceState` returns `skinSelected: true`, or the latest `voice.skin` event says `selected: true`. Otherwise the user picked another skin and KS draws the turn. While a turn shows, `selected` follows the assistant answering: **Assistant 2 skin** for a turn wake word 2 starts and **Assistant 1 skin** for every other turn. While nothing shows, it is true if either setting picks the plugin. KS sends `voice.skin` before the `voice.overlay` event of the same turn, so check it before you draw. Then draw the look `overlay` names, from `getVoiceState` or the latest `voice.overlay` event:

| `overlay` | What the skin draws |
| --- | --- |
| `full` | The full screen look. It covers the kiosk, like the built-in skins |
| `docked` | The docked look: a small bubble that leaves the dashboard in view and usable. Keep it clear of the dashboard's controls and leave touches to them |
| `hidden` | Nothing. Remove the overlay |

`overlay` can change from `full` to `docked` and back while a turn shows when the user changes **Overlay mode**. Replace the overlay with the other look when it does.

| Event | Payload |
| --- | --- |
| `voice.skin` | `selected`: true while the skin setting of the assistant on screen picks this plugin |
| `voice.appearance` | `theme`, `background`, `textScale` and `reactive`. See [Appearance settings](#appearance-settings) |
| `voice.overlay` | `overlay`: `hidden`, `full` or `docked` |
| `voice.level` | `level`: 0 to 1 |
| `voice.text` | `command`, `answer`, `tools`, `streaming` and `announcement`. Requires `voice.text` |

Follow `voice.overlay` rather than `voice.state` to decide when to show. The overlay also shows for **Preview** and while an answer stays on screen after it is spoken. `voice.state` reads `idle` at those times.

Use `voice.state` to tell listening, thinking and speaking apart, and read its `assistant` field (`1`, `2` or null) when a skin styles the two assistants differently. It also works on a [companion screen](ks-api.md#companion-screens), which shows the turns of another kiosk. `getVoiceState` returns `enabled: false` and `companion: true` there, so don't draw Voice Satellite as off when `companion` is true. Kiosk Satellite releases up to 2026.12.32 send no `voice.state` on a companion screen.

Show the overlay with `onTop(true)` so it draws over the screensaver, camera views and the black screen-off cover, and with `touchable(false)` unless it has controls. Touches that pass through reach KS, which dismisses the turn on a double tap.

```java
host.showOverlay("skin",
    OverlaySpec.fullScreen().onTop(true).touchable(false).closeOnBack(false)
        .enter(OverlaySpec.FADE).exit(OverlaySpec.FADE).transitionDuration(300),
    new SkinFactory());
```

For the docked look, anchor a wrapped overlay to the bottom of the screen:

```java
host.showOverlay("skin",
    OverlaySpec.at(OverlaySpec.BOTTOM).inset(24).onTop(true).touchable(false).closeOnBack(false),
    new DockedFactory());
```

Read `getVoiceState` once after subscribing and let events win over an older read, the same as for [Voice Satellite state](ks-api.md#voice-satellite-state).

## Appearance settings

A skin follows the settings under **Voice Satellite > Appearance** the way the built-in skins do. Read them with `getVoiceAppearance` and follow `voice.appearance`, which fires when one changes. Both need only `host.read`.

| Field | Setting | What the skin does |
| --- | --- | --- |
| `theme` | Theme | `auto`, `light` or `dark`. With `auto`, use `KsTheme.isDark()` from the overlay's theme. With `light` or `dark`, draw that palette whatever the KS theme is |
| `background` | Background | The full screen backdrop's opacity from 0 to 1. `null` means Skin default: use the skin's own. The docked look has no backdrop |
| `textScale` | Text size | A factor from 0.5 to 2. Multiply every text size in both looks by it |
| `reactive` | Reactive activity bar | While false, nothing moves with the voice. `voice.level` stays at 0 then |

```java
host.subscribe("voice.appearance");
host.executeCommand("getVoiceAppearance", Collections.emptyMap(), (ok, data, error) -> {
    if (ok) apply((Map<?, ?>) data);
});

// In KioskPlugin.onEvent:
if (event.equals("ks.voice.appearance")) apply(payload);
```

## An opaque full screen look

While the Home Assistant dashboard is in the frame, KS draws its whole screen through a slower Android path, and a skin's animation over it can drop frames on a slow tablet. Under a built-in skin with an opaque backdrop, KS takes the dashboard out of the frame for the length of the turn. A plugin skin gets the same when its full screen overlay is marked with `opaque(true)`:

```java
OverlaySpec spec = OverlaySpec.fullScreen().onTop(true).touchable(false).closeOnBack(false)
    .enter(OverlaySpec.FADE).exit(OverlaySpec.FADE).transitionDuration(300);
try {
    // background is the Background setting from getVoiceAppearance.
    spec.opaque(background != null && background >= 1);
} catch (LinkageError olderHost) {
    // Kiosk Satellite 2026.12.26 and earlier draw the dashboard under the skin.
}
host.showOverlay("skin", spec, new SkinFactory());
```

- Set it only while the view fills the overlay with fully opaque pixels from its first frame. Set the backdrop color on the root view in `create`, before anything that arrives later, such as a picture or a web page. KS draws nothing under an opaque overlay, so a see-through pixel shows black instead of the dashboard.
- The dashboard leaves the frame once the view has drawn its first frame and the `enter` transition has ended, so the skin still fades in over it. It is back as soon as the overlay is hidden or replaced, the turn ends or the plugin stops. With an `exit` transition, the skin fades out over it.
- The dashboard stays loaded and connected the whole time. Nothing reloads.
- Follow **Background**. The look is opaque while `background` is 1, or while it is `null` and the skin's own backdrop is opaque. `opaque` is part of the overlay, so when `voice.appearance` changes the answer, show the overlay again with the new value and `enter(OverlaySpec.NONE)`. The new view swaps in with no fade.
- It needs a `fullScreen()` overlay with no insets. Any other size throws `IllegalArgumentException`, so leave it out of the docked look.
- It only takes effect on a `LAYER_TOP` overlay of the skin that draws the turn, while `overlay` is `full`.

Requires a Kiosk Satellite release after 2026.12.26.

## Thumbnail

Name a picture of the skin with `voiceSkinThumbnail` in the manifest. KS shows it in the skin picker on the kiosk and in the remote admin, where the built-in skins show theirs. Without one, the plugin shows a generic plugin icon.

```json
"voiceSkinThumbnail": "voice-skin.webp"
```

The path is relative to the plugin's `assets/` folder. Use a PNG, JPEG or WebP image of at most 256 KB, 16:10 and about 640 by 400 pixels. The picker crops it to fill its tile. A screenshot of the full screen look answering a question reads best next to the built-in skins. KS refuses to install a package whose manifest names a missing or larger image, and a manifest that names one without declaring `voice.skin`.

## Voice level

`voice.level` is the level the built-in skins' reactive bar follows: the user's voice while listening and the answer while it plays. It is 0 while the assistant thinks, while the wake chime plays, when no turn shows and while **Reactive activity bar** is off. It needs only `host.read`. No audio is delivered.

KS sends it about 30 times a second while it changes, and once more with 0 when the turn ends. Ease toward the latest value on each frame instead of jumping to it.

## Conversation text

With `voice.text`, `getVoiceText` and the `voice.text` event return the turn's words as the built-in skins would show them.

| Field | Meaning |
| --- | --- |
| `command` | What the user said. Empty while **Show what you said** is off |
| `answer` | The assistant's answer or an announcement's text. Empty while **Show the answer** is off. Sentiment tags such as `[happy]` are left out while **Hide sentiment tags** is on |
| `tools` | A list with one line per action the assistant took. Empty while **Show tool use** is off |
| `streaming` | True while the answer is still arriving |
| `announcement` | True while an announcement shows instead of a turn |

The event fires when any field changes, including when the user changes one of those Conversation settings. A streamed answer arrives in steps. Each event carries the whole answer so far, not just the new words. Fields are empty when no turn shows. The command and answer are cut at 16,000 characters and tools at 20 lines.

```java
host.subscribe("voice.text");

// In KioskPlugin.onEvent:
if (event.equals("ks.voice.text")) {
    String command = (String) payload.get("command");
    String answer = (String) payload.get("answer");
    // Hand the words to the overlay view on its own thread.
}
```

## Who is talking

With `voice.match`, `getVoiceMatch` and the `voice.match` event return who Voice Match recognized, with their name and color, their Home Assistant person and user and how close the voice was. `getSpeakerPicture` returns their picture. The built-in skins show both before the command once `state` is `recognized`:

- **The name**, in the person's color, while `show` is true (**Show speaker name**).
- **The picture**, in a circle with a border in the person's color, while `showPicture` is true (**Show speaker profile picture**). When `speaker.picture` is false, the circle has the first letter of their name in white on their color.

Follow each flag on its own, as the user can turn off one and keep the other. Both are false while **Show who is talking** is off. The fields are under [Who is talking](ks-api.md#who-is-talking).

```java
host.subscribe("voice.match");

// In KioskPlugin.onEvent:
if (event.equals("ks.voice.match")) {
    Map<?, ?> speaker = "recognized".equals(payload.get("state"))
            ? (Map<?, ?>) payload.get("speaker") : null;
    String name = speaker == null ? null : (String) speaker.get("name");
    String color = speaker == null ? null : (String) speaker.get("color");
    boolean showName = name != null && Boolean.TRUE.equals(payload.get("show"));
    boolean showPicture = name != null && Boolean.TRUE.equals(payload.get("showPicture"));
    // Hand these to the overlay view on its own thread. It draws the first
    // letter of the name until a picture arrives.
    if (showPicture && Boolean.TRUE.equals(speaker.get("picture"))) {
        Object id = speaker.get("id");
        host.executeCommand("getSpeakerPicture", Collections.emptyMap(), (ok, data, error) -> {
            if (!ok) return;
            Map<?, ?> result = (Map<?, ?>) data;
            if (!Objects.equals(id, result.get("id"))) return;
            byte[] bytes = Base64.decode((String) result.get("data"), Base64.DEFAULT);
            Bitmap picture = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            // Hand the picture to the overlay view too.
        });
    }
}
```

Kiosk Satellite releases up to 2026.12.31 leave out `showPicture` and `speaker.picture`, so the skin shows only the name there.

## Example

Hello World declares `voice.skin` and `voice.text` and ships a thumbnail. Pick **Hello World** in **Voice Satellite > Appearance > Assistant 1 skin** and press **Preview**, or say the wake word. A ring swells with the voice, an arc turns while the assistant thinks and the conversation shows under it. With **Overlay mode** set to Docked, the same ring and conversation sit in a card at the bottom of the screen. Change Theme, Background, Text size or Reactive activity bar to see both looks follow them. With **Background** at 100%, the full screen look is shown with `opaque(true)`. Until its skin is picked, the demo follows only `voice.skin`, and it subscribes to the turn's events once the skin is picked, so a skin costs nothing while another one draws the turn. See [VoiceSkinDemo.java](../src/example/hello/VoiceSkinDemo.java).

KS versions without voice skins refuse to install a plugin that declares `voice.skin` or `voice.text`.
