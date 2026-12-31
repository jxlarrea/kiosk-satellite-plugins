# Plugin interactions with Kiosk Satellite

SDK 1 is the first public plugin API. Plugins can inspect KS state, observe passive events and use transient controls such as dismissing the screensaver or opening a configured camera view. The host bridge does not edit saved KS settings, except the volume levels `setVolume` changes and the wake word mute `setWakeWordMuted` sets, and does not manage files or change permissions. Plugin-owned windows, settings, charts, actions, sensors, selects, switches, numbers, RGB lights and screensaver renderers are also supported.

## Capabilities

Every plugin declares `"apiVersion": 1`. All features below belong to that single public SDK.

| Manifest capability | Host interaction |
| --- | --- |
| `overlay` | Show or update the plugin's floating window and [native overlays](overlays.md) |
| `overlay.system` | Show [overlays over other apps](overlays.md#overlays-over-other-apps). Needs the Display over other apps permission |
| `view` | Offer full-screen [plugin views](views.md) in Compass navigation, Quick Controls, gestures and `ks://view` links |
| `screensaver` | Register rendering content inside the stock screensaver system and tint the widgets over it. See [Tint the widgets](screensavers.md#tint-the-widgets) |
| `screensaver.mode` | Choose which screensaver shows while the plugin runs. See [Switch screensavers](screensavers.md#switch-screensavers) |
| None | Hide its window, log, publish runtime status and charts, save its own settings, receive declared actions and get a session-scoped Android `Context` through [`applicationContext()`](creating-plugins.md#android-application-context) |
| `native` | Locate its verified packaged JNI library and DEX container |
| `entities` | Publish and remove its own RGB lights, sensors, selects, switches and numbers |
| `host.read` | Execute read commands and subscribe to passive events |
| `host.control` | Execute the transient controls listed below |
| `noise` | Read the [room noise level](#room-noise-level). Requires `host.read` |
| `ha` | Call Home Assistant services, run other commands and subscribe to triggers, events and templates. See the [Home Assistant guide](home-assistant.md#call-services-and-other-commands) |
| `voice.skin` | Appear in Voice Satellite's skin lists and draw the turn in place of the KS overlay. Requires `overlay` and `host.read`. See [Voice skins](voice-skins.md) |
| `voice.text` | Read what the user said and the assistant answered. Requires `host.read`. See [Conversation text](voice-skins.md#conversation-text) |
| `voice.speak` | Speak announcements in the kiosk's configured assistant voice with completion and cancellation. See [Speak with the assistant](#speak-with-the-assistant) |
| `vision.match` | Read who Vision Match sees at the kiosk. Requires `host.read`. See [Who is at the kiosk](#who-is-at-the-kiosk) |
| `voice.match` | Read who Voice Match recognized in a voice command and their picture. Requires `host.read`. See [Who is talking](#who-is-talking) |
| `camera` | Receive frames from the device camera. See [Camera frames](camera.md#camera-frames) |
| `barcode` | Open the KS scanner and read a barcode or a QR code. See [Scan a code](camera.md#scan-a-code) |
| `microphone` | Receive 16 kHz mono PCM frames from the shared microphone capture. See [Microphone](microphone.md) |
| `ma` | Run Music Assistant commands for players, queues and the library and follow its events. See the [Music Assistant guide](music-assistant.md#run-commands) |
| `visualizer` | Add music visualizers to Now Playing. See [Music visualizers](visualizers.md) |
| `playback.audio` | Receive levels, spectrum and beats of the music this kiosk plays. See [Use the sound elsewhere](visualizers.md#use-the-sound-elsewhere) |
| `player` | Offer a player under Media Player > Player that plays through the kiosk's own audio output, with an optional queue and Music Library source. See [Players](players.md) |

Request only the capabilities the plugin uses. `getHostApi` is available with either host capability and lists the commands and events available to that session. Plugins execute inside the app and are not sandboxed from arbitrary Java or native code. These capabilities describe the public API contract. Users must trust installed code.

## Read commands

```java
host.executeCommand("isScreensaverActive", Collections.emptyMap(), (ok, data, error) -> {
    if (ok) {
        boolean active = Boolean.TRUE.equals(data);
        host.status(active ? "Screensaver active" : "Screensaver idle", false);
    } else {
        host.status(error, true);
    }
});
```

`executeCommand(String command, Map<String, Object> arguments, PluginHost.CommandCallback callback)` returns immediately. `onResult(boolean ok, Object data, String error)` runs later on the plugin's serialized callback worker. Data is a detached JSON-compatible value: a map, list, string, number, boolean or null. Check `ok` before reading it. On success `error` is null. Missing platform support or an unavailable feature can produce a null reading or a failed result.

Except for `getBrightness`, `getVolume` and `getHaEntityState`, every read command requires an empty arguments map. Names are case-sensitive. The read and control tables form the complete command allowlist. A new core KS command does not automatically become available to plugins.

| Command | Result |
| --- | --- |
| `getHostApi` | `{apiVersion: 1, capabilities: [...], commands: [...], events: [...]}` listing this host's supported names |
| `isScreensaverActive` | Boolean indicating whether the screensaver is active |
| `getScreensaverDue` | Next idle deadline as an ISO 8601 UTC string, or null while no countdown is armed |
| `getScreensaverSuppressed` | Boolean. Currently true because KS owns the screen and suppresses the dashboard's separate screensaver |
| `getScreensaverAppearance` | `{view, night, nowPlaying, nowPlayingShared, textColor, backgroundColor, cardColor, widgetsHidden}`: whether the Clock screensaver shows its Night mode colors and what they are and whether the Now Playing player is on screen. See [Clock Night mode](#clock-night-mode) |
| `isScreenOn` | Boolean representing KS's logical screen state |
| `getBrightness` | Brightness from 0 to 1, or null if unavailable. `{}` reads the level controlled by the Screen light. `{"panel": true}` reads current panel brightness. `{"ceiling": true}` reads the adaptive brightness ceiling. Both flags accept booleans and cannot both be true |
| `getAmbientDisplay` | Boolean indicating whether KS has detected that the device leaves an ambient display lit after screen-off |
| `getVolume` | Volume percentage from 0 to 100. `{}` reads the master volume, the device's media volume. `{"channel": "media"}`, `"assistant"` or `"intercom"` reads that share of the master volume, as set in KS's Audio Volume settings. `"master"` is also accepted |
| `getLightLevel` | `{present, lux, live, source}`. Whether a light level is available, the latest lux reading and whether readings are live. `source` is `entity` while KS's Adaptive brightness follows a Home Assistant light sensor, which then stands in for the device's sensor, `sensor` for the device's own sensor and `none` when there is neither. Lux can be null |
| `getStats` | `{battery, charging, cpu, cpuClock, temp, batteryTemp}`. Battery percentage, external power connected, CPU usage percentage, average CPU clock in MHz, CPU temperature in Celsius and battery temperature in Celsius. Unavailable numeric readings can be null. `cpu` is null on a device that does not let an app measure CPU load. `battery` and `batteryTemp` are null on a device without a battery |
| `getUptime` | `{app, network}` in seconds. Network is null while offline |
| `getDashboardState` | `{homeAssistantUrl, startUrl, currentUrl, currentPath}`. Sanitized HTTP/HTTPS URLs and the main WebView path. Fields can be null. See the [dashboard URL guide](dashboard.md) |
| `getDeviceInfo` | `{name, model, device, board, manufacturer, abis, os, osVersion, sdkInt, appVersion, buildNumber, buildMode, package, ramFree, ramTotal, storageFree, storageTotal, ip, ipv6, battery, brightness, screenOn, screenWidth, screenHeight, screenDensity}`. Device identity and a live resource, network and display snapshot. See the field definitions below |
| `getMotionEnabled` | Boolean indicating whether camera motion detection is enabled |
| `getFaceEnabled` | Boolean indicating whether camera face detection is enabled |
| `getProximityEnabled` | Boolean indicating whether proximity detection is enabled |
| `getCameraViewState` | `{active, viewId, viewName, focusedCameraId}` for the existing camera overlay. IDs and name can be null. No images or stream URLs |
| `getNavigationView` | `{mode, view, type, id, dialog, nowPlayingLayout, nowPlayingPanel, nowPlayingSide, nowPlayingControls}`: the page or view on screen. See [Navigation view](#navigation-view) |
| `getCameraViews` | A list of `{id, name, cameraCount}`, one per camera view set up in KS, in their order. Pass `id` to `showCameraView`. No servers, stream URLs or credentials |
| `getPluginViews` | A list of `{id, pluginId, pluginName, key, title, label, icon, layout, isTemplate, quickControls, enabled, available, inCompass}` for views declared by installed plugins. `icon` is left out for a view without one. `inCompass` says whether the view is in the [Compass layout](views.md#in-the-compass-layout). Pass `id` to `openPluginView`. See [Plugin views](views.md) |
| `getDashboards` | A list of `{urlPath, title, icon, custom, builtIn, views}`, one per Home Assistant dashboard, with `views` a list of `{path, title, icon, subview}`. Pass a view's `path` to `haNavigate`. Icons are MDI names or null. `custom` marks KS's Custom Pages entry. `builtIn` marks Home Assistant's own pages, such as Energy, History and Media, and the pages integrations add. They have no views, so pass `urlPath` to `haNavigate`. Older Kiosk Satellite releases leave them out. Fails while Home Assistant is not set up or cannot be reached |
| `getWakeWordState` | `{available, stopWordAvailable, enabled, active, listening, engine, engineLabel, status, statusLabel, muted}`. Engine names can be null. No audio, model files or internal configuration |
| `getVoiceState` | `{enabled, state, companion, assistant, skinSelected, overlay}`. `enabled` is true while the native Voice Satellite runtime is on. `state` is `idle`, `listening`, `processing` or `responding`. `companion` is true on a [companion screen](#companion-screens), where `enabled` is false and `state` follows the turn of the kiosk it shows. `assistant` is `1` or `2` while that assistant owns the active or lingering turn, or null when idle or playing a passive announcement. `skinSelected` is true while the skin setting of the assistant on screen picks this plugin, or while nothing shows, either skin setting does. `overlay` is `hidden`, `full` or `docked`. See [Voice Satellite state](#voice-satellite-state) and [Voice skins](voice-skins.md) |
| `getVoiceAppearance` | `{theme, background, textScale, reactive}`: Voice Satellite's Appearance settings a skin follows. See [Appearance settings](voice-skins.md#appearance-settings) |
| `getVoiceProfile` | `{enabled, assistants}`: each assistant slot's configured provider, upstream family, effective voice ID and wake word without credentials or instructions. See [Assistant profile](#assistant-profile) |
| `getVoiceText` | `{command, answer, tools, streaming, announcement}`. Requires `voice.text`. See [Conversation text](voice-skins.md#conversation-text) |
| `getIntercomState` | `{enabled, state, kiosk, dnd}`. `enabled` is true while the intercom is on. See [Intercom state](#intercom-state) |
| `getAlarmState` | `{phase, label, at, snoozedUntil, next}`: what this kiosk's alarms are doing. See [Alarms](#alarms) |
| `getTimers` | `{canStart, now, timers}`: every timer this kiosk shows, its own and the ones other kiosks share. See [Timers](#timers) |
| `getCardState` | `{placed, shown, cards}`: how many of the plugin's native dashboard cards are on this kiosk's dashboards and on screen. See [Know when the cards show](dashboard-cards.md#know-when-the-cards-show) |
| `getCardSettings` | `{cards}`: what each of the plugin's native dashboard cards on this kiosk's dashboards is set to. See [Read what the cards are set to](dashboard-cards.md#read-what-the-cards-are-set-to) |
| `getCalendars` | `{calendars}`: the calendars under **Settings > Calendar** with their names, colors and people. See [Calendars](#calendars) |
| `getTodoLists` | `{lists}`: Home Assistant's to-do lists with the names, colors, icons and people **Settings > To-do** gives them and their counts of open items. See [To-do lists](#to-do-lists) |
| `getActiveUser` | `{id, name, isGuest, color, personEntity, role}`: the user profile and role currently active on the kiosk. See [Active user](#active-user) |
| `getUpdateState` | `{available, app, system}`: cached Kiosk Satellite app update and system image update availability. See [Updates](#updates) |
| `getNowPlaying` | `{active, playing, title, artist, album, artwork, positionMs, durationMs, volume, muted, playerName, commands}`: what the player Now Playing shows plays. See [Now playing](#now-playing) |
| `getPlayerQueue` | `{available, upNext, items}`: that player's queue from the playing item on. See [Now playing](#now-playing) |
| `getPlayerArtwork` | `{id?: string}`. `{data}`: the artwork of the playing track, or of the queue item `id`, as base64 image bytes. See [Now playing](#now-playing) |
| `getNoiseLevel` | `{available, dbfs, held, updated}`. Requires `noise`. See [Room noise level](#room-noise-level) |
| `getVisionMatch` | `{enabled, atKiosk, people, present, looking}`. Requires `vision.match`. See [Who is at the kiosk](#who-is-at-the-kiosk) |
| `getVoiceMatch` | `{enabled, show, showPicture, state, speaker}`. Requires `voice.match`. See [Who is talking](#who-is-talking) |
| `getSpeakerPicture` | `{id, data}`: the Home Assistant picture of the person talking as base64 image bytes. Requires `voice.match`. See [Who is talking](#who-is-talking) |
| `getHaEntityState` | `{entityId: string}` arguments. Returns `{entityId, status, state, attributes, lastChanged, lastUpdated}`. Read-only HA entity snapshot. See the [Home Assistant guide](home-assistant.md) |
| `haStatus` | `{configured, connected}` booleans reflecting KS's existing Home Assistant connection check. This does not initiate a new connection check |
| `getSendspinPlayer` | `{enabled, running, connected, playing, clientId, playerName, serverName, maConfigured, maPlayerId, maServerId, maServerName, maServerVersion}`: the kiosk's own Sendspin player and the Music Assistant player that stands for it. See [The kiosk's player](music-assistant.md#the-kiosks-player) |
| `getLauncherApps` | A list of `{package, label}`, one per app the plugin can open with `launchApp`, in the App Launcher's order. See [Open an app](#open-an-app) |

Object responses expose only the fields listed above. A field absent from the underlying feature is returned as null. KS failure details are reduced to a generic SDK error rather than exposing internal responses. Reads use the existing feature state and queries. They do not request Android permissions or enable disabled features.

### Device snapshot

`getDeviceInfo` returns the configured device `name`, the existing `model` display string and these additional readings using `host.read`:

| Field | Value |
| --- | --- |
| `ramFree`, `ramTotal` | Available and total system RAM in bytes. Available RAM includes memory Android can reclaim, matching KS's device details |
| `storageFree`, `storageTotal` | Available and total bytes on Android's internal data partition. This is not removable storage or the app's storage usage |
| `ip` | First non-loopback IPv4 address excluding link-local addresses, or null when unavailable. This is an interface address, not a public IP lookup or a guarantee of the current default route |
| `ipv6` | List of non-loopback IPv6 addresses across interfaces, including link-local addresses. Empty when none are available |
| `battery` | Charge percentage from 0 to 100, or null when unavailable or the device has no battery |
| `brightness` | Current panel brightness setting from 0 to 1, equivalent to `getBrightness` with `{"panel": true}`. Includes KS's window override when active. This is not the adaptive brightness ceiling or a physical luminance measurement |
| `screenOn` | KS's logical screen status, equivalent to `isScreenOn`. This does not guarantee that manufacturer hardware has fully powered the panel off |
| `screenWidth`, `screenHeight` | Full display dimensions in pixels as reported by Android. These are not the plugin window dimensions or physical inches |
| `screenDensity` | Android's logical display density scale, such as 1.0 or 2.0. This is not DPI |

Unavailable resource and display readings are null. These values are collected on demand and may change during the read. The response is not an atomic system snapshot. For frequent updates, keep using `getStats`, `getBrightness` and `isScreenOn` rather than repeatedly collecting all device details and network addresses.

Network addresses are now included in the existing `host.read` capability. No root, Shizuku or additional permission prompt is required. Fields outside this documented response, such as Android build fingerprints, remain filtered out.

### Android hardware identity

`getDeviceInfo` includes raw Android build metadata through the existing `host.read` capability. It does not require root, Shizuku or an additional Android permission. SDK `apiVersion` remains 1.

| Field | Value |
| --- | --- |
| `model` | Existing display string combining manufacturer and model. Do not split it to identify hardware |
| `device` | Android `Build.DEVICE`, the product codename, such as `rk3576_u` |
| `board` | Android `Build.BOARD`, the board identifier. This is the vendor's reported value, not a normalized SoC name or `Build.HARDWARE` |
| `manufacturer` | Android `Build.MANUFACTURER` without the model appended |
| `abis` | List of Android `Build.SUPPORTED_ABIS` in preference order, such as `["arm64-v8a", "armeabi-v7a", "armeabi"]` |
| `sdkInt` | Existing Android API level, useful alongside `abis` when choosing compatible native packages |

Before Android metadata is initialized or on another platform, `device`, `board` and `manufacturer` are null and `abis` is empty. A 64-bit processor running 32-bit Android reports the ABIs supported by that Android installation. Use `abis` to select a compatible build rather than guessing from the board or model.

## Transient controls

Declare `host.control` and call the same asynchronous `executeCommand` method:

```java
host.executeCommand("stopScreensaver", Collections.emptyMap(), (ok, data, error) -> {
    if (!ok) host.status(error, true);
});
host.executeCommand("showCameraView", Collections.singletonMap("viewId", "front-door"),
    (ok, data, error) -> { if (!ok) host.status(error, true); });
```

| Command | Arguments and behavior |
| --- | --- |
| `startScreensaver` | `{}`. Start the configured screensaver |
| `stopScreensaver` | `{}`. Dismiss it, wake the display and reset the idle timer |
| `postponeScreensaver` | `{}`. Report activity to reset the idle timer and dismiss an active screensaver |
| `nextScreensaverSlide` | `{}`. Step forward in the active slideshow or camera rotation. Returns whether anything stepped |
| `previousScreensaverSlide` | `{}`. Step backward. Returns whether anything stepped |
| `screenOn` | `{}`. Wake the display |
| `screenOff` | `{}`. Turn off the display using an existing permission. Fails quietly when permission is missing and never opens a grant prompt |
| `showCameraView` | `{viewId: string, toggle?: boolean}`. Open an existing configured view. `toggle: true` closes that view if already open |
| `hideCameraView` | `{}`. Close the current camera overlay |
| `focusCamera` | `{cameraId: string}`. Focus an existing camera in the active view. Empty string or `{}` returns to its grid |
| `showNowPlaying` | `{}`. Show full-screen Now Playing when enabled and a track is loaded |
| `hideNowPlaying` | `{}`. Dismiss full-screen Now Playing. Playback and saved preferences stay unchanged. Normal idle behavior can show it again later |
| `sendspinControl` | `{command: "play" | "pause" | "next" | "previous"}`. Control the current Sendspin group or followed player. Does not edit queues or playlists |
| `playQueueItem` | `{id: string}`. Play the item `id` of `getPlayerQueue`. See [Now playing](#now-playing) |
| `setPlayerVolume` | `{percent: string}`. Set the volume of the player Now Playing shows, from `"0"` to `"100"`, as its volume slider does. Fails while nothing plays or when the player takes no volume |
| `setPlayerMuted` | `{muted: boolean}`. Mute or unmute that player, as the speaker button beside its volume does. Fails while nothing plays |
| `setVolume` | `{percent: string, channel?: string}`. Set a volume from `"0"` to `"100"`. Decimals are allowed. Without a channel, or with `"master"`, it sets the device's media volume. `"media"`, `"assistant"` and `"intercom"` set the matching KS Audio Volume slider, which is saved like a change made in Settings. The master volume has the device's own steps, often 15, so a small change can round to the current level |
| `setWakeWordMuted` | `{muted: boolean}`. Mute or unmute wake word detection, the same mute as Voice Satellite's Mute switch in Home Assistant. Returns the muted state it set. With Voice Satellite running in the app, KS sets it without Home Assistant. With Voice Satellite running in the dashboard, KS turns the integration's Mute switch through Home Assistant, so `wakeword.state` follows once it applies. Fails while Voice Satellite is off |
| `showAppLauncher` | `{}`. Open the configured launcher when enabled and apps exist |
| `hideAppLauncher` | `{}`. Close the launcher overlay |
| `launchApp` | `{package: string}`. Open an app from the App Launcher over the kiosk. Fails for any other app. See [Open an app](#open-an-app) |
| `showOverlayPage` | `{url: string}`. Open an HTTP or HTTPS page over the dashboard without a close button |
| `showLinkPage` | `{url: string}`. Open an HTTP or HTTPS page with a close button |
| `hideOverlayPage` | `{}`. Close the web overlay, including Music Assistant |
| `showMusicAssistant` | `{}`. Open the configured Music Assistant interface |
| `openCalendar` | `{view?: "day" \| "week" \| "month" \| "schedule", date?: string}`. Open the full screen calendar, waking the display and dismissing the screensaver. `date` is the day to open on, as `yyyy-MM-dd`. Without them it opens on the default view from **Settings > Calendar** and today. If the calendar is already open, it moves to the view and day asked for |
| `hideCalendar` | `{}`. Close the calendar |
| `openPluginView` | `{id: string, args?: string[]}`. Open an enabled [plugin view](views.md) such as `"hello-world/hello-board"` with up to 8 arguments, moving Compass to its slot when placed in the layout or opening it over the screen otherwise |
| `hidePluginView` | `{}`. Close the active plugin view |
| `openAlarms` | `{alarm?: "next"}`. Open the full screen alarm list, waking the display and dismissing the screensaver. With `alarm: "next"` it opens the alarm that rings next, snoozed alarms included, on its details page, or the list when no alarm is set. If the list is already open, it moves to that alarm |
| `hideAlarms` | `{}`. Close the alarm list. An alarm being edited keeps its changes |
| `snoozeAlarm` | `{}`. Snooze the ringing alarm for the **Snooze length** in **Settings > Alarms**. Fails with `no alarm is ringing` when none rings |
| `stopAlarm` | `{}`. Stop the ringing or snoozed alarm, or a sunrise. Stopping a sunrise skips its ring. Fails with `no alarm is going` when there is nothing to stop |
| `skipNextAlarm` | `{}`. Skip the next ring and every alarm set to the same minute. A repeating alarm rings again on its next day and a one time alarm turns off. Ends a sunrise going for that ring. Fails with `no alarm to skip` while an alarm rings or is snoozed, or when no alarm is set |
| `endAlarmSunrise` | `{}`. End the sunrise going and keep its ring: the screen goes back to its brightness and the alarm rings at its time. The same sunrise does not start again. Fails with `no sunrise is going` outside a sunrise. See [Alarms](#alarms) |
| `sayAlarm` | `{text: string, percent?: string}`. Say up to 250 characters once in the alarms voice, such as a snooze count. It plays at the alarm volume, or at `percent` (5 to 100) when that is quieter. See [Alarms](#alarms) |
| `speak` | `{text: string, assistant?: "1" \| "2", chime?: boolean, overlay?: boolean}`. Speak up to 500 characters in the configured assistant voice (`1` by default) and return `{id, assistant}`. Requires `voice.speak`. See [Speak with the assistant](#speak-with-the-assistant) |
| `cancelSpeech` | `{id?: string}`. Stop an active utterance this plugin session started with `speak`, returning `true` when one was stopped. Requires `voice.speak`. See [Speak with the assistant](#speak-with-the-assistant) |
| `startTimer` | `{seconds: string, name?: string}`. Start a timer on this kiosk through Home Assistant. `seconds` is text from `1` to `86399` and `name` holds up to 40 characters. See [Timers](#timers) |
| `controlTimer` | `{id: string, action: string}`. `action` is `pause`, `resume`, `cancel` or `dismiss` for the timer with that `id` from `getTimers`. `dismiss` stops a ringing timer. See [Timers](#timers) |
| `setTimerRemaining` | `{id: string, seconds: string}`. Set the time a timer has left, as text from `1` to `86399`. See [Timers](#timers) |
| `openKioskLink` | `{url: string}`, such as `ks://alarms`. Run a `ks://` link the way a dashboard button does, so a plugin reaches every screen that has a link, including ones added later. See [Open a kiosk link](#open-a-kiosk-link) |
| `loadUrl` | `{url: string}`. Navigate the main WebView to HTTP or HTTPS. Does not change the saved Start URL |
| `loadDashboard` | `{dashboard: string}`. Navigate to a dashboard path on the configured HA server |
| `loadStartUrl` | `{}`. Navigate to the saved Start URL |
| `haNavigate` | `{path: string}`, such as `lovelace/0` or `cameras/0?camera=garage`. Navigate to a dashboard view and dismiss obstructing overlays. With Compass navigation, the kiosk moves to the dashboard view that shows the path and closes the view on screen, such as Timers. Kiosk Satellite releases up to 2026.12.16 only move the page under that view. Returns true once the page is on the view, including when it already was, and false when it could not move, for example while a page that is not Home Assistant is on screen. The result can take a few seconds while KS checks that the view rendered |
| `reload` | `{}`. Reload the current dashboard page without clearing browser data |

Controls return null on success unless the table documents a boolean result. Missing configuration, unsupported media commands and normal KS feature gates can cause failure. URLs must not contain credentials or use executable schemes such as `javascript:`. Dashboard paths accept slash-separated letters, digits, underscores and hyphens. `haNavigate` paths also accept dots, a query string and a fragment, but no `.` or `..` segments. Unknown arguments are rejected.

These commands change live presentation or playback without editing saved configuration or content. Navigation can leave an unfinished form and screen-off can interrupt someone using the device. Authors should make these behaviors intentional. The usual screensaver session bookkeeping and idle behavior still apply. Plugins cannot take ownership of shared internal voice suppression or screen wake-lock flags.

### Open a kiosk link

`openKioskLink` takes any link from [Dashboard Links](https://kiosksatellite.com/docs/dashboard-links/#kiosk-features-ks), such as `ks://alarms/next`, `ks://music-library` or `ks://calendar/week`, and runs it with the same rules a dashboard link follows. For example, `ks://apps` fails while the App Launcher is off or has no apps. It also fails:

- While Lockdown Mode is on.
- For `ks://android-settings`, since Android Settings is a way out of the kiosk.
- For `ks://intercom/<kiosk id>`, since a kiosk can answer a call on its own. `ks://intercom`, which opens the **Call a kiosk** sheet, works.
- For `ks://plugin/<plugin id>/<command id>`, so a plugin cannot run another plugin's commands. Call your own code directly instead.
- For a link Kiosk Satellite does not know, or one with a query or fragment. Older releases fail every `openKioskLink` call, so check `getHostApi` or `minAppVersion` first.

With Compass navigation, a link to a view of the layout moves the kiosk to that view, so `ks://timers` or `ks://calendar` is how a plugin goes from one view to another. A link to a native dashboard, such as `ks://dashboard/office`, does the same. A native dashboard the layout does not hold closes the view on screen and shows over the center view. Kiosk Satellite releases up to 2026.12.16 open such a dashboard under the Timers, Calendar and other views. Use `haNavigate` for a Home Assistant dashboard view.

```java
host.executeCommand("openKioskLink", Collections.singletonMap("url", "ks://alarms"),
    (ok, data, error) -> { if (!ok) host.status(error, true); });
```

Hello World's **Kiosk link demo** group runs a link you type and has **Open the next alarm** and **Close the alarm list** actions. See [LinkDemo.java](../src/example/hello/LinkDemo.java).

### Open an app

`launchApp` opens only the apps added in **Settings > App Launcher > Apps**, never any other app on the device. `getLauncherApps` lists them, so a plugin can offer them with [plugin choices](setup-controls.md#plugin-choices) instead of asking for a package name. Kiosk Mode restrictions apply:

- While the App Launcher is off or Lockdown Mode is on, the list is empty and `launchApp` fails.
- While Kiosk Mode is on, the list holds only the apps under **Settings > Kiosk Mode > Allowed Actions > Allowed Apps**. It is empty when the **Apps** action is not allowed.

The app opens with the kiosk running behind it, the same as from the App Launcher. The App Launcher's **Return automatically** setting brings the kiosk back. Read the list again before showing it, since the user can change these settings at any time.

```java
host.executeCommand("launchApp", Collections.singletonMap("package", "com.spotify.music"),
    (ok, data, error) -> { if (!ok) host.status(error, true); });
```

## Events

```java
host.subscribe("screensaver.state");

// In KioskPlugin.onEvent:
if (event.equals("ks.screensaver.state")) {
    boolean active = Boolean.TRUE.equals(payload.get("active"));
    host.status(active ? "Screensaver active" : "Screensaver idle", false);
}

// While still running, if the plugin no longer needs this event:
host.unsubscribe("screensaver.state");
```

Pass the subscription name from this table to `subscribe` or `unsubscribe`. Delivery uses `onEvent("ks." + name, payload)`. Every payload also contains `time`, an ISO 8601 UTC string recording when the SDK observed the event. Subscriptions are idempotent, apply only to the current plugin session and do not replay earlier events. Subscribe first and use read commands for initial state. Responses and subsequent events can race, so prefer the latest event if a read was requested before it.

| Subscription name | Payload fields besides `time` |
| --- | --- |
| `screensaver.state` | `active`: boolean |
| `screensaver.countdown` | `due`: ISO 8601 UTC string or null |
| `screensaver.view` | `view`: active overlay mode string or null. Dim mode has no overlay |
| `screensaver.appearance` | The `getScreensaverAppearance` fields. Fires when Night mode starts or ends on the clock, its colors change, the view changes or the Now Playing player opens, closes or changes layout. See [Clock Night mode](#clock-night-mode) |
| `screensaver.slide` | `direction`: `next` or `previous`. Only sent to the plugin whose screensaver is on screen, when a slide action asks for the next or previous slide. See [Step slides](screensavers.md#step-slides) |
| `screen.state` | `on`: boolean, `source`: `app`, `system` or `probe` |
| `screen.brightness` | `level`: configured control level, `panel`: actual panel level. Both normalized to 0 through 1 |
| `screen.ambient` | `on`: boolean indicating detected ambient display behavior |
| `device.power` | `charging`: boolean indicating external power connected |
| `device.network` | `up`: boolean for the default network |
| `device.volume` | No additional fields. Fires when the master volume or the media, assistant or intercom share changes. Read `getVolume` for each channel you need |
| `device.light` | `lux`: ambient light reading. `source`: `sensor` or `entity`, as in `getLightLevel`. Fires again with the new source's reading when the source changes |
| `device.key` | `key`: Android key name without the `KEYCODE_` prefix, such as `VOLUME_UP`. `code`: Android key code. `scanCode`: hardware scan code. `action`: `down` or `up`. `repeat`: repeat count while held. See [hardware keys](#hardware-keys) |
| `detection.motion` | No additional fields |
| `detection.face` | No additional fields |
| `detection.proximity` | `held`: false on approach, true while still near |
| `detection.person` | `held`: false on arrival, true while presence continues |
| `detection.presence` | `present`: boolean from the device person sensor. `people`: how many people are in view, or `null` when the sensor has no count (a Meta Portal with **Enable AI logging** off) |
| `voice.interaction` | `active`: boolean, `source`: `page`, `sendspin` or `command`. No speech or conversation content |
| `voice.state` | `state`: `idle`, `listening`, `processing` or `responding`. `companion`: true on a [companion screen](#companion-screens). `assistant`: `1` or `2` during an assistant turn, or null when idle or playing a passive announcement. See [Voice Satellite state](#voice-satellite-state) |
| `voice.overlay` | `overlay`: `hidden`, `full` or `docked`, as the voice overlay shows. See [Voice skins](voice-skins.md#when-to-draw) |
| `voice.level` | `level`: 0 to 1, the level the reactive bar follows. 0 while Reactive activity bar is off. No audio. See [Voice level](voice-skins.md#voice-level) |
| `voice.skin` | `selected`: true while the skin setting of the assistant on screen picks this plugin. See [Voice skins](voice-skins.md) |
| `voice.appearance` | `theme`, `background`, `textScale` and `reactive`. See [Appearance settings](voice-skins.md#appearance-settings) |
| `voice.profile` | The `getVoiceProfile` fields. Fires when Voice Satellite turns on or off or either assistant's provider, voice or wake word changes. See [Assistant profile](#assistant-profile) |
| `voice.text` | `command`, `answer`, `tools`, `streaming` and `announcement`. Requires `voice.text`. See [Conversation text](voice-skins.md#conversation-text) |
| `voice.speech` | `id`, `assistant`, `state` (`speaking`, `done`, `canceled` or `error`) and `error` on failure. Only delivered to the session that started `id`. Requires `voice.speak`. See [Speak with the assistant](#speak-with-the-assistant) |
| `intercom.state` | `state`, `kiosk` and `dnd`. See [Intercom state](#intercom-state) |
| `alarm.state` | The `getAlarmState` fields. Fires when one of them changes. See [Alarms](#alarms) |
| `timers.state` | The `getTimers` fields. Fires when a timer starts, changes, finishes or goes. See [Timers](#timers) |
| `dashboard.cards` | The `getCardState` fields. Fires when one of the counts changes. See [Know when the cards show](dashboard-cards.md#know-when-the-cards-show) |
| `cards.settings` | No additional fields. One of the plugin's native dashboard cards was added, removed or set to something else. Read `getCardSettings` for the current settings. See [Read what the cards are set to](dashboard-cards.md#read-what-the-cards-are-set-to) |
| `calendars.state` | The `getCalendars` fields. Fires when a calendar is added, removed or changed and when its chip hides or shows it on this kiosk. See [Calendars](#calendars) |
| `todo.state` | The `getTodoLists` fields. Fires when a to-do list is added, removed or changed, when it is hidden or shown on this kiosk and when its count of open items changes. See [To-do lists](#to-do-lists) |
| `user.state` | The `getActiveUser` fields. Fires when the active user profile on the kiosk changes. See [Active user](#active-user) |
| `update.state` | The `getUpdateState` fields. Fires when app or system update availability, `inProgress` or `rebootRequired` changes. See [Updates](#updates) |
| `player.state` | The `getNowPlaying` fields. Fires when the track, the state, the volume or the mute changes, or the position jumps. See [Now playing](#now-playing) |
| `player.queue` | `upNext`. Fires when the queue changes. Following it keeps the queue fetched. See [Now playing](#now-playing) |
| `wakeword.state` | `active`, `listening` and `muted`: booleans |
| `wakeword.detected` | `model` and `phrase`: wake-word identifiers. No captured audio |
| `stopword.detected` | No additional fields |
| `browser.state` | No additional fields. The main WebView URL or saved HA/Start URL changed. Read `getDashboardState` for the current snapshot |
| `camera.view` | `active`, `viewId`, `viewName` and `focusedCameraId` |
| `navigation.view` | `mode`, `view`, `type`, `id`, `dialog` and the `nowPlaying` fields, as `getNavigationView` reports them. Fires when another page or view comes up, the dashboard switches between a native dashboard and the WebView page, a native dashboard's more info dialog or popup opens or closes or Now Playing changes how it is drawn. See [Navigation view](#navigation-view) |
| `sendspin.player` | The `getSendspinPlayer` fields. Fires when the player turns on or off, connects or disconnects, starts or stops playing, or Music Assistant names its player |
| `audio.noise` | `available`, `dbfs` and `held`. Requires `noise`. See [Room noise level](#room-noise-level) |
| `vision.match` | The `getVisionMatch` fields. Fires when one of them changes. Requires `vision.match`. See [Who is at the kiosk](#who-is-at-the-kiosk) |
| `vision.arrival` | `event` (`arrived` or `left`) and `who`, the person as described under [People](#people). Requires `vision.match`. See [Who is at the kiosk](#who-is-at-the-kiosk) |
| `voice.match` | The `getVoiceMatch` fields. Fires when one of them changes. Requires `voice.match`. See [Who is talking](#who-is-talking) |

Events are passive observations. Motion, face, person, proximity and wake-word events only exist when the corresponding KS feature is already producing them. A subscription never starts a camera, opens a microphone or changes the screensaver policy. No general event-bus subscription is provided.

Delivery is best effort. KS coalesces repeated events of the same type over a 100 ms window, about 33 ms for `voice.level`, and keeps only the latest pending payload of each type while the plugin is busy. Do not use these events as an audit log or exact occurrence counter.

### Hardware keys

`device.key` reports the hardware keys that reach KS while it is in the foreground, such as volume, media, D-pad and remote buttons. A button without an Android key code can arrive as `UNKNOWN` with its `scanCode`. Printing and modifier keys are never reported, so typed text does not reach plugins. Keys the system handles before any app, such as power and home, are not reported either, and nothing arrives while another app is in front or the screen is off.

The event is a passive observation. KS still handles the key as usual, so a plugin that controls volume itself should be paired with **Disable volume buttons** in Kiosk mode. KS then stops the system volume change and the plugin still receives every press.

Key events are not coalesced. Each down, up and repeat arrives as its own event. Up to 16 presses are queued while the plugin is busy and later presses are dropped until it catches up.

```java
host.subscribe("device.key");

// In KioskPlugin.onEvent:
if (event.equals("ks.device.key") && "down".equals(payload.get("action"))) {
    host.status("Pressed " + payload.get("key"), false);
}
```

To let a press run any action the user picks under **Gestures**, declare a [gesture trigger](creating-plugins.md#gesture-triggers) and call `host.fireTrigger` from the press. No `host.control` is needed for that.

With `host.control`, a plugin can turn the presses into volume changes. Read the current level with `getVolume`, keep it up to date from `device.volume` and write the new one with `setVolume`:

```java
// level holds the last getVolume result for the assistant channel.
if ("VOLUME_UP".equals(payload.get("key"))) {
    Map<String, Object> arguments = new HashMap<>();
    arguments.put("channel", "assistant");
    arguments.put("percent", String.valueOf(Math.min(100, level + 10)));
    host.executeCommand("setVolume", arguments, (ok, data, error) -> {
        if (!ok) host.status(error, true);
    });
}
```

### Navigation view

`getNavigationView` and `navigation.view` report what the kiosk shows. `mode` is the navigation style, `classic` or `compass`. `view` is the topmost page or view:

| `view` | What is on screen |
| --- | --- |
| `dashboard` | The dashboard |
| `overlay_page` | An overlay page over the dashboard, such as a rotation page or one from `showOverlayPage` |
| `menu` | The Classic menu, or the Quick Controls view with Compass |
| `app_launcher` | The app launcher |
| `intercom` | Call a kiosk |
| `alarms` | The alarm list |
| `calendar` | The Calendar |
| `todo` | The To-do view |
| `music_library` | The Music Library |
| `now_playing` | Now Playing, as a view or in place of the screensaver |
| `camera` | A camera view. `id` is its ID, as `getCameraViews` lists it |
| `plugin_view` | A [plugin view](views.md). `id` is `<pluginId>/<viewKey>`, as `getPluginViews` lists it |

`id` is null for every view except `camera` and `plugin_view`. The screensaver is not a view: the view under it stays the one reported, and `screensaver.state` says when it comes and goes. A plugin's own overlays and windows are not reported either. Use it with [`LAYER_VIEWS`](overlays.md#layering) to keep a control on screen across pages, for example to mark the active item of a navigation bar.

`type` says which kind of dashboard is on screen while `view` is `dashboard`: `native` when a native dashboard is on screen (opened over the page or used as the start dashboard) and `webview` when the WebView dashboard page is on screen. It is null for every other view. Because `setContentInsets` pads only the WebView page, an overlay in `LAYER_VIEWS` along the top edge can check `type` and move aside when a native dashboard is up so it does not cover the dashboard's heading or close button. Kiosk Satellite releases up to 2026.12.40 leave `type` out.

`dialog` says what a native dashboard shows over its view while `view` is `dashboard`, and is null otherwise:

| `dialog` | What is on screen |
| --- | --- |
| `confirmation` | The question an action with [`confirmation`](dashboard-cards.md#actions) asks before it runs, over the view, a popup or a more info dialog. The dialog of an action with [`input`](dashboard-cards.md#ask-for-a-text-a-date-or-a-time) is reported the same way |
| `more_info` | An entity's more info dialog, opened from a card or from a popup |
| `popup` | A Popup card's sheet |
| null | Neither |

Use it to hide a control while one is up, such as a navigation bar in `LAYER_VIEWS`, which draws over them. An overlay in `LAYER_DASHBOARD` sits under them and needs no change. A more info dialog or popup opened on the Native Dashboard screensaver is reported too, with the screensaver over the view as usual. Kiosk Satellite releases before 2026.12.8 leave `dialog` out, and those before 2026.12.10 never report `confirmation`.

The `nowPlaying` fields say how Now Playing is drawn while `view` is `now_playing`, and are null for every other view:

| Field | What it says |
| --- | --- |
| `nowPlayingLayout` | The layout on screen: `vertical`, `horizontal` or `art_only`. Art only shows as `vertical` while lyrics or the queue show, and the player is always `vertical` beside the screensaver |
| `nowPlayingPanel` | What fills the space beside or under the cover: `lyrics`, `queue` or null for neither |
| `nowPlayingSide` | Where the player is when it shares the screen with the screensaver: `right` on a landscape screen, `bottom` on a portrait one, null when it fills the screen |
| `nowPlayingControls` | Whether the player has its transport along the bottom. With `art_only` the transport shows only for a few seconds after a touch |

`nowPlayingPanel` follows what is on screen, not the settings. It is `lyrics` only while the lyrics show. It is null when **Show lyrics** is on and the track has no lyrics, when **Enable lyrics** is off and when **Hide lyrics** takes them off the shared player. While the queue is open in their place it is `queue`. Use it to make room for the panel, for example to shrink a clock drawn over Now Playing while the lyrics show. All four fields are null for a moment when Now Playing comes up, until it is drawn, and `navigation.view` fires again with them. Kiosk Satellite releases up to 2026.12.15 leave them out.

### Voice Satellite state

`voice.state` follows this kiosk's own Voice Satellite turns, the same value as the **Voice Satellite** sensor on its ESPHome device. Use it to drive an LED ring or any other indicator without asking the user to pick an entity.

| State | Meaning |
| --- | --- |
| `idle` | No turn in progress |
| `listening` | The microphone is capturing the request |
| `processing` | The request is with the assistant |
| `responding` | The answer or an announcement is playing |

It covers realtime conversations too. A realtime conversation runs no Assist pipeline, so Home Assistant's `assist_satellite` entity stays at `idle` through it while `voice.state` moves through listening and responding as the conversation goes. Following `voice.state` also needs no Home Assistant connection and does not break when the device or its entities are renamed.

The state comes from the native Voice Satellite runtime. While it is off, `getVoiceState` returns `enabled: false` with `state: "idle"` and no events arrive, except on a [companion screen](#companion-screens). The event only fires on changes, so read `getVoiceState` once after subscribing. A change can arrive before the read returns, so let an event win over an older read. No speech, transcript or answer text is included. A plugin that declares `voice.text` can read the words with [`getVoiceText`](voice-skins.md#conversation-text).

```java
host.subscribe("voice.state");
host.executeCommand("getVoiceState", Collections.emptyMap(), (ok, data, error) -> {
    if (ok) showState((String) ((Map<?, ?>) data).get("state"));
});

// In KioskPlugin.onEvent:
if (event.equals("ks.voice.state")) showState((String) payload.get("state"));
```

Older KS versions reject the `voice.state` subscription with `IllegalArgumentException`. See [VoiceDemo.java](../src/example/hello/VoiceDemo.java) for a complete example that handles both.

#### Companion screens

A companion screen shows the voice turns of another kiosk and runs no Voice Satellite of its own. `getVoiceState` and `voice.state` have `companion: true` there, and `state` follows the turn it shows. `enabled` stays false because the kiosk doesn't listen. Don't treat `enabled: false` as "no turns" without checking `companion` first:

```java
boolean companion = Boolean.TRUE.equals(state.get("companion"));
boolean off = !companion && !Boolean.TRUE.equals(state.get("enabled"));
```

On a companion screen `voice.state` differs from the **Voice Satellite** sensor on the ESPHome device, which only follows the kiosk's own turns.

Kiosk Satellite releases up to 2026.12.32 leave out `companion`. On a companion screen they return `state: "idle"` and send no `voice.state` events. Releases up to 2026.12.40 leave out `assistant`.

### Assistant profile

`getVoiceProfile` and `voice.profile` report how **Assistant 1** and **Assistant 2** are configured on this kiosk without exposing API keys, tokens, custom endpoints or system instructions. Use them when a plugin needs to match the configured voice or react to which wake word belongs to each assistant slot.

```json
{
  "enabled": true,
  "assistants": [
    {
      "slot": 1,
      "provider": "gemini",
      "family": "gemini",
      "voice": "Puck",
      "wakeWord": {"model": "ok_nabu", "phrase": "Okay Nabu"}
    },
    {
      "slot": 2,
      "provider": "assist",
      "family": null,
      "voice": null,
      "wakeWord": null
    }
  ]
}
```

| Field | Value |
| --- | --- |
| `enabled` | True while the native Voice Satellite runtime is enabled on this kiosk |
| `assistants` | Two entries, for `slot` `1` and `2` |
| `provider` | `assist`, `openai`, `xai`, `gemini` or `vercel`. An unvalidated realtime provider falls back to `assist` |
| `family` | The upstream model family for a realtime slot (`openai`, `xai`, `gemini` or `elevenlabs`), including models routed through Vercel AI Gateway, or null when `provider` is `assist` |
| `voice` | The effective realtime voice identifier (such as `Puck`, `marin`, `eve` or `brian`), or null when `provider` is `assist` |
| `wakeWord` | `{model, phrase}` for the wake word assigned to that slot, or null when none is active for it |

### Speak with the assistant

A plugin that declares `voice.speak` can speak short announcements and spoken guidance in the kiosk's configured assistant voice on both display kiosks and headless Echo Dot devices. Speech plays at the **Assistant** volume, ducks local music, feeds Kiosk Satellite's echo canceller and arms the stop word when **Stop word** is enabled. `voice.speak` works on its own without `host.read` or `host.control`.

Because connecting a realtime voice model and playing several sentences can take longer than the eight-second command timeout, `speak` returns `{id, assistant}` as soon as the request is accepted and reports progress through `voice.speech`. `voice.speech` events are ordered, never coalesced and delivered only to the plugin session that started the utterance.

```java
host.subscribe("voice.speech");

Map<String, Object> args = new LinkedHashMap<>();
args.put("text", "Paper waste collection is tomorrow.");
args.put("assistant", "1");
host.executeCommand("speak", args, (ok, data, error) -> {
    if (ok) activeSpeechId = (String) ((Map<?, ?>) data).get("id");
});

// In KioskPlugin.onEvent:
if (event.equals("ks.voice.speech")) {
    String id = (String) payload.get("id");
    String state = (String) payload.get("state");
    // "speaking", "done", "canceled" or "error" (with payload.get("error"))
}
```

Pass `assistant: "2"` to speak with **Assistant 2** instead of **Assistant 1**. By default speech is audio-only so spoken guidance never covers an open plugin view or wakes a dark display. Pass `chime: true` to play the announcement chime first and `overlay: true` to wake the screen and show the announcement overlay on display devices.

Call `cancelSpeech` with `{"id": activeSpeechId}` (or `{}` to cancel whatever utterance this session has running) to stop playback early. Playback also cancels automatically if the plugin session stops, someone says the stop word or a wake word, or an alarm or intercom call starts. `speak` fails right away with `Voice Satellite is off`, `voice is busy`, `an alarm is ringing`, `in a call`, `Home Assistant is not configured` or `speech rate limit exceeded` (more than 12 utterances per minute from one plugin).

Kiosk Satellite releases up to 2026.12.40 reject manifests that declare `voice.speak`. Set `minAppVersion` to `2026.12.41` or newer when submitting to Community Plugins.

### Clock Night mode

`getScreensaverAppearance` and `screensaver.appearance` tell an overlay when the Clock screensaver switches to its Night mode colors, so the overlay can switch with it. Kiosk Satellite makes the call from the room's light, the Night mode settings and the last decision, so a plugin never has to repeat that logic from `device.light`.

| Field | Value |
| --- | --- |
| `view` | The screensaver view on screen, as `screensaver.view` reports it, or null |
| `night` | True while the Clock screensaver shows its Night mode colors. Always false on any other view, under a Now Playing player that fills the screen or while no screensaver shows. A Clock screensaver in a shared layout keeps its Night mode |
| `nowPlaying` | True while the Now Playing player is on screen, including a paused player and a shared layout. False while music plays with no player on screen. `view` keeps naming the screensaver view under the player. Older Kiosk Satellite versions leave this field out |
| `nowPlayingShared` | True while the player shares the screen and the screensaver view stays in sight beside it. False while the player fills the screen or `nowPlaying` is false. A shared layout can take a moment to report after the player opens and can end on a rotation, so follow the event. Older Kiosk Satellite versions leave this field out |
| `textColor` | The **Night color** of the clock and its widgets, as an opaque ARGB number. Null while `night` is false |
| `backgroundColor` | The **Night background** behind the clock, as ARGB. A background photo stays on top of it unless **Hide background photo** is on. Null while `night` is false |
| `cardColor` | The **Night card color** of the flip cards, as ARGB. Null unless `night` is true and the Flip style is picked |
| `widgetsHidden` | True while `night` is true and **Hide widgets and At a Glance** clears the face |

Colors arrive as numbers. Read them with `((Number) payload.get("textColor")).intValue()`. Subscribe first and then read the current state:

```java
host.subscribe("screensaver.appearance");
host.executeCommand("getScreensaverAppearance", Collections.emptyMap(), (ok, data, error) -> {
    if (ok) applyAppearance((Map<?, ?>) data);
});

@Override
public void onEvent(String event, Map<String, Object> payload) {
    if (event.equals("ks.screensaver.appearance")) applyAppearance(payload);
}

private void applyAppearance(Map<?, ?> appearance) {
    if (Boolean.TRUE.equals(appearance.get("night"))) {
        tint(((Number) appearance.get("textColor")).intValue());
    } else {
        tint(theme.color("onSurface"));
    }
}
```

Older Kiosk Satellite releases do not have this command. Check `getHostApi` before relying on it.

Night mode belongs to the Clock screensaver. A plugin screensaver can give the widgets over itself a color of its own with `setScreensaverTint`. See [Tint the widgets](screensavers.md#tint-the-widgets).

### Intercom state

`intercom.state` follows this kiosk's intercom, the same values as the **Intercom**, **Intercom kiosk** and **Intercom do not disturb** entities on its ESPHome device. Use it for a call light or a ring indicator.

| State | Meaning |
| --- | --- |
| `idle` | No call |
| `calling` | This kiosk is ringing another kiosk |
| `ringing` | Another kiosk is ringing this one |
| `in_call` | A call is live |
| `broadcasting` | This kiosk is announcing to every kiosk |
| `listening` | Another kiosk's announcement is playing here |
| `ended` | A call or announcement just ended. Holds for a few seconds before `idle` |
| `missed` | A call nobody answered. Holds for a minute before `idle` |

`kiosk` is the other kiosk's name during a call and the caller's through `missed`, else an empty string. `dnd` is true while Do not disturb holds, from the answer mode or Lockdown Mode.

The event fires only when one of the three values changes. While the intercom is off, `getIntercomState` returns `enabled: false` and no events arrive. Read `getIntercomState` once after subscribing and let an event win over an older read, the same as [Voice Satellite state](#voice-satellite-state). No audio, call IDs or kiosk addresses are included. Older KS versions reject the subscription with `IllegalArgumentException`. See [IntercomDemo.java](../src/example/hello/IntercomDemo.java).

### Alarms

`alarm.state` follows this kiosk's own alarms, the ones in **Settings > Alarms**. It works without Home Assistant. Use it with the alarm controls to turn the whole screen or a hardware key into Snooze and Stop. A native screensaver can show the ringing alarm itself. See [Show alarms](screensavers.md#show-alarms).

| Field | Meaning |
| --- | --- |
| `phase` | `idle`, `sunrise`, `ringing` or `snoozed` |
| `label` | The ringing, snoozed or sunrise alarm's name. Empty when it has none or nothing is going |
| `at` | The ring time the phase is about, as an ISO 8601 UTC string. Null while idle. It stays the same through every snooze of a ring, so a plugin can count snoozes per ring |
| `snoozedUntil` | When a snoozed alarm rings again. Null unless `phase` is `snoozed` |
| `next` | The next ring of any alarm, snoozes included. Null when no alarm is set |

A ring goes from `ringing` to `snoozed` and back as often as it is snoozed, and to `idle` when someone stops it or **Silence after** ends it. A sunrise alarm starts at `sunrise`. The event fires only when a field changes, not on every edit to the list. The alarm list, times and days stay private. Read `getAlarmState` once after subscribing and let an event win over an older read, the same as [Voice Satellite state](#voice-satellite-state).

`snoozeAlarm` only works on a ringing alarm, so a sunrise has nothing to snooze. A plugin that turns a tap or a key into Snooze can call `endAlarmSunrise` while `phase` is `sunrise`. It does what a touch on a Clock screensaver with **Let alarms take over** does: the glow ends and the alarm still rings at its time. Snooze then works on the ring as usual. Kiosk Satellite 2026.12.15 and earlier reject `endAlarmSunrise` with `ok=false`.

`sayAlarm` speaks through Home Assistant with the engine, language and voice under **Settings > Alarms > Text to Speech**, at the **Alarm volume**, so a confirmation sounds like the alarm's own phrase. Pass `percent` as text from `5` to `100`, the same as `setVolume`, to say it quieter. It never plays louder than the **Alarm volume**, so `percent` above it plays at the Alarm volume. KS 2026.11.30 refuses `percent` with `Invalid host command arguments`. KS keeps each text it has spoken, so saying the same words again plays at once. It works during a sunrise or a snooze and for 30 seconds after an alarm stops, so "Alarm off" still plays after `stopAlarm`. It fails with `an alarm is ringing` while one rings, because the tone would cover the words, and with `no alarm is going` outside an alarm. A slow Home Assistant can take longer than the eight second command timeout. The words then still play once they arrive.

```java
host.executeCommand("snoozeAlarm", Collections.emptyMap(), (ok, data, error) -> {
    if (ok) host.executeCommand("sayAlarm", Collections.singletonMap("text", "Snooze 1, 10 minutes"),
        (said, none, why) -> { if (!said) host.log("Not said: " + why); });
});
```

The controls need `host.control` and the read and the event need `host.read`. Older KS versions reject the subscription with `IllegalArgumentException` and the controls with `ok=false`. See [AlarmDemo.java](../src/example/hello/AlarmDemo.java).

### Timers

`timers.state` follows every timer this kiosk shows: its own Voice Satellite timers and the ones other kiosks share with it under **Settings > Timers**. Shared timers are sent from kiosk to kiosk, so Home Assistant does not list them for this kiosk. Use the event with the timer controls to draw timers on an overlay or a screensaver and to pause, change or stop them from there.

| Field | Meaning |
| --- | --- |
| `canStart` | True when `startTimer` can start a timer: timers are on and native Voice Satellite runs on this kiosk |
| `now` | The kiosk's clock when the reply or event was made, in epoch milliseconds |
| `timers` | The timers, the ringing ones first |

Each timer has these fields:

| Field | Meaning |
| --- | --- |
| `id` | The ID `controlTimer` and `setTimerRemaining` take. A shared timer has its own ID on each kiosk that shows it |
| `name` | The timer's name. Empty when it has none |
| `remaining` | Seconds left when the reply or event was made. 0 while it rings |
| `duration` | The timer's full length in seconds, for a progress ring. A change of the time left starts it over at the new time. 0 while it rings |
| `active` | True while it runs. False while it is paused or rings |
| `finished` | True while it rings |
| `origin` | The name of the kiosk that shares it. Empty for this kiosk's own |
| `canEdit` | True when `setTimerRemaining` can change it |
| `endsAt` | When it ends, in epoch milliseconds on this kiosk's clock. Null while it is paused or rings |

`timers.state` carries the same fields. It fires when a timer starts, is paused, resumed, changed or cancelled, when it finishes, when its ring is dismissed and when another kiosk shares or removes one. It does not fire while a timer only runs down, so count down from `endsAt`. Numbers arrive as `Number`. Read `now` and `endsAt` with `longValue()`. Read `getTimers` once after subscribing and let an event win over an older read, the same as [Voice Satellite state](#voice-satellite-state).

```java
host.subscribe("timers.state");
host.executeCommand("getTimers", Collections.emptyMap(), (ok, data, error) -> {
    if (ok) draw((Map<?, ?>) data);
});

Map<String, Object> tea = new HashMap<>();
tea.put("seconds", "240");
tea.put("name", "Tea");
host.executeCommand("startTimer", tea, (ok, data, error) -> {
    if (!ok) host.log("Not started: " + error);
});
```

Command arguments are booleans and strings, so `seconds` is text from `1` to `86399`, the same way `setVolume` takes its `percent`. Anything else fails with `Invalid host command arguments`.

`startTimer` starts the timer through Home Assistant and succeeds once Home Assistant has started it. The timer then arrives with the next `timers.state`. It fails with `Voice Satellite is off` while `canStart` is false. A slow Home Assistant can take longer than the eight second command timeout. The timer then still starts. Home Assistant cannot rename a timer, so the name is set here or not at all. The new timer is shared with the kiosks under **Share with** like any other.

`controlTimer` and `setTimerRemaining` succeed as soon as the change is sent. The new state comes with the next `timers.state`. A shared timer is changed on the kiosk that owns it. `controlTimer` fails with `no such timer` for an ID the kiosk does not show. Any action on a ringing timer stops its ring, and `dismiss` does nothing to a timer that is not ringing. `setTimerRemaining` fails with `this timer cannot be changed` for a timer without `canEdit`.

The controls need `host.control` and the read and the event need `host.read`. Needs Kiosk Satellite 2026.12.11 or later. Older versions reject the subscription with `IllegalArgumentException` and the commands with `ok=false`. See [TimerDemo.java](../src/example/hello/TimerDemo.java).

Entity-specific events use `ha.entity.<entity_id>` with `host.read` and arrive as `ks.ha.entity.<entity_id>`. They include an initial state, live updates and connection status. See the [Home Assistant guide](home-assistant.md) for payloads, limits and subscription cleanup.

### Calendars

`getCalendars` reads the calendars under **Settings > Calendar**, so a plugin can draw an event in the color its calendar has on the kiosk. Calendars turned off there are left out. The events come from Home Assistant. Call `calendar.get_events` with `return_response` through [`host.haCall`](home-assistant.md#call-services-and-other-commands) for the calendars and days the plugin needs. Card templates read the same list as [`calendars`](dashboard-cards.md#the-kiosks-calendars).

| Field | Meaning |
| --- | --- |
| `calendars` | The calendars in the order **Settings > Calendar** lists them |

Each calendar has these fields:

| Field | Meaning |
| --- | --- |
| `entity` | The calendar's entity ID, such as `calendar.sam` |
| `name` | The name on its chip |
| `color` | Its color as `#rrggbb` |
| `person` | The person entity it belongs to, such as `person.sam`, or null |
| `hidden` | True while its chip hides it on this kiosk. The Calendar view and the Up next widget leave it out until the chip is tapped again |

`calendars.state` carries the same fields. It fires when a calendar is added, removed, turned off or changed and when a chip hides or shows one on this kiosk. It does not fire when the events change. Read `getCalendars` once after subscribing and let an event win over an older read, the same as [Voice Satellite state](#voice-satellite-state).

```java
host.subscribe("calendars.state");
host.executeCommand("getCalendars", Collections.emptyMap(), (ok, data, error) -> {
    if (ok) colors((Map<?, ?>) data);
});
```

The read and the event need `host.read`. Needs a Kiosk Satellite release after 2026.12.16. Older versions reject the subscription with `IllegalArgumentException` and the read with `ok=false`.

### To-do lists

`getTodoLists` reads Home Assistant's to-do lists as **Settings > To-do** names, colors and orders them, so a plugin can draw a list the way the To-do view does. Lists turned off there are left out. The items come from Home Assistant. Call `todo.get_items` with `return_response` through [`host.haCall`](home-assistant.md#call-services-and-other-commands), or follow a list's items with `todo/item/subscribe` through a [subscription](home-assistant.md#subscribe-to-triggers-events-and-templates). Card templates read the same lists as [`todo_lists`](dashboard-cards.md#the-kiosks-to-do-lists).

| Field | Meaning |
| --- | --- |
| `lists` | The lists in the order **Settings > To-do** lists them |

Each list has these fields:

| Field | Meaning |
| --- | --- |
| `entity` | The list's entity ID, such as `todo.groceries` |
| `name` | The name the To-do view shows: the one set in Settings, or Home Assistant's |
| `color` | Its color as `#rrggbb` |
| `icon` | Its icon, such as `mdi:cart-outline`. A list with no icon of its own has `mdi:format-list-checks` |
| `person` | The person entity it belongs to, such as `person.sam`, or null |
| `hidden` | True while **Hide on this kiosk** is on for it. The To-do view and the To-do card leave it out |
| `open` | How many of its items are not completed, or null when Home Assistant gives no count |

`todo.state` carries the same fields. It fires when a list is added, removed, turned off or changed, when it is hidden or shown on this kiosk and when its count of open items changes. It does not fire for a change to an item that leaves the count as it was, such as a new name or due date. The lists follow Home Assistant while the plugin is subscribed. Read `getTodoLists` once after subscribing and let an event win over an older read, the same as [Voice Satellite state](#voice-satellite-state).

```java
host.subscribe("todo.state");
host.executeCommand("getTodoLists", Collections.emptyMap(), (ok, data, error) -> {
    if (ok) lists((Map<?, ?>) data);
});
```

`getTodoLists` asks Home Assistant on each call, so the answer can take a few seconds while Home Assistant is slow or unreachable. It then has the lists the kiosk read last, which is none on a kiosk that has not reached Home Assistant yet.

The read and the event need `host.read`. Needs a Kiosk Satellite release after 2026.12.21. Older versions reject the subscription with `IllegalArgumentException` and the read with `ok=false`.

### Active user

`getActiveUser` reads the user profile and role currently active on the kiosk under **Settings > Users & Roles**. Fresh installs and upgrades start with a seeded **Admin** profile active by default, while **Guest** is active when selected, after the idle return timeout on a kiosk whose default profile is **Guest** or while Kiosk Mode is locked on **Guest**. PINs and personal tokens are never included.

| Field | Meaning |
| --- | --- |
| `id` | The user's ID on the kiosk, or `guest` while **Guest** is active |
| `name` | The user's display name |
| `isGuest` | True while **Guest** is active |
| `color` | The user's accent color as `R,G,B`, such as `107,114,128` |
| `personEntity` | Their Home Assistant person entity, such as `person.sam`, or empty |
| `role` | `{id, name, permissions}`: the active user's role and its boolean permission flags (`admin`, `switchProfiles`, `unlockLockdown`, `dashboards`, `media`, `alarmsTimers`, `calendarTodo`, `cameras`, `intercom`, `apps`, `controls` and `gesturesGlance`) |

`user.state` carries the same fields whenever the active profile changes, whether switched on screen, by Vision Match or Voice Match, from Home Assistant or on the idle timeout. Read `getActiveUser` once after subscribing and let an event win over an older read.

```java
host.subscribe("user.state");
host.executeCommand("getActiveUser", Collections.emptyMap(), (ok, data, error) -> {
    if (ok) activeUser((Map<?, ?>) data);
});
```

When a user has **Keep personal calendar and to-do list private** turned on under **Settings > Users & Roles**, `getCalendars`, `calendars.state`, `getTodoLists` and `todo.state` leave their personal calendar and to-do list out while another profile or **Guest** is active.

The read and the event need `host.read`. Needs a Kiosk Satellite release after 2026.12.27. Older versions reject the subscription with `IllegalArgumentException` and the read with `ok=false`.

### Updates

`getUpdateState` reads the cached Kiosk Satellite app update and system image update state without starting a check or exposing local file paths, custom mirror URLs or release notes. It reflects the kiosk's own scheduled checks (including custom offline update repositories) and the ROM updater on Kiosk Satellite Edition Echo images and custom ROMs.

```json
{
  "available": true,
  "app": {
    "currentVersion": "2026.12.44",
    "availableVersion": "2026.12.45",
    "available": true,
    "inProgress": false
  },
  "system": {
    "supported": true,
    "title": "LineageOS 18.1 Kiosk Satellite Edition for Echo Show 8 (2nd gen)",
    "currentVersion": "2026.10.4",
    "availableVersion": null,
    "manualVersion": null,
    "available": false,
    "inProgress": false,
    "rebootRequired": false
  }
}
```

| Field | Meaning |
| --- | --- |
| `available` | True when an app update, a system update or a pending seamless system reboot is waiting (`app.available \|\| system.available \|\| system.rebootRequired`) |
| `app.currentVersion` | Installed Kiosk Satellite release, such as `2026.12.44`, or null |
| `app.availableVersion` | Newer Kiosk Satellite release found by the last check, or null when up to date |
| `app.available` | True when `app.availableVersion` is non-null |
| `app.inProgress` | True while an app update is downloading or being handed to the installer |
| `system.supported` | True on devices whose system image provides a ROM updater, such as Kiosk Satellite Edition Echo images and custom ROMs implementing `IRomUpdateService` |
| `system.title` | Display name of the system image when `system.supported` is true, else null |
| `system.currentVersion` | Installed system image release when `system.supported` is true, else null |
| `system.availableVersion` | Newer over-the-air system image release when `system.supported` is true, else null |
| `system.manualVersion` | Newer successor image release that must be installed by hand when no over-the-air update is available or running, else null |
| `system.available` | True when `system.availableVersion` or `system.manualVersion` is non-null |
| `system.inProgress` | True while a system update is downloading, verifying or installing |
| `system.rebootRequired` | True when a seamless A/B system update finished writing the inactive slot and waits for a reboot |

`update.state` carries the same fields whenever any of them changes, such as when a check finds a release, a download starts or ends or a seamless system update reaches `rebootRequired`. Mid-download progress ticks do not fire extra events. Read `getUpdateState` once after subscribing and let an event win over an older read.

```java
host.subscribe("update.state");
host.executeCommand("getUpdateState", Collections.emptyMap(), (ok, data, error) -> {
    if (ok) updateState((Map<?, ?>) data);
});
```

Plugins cannot trigger update checks, start installations or open update screens. The read and the event need `host.read`. Needs a Kiosk Satellite release after 2026.12.44. Older versions reject the subscription with `IllegalArgumentException` and the read with `ok=false`.

### Now playing

`getNowPlaying`, `getPlayerQueue` and `getPlayerArtwork` read the player Now Playing shows: the one picked under **Settings > Media Player > Player**, whether it is this kiosk's own Sendspin player, a Music Assistant player it follows, a Sonos, a Home Assistant speaker, AirPlay or a plugin's player. They are what the Now Playing view and the Mini media player card show, so a plugin needs no `ma` capability and no player ID to follow them. Card templates read the same through [`player`](dashboard-cards.md#the-kiosks-player).

| Field | Meaning |
| --- | --- |
| `active` | True while a track is loaded, playing or paused |
| `playing` | True while it plays |
| `title`, `artist`, `album` | The track, or null |
| `artwork` | True when the track has artwork. Read it with `getPlayerArtwork` |
| `positionMs`, `durationMs` | Where the track is and its length, or null. `positionMs` is where it was when the reply or event was made, the event's `time`. Move it on yourself while `playing` |
| `volume` | 0 to 100, or null when the player takes no volume |
| `muted` | True while it is muted |
| `playerName` | The speaker it plays on, such as `Living Room`, or null while nothing plays |
| `commands` | What the player takes, such as `play`, `pause`, `next`, `previous` and `volume`. Empty when it does not say |

`player.state` carries the same fields. It fires when one of them changes, except for the position moving on with the time: a seek, a skip or a pause does fire it. Read `getNowPlaying` once after subscribing and let an event win over an older read, the same as [Voice Satellite state](#voice-satellite-state).

`getPlayerQueue` lists the queue from the playing item on, the way Now Playing lists what is next, for players that have one: Music Assistant, Sonos, AirPlay and plugin players. `available` is false for a player without a queue, such as a Home Assistant speaker, and `items` is then empty. `upNext` counts the items after the playing one. Each item has:

| Field | Meaning |
| --- | --- |
| `id` | The item for `playQueueItem` and `getPlayerArtwork` |
| `title`, `artist` | The track. `artist` can be null |
| `durationMs` | Its length, or null |
| `current` | True for the playing item, the first one |
| `artwork` | True when the item has artwork |

KS fetches the queue only while something needs it. Subscribe to `player.queue` to keep it fetched: each event then means the queue changed, and `getPlayerQueue` answers at once with the new one. Without the subscription `getPlayerQueue` fetches it each time, which takes as long as the player takes to answer.

`getPlayerArtwork` returns `data`, the image file's bytes in base64, as the player serves it. It fails when there is no artwork. Read it once per track or item: an image can be up to 2 MB. KS never hands out the artwork's address, which can carry a Home Assistant access token.

```java
host.subscribe("player.state");
host.subscribe("player.queue");
host.executeCommand("getPlayerQueue", Collections.emptyMap(), (ok, data, error) -> {
    if (!ok) return;
    List<?> items = (List<?>) ((Map<?, ?>) data).get("items");
    // The next three, after the playing one.
    List<Object> next = new ArrayList<>();
    for (int i = 1; i < items.size() && i <= 3; i++) next.add(((Map<?, ?>) items.get(i)).get("title"));
    host.publishCardData("next", Collections.singletonMap("titles", next));
});
```

The reads and events need `host.read`, and `playQueueItem`, `setPlayerVolume` and `setPlayerMuted` need `host.control`. Kiosk Satellite releases before 2026.12.8 refuse them: the commands with `ok=false` and the subscriptions with `IllegalArgumentException`.

### Room noise level

`getNoiseLevel` and `audio.noise` report how loud the room is as one number, so a plugin can lower answers and chimes in a silent house and raise them over the TV with `setVolume`. They need the `noise` capability on top of `host.read`, which tells users the plugin reads the room. The same level feeds the kiosk's **Ambient noise** sensor in Home Assistant.

| Field | Meaning |
| --- | --- |
| `available` | False while wake word detection is not listening or the satellite is muted. `dbfs` is null then |
| `dbfs` | Mean level over 5 seconds as a whole number in dBFS, where 0 is the loudest the microphone records. Null until the first 5 seconds are measured |
| `held` | True while a voice turn, announcement, timer, alarm, media playback or intercom call runs. Also true right after the kiosk played a sound of its own. `dbfs` keeps its last value then |
| `updated` | ISO 8601 UTC time of the latest measurement. `getNoiseLevel` only |

`getNoiseLevel` returns the latest 5 second reading. `audio.noise` fires when the level moves by 2 dB or more and when `held` or `available` changes. The level comes from the capture the wake word engine already has open, so subscribing never opens the microphone. No audio, spectrum or speech detection is exposed. The reading is relative to the microphone and its gain, not a calibrated sound level, so let users set thresholds for their room.

### People

`vision.match` and `voice.match` describe a person the same way:

| Field | Meaning |
| --- | --- |
| `id` | Their id in Ground Control. It stays the same when the person is renamed, so use it to tell people apart. Null for a voice nobody enrolled |
| `name` | Their name in Ground Control. Empty for a voice nobody enrolled |
| `color` | Their color in Ground Control as `#RRGGBB` or null |
| `person` | Their Home Assistant person, such as `person.ana`, set on Ground Control's People page. Empty when none is set |
| `personName` | That person's name in Home Assistant. Empty when none is set or Home Assistant can't be reached |
| `user` | The id of the Home Assistant user that person belongs to. Null when the person has no user |
| `score` | How close the face or voice was to theirs when it was recognized, from 0 to 1 or null |

Use `person` or `user` to act on someone in Home Assistant. A photo or a recording of an enrolled person can be recognized as them, so never use these fields to unlock doors or disarm an alarm. See [Face Recognition Is Not Security](https://github.com/jxlarrea/kiosk-satellite/blob/main/docs/vision-match.md#face-recognition-is-not-security).

### Who is at the kiosk

`getVisionMatch`, `vision.match` and `vision.arrival` report who Kiosk Satellite's [Face Recognition](https://github.com/jxlarrea/kiosk-satellite/blob/main/docs/vision-match.md#face-recognition) sees at the kiosk. They need the `vision.match` capability on top of `host.read`, which tells users the plugin learns who is in front of the kiosk. Face Recognition runs on Ground Control, so the kiosk needs Ground Control with Vision Match and Face Recognition on.

| Field | Meaning |
| --- | --- |
| `enabled` | True while Face Recognition is on. Everything else is empty or null while it is off |
| `atKiosk` | The person at the kiosk, as described under [People](#people). Null when nobody known is in view. The same person the kiosk's **Face** sensor shows |
| `people` | Everyone recognized in view, the person at the kiosk first, at most 8. The same people the **People in view** sensor lists |
| `present` | True while someone is in front of the kiosk, looking at it or not. Null while **Presence sensors** is off |
| `looking` | True while a face looks at the screen. Null while **Presence sensors** is off |

Only faces looking at the kiosk are recognized, so `atKiosk` also means that person is looking at the screen. It clears 3 seconds after their face leaves. When two people stand at the kiosk, the person at the kiosk changes only after the other one scores higher two checks in a row or the first one leaves. A `score` is the one Ground Control gave when it recognized the face and doesn't change while the person stays in view.

`vision.match` fires when any field changes, including when Home Assistant's answer for a person arrives after the face was recognized. `vision.arrival` fires as `{event, who, time}` once when someone recognized arrives at the kiosk (`event` is `arrived`) and once when they leave (`left`), on the same rule as the kiosk's `esphome.kiosk_satellite_face` event in Home Assistant. An arrival fires again for the same person only after they have been out of view for a minute, which is also when `left` fires. Arrivals are never merged. Each one reaches the plugin.

Subscribing never turns on the camera or sends more frames to Ground Control. No frames or face pictures are exposed.

To start a voice turn when someone is looking at the kiosk, call `openKioskLink` with `ks://voice` from a plugin that also declares `host.control`.

### Who is talking

`getVoiceMatch` and `voice.match` report who Kiosk Satellite's [Voice Match](https://github.com/jxlarrea/kiosk-satellite/blob/main/docs/voice-match.md) recognized in the kiosk's voice commands. They need the `voice.match` capability on top of `host.read`, which tells users the plugin learns who is talking. Voice Match runs on Ground Control, so the kiosk needs Ground Control with Voice Match on.

| Field | Meaning |
| --- | --- |
| `enabled` | True while Voice Match is on and Ground Control is connected. `state` is `none` and `speaker` null while it is false |
| `show` | True while **Show who is talking** and **Show speaker name** are on. The built-in skins show the speaker's name only then. See [Who is talking](voice-skins.md#who-is-talking) |
| `showPicture` | True while **Show who is talking** and **Show speaker profile picture** are on. The built-in skins show the speaker's picture only then |
| `state` | `none` before the first voice command and after one where nobody was recognized, `matching` while a command waits for its voice to be recognized, `recognized` for an enrolled voice and `unknown` for a voice nobody enrolled |
| `speaker` | Who is talking, as described under [People](#people), with `by` and `picture` added. `color` and `person` come from their profile under **Users & Roles** when one is linked. Null while `state` is `none` or `matching` |
| `speaker.by` | How the voice was recognized: `voice` by the voice alone, `wake_word` by the wake word, `only_person` because only one person is enrolled or `face` because Face Recognition saw them at the kiosk. Null for a voice nobody enrolled |
| `speaker.picture` | True when their Home Assistant person has a picture, for `getSpeakerPicture` |

A voice command starts as `matching`. The voice is usually recognized while the user is still talking, so the speaker often arrives before the command is done and sometimes after it. A voice nobody enrolled comes as `unknown` with only a `score`. The speaker stays after the command ends until the next one starts, like the kiosk's **Speaker** sensor. A command that ends with nobody recognized goes back to `none`.

`getSpeakerPicture` takes no arguments and returns the picture of the last recognized speaker, the one their Home Assistant person has. `data` is the image as Home Assistant sends it, usually a square PNG or JPEG of 512 pixels, at most 2 MB. `id` is the speaker's id, so a picture that arrives after the next command started can be told apart. It fails when nobody is recognized and when `speaker.picture` is false. Draw the first letter of their name on their color then, as the built-in skins do. The picture is read from Home Assistant on each call, so keep it by `id` instead of asking again for each frame.

`voice.match` fires when any field changes, including when the user changes **Show who is talking** or one of the two settings under **Voice Satellite > Appearance > Ground Control Voice Match**. `picture` can turn true shortly after the speaker is recognized, once Home Assistant has answered.

Kiosk Satellite releases up to 2026.12.31 have no `getSpeakerPicture` and leave out `showPicture` and `speaker.picture`. There, `show` follows only **Show who is talking**, and `color` and `person` are always Ground Control's.

Kiosk Satellite releases up to 2026.12.19 refuse a manifest that declares `vision.match` or `voice.match`, so set `minAppVersion` to 2026.12.20 or later. Community Plugins refuses a submission that declares either one with an older `minAppVersion`. For a plugin already listed, the index names 2026.12.20 even when the manifest names less, so **Browse plugins** on an older kiosk says which release it needs. Releases up to 2026.12.19 had `face.recognition` with `getFaceRecognition`, `face.recognition` and `face.arrival` in their place. Later releases refuse a manifest that declares it.

## Lifetime, errors and limits

- Commands require an active SDK 1 session with the matching host capability. Subscriptions require `host.read`. Missing access, invalid native arguments, unknown subscription names or exceeded request limits throw synchronously. Handle these errors in plugin code.
- Unknown commands, invalid command-specific arguments, unavailable features and command failures return `ok=false` through the callback.
- At most eight command callbacks may be pending per plugin. At most 20 commands may start per one-second rate window. Arguments are limited to two fields with boolean or string values. Keys are at most 32 characters and strings at most 2048 characters and responses to 32 KiB of JSON.
- KS commands time out after eight seconds. The Android bridge has a ten-second response deadline. Callback delivery can be later while the plugin worker is occupied. A timed-out command may still finish internally. Its late result is ignored, but a control may already have taken effect. Do not blindly retry controls such as toggle or next.
- Command completions, KS events and existing lifecycle callbacks share the plugin's worker. Each callback must finish within three seconds. Never block a lifecycle callback waiting for a command callback. A callback exception or timeout disables the plugin through the existing failure handling.
- Disabling, uninstalling, updating or turning off Enable Plugins revokes the session. Pending command completions and queued events for it are discarded. A replacement session cannot receive old results, even when it has the same plugin ID.
- Subscriptions are not saved. Subscribe again in `start`. KS revokes access before calling `stop`, so `stop` should release plugin resources and should not call the host API to unsubscribe.
- Command requests are logged with the plugin ID through KS's normal command logging. Existing quiet queries remain quiet. Subscribing does not add polling.

## Other supported host interactions

These methods operate on resources owned by the plugin and are part of SDK 1.

| Method or callback | Contract |
| --- | --- |
| `showWindow(title, message, buttonLabel)` | One draggable plain-text window per plugin above the dashboard. Title is 1 to 80 characters, message at most 4096 and button label at most 80. An empty label hides its button |
| `hideWindow()` | Removes that plugin's window |
| `showOverlay(key, spec, factory)` | With `overlay`, show or replace a native Android view over the kiosk. Up to four per session. See [native overlays](overlays.md) |
| `hideOverlay(key)` | Removes that overlay. Unknown keys are ignored |
| `setContentInsets(left, top, right, bottom)` | With `overlay`, reserve space along the screen edges in dp, so Home Assistant pads its views clear of a bar. See [Keep the dashboard clear](overlays.md#keep-the-dashboard-clear) |
| `isHeadless()` | `true` on a device without a screen, where overlays, the window and screensavers never show. Older Kiosk Satellite versions return `false`. See [Devices without a screen](creating-plugins.md#devices-without-a-screen) |
| `log(message)` | Plugin-prefixed diagnostic log, truncated to 1000 characters |
| `status(message, error)` | Runtime status in the plugin subpage, at most 1000 characters. Not persisted |
| `publishScreensaverAsset(key, title, entry, data)` | With `screensaver`, register an HTML asset and scalar rendering options. Bundled resources load on demand from the verified package. See [screensavers](screensavers.md). |
| `publishVisualizer(key, title, spec, factory)` | With `visualizer`, register a music visualizer drawn by an Android view. See [Music visualizers](visualizers.md) |
| `publishVisualizerAsset(key, title, entry, spec)` | With `visualizer`, register a music visualizer drawn by a page under `assets/` |
| `removeVisualizer(key)` | Remove one of the plugin's visualizers |
| `openPlaybackAudio(options, listener)` | With `playback.audio`, receive the music this kiosk plays as frames. `closePlaybackAudio()` stops them |
| `publishScreensaverView(key, title, factory)` | With `screensaver`, register a screensaver drawn by a native Android view. See [Draw it natively](screensavers.md#draw-it-natively) |
| `publishScreensaverView(key, title, factory, touch)` | With `touch` set, single taps reach the view and a double tap closes the screensaver. See [Take taps](screensavers.md#take-taps) |
| `publishScreensaverView(key, title, factory, touch, alarms)` | With `alarms` set and `host.control` declared, an alarm rings on the screensaver instead of on its own view. Needs `touch`. See [Show alarms](screensavers.md#show-alarms) |
| `publishScreensaverView(key, title, factory, touch, alarms, closes)` | With `closes` set and `host.control` declared, a double tap no longer closes the screensaver and the plugin closes it with `stopScreensaver`. Needs `touch`. See [Close it yourself](screensavers.md#close-it-yourself) |
| `publishScreensaver(key, title, html)` / `removeScreensaver(key)` | With `screensaver`, register or withdraw rendering content inside the stock screensaver system. See [screensavers](screensavers.md). |
| `publishSeries(key, chart)` | Publish a read-only chart in the plugin subpage. Up to four charts per session with four series and 240 samples each. See the [chart API](charts.md) |
| `removeSeries(key)` | Remove a chart from the active plugin session |
| `saveSettings(values)` | Saves values validated against the plugin's declared settings. Unknown keys are rejected and omitted values use defaults. Does not invoke `configure` again |
| `updateSettings(values)` | Saves only the named settings. Omitted values, secrets included, keep what was saved. Does not invoke `configure` again |
| `setupResult(run, state, message)` / `setupResult(run, state, message, url, linkLabel)` | Reports `running`, `success` or `error` for a settings button or choices run, optionally attaching an `http` or `https` URL (up to 2000 characters, without credentials) and button label (up to 40 characters, defaulting to **Open link**) alongside a **Copy link** button. Returns `false` once the run is over. See [settings buttons and plugin choices](setup-controls.md) |
| `confirmSetup(run, title, message, confirmLabel)` | Asks the person who started the run to confirm a step. The answer arrives as `settings.confirm` |
| `setSettingChoices(key, ids, labels)` / `setSettingChoices(key, choices)` | Lists the choices of a `string` setting or list row field declared with `"choices": "plugin"`. The second form takes up to 2000 grouped choices with details and icons. See [settings buttons and plugin choices](setup-controls.md#plugin-choices) |
| `nativeLibraryPath(name)` | Verified per-session path to a packaged library matching the process ABI. Pass `rockchip_led` for `librockchip_led.so` |
| `packagePath()` | Verified plugin DEX JAR path, for a plugin-owned helper |
| `assetPath(name)` | Absolute path to a verified, read-only file under the package's `assets/` folder, such as `fonts/icons.ttf` for `Typeface.createFromFile`. Throws `IllegalArgumentException` for a missing file or a path that leaves `assets/`. No capability is required |
| `openAsset(name)` | Opens the same file as an `InputStream`. Close it when done |
| `openCamera(options, listener)` / `closeCamera()` | With `camera`, receive frames from the device camera on a camera thread of the plugin's own. See [Camera frames](camera.md#camera-frames) |
| `scanBarcode(options, callback)` / `cancelBarcodeScan()` | With `barcode`, open the Kiosk Satellite scanner for a barcode or QR code. See [Scan a code](camera.md#scan-a-code) |
| `openMicrophone(options, listener)` / `closeMicrophone()` | With `microphone`, receive 16 kHz mono PCM16 frames from the shared microphone capture on a microphone thread of the plugin's own. See [Microphone](microphone.md) |
| `publishLight(key, name, effects, state)` | Registers or updates a plugin-owned RGB light. At most four lights, 24 effects per light and bounded names. See [RGB states](creating-plugins.md#rich-settings-and-hardware) |
| `publishSensor`, `publishTextSensor`, `publishBinarySensor` | Publish numeric, text or boolean readings shown on the plugin subpage and exposed through ESPHome. See the [entity API](entities.md) for signatures, metadata and limits |
| `publishSwitch(key, name, state)` | Publish a writable switch with a confirmed boolean state. Commands arrive as `onEvent("switch.KEY", {"on": boolean})`. See the [entity API](entities.md#writable-switches) |
| `publishSelect(key, name, options, state)` | Publish a writable select. Confirm applied changes by publishing its resulting state |
| `publishNumber(key, name, metadata, state)` | Publish a writable number with `min`, `max`, `step`, `unit` and `mode`. Changes arrive as `onEvent("number.KEY", {"value": double})`. See the [entity API](entities.md#writable-numbers) |
| `removeSensor`, `removeTextSensor`, `removeBinarySensor`, `removeSelect`, `removeSwitch`, `removeNumber` | Remove the corresponding entity owned by the active session |
| `onEvent("select.KEY", payload)` | A request for an advertised select option, passed as `option`. No automatic setting write or optimistic state change |
| `onEvent("number.KEY", payload)` | A request for a number value between its `min` and `max`, passed as `value`. No automatic setting write or optimistic state change |
| `removeLight(key)` | Removes the plugin-owned light |
| `start(host, settings)` | Receives the host and validated settings when the plugin starts |
| `configure(settings)` | Receives validated saved settings changes |
| `execute(command, arguments)` | Receives a declared action invoked by a gesture, drawer shortcut, ESPHome button, dashboard link or authenticated API. Arguments are empty, except for the `args` list of a [dashboard link](creating-plugins.md#dashboard-links) |
| `onEvent("window.action", payload)` | The plugin window's button was pressed. Empty payload |
| `onEvent("window.closed", payload)` | The user dismissed its window. Empty payload |
| `onEvent("overlay.closed", payload)` | Back closed one of its overlays. `key` names it |
| `onEvent("system_overlay.closed", payload)` | Back or an outside touch closed one of its overlays over other apps. `key` names it |
| `onEvent("system_overlay.state", payload)` | Overlays over other apps can show again or no longer can. `available`, `reason`. See [Overlays over other apps](overlays.md#overlays-over-other-apps) |
| `onEvent("settings.button", payload)` | A settings button was pressed. `id` names it and `run` names the run to report on |
| `onEvent("settings.choices", payload)` | Refresh was pressed on a choices setting. `key` names it and `run` names the run |
| `onEvent("settings.cancel", payload)` | A run ended before the plugin finished it. `run`, `reason`: `canceled`, `replaced` or `timeout` |
| `onEvent("settings.confirm", payload)` | The answer to `confirmSetup`. `run`, `accepted` |
| `onEvent("settings.page", payload)` | Its settings page opened on the kiosk or in any Remote Admin browser, or closed everywhere. `open`. Only changes arrive. See [Know when the settings page is open](setup-controls.md#know-when-the-settings-page-is-open) |
| `onEvent("light.KEY", payload)` | A command for its RGB light, containing the supplied fields from `on`, `brightness`, `red`, `green`, `blue` and `effect` |
| `onEvent("ks.NAME", payload)` | A subscribed SDK 1 event from the table above |
| `stop()` | Ends the session. Release timers, threads and hardware handles |

Settings controls support strings, booleans, numbers, colors, selections, groups, descriptions, buttons and plugin choices. Actions and RGB lights are namespaced by plugin ID. Users opt actions into the drawer and Home Assistant through Plugin Manager. Neither mechanism lets a plugin replace a core KS command.

## Not exposed

The `executeCommand` host bridge does not expose edits to saved KS settings, file creation or deletion, kiosk unlock, app launching outside the configured launcher, restarts, installs, permission changes or commands targeting another plugin. It also excludes raw settings, credentials, browser storage, arbitrary JavaScript, camera images (use the `camera` capability), microphone audio (use the `microphone` capability), screenshots, notification management, logs and arbitrary Home Assistant calls. A command name beginning with `get` does not grant access. Brightness and volume setters are excluded from `executeCommand`, except the volume levels `setVolume` changes. Internal voice suppression and wake-lock controls are excluded because they modify shared ownership state.

## Buildable example

The [read-only example](../examples/read-only/src/example/kiosk/ReadOnlyPlugin.java) reads initial screen and screensaver state and observes changes. It reports them in its own runtime status without changing KS state.

From this repository:

```sh
python3 tools/build.py examples/read-only
```

Install `examples/read-only/dist/ks-read-only-example-1.0.0.zip` through **Plugin Manager > Developer Tools > Install from ZIP** on an SDK 1 build. Enable the example and open its subpage to see its status. The Hello World template and Rockchip LED Control use the same SDK 1 contract.

## Optional Shizuku commands

The `shizuku` capability adds `shizukuState()` and asynchronous `executeShizuku(command, timeoutMs, callback)`. It requires separate user permission for KS and does not change the `host.read` or `host.control` allowlists. See the [Shizuku guide](shizuku.md) for the complete contract and separate example.
