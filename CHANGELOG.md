# Changelog

## Unreleased

### Added

- A list setting can name a nested list in `row.subtitle`, alone or as one of its keys (kiosk-satellite#2280). Each row then shows the titles of its nested rows, such as **Person, Car** under a camera, on the kiosk and in Remote Admin. Entities and plugin choices show by name, rows without a title are left out and an empty nested list gives way to the next key. Needs a Kiosk Satellite release after 2027.1.1. Earlier releases refuse the manifest, so set `minAppVersion` to `2027.1.2`. docs/creating-plugins.md describes it under **Nested lists on the second line**.

- A setting of a `dashboard.card` card can name the `group` it goes in, such as `"group": "Data source"` (kiosk-satellite#2266). The card's settings then show in collapsible groups like those of the built-in cards, on the kiosk and in Remote Admin. Groups follow the order their first settings come in the manifest and a setting without one stays in the group named after the card. Needs a Kiosk Satellite release after 2026.12.45. Earlier releases refuse the manifest, so set `minAppVersion` to `2026.12.46`. docs/dashboard-cards.md describes it under **Settings groups**.

- Add the `overlay.system` capability with `showSystemOverlay`, `hideSystemOverlay` and `systemOverlayState` (#129). They show native overlays over other apps, such as a clock over a streaming app, and work when Android restarted only the Kiosk Satellite service. KS owns the windows, hides them while KS is in front or Lockdown Mode is on and removes them when the plugin stops. `OverlaySpec.focusable` gives an overlay the keys of a remote. Needs the Display over other apps permission and a Kiosk Satellite release after 2026.12.45. docs/overlays.md describes it under **Overlays over other apps**.

- A `popup` action in a card template can name values for the card's popup in `let`, such as `{"action": "popup", "let": {"selected": "=item"}}` on a row of a `repeat` (kiosk-satellite#2261). The popup's template reads them by name, as in `=selected.title`. They are worked out at the tap and stay the same until the popup closes. Needs a Kiosk Satellite release after 2026.12.45. Earlier releases open the popup without the values. docs/dashboard-cards.md describes it under **Open it on the row that was tapped**.

- Add the `visualizer` and `playback.audio` capabilities (kiosk-satellite#2231). `publishVisualizer` and `publishVisualizerAsset` add music visualizers to Now Playing, drawn by an Android view or a page. KS sends the stage, the song and up to 60 `AudioFrame`s a second with levels, spectrum, beats, tempo and optional waveform and FFT. `openPlaybackAudio` gives a plugin the same frames outside Now Playing. See [Music visualizers](docs/visualizers.md) and the [Visualizers example](examples/visualizers). Needs a Kiosk Satellite release after 2026.12.44.

### Changed

- Add `sort(list, x => key, 'desc')`, `reverse(list)`, `replace(text, find, with)`, `split(text, sep)`, `trim(text)`, `minutes_since(t)`, `hours_since(t)` and `days_since(t)` to template expressions (kiosk-satellite#2234). Gradients on `box` blocks and vector shapes can also use three or more colors with evenly spaced defaults or explicit `stops` without failing draw validation. Needs a Kiosk Satellite release after 2026.12.44. docs/dashboard-cards.md lists them under **Blocks**, **Functions** and **Operations**.

- Add `getUpdateState` and the `update.state` event under `host.read` (kiosk-satellite#2219). Plugins can read cached Kiosk Satellite app update and system image update availability (`available`, `app` and `system`, including manual image upgrades and pending seamless A/B reboots) from the kiosk's own scheduled checks without polling GitHub directly or relying on Home Assistant entities. Update checks, installations, local staging paths and custom repository URLs remain private to the host. Needs a Kiosk Satellite release after 2026.12.44. Earlier releases reject the subscription and the read. docs/ks-api.md describes both under **Updates**.

- Add `host.setupResult(run, state, message, url, linkLabel)` to `PluginHost` (kiosk-satellite#2207). A settings button or choices refresh run can now attach a validated `http` or `https` URL without credentials (up to 2000 characters) and an optional single-line button label (up to 40 characters, defaulting to **Open link**). Remote Admin and the on-device settings page render a button that opens the URL in a browser tab alongside a **Copy link** button. Pass `null` or `""` for `url` (or call the 3-argument `setupResult`) to clear an earlier link on the same run. Catch `UnsupportedOperationException` and `LinkageError` to fall back to plain text on older Kiosk Satellite releases, as Hello World's **Setup demo** does. docs/setup-controls.md describes it under **Returning a link**.

- Add `host.applicationContext()` to `PluginHost` (kiosk-satellite#2191). It returns an Android application `Context` scoped to the plugin session on every device, with or without a screen, so headless and background plugins can bind to Android services, register broadcast receivers and reach system services such as `UsbManager`, `SensorManager` and `BluetoothManager` without an invisible overlay or hidden API reflection. Storage, database and `SharedPreferences` paths are isolated to the plugin, teardown calls remain open during `stop()`, leftover bound services and registered receivers are released automatically when the session ends and `WindowManager`, `DevicePolicyManager` and `startActivity` stay refused in favor of the existing SDK methods. No extra capability is required. Set `minAppVersion` to `2026.12.41` or later or catch `UnsupportedOperationException` and `LinkageError` on older releases. docs/creating-plugins.md describes it under **Android application context**.

- `getNavigationView` and `navigation.view` now carry `type` while `view` is `dashboard`: `native` when a native dashboard is on screen (opened over the page or used as the start dashboard) and `webview` when the WebView dashboard page is on screen (kiosk-satellite#2192). `type` is null for every other view and `navigation.view` fires when the dashboard switches between the two, so an overlay in `LAYER_VIEWS` can step aside from a native dashboard's heading and close button. Kiosk Satellite releases up to 2026.12.40 leave `type` out. docs/ks-api.md describes it under **Navigation view**.

- Add `getVoiceProfile`, `voice.profile`, `assistant` on `getVoiceState` and `voice.state` and the `voice.speak` capability with `speak`, `cancelSpeech` and `voice.speech` (kiosk-satellite#2189). `getVoiceProfile` and `voice.profile` report each assistant slot's configured provider, upstream family, effective realtime voice ID and wake word without credentials or instructions. `voice.speak` speaks up to 500 characters in **Assistant 1** or **Assistant 2**'s configured voice at the Assistant volume with echo cancellation, completion events and cancellation on both display kiosks and headless Echo Dot devices. Hello World's **Voice Satellite demo** shows the assistant profile and has **Speak announcement** and **Stop announcement** buttons. The Community Plugins check requires `minAppVersion` `2026.12.41` or later for `voice.speak`. docs/ks-api.md documents both under **Assistant profile** and **Speak with the assistant**.

- A `text` block and the `text` operation of a vector drawing take a `font`, one of the fonts of the Clock card such as `oswald`, `casual` or `lcd` (kiosk-satellite#2147). Without it the text stays in the font of the dashboard's skin. Kiosk Satellite releases up to 2026.12.36 do not read it and draw all text in the skin's font. docs/dashboard-cards.md lists the values under **Fonts**.

- Add `host.publishScreensaverView(key, title, factory, touch, alarms, closes)`. With `closes` set, a double tap no longer closes the plugin's native screensaver. Every touch is the view's and the plugin closes the screensaver with `stopScreensaver`. It needs `touch` and the `host.control` capability. Kiosk Satellite releases up to 2026.12.33 throw `UnsupportedOperationException` or `LinkageError`. docs/screensavers.md describes it under Close it yourself (kiosk-satellite#2128).

- Add the `screensaver.slide` event to `host.read`. The **Screensaver next slide** and **Screensaver previous slide** buttons in Home Assistant now reach the plugin whose screensaver is on screen, with `direction` set to `next` or `previous`. Kiosk Satellite releases up to 2026.12.33 reject the subscription with `IllegalArgumentException`. docs/screensavers.md describes it under Step slides (kiosk-satellite#2128).

- Two quick swipes no longer close a native screensaver published with `touch`. They counted as a double tap in Kiosk Satellite releases up to 2026.12.33 (kiosk-satellite#2128).

- `voice.state` and `getVoiceState` follow the turn a companion screen shows (kiosk-satellite#2112). A companion screen shows the voice turns of another kiosk, and `state` stayed at `idle` there, so a voice skin could not tell listening from thinking or speaking. The new `companion` field is true on a companion screen. `enabled` stays false there because the kiosk runs no Voice Satellite of its own, so check `companion` before you treat Voice Satellite as off. The Voice Satellite demo in Hello World does this. Kiosk Satellite releases up to 2026.12.32 leave out `companion` and send no `voice.state` on a companion screen.

- A voice skin can show the picture of the person talking. `getSpeakerPicture`, under the `voice.match` capability, returns the picture of their Home Assistant person. `getVoiceMatch` and `voice.match` have two new fields: `speaker.picture` says if there is one and `showPicture` if **Show speaker profile picture** is on. `show` now also needs the new **Show speaker name** setting, so a skin that follows it hides the name with no change. docs/voice-skins.md shows how to draw both and docs/ks-api.md lists the fields. Kiosk Satellite releases up to 2026.12.31 have none of this.

- docs/ks-api.md lists the new `inCompass` field of `getPluginViews`: whether the user has the view in their Compass layout. Kiosk Satellite releases up to 2026.12.29 leave it out. The same entry named a `template` field that never existed. The field is `isTemplate`, and `label` and `quickControls` were missing. docs/views.md has two new sections, **In the Compass layout** and **Know when the user comes and goes**, the second about `onShow`, `onHide` and the `navigation.view` event.

- `host.maCall` now allows the read-only `audio_analysis/wave_form` command under the `ma` capability (kiosk-satellite#2038). Pass `item_id` and `provider_instance_id_or_domain` from a queue item's `streamdetails` to read the track's 1800 stored RMS waveform bins (`0.0` to `1.0`) or `null` when no analysis exists while other `audio_analysis/` commands stay refused. Needs Kiosk Satellite 2026.12.28 or later (releases up to 2026.12.27 refuse it with `not_allowed`) and Music Assistant 2.10 or later. docs/music-assistant.md lists it under **Run commands**.

- docs/ks-api.md lists `people` on the `detection.presence` event: how many people the device's person sensor sees, or `null` when it has no count, such as a Meta Portal with **Enable AI logging** off (kiosk-satellite#2015). Kiosk Satellite releases up to 2026.12.26 send `present` alone.

- Add `OverlaySpec.opaque` for a voice skin whose full screen look hides the kiosk (kiosk-satellite#1999). A plugin skin always drew over the live dashboard, which keeps Kiosk Satellite on a slower drawing path and can make a skin's animation drop frames on a slow tablet. With `opaque(true)` on its full screen `LAYER_TOP` overlay, the dashboard leaves the frame for the turn once the overlay's view has drawn and its enter transition has ended, as it does under an opaque built-in skin. It is back as soon as the overlay is hidden or replaced, the turn ends or the plugin stops, and it stays loaded and connected. `opaque` needs `FILL` on both sides and no insets. Hello World's voice skin sets it while **Background** is at 100% and shows its look again when that changes. Needs a Kiosk Satellite release after 2026.12.26. Earlier releases throw `NoSuchMethodError` for it, so catch `LinkageError`. docs/voice-skins.md describes it under An opaque full screen look and docs/overlays.md lists it.

- docs/dashboard-cards.md lists `size.pad`, the room a built-in card keeps around text (kiosk-satellite#1972). `size.inset` is the room around a disc, a control or a picture, 10 on a tablet where it was 14. Kiosk Satellite releases up to 2026.12.23 have no `size.pad`.

- The Community Plugins check refuses a submission that declares `vision.match` or `voice.match` with a `minAppVersion` older than 2026.12.20, the first Kiosk Satellite release that takes them. It passed before, so kiosks on an older release were offered a plugin they refuse to install. The check names the capability and the release to set. For a listed plugin the index names 2026.12.20 even when the manifest names less. `CAPABILITY_APP_VERSIONS` in tools/community_plugins.py holds the release of each capability and docs/ks-api.md says what the check expects.

- docs/dashboard-cards.md says that a block with `visible` false takes no room: a `row`, a `column` and a `repeat` leave out the `gap` before it and its `flex` share. Kiosk Satellite releases up to 2026.12.21 keep both.

- The `face.recognition` capability is replaced by `vision.match` and the new `voice.match` capability reports who Voice Match recognized in a voice command (kiosk-satellite#1945). docs/ks-api.md has a new **People** section for the person both describe: their Ground Control id, name and color, their Home Assistant person with its name and user and the match score. **Who is at the kiosk** documents `getVisionMatch`, `vision.match` and `vision.arrival`, and a new **Who is talking** section documents `getVoiceMatch` and `voice.match`, with the `matching`, `recognized` and `unknown` states of a voice command and how the voice was recognized. docs/voice-skins.md has a **Who is talking** section that shows a skin drawing the speaker's name while **Show who is talking** is on. The Community Plugins check in tools/community_plugins.py accepts `vision.match` and `voice.match` with `host.read` and rejects `face.recognition`. Kiosk Satellite releases up to 2026.12.19 refuse a manifest that declares the new capabilities, and later releases refuse one that declares `face.recognition`.

- A list row takes up to 32 fields, up from 16 (kiosk-satellite#1925). docs/creating-plugins.md says so and that Kiosk Satellite releases up to 2026.12.17 reject a row with more than 16. The Community Plugins check in tools/community_plugins.py accepts a card list row with up to 32 fields.

- docs/home-assistant.md has a `render_template` example under **Follow a template**, with the event a result arrives in, the event an error arrives in with `report_errors` and what `level` means in it. It says that Home Assistant turns a result into a number, list or map where it reads as one, that `listeners` counts toward the 30 KB an event can be and how to get a fresh result after `overflow`.

- docs/dashboard-cards.md lists the card data limits in a table. The 16 keys are the keys a plugin publishes. A map holds up to 256 entries under keys of up to 64 characters, which the docs did not say. **Know when the cards show** now says to follow `shown` for polling and `placed` for a Home Assistant or Music Assistant subscription, since a subscription that ends under the screensaver leaves old data on the cards when the kiosk wakes. A new **Test a card** section names the remote commands that show a native dashboard on the kiosk.

- docs/dashboard-cards.md says that expressions have no map literals and what to write instead. An expression that does not parse shows in red on the card while the dashboard is being edited and is in the app log once. Kiosk Satellite releases up to 2026.12.16 show and log nothing.

- docs/creating-plugins.md says that a `select` option is both the text shown and the value stored. When an update no longer offers a saved choice, the setting goes back to its default. Kiosk Satellite releases up to 2026.12.16 refuse that update with `Unknown selection option`.

- docs/ks-api.md says what `haNavigate` and `openKioskLink` do with Compass navigation (kiosk-satellite#1909). `haNavigate` moves the kiosk to the dashboard view that shows the path and closes the view on screen, such as Timers. A `ks://` link to a view of the layout or to a native dashboard moves the kiosk to it. Kiosk Satellite releases up to 2026.12.16 only move the page under the view on screen.

- Hello World's code moved from `me.jxl.kiosk.plugins.hello` to `example.hello`, so plugins started from the template no longer land in the SDK's own namespace. docs/getting-started.md and the `entryClass` row in docs/creating-plugins.md ask for a package of your own, such as `io.github.yourname.yourplugin`.

- docs/overlays.md says `LAYER_DASHBOARD` sits over a native dashboard opened over the kiosk too, as every native dashboard is with Compass navigation. Kiosk Satellite releases before 2026.12.8 draw such a dashboard over the layer.

- docs/dashboard-cards.md explains that a card's `name` is separate from the plugin's `name`, and that a card is named like the built-in cards, after what it shows and without the word "card".

### Added

- Add the `view` capability for offering up to four full-screen plugin views alongside Calendar, To-do and Music Library in Compass navigation, Quick Controls, gestures, `ks://view/<pluginId>/<viewKey>[/<args>...]` links and Users & Roles permissions. Kiosk Satellite draws the shared outer chrome in `"standard"` or `"full_bleed"` layout mode with the eyebrow user switcher, optional breadcrumb `trail`, mode `tabs`, header `actions`, sub-step Back button and Compass Close button. Views can be built in Java with `host.registerView(key, factory)`, `PluginViewFactory`, `KsViewContext` (including `claimTouch` for custom interactive surfaces inside Compass), `KsViewHeader` and `KsTheme` (`groundColor()`, `raisedCard()`, `panel()`, `rowBackground()` and `tappableRow(selected)`) or declaratively in JSON under `"template"` (including in plugins without code) with `scroll`, responsive `grid`, `user`, `view` and `state` bindings and `view-state`, `view-tab`, `view-back` and `plugin-command` actions. `host.read` adds `getPluginViews`, `host.control` adds `openPluginView` and `hidePluginView` and `getNavigationView` reports `plugin_view` with `<pluginId>/<viewKey>` as `id`. Hello World adds **Hello Board**, **Hello Canvas** and **Hello Pulse** under its new **View demo** group. Needs Kiosk Satellite 2026.12.29 or later and the Community Plugins check requires `minAppVersion` to name `2026.12.29` or a newer release. Documented in the new [Plugin views](docs/views.md) guide.

- Add the `microphone` capability for receiving 16 kHz mono PCM16 frames from the shared microphone capture (kiosk-satellite#2034). `openMicrophone(options, listener)` delivers `MicrophoneFrame` chunks (`sampleRate()`, `channels()`, `sampleCount()`, `timestampNanos()`, `data()` and `samples()`) after software echo cancellation, noise suppression and microphone gain on a dedicated per-plugin microphone thread without opening a second `AudioRecord` or interrupting voice turns, until `closeMicrophone()` or an optional `timeoutSeconds` limit. Setting `passive` to `true` listens as a read-only tap only while wake word detection or another feature already holds the microphone open and never opens capture or prompts for microphone permission on its own. Multiple plugins can listen at once and delivery pauses automatically while the satellite is muted, a web page holds `getUserMedia` or Battery Saver pauses background audio. Needs Kiosk Satellite 2026.12.28 or later and the Community Plugins check requires `minAppVersion` to name `2026.12.28` or a newer release. Documented in the new [Microphone](docs/microphone.md) guide.

- Plugins read the active user profile and role on the kiosk with `getActiveUser` and the `user.state` event under `host.read`: the user's `id`, `name`, `isGuest`, `color`, `personEntity` and `role` (`id`, `name` and boolean `permissions`), with PINs and personal tokens never exposed. When a user turns on **Keep personal calendar and to-do list private** under **Settings > Users & Roles**, `getCalendars`, `calendars.state`, `getTodoLists` and `todo.state` leave their personal calendar and to-do list out while another profile is active. Needs a Kiosk Satellite release after 2026.12.27. Earlier releases reject the subscription and the read. docs/ks-api.md describes both under Active user.

- Plugins read Home Assistant's to-do lists as the kiosk shows them. `getTodoLists` gives each list that is on under **Settings > To-do** with its entity, the name, color and icon the To-do view draws it with, its person, whether **Hide on this kiosk** is on for it and its count of open items. `todo.state` carries the same fields when a list or a count changes, and the lists follow Home Assistant while a plugin is subscribed. Card templates read the same lists as `todo_lists`. The items stay in Home Assistant: read them with `todo.get_items` through `host.haCall` or follow them with `todo/item/subscribe`. `getNavigationView` and `navigation.view` report the To-do view as `todo`. Needs a Kiosk Satellite release after 2026.12.21. Earlier releases reject the subscription and the read, and read `todo_lists` as null. docs/ks-api.md describes it under To-do lists and docs/dashboard-cards.md under The kiosk's to-do lists.

- A card action can ask for a text, a date or a time before it runs. `input` on an action opens a dialog in the skin's look with a text field, a month calendar, an hour and a minute or the calendar and the time, and the action reads the answer as `value`, such as `"due_date": "=value"` in a `todo.update_item` call. Its keys are `type` (`text`, `date`, `time` or `datetime`), `title`, `value`, `placeholder`, `max_length`, `required`, `clear`, `min` and `max`. It works on a block's `tap`, `hold` and `double_tap` and on a vector `hit`. The new `encode` function puts the answer in a `ks://plugin/` link, so a command of the plugin gets it as an argument. Needs a Kiosk Satellite release after 2026.12.17. Earlier releases ignore `input` and run the action at once with a `value` of null. docs/dashboard-cards.md describes it under Ask for a text, a date or a time.

- Add a `checkbox` block to card templates. The skin draws it, as it draws a `toggle`: a box that fills with a tick on Default, a frosted box on Glass, an ink box ticked by hand on Notebook and a square cut into the panel on Wood, with the corners, rim and colors of a plugin skin's controls. Its keys are `value`, `size`, `color` and `on_change`, an action run with the new `value`. Needs a Kiosk Satellite release after 2026.12.17. Earlier releases draw nothing for it. docs/dashboard-cards.md describes it under Blocks.

- Add `getCardSettings` and the `cards.settings` event to `host.read`. `getCardSettings` gives the settings of every card of the plugin on the kiosk's native dashboards, by card key and as the card's template reads them in `config`, so the plugin's code knows what its cards ask for, such as the to-do list each one picked. `cards.settings` fires when one of the plugin's cards is added, removed or set to something else. Needs a Kiosk Satellite release after 2026.12.17. docs/dashboard-cards.md describes both under Read what the cards are set to.

- docs/creating-plugins.md says that a `ks://plugin/` link on a native dashboard card passes its arguments from the release after Kiosk Satellite 2026.12.17 on. Releases up to it run the command without them and show a toast for every run.

- Add the kiosk's calendars to `host.read` and to card templates. `getCalendars` and the `calendars.state` event give the calendars under **Settings > Calendar** with each one's entity, name, color as `#rrggbb`, person and whether its chip hides it on this kiosk, and a card template reads the same list as `calendars`. A plugin can then draw a calendar's events in the color the kiosk gives it. The events come from Home Assistant through `calendar.get_events`. Needs a Kiosk Satellite release after 2026.12.16. docs/ks-api.md describes the read under Calendars and docs/dashboard-cards.md the template name under The kiosk's calendars (kiosk-satellite#1899).

- `getNavigationView` and `navigation.view` now say how Now Playing is drawn while `view` is `now_playing`. `nowPlayingLayout` is `vertical`, `horizontal` or `art_only`, `nowPlayingPanel` is `lyrics` or `queue` while one shows beside or under the cover, `nowPlayingSide` is `right` or `bottom` while the player shares the screen with the screensaver and `nowPlayingControls` says whether the player has its transport. `navigation.view` fires when any of them changes, so an overlay drawn over Now Playing can make room while the lyrics show without a setting of its own. Needs a Kiosk Satellite release after 2026.12.15. docs/ks-api.md describes them under Navigation view (kiosk-satellite#1893).

- Add `endAlarmSunrise` to `host.control`. It ends the sunrise going and keeps its ring, as a touch on a Clock screensaver with **Let alarms take over** does, and fails with `no sunrise is going` outside one. `snoozeAlarm` only works on a ringing alarm, so a plugin that turns a tap into Snooze can call it during the sunrise. Needs a Kiosk Satellite release after 2026.12.15. docs/ks-api.md describes it under Alarms (kiosk-satellite#1878).

- A `text` block in a card template takes `items`, a list of names. The block draws as many of them as fit its width and its `max_lines`, then a count of the rest, such as **Garage, Patio +2**. `separator` sets what goes between two names and `more` writes the count from `rest`, the number of names not shown. The names are measured on the kiosk, so the count is right at any card size, font and UI scale and follows the card as it is resized. When the first name does not fit beside the count, the name is cut with an ellipsis and the count stays whole. Needs Kiosk Satellite 2026.12.11 or later. Older releases draw the block's `text`. docs/dashboard-cards.md describes it under A list that fits.

- Add the timers to `host.read` and `host.control`. `getTimers` and the `timers.state` event give every timer the kiosk shows, its own and the ones other kiosks share, with each timer's name, time left, length, end time, the kiosk that shares it and whether it runs, is paused or rings. `startTimer` starts a timer on the kiosk, `controlTimer` pauses, resumes, cancels or dismisses one and `setTimerRemaining` sets the time one has left. The controls fail with the reason, such as `no such timer`. Hello World's new **Timer demo** group lists the timers and has Start, Pause or resume, Add a minute and Stop buttons. Needs Kiosk Satellite 2026.12.11 or later. Document it under Timers in the KS API reference (kiosk-satellite#1814).

- A dashboard card can keep rows of its own with a `list` setting, such as a door's name, sensor and lock. It takes the `fields`, `row`, `addTitle`, `maxItems`, `minItems` and `duplicate` of a plugin's own list setting, both card editors draw it with the same row editor and the template reads the rows as `config.KEY`. Needs Kiosk Satellite 2026.12.10 or later. docs/dashboard-cards.md describes it under List settings.

- Card template expressions take list functions with a function of one item, `d => ...`: `filter`, `find`, `map`, `count`, `any`, `all` and `sum`, as in `count(config.doors, d => state(d.contact) == 'on')`. A block's `let` names values for itself and the blocks in it. Needs Kiosk Satellite 2026.12.10 or later. docs/dashboard-cards.md describes them under Functions and Blocks.

- A dashboard card can bring a popup of its own: `"popup": {"template": "cards/details.json"}`. A tap on the card opens it in the sheet a Popup card uses, drawn with the card's settings and as tall as what it draws, and `{"action": "popup"}` opens it from a block. Needs Kiosk Satellite 2026.12.10 or later. docs/dashboard-cards.md describes it under The card's own popup. The Community Plugins check asks for `minAppVersion` 2026.12.10 for a card with a list setting or a popup.

- Actions in card templates take Home Assistant's `confirmation`. `"confirmation": true` or `{"text": "Lock all doors?"}` on a `tap`, `hold`, `double_tap` or `on_change` action asks with Cancel and Confirm before it runs, over the view, a popup or a more info dialog. `getNavigationView` and `navigation.view` report it as the `confirmation` dialog. Needs Kiosk Satellite 2026.12.10 or later. Older releases run the action without asking. docs/dashboard-cards.md describes it under Actions.

- A dashboard card can be as tall as what it draws: `"size": {"columns": 12, "rows": "auto"}`. The view, a stack or a popup lays out around the height its template measures, and its Size settings show Fit to content. Needs Kiosk Satellite 2026.12.10 or later, and the Community Plugins check asks for that `minAppVersion`. docs/dashboard-cards.md describes it under Size to content.

- A plugin's `entity` setting and a list row's `entity` field take `domains`, 1 to 8 entity domains the picker lists, as a card's entity setting does. Kiosk Satellite releases before 2026.12.10 ignore it. docs/home-assistant.md describes it.

- Add `host.publishScreensaverView(key, title, factory, touch, alarms)`. With `alarms` set, an alarm rings on the plugin's native screensaver instead of on its own view, as on Clock with **Let alarms take over**, and the view draws the alarm with its own Snooze and Stop from `alarm.state`, `snoozeAlarm` and `stopAlarm`. It needs `touch` and the `host.control` capability. A double tap closes the screensaver and the alarm rings on over its own view. Needs Kiosk Satellite 2026.12.10 or later. docs/screensavers.md describes it under Show alarms (kiosk-satellite#1794).

- `getCardState` and the `dashboard.cards` event say how many of a plugin's native dashboard cards are on this kiosk's dashboards and how many are on screen, in all and for each card key, so a plugin can pause the work that feeds them while none shows. Needs Kiosk Satellite 2026.12.8 or later. docs/dashboard-cards.md describes them under Know when the cards show.

- Plugins read the player Now Playing shows, whichever it is, with `getNowPlaying`, `getPlayerQueue` and `getPlayerArtwork` and the `player.state` and `player.queue` events, and steer it with `playQueueItem`, `setPlayerVolume` and `setPlayerMuted`. Following `player.queue` keeps the queue fetched. Card templates take `slice(v, start, end)`. Needs Kiosk Satellite 2026.12.8 or later. docs/ks-api.md describes them under Now playing.

- Card templates read `player`, what the kiosk's own player plays: title, artist, album, artwork, state, position, duration, progress, volume, mute and the speaker's name. An `image` block shows `player.artwork`, and `player.queue` lists the queue from the playing item on, and the `player` action plays, pauses, skips, mutes, sets the volume, plays an item of the queue and opens Now Playing. A card that reads it needs no entity, so one dashboard shows each kiosk's own speaker. Needs Kiosk Satellite 2026.12.8 or later. docs/dashboard-cards.md describes it.

- `getNavigationView` and `navigation.view` add `dialog`: `more_info` or `popup` while a native dashboard's more info dialog or popup is up over the dashboard, and null otherwise. `navigation.view` fires when one opens or closes, so a navigation bar in `LAYER_VIEWS` can hide while it is up. Needs Kiosk Satellite 2026.12.8 or later. docs/ks-api.md describes it.

- Add native dashboard skins with the `dashboard.skin` capability. A skin file under `dashboard.skins` sets the colors for light and dark, a font the plugin brings, card corners, buttons and sliders, a card material of layers (fill, frosted blur, border, shadows, highlights and how they change while a card is on, pressed or unavailable) and the page background, and it can replace the look of built-in cards with card templates. Users pick it under **Skin** in Settings > Native Dashboards. Needs Kiosk Satellite 2026.12.3 or later. docs/dashboard-skins.md describes the format.

- Add native dashboard cards with the `dashboard.card` capability. Cards listed under `dashboard.cards` join **Add card** with settings the card editors draw from the manifest, and each is drawn from a template of blocks whose values are `=` expressions over the card's entity, its settings, the skin, the time, the views and the forecast. A `vector` block draws shapes, paths and text with animation channels the app runs and places to tap and drag. A `texture` block shows a surface a `CardRenderer` draws into on a render thread of the plugin's own, on request and within a share of a CPU core, through the new `publishCardRenderer`. `publishCardData` publishes data templates read as `data`. Needs Kiosk Satellite 2026.12.3 or later. docs/dashboard-cards.md describes them.

- Add native dashboard templates with the `dashboard.template` capability. A template under `dashboard.templates` is a dashboard with slots that Start from template fills with the user's entities and areas, laid out for the screen it names, with a preview and the plugin's skin it is made for. Needs Kiosk Satellite 2026.12.3 or later. docs/dashboard-templates.md describes the format.

- Add plugins without code. A manifest without `entryClass` makes a plugin of files only, with no `src/` or `plugin.jar`, that declares only `dashboard.skin`, `dashboard.card` and `dashboard.template` and no commands, triggers or buttons. `tools/build.py` builds one without compiling and the Community Plugins check accepts one. Creating plugins describes them.

- Add two examples: examples/neon-dashboard, a plugin without code with a skin, looks for the Tile and Button cards, a template card, a vector card you drag to set a light's brightness and a dashboard template, and examples/live-cards, a plugin that publishes the data of a vector card and draws a texture card.

- Community Plugins refuses a submission of a plugin without code or with dashboard skins, cards or templates whose `minAppVersion` is older than 2026.12.3, and the index names 2026.12.3 for one already listed. Index entries carry `noCode` for plugins of files only.

- Add examples/wall-panels, a plugin without code with two complete wall panel looks, Evening and Vivid. Each brings a skin with its own Tile looks, cards of its own and a dashboard to start from. Evening follows u/ElementZoom's tablet dashboard on Reddit and Vivid follows matt8707's ha-fusion, both credited in its README.

- The Community Plugins check accepts the three dashboard capabilities and checks each skin, card and template the way Kiosk Satellite does, down to the files a package must carry.

- Add the `device.owner` capability. `deviceOwnerState()` says whether Kiosk Satellite is the device owner, `readDeviceSetting(namespace, key)` reads a global, secure or system setting and `writeDeviceSetting(namespace, key, value)` changes one through Kiosk Satellite's device owner admin with `DevicePolicyManager`. Android decides which keys a device owner may change. Each change is written to the plugin's log and the review before an install shows a notice for plugins that declare it. Needs Kiosk Satellite 2026.12.2. The Community Plugins check accepts the capability. docs/device-owner.md describes it.

- Add plugin storage. `host.dataDirectory()` returns the absolute path of a directory of the plugin's own for files it downloads or creates, such as sound or picture packs that do not fit in the 4 MB package or that only some users want. It is created on the first call, survives restarts and updates and is deleted on uninstall. KS does not check, sync or export these files. While the directory holds files, the plugin subpage shows a **Storage** section with their size and a **Clear** button that stops a running plugin, deletes the files and starts it again. The remote API adds `getPluginStorage` and `clearPluginStorage`. Older Kiosk Satellite releases throw `UnsupportedOperationException`. Hello World's new **Storage demo** group downloads a sample pack of three files with progress, checks the size and SHA-256 of each and can delete it. Document it under Plugin storage in Creating plugins (#80).

- Add the `face.recognition` capability. `getFaceRecognition` and the `face.recognition` event report who Kiosk Satellite's Face Recognition sees at the kiosk: the person at the kiosk with their Home Assistant person and color, everyone recognized in view and, with Presence sensors on, whether someone is in front of the kiosk and looking at it. `face.arrival` fires when someone recognized arrives at the kiosk and when they leave. It requires `host.read`. Older Kiosk Satellite releases refuse a manifest that declares it. Document it under Who is at the kiosk in the KS API reference.

- Add an optional `percent` to `sayAlarm`, from `5` to `100` as text like `setVolume`, to say a text quieter than the alarm volume. It never plays louder than the **Alarm volume**. Kiosk Satellite 2026.11.30 refuses it with `Invalid host command arguments` (kiosk-satellite#1585).

- Add the alarms to `host.read` and `host.control`. `getAlarmState` and the `alarm.state` event report the phase of the kiosk's own alarms (`idle`, `sunrise`, `ringing` or `snoozed`), the alarm's name, its ring time, the end of a snooze and the next ring, without Home Assistant. `snoozeAlarm`, `stopAlarm` and `skipNextAlarm` run the alarm's buttons and fail with the reason, such as `no alarm is ringing`. `sayAlarm` says up to 250 characters in the alarms voice at the alarm volume during a sunrise or a snooze and for 30 seconds after an alarm stops. Hello World's new **Alarm demo** group shows the state with the snoozes of each ring, can say the count and has Snooze, Stop and Skip buttons. Document it under Alarms in the KS API reference (kiosk-satellite#1585).

- Add dashboard links for plugin actions. `ks://plugin/PLUGIN_ID/COMMAND_ID` runs a declared command from a dashboard button, and each command's dialog on the plugin subpage shows its link. Parts after the command ID reach `execute` as `arguments.get("args")`, a list of up to 8 strings. Gestures, drawer shortcuts and ESPHome buttons still pass an empty map. `openKioskLink` refuses `ks://plugin` links. Document it under Dashboard links in Creating plugins (kiosk-satellite#1385).

- Add `publishNumber(key, name, metadata, state)` and `removeNumber(key)` to the `entities` capability. Metadata takes `min`, `max`, `step`, `unit` and `mode` (`auto`, `slider` or `box`). Home Assistant shows the number as a slider or an input box, and a change arrives as `onEvent("number.KEY", {"value": double})` within min and max. Publish the applied value to confirm it. Readings show it with its unit and the decimals of its step, and manifest groups take `number.KEY` references. Older Kiosk Satellite releases throw `UnsupportedOperationException`. Document it under Writable numbers in the entity guide (kiosk-satellite#1378).

- Add `OverlaySpec.layer` with `LAYER_DASHBOARD`, `LAYER_VIEWS` and `LAYER_TOP`. An overlay in `LAYER_VIEWS` draws over every Kiosk Satellite page and view, camera views included, and hides while the screensaver, the menu or the Quick Controls view is up, so a navigation bar stays on screen without replacing itself when a page or camera view opens. Back closes it before the page under it. `onTop(true)` is now the same as `layer(LAYER_TOP)`. Older Kiosk Satellite releases throw `NoSuchMethodError` for `layer`. Document it under Layering in the overlay guide (kiosk-satellite#1366).

- Add `getNavigationView` and the `navigation.view` event to `host.read`. They report the page or view on screen, such as `dashboard`, `calendar`, `music_library`, `camera` with its ID or `menu`, and whether Classic or Compass navigation is on. Document it under Navigation view in the KS API reference (kiosk-satellite#1366).

- Add the `player` capability. `host.publishPlayer(key, title, listener)` offers a player under Settings > Media Player > Player, and `PlayerListener` hears when the user picks it, when the pick moves on and the transport commands. `PluginPlayer.update` shows the track, artwork, progress and the buttons in Now Playing, and `PluginPlayer.openAudio` gives a 16-bit PCM `AudioOutput` that plays through the kiosk's own output, so the echo canceller, the media volume and the assistant's duck apply to it. `AudioOutput.getTimestamp` reports when written frames are heard, for players that keep time with other speakers. Implement `PlayerQueue` for a queue the user edits in Now Playing and `PlayerLibrary` for a Music Library source with Discover, Search and Browse. Hello World offers a player that plays Creative Commons music from the Internet Archive, with a queue and a library. Document it in the new Players guide (kiosk-satellite-plugins#61).

### Changed

- The Wall Panels, Neon Dashboard and Live Cards examples name `minAppVersion` 2026.12.3 in their manifests, so a plugin started from one passes the Community Plugins check.
- docs/dashboard-skins.md says that a blurred `textShadow` is drawn again for every line of text on every frame and suggests a 1 px offset with no blur instead.
- The Neon Dashboard example's README says its skin keeps a blurred `textShadow` on purpose for the neon glow, and what that costs.
- Shizuku stays available while `stop()` runs, so a plugin can undo what it set up as root, such as iptables rules. During `stop()` the `executeShizuku` callback runs on KS's Shizuku thread, so `stop()` can wait for it within its three-second deadline. Once `stop()` returns, KS takes no new commands, lets a command already sent run to its timeout and discards its callback. Earlier Kiosk Satellite releases revoke Shizuku before `stop()`. Document it under Bounds and lifecycle in the Shizuku guide.

- Hello World publishes a **Demo amplitude** number for its Amplitude setting. Home Assistant shows it as a 0 to 100% slider in steps of 5, and a change saves the setting and shows under Chart readings.

- Hello World 1.1.0 needs Kiosk Satellite 2026.11.14 or newer. Its demos start off, so a fresh install does almost nothing until you turn a demo on: the greeting window, the chart, the status tile, the hardware keys, Voice Satellite and intercom states, the Music Assistant player and the Internet Archive player each have a switch in their group. The Music Assistant demo gets its own **Show Music Assistant player** switch. The voice skin demo follows only `voice.skin` until its skin is picked, and the device stats demo reads the screensaver mode when its settings page opens instead of at start.

### Fixed

- `tools/build.py` and `tools/test.py` pass `-encoding UTF-8` to `javac`. Where Java's default charset is not UTF-8, as on Windows with JDK 17 or older, a UTF-8 source with a character such as `·` in a string compiled into `Â·` with no warning.

- The Community Plugins check passes a repository that uses SHA-256 object names. GitHub names its release tag with 64 characters, and the README step accepted only the 40 of a SHA-1 repository (#92).

- Document that `night` in `getScreensaverAppearance` stays true for a Clock screensaver in a shared layout. It is now false only under a Now Playing player that fills the screen.

- Keep Community Plugins download counts steady. GitHub sometimes answers a release list with an empty page, which showed a plugin with 0 downloads. The refresh now asks again and never lowers a count from one refresh to the next.

- Updating a plugin that removes a field from a list setting's rows no longer fails with "Unknown plugin setting" when rows were saved. Kiosk Satellite drops the field from the saved rows, the way it drops a removed setting. Document it under Settings.

### Added

- Add `duplicate` to list settings. With `"duplicate": true`, the row editor on the kiosk and in Remote Admin offers Duplicate beside Delete. It opens a new row that holds a copy of the row on screen, action fields included, and Save adds it at the end of the list. A plugin cannot write action settings itself, so this is the way to copy a row with an action. It works for a nested list too. Older Kiosk Satellite releases ignore the field. Document it under Settings (kiosk-satellite#1357).

- Add `nowPlaying` to `getScreensaverAppearance` and `screensaver.appearance`. It is true while the Now Playing player is on screen, including a paused player and a shared layout, and the event fires when the player opens or closes over an unchanged view. `nowPlayingShared` is true while the screensaver view stays in sight beside the player. A plugin drawn over the screensaver can use them to get out of the way of the player (kiosk-satellite#1335).

- Document plugin update notices and the `getPluginUpdates` remote command. Plugin updates are checked a minute after the app starts and every 12 hours and never install automatically.

- Add `setScreensaverTint` and `clearScreensaverTint` for plugin screensavers. A screensaver can draw the stock widgets and At a Glance row over itself in one color, the way the Clock screensaver's Night mode does, for example when the room goes dark. The tint ends when that screensaver leaves the screen, so it never reaches another one. Only the `screensaver` capability is needed. Document it under Tint the widgets in the screensaver guide (kiosk-satellite#1299).

- Add `host.publishScreensaverView(key, title, factory, touch)`. With `touch` set, single taps reach the native screensaver's view and a double tap closes it, so a screensaver can have its own buttons. Motion, the wake word and the back button still close it. Older Kiosk Satellite releases throw `UnsupportedOperationException` or `LinkageError`. Document it under Take taps in the screensaver guide (kiosk-satellite#1282).

- Add `getScreensaverAppearance` and the `screensaver.appearance` event to `host.read`. They report whether the Clock screensaver shows its Night mode colors and give its night text, background and flip card colors as ARGB, so an overlay can switch colors with the clock. Document it under Clock Night mode in the KS API reference (kiosk-satellite#1250).

- Add `openKioskLink` to `host.control`. A plugin can run any `ks://` link a dashboard can, such as `ks://alarms`, so every screen with a link is reachable without a control for each. Lockdown Mode refuses it, and so do the links that open Android Settings or call a kiosk. Document it under Open a kiosk link in the KS API reference (kiosk-satellite#1213).

- Add the `openAlarms` and `hideAlarms` controls to `host.control`, so a plugin can open the Kiosk Satellite alarm list, or the alarm that rings next with `alarm: "next"`, and close it again (kiosk-satellite#1213).

- Show kiosk links and the alarm list in Hello World. The new **Kiosk link demo** group has a **Kiosk link** field and an **Open** button that runs it with `openKioskLink`, starting on `ks://alarms/next`. The new **Open the next alarm** and **Close the alarm list** actions call `openAlarms` and `hideAlarms`, and the **Last link** reading shows how the last one went. Hello World now declares `host.control` and needs Kiosk Satellite 2026.10.45 or newer, which the README now says. Document it under Try kiosk links in Getting started.

- Add `builtIn` to `getDashboards`. Home Assistant's own pages, such as Energy, History and Media, and the pages integrations add are now listed after the dashboards and apps, with no views, and the `dashboard` setting's picker offers them too. Older Kiosk Satellite releases leave them out. Document it in the KS API reference and under Pickers, lists and conditions in Creating plugins.

- Add the `action` setting type and `host.runAction`. The user picks any Kiosk Satellite action in the plugin's settings with the Gestures action chooser, and the plugin runs it by naming the setting, or a list row field such as `items.2.action`. Only the user chooses an action: `saveSettings` keeps action settings as the user saved them, `updateSettings` refuses them and the default must be `{}`. `runAction` needs no capability, reports errors through its callback, follows Lockdown Mode and allows four runs per second. Hello World's new **Action demo** group has a Run button for one action and a list of quick actions that show in its top bar's More menu. Hello World now needs Kiosk Satellite 2026.10.42 or newer. Community Plugins accepts the type. Document it under Action settings in Creating plugins.

- Add `playing` to `getSendspinPlayer` and the `sendspin.player` event, which now also fires when music starts or stops. It follows the player `sendspinControl` controls, the followed player when the kiosk follows one. Document it under The kiosk's player in Music Assistant, with an example that pauses the music and resumes it only if it was playing.

- Add `includeHidden` to `entity` settings and `entity` fields in `list` settings. With it, the entity picker also lists the entities Home Assistant hides, marked with the hidden icon. Older Kiosk Satellite releases ignore it. Document it under Choose an entity in Settings in Home Assistant.

- Document the barcode scanner's screen light button, which turns the screen white around a smaller preview at full brightness to light the code for a front camera, and which the kiosk remembers for the next scan. Document it under Scan a code in Camera.

- Add `minAppVersion` to the manifest, the oldest Kiosk Satellite release a plugin works on. Kiosk Satellite releases after 2026.10.39 refuse a plugin that needs a newer release at preview, install, update and fleet sync, with a message that names both versions, and Browse plugins shows the release it needs instead of Install or Update. Community Plugins now requires it on new submissions and checks that it names a published Kiosk Satellite release. Listed plugins keep passing without it. Hello World sets it to 2026.10.36. Document it under Minimum Kiosk Satellite version in Creating plugins.

- Document the Assistant 1 skin and Assistant 2 skin settings that replace Skin, so a voice skin can be picked for one assistant alone. `voice.skin` and `skinSelected` now follow the assistant answering the turn on screen, and while nothing shows they are true if either setting picks the plugin. Document it under When to draw in Voice skins and in the KS API reference.

- Add `launchApp` for `host.control` and `getLauncherApps` for `host.read`. A plugin can open only the apps added to the App Launcher. Kiosk Mode's Allowed Apps and Lockdown Mode apply. Document them under Open an app in the KS API reference.

- Show the newest SDK features in Hello World. The new **Device stats demo** group draws a native **Device stats** screensaver with `publishScreensaverView`, with a card for each of the kiosk's `getStats` readings that its **Tiles** list picks, `cpuClock` and `batteryTemp` among them. **Reading** in each row takes grouped plugin choices with their current values, which the plugin refreshes only while `settings.page` says the page is open. Each tile gets a chart, which the group claims with `"charts": ["*"]`. **Temperature warning** is a number field with `"input": "field"`. The **Use device stats screensaver** and **Restore screensaver mode** actions set and clear a `screensaver.mode` override, and the **Screensaver mode** reading shows `getScreensaverMode`. In the **Setup demo** group, **Device** shows an `emptyText` and `setSettingChoicesEnabled` turns it off while the address contains `fail`. Hello World now needs Kiosk Satellite 2026.10.36 or newer, which the README now says.

- Add `cpuClock` to `getStats`, the average clock of the active CPU cores in MHz. `cpu` is now null on a device that does not let an app measure CPU load, where it used to report the clock position. Document both under Read commands in the KS API reference.

- Add `batteryTemp` to `getStats`, the battery temperature in Celsius. It is null on a device without a battery or one whose battery has no temperature sensor. Document it under Read commands in the KS API reference.

- Add `host.setSettingChoicesEnabled(key, enabled)`, which turns a choices setting or list row field off while it cannot work and back on. Off, its picker and Refresh do not open. Document it under Plugin choices.

- Add `emptyText` for settings and list row fields with plugin choices. Their field and picker show it until the plugin lists any choices, in place of "No choices yet. Refresh to look for them." Document it under Plugin choices.

- Add the `settings.page` event. Kiosk Satellite sends `{"open": true}` when the plugin's settings page opens on the kiosk or in any Remote Admin browser and `{"open": false}` once it is closed everywhere, so a plugin can refresh its choice values only while someone looks. Document it under Know when the settings page is open in the Settings buttons and plugin choices guide.

- Add `"input": "field"` for `number` settings and list row fields. It shows a number field instead of a slider, for a wide range or an exact value, and lifts the 10000 step limit. Document it under Rich settings and hardware.

- Let a display group claim readings and charts with wildcards. `"*"` takes every one no other group names and `"sensor.*"` every reading of one type, for plugins that make their keys at runtime. Document them under Group settings, charts and readings.

- Add native screensavers. `host.publishScreensaverView(key, title, factory)` registers a screensaver drawn by an Android view, with the KS theme, fonts, icons and UI scale. Document it under Draw it natively in the screensaver guide.

- Add the `screensaver.mode` capability with the `getScreensaverMode`, `setScreensaverMode` and `clearScreensaverMode` commands, which let a plugin choose which screensaver shows while it runs. Document them under Switch screensavers in the screensaver guide. Community Plugins accepts the capability.

- Add plugin choices in list rows and grouped choices. A `string` field inside a list or nested list takes `"choices": "plugin"` under its dotted path, such as `panels.tiles.sensor`. A new `setSettingChoices(key, choices)` overload takes up to 2000 maps with a label, group, detail, value, category and icon, and the picker shows them the way the entity pickers do. Kiosk Satellite keeps the latest list across restarts. `getPluginSetup` takes and returns `choiceRevisions`. Document them in the Settings buttons and plugin choices guide.

- Add three submission rules to Submit your plugin. The plugin name can't be just a trademark or another product's name. The icon must be the author's own artwork or the unmodified logo of the service the plugin connects to, with a note in the README that the plugin isn't affiliated with that company. The README must include the Installation section with the Install in Kiosk Satellite button.

- Add the `openCalendar` and `hideCalendar` controls to `host.control`, so a plugin can open the Kiosk Satellite calendar on a view and day and close it again (kiosk-satellite#1062).

- Add the `ma` capability with `host.maCall(command, args, callback)`, which runs one Music Assistant API command such as `player_queues/play_media`, and `host.maSubscribe(key, filter, callback)` and `host.maUnsubscribe(key)`, which follow the Music Assistant events a filter names through `ks.ma.subscription.KEY` events. KS signs in with its own Music Assistant token and refuses sign-in, user, token and server configuration commands. Add the `getSendspinPlayer` read and the `sendspin.player` event, which give the kiosk's own Sendspin player and the Music Assistant player and server that stand for it. Hello World shows the kiosk's Music Assistant player and its volume under **Music Assistant player** and **Music Assistant volume** and adds a **Play or pause Music Assistant** action. Document all of them in the new Music Assistant guide. Community Plugins accepts the capability. Hello World now needs a Kiosk Satellite version with it.

- Check submit and remove requests opened through the GitHub API or the gh CLI. GitHub applies the issue form's label only on the website, so the check now also recognizes a request by its "Submit plugin:" or "Remove plugin:" title and adds the missing label.

- Run the Community Plugins check when a maintainer adds the submission or removal label to an issue by hand, as well as when the issue is opened or edited.

- Add the `barcode` and `camera` capabilities. `scanBarcode` opens the Kiosk Satellite scanner and answers with the code it reads and its format, and `cancelBarcodeScan` closes it. `openCamera` delivers frames from the device camera as the new `CameraFrame`, in luminance or NV21, until `closeCamera` or the time limit. Hello World gets a **Scan a code** action that publishes the code as readings and fires a `hello_world_barcode` event in Home Assistant, and a **Show camera preview** action that draws the frames in color in a small overlay with a brightness reading. Document both in the new Camera and barcodes guide. Community Plugins accepts both capabilities. Hello World now needs a Kiosk Satellite version with them.

- Hello World's author is now jxlarrea.

- Add the Install in Kiosk Satellite badge and an Installation section plugin authors copy into their README, with a one-click install button and manual steps, the way HACS repositories show theirs.

- Give Hello World an icon, the Kiosk Satellite mark, through the new `icon` manifest field. Community Plugins shows it.

- Add Community Plugins, the plugin directory on kiosksatellite.com and under **Plugin Manager > Browse plugins**. Authors submit a plugin through the new **Submit a plugin** issue form. A workflow checks it the way Kiosk Satellite checks an install and lists it in `community/plugins.json` once a maintainer approves it. `tools/community_plugins.py check` runs the same check from a clone. Add the optional `icon` manifest field, a 256 by 256 PNG under `assets/` that the directory shows. The README now covers submitting a plugin, and the guide it held moved to the new Getting started page.

- Document that a list row shows an `entity` field the way the entity picker does: its friendly name and state, and as the row title its icon and entity ID too.

- Document that overlays follow the kiosk's **Scale UI** setting. The context passed to `OverlayFactory.create` has a density that includes it, so `KsTheme.px`, dp and sp grow with it, and KS scales `OverlaySpec` sizes, insets and offsets and `setContentInsets` to match. A new scale builds the view again.

- Add settings buttons and plugin choices. A top-level `buttons` array puts buttons on the plugin's settings page, each closing its settings group, with an optional `confirm` dialog and `visibleWhen`. A press arrives as `settings.button` with a run the plugin reports on through `host.setupResult(run, state, message)`. `settings.cancel` ends a canceled, replaced or timed out run. `host.confirmSetup` asks the person a question partway through a run, answered through `settings.confirm`. A `string` setting with `"choices": "plugin"` lists what `host.setSettingChoices` publishes. Refresh arrives as `settings.choices`. Add `host.updateSettings(values)`, which saves only the named settings. The new **Setup demo** group tests a pretend address, pairs with a fingerprint question and finds devices that fill in a dependent setting. Document all of them in the new Settings buttons and plugin choices guide.

- Add voice skins. A plugin that declares the new `voice.skin` capability appears in **Voice Satellite > Appearance > Skin**, and while it is picked KS draws none of its own overlay for a turn. Add the `voice.overlay`, `voice.level` and `voice.skin` events and the `skinSelected` and `overlay` fields of `getVoiceState`, which tell a skin when to draw and how loud the voice is. Add the `voice.text` capability with `getVoiceText` and the `voice.text` event, which give the command, the answer and the tool lines as the Conversation settings allow. Add `getVoiceAppearance` and the `voice.appearance` event, which give a skin the Theme, Background, Text size and Reactive activity bar settings, and keep `voice.level` at 0 while Reactive activity bar is off. Add the optional `voiceSkinThumbnail` manifest field, which names the skin's picture in the Skin picker. Hello World is now a voice skin with a full screen look and a docked bubble, both with a ring that follows the voice and the conversation and both following the Appearance settings, and a thumbnail. Document all of them in the new Voice skins guide. Hello World now needs a Kiosk Satellite version with voice skins.

- Add the optional `headless` manifest field and `host.isHeadless()` for devices without a screen, such as an Echo Dot. A plugin that declares `overlay` or `screensaver` installs there only with `"headless": true`, and then checks `isHeadless()` to skip its display features. Document both under Devices without a screen.

- Document the SDK 1 `setWakeWordMuted` control, which mutes or unmutes wake word detection like Voice Satellite's Mute switch, and the `muted` field `getWakeWordState` now returns.

- Add the `ha` capability with `host.haCall(message, callback)`, which sends one Home Assistant WebSocket API command such as `call_service`, and `host.haSubscribe(key, message, callback)` and `host.haUnsubscribe(key)`, which follow triggers, events and templates through `ks.ha.subscription.KEY` events. KS signs in with its own token, numbers the messages and refuses credential commands. The Hello World Home Assistant demo now follows its entity with a state trigger under **Home Assistant trigger** and adds a **Toggle Home Assistant entity** action. Document both in the Home Assistant guide, which now covers reads, calls and subscriptions.

- Add `host.setContentInsets(left, top, right, bottom)`, which reserves space along the screen edges so Home Assistant pads its views, dialogs and toasts clear of a plugin's bar. The Hello World top bar reserves its depth while it shows. Document it, including the `--ks-content-inset-*` variables custom pages read.

- Add per-edge insets with `OverlaySpec.inset(left, top, right, bottom)` and `offset(x, y)`, which KS keeps on screen, `closeOnOutsideTouch` and `passOutsideTouch` for popups, and `enter`, `exit` and `transitionDuration` with fade, slide and scale transitions. Add `KsTheme.icon(name, role)` and `KsTheme.iconPath(name)`, which draw KS's own Material Design Icons. The top bar now slides in and out, and its new **More** button opens a menu under it that closes on an outside tap. Document all of them and the `LinkageError` fallback for older Kiosk Satellite versions.

- Document the SDK 1 `getCameraViews` and `getDashboards` reads, which list camera views by name and Home Assistant dashboards with their views, ready for `showCameraView` and `haNavigate`.

- Add `host.assetPath(name)` and `host.openAsset(name)`, which give plugin code a verified file from its own `assets/` folder, such as a font.

- Document that `haNavigate` accepts a query string and a fragment, and that it returns true once the page is on the view.

- Document the overlay threading contract: `showOverlay` and `hideOverlay` never block, and `create` and `onDestroy` run later on the main thread. Document that creating an overlay is the expensive part, so plugins should reuse a long-lived overlay, and that screenshots can miss native overlays.

- Find `d8.bat` on Windows in `tools/build.py`, and skip the two asset tests that need symbolic links or `?` and `#` in file names there.

- Add a List demo group with a Shortcuts list setting, whose rows open a page, a camera view or a nested list of menu entries, and Favorite page, Featured icon and Camera view picker settings. Camera view only shows while Use a camera view is on. Shortcuts received and Picker values under List demo readings show what `configure` received. Document the `list` setting type, which holds rows users add, edit, reorder and delete, with one nested list allowed. Document the `icon`, `dashboard` and `cameraView` picker types and the `visibleWhen` and `required` fields. Hello World now needs a Kiosk Satellite version with these setting types.

- Document the `secret` setting type for passwords, tokens and API keys. Kiosk Satellite masks it in the Plugin Manager and Remote Admin and reports a saved value as `__set__` in `listPlugins` and `getPluginState`.

- Add `KsTheme.styleSlider`, which styles a `SeekBar` like the Kiosk Satellite sliders, and a slider to the Hello World top bar.

- Add SDK 1 native overlays: with the `overlay` capability, `host.showOverlay(key, spec, factory)` shows a plugin's own Android view over the kiosk, from a small anchored bar to a full screen panel, and `hideOverlay(key)` removes it. `OverlaySpec` sets the anchor, size, inset, whether back closes it, whether it draws on top in the voice overlay's slot over the screensaver and camera views and whether touches pass through. `KsTheme` passes the KS colors, radii, spacing and Rubik typeface, with card and pill button helpers, and restyles live overlays when the theme changes. Back sends `overlay.closed`. Add Show top bar, Hide top bar, Show full screen overlay, Show edge glow and Hide edge glow actions that demonstrate a bar, a full screen card and a visual-only animated glow on top, and an overlay guide.

- Document the new limit of 50 settings per plugin, up from 20.

- Compile the SDK against the Android platform in `tools/build.py` and `tools/test.py`, since the overlay classes use Android views.

- Add the SDK 1 `getIntercomState` read and `intercom.state` event, which follow this kiosk's intercom with the same state, other kiosk and Do not disturb values as its ESPHome entities. Add an Intercom demo group that shows them under Readings while Show intercom state is on. Document the states and how long ended and missed hold.

- Add the SDK 1 `getVoiceState` read and `voice.state` event, which follow this kiosk's Voice Satellite turns through idle, listening, processing and responding, realtime conversations included. Add a Voice Satellite demo group that shows the state under Readings while Show Voice Satellite state is on. Document the states, the read and event pairing and the fallback for older Kiosk Satellite versions.

- Add SDK 1 gesture triggers: declare `triggers` in the manifest and call `host.fireTrigger(id)` so a gesture mapped to the trigger runs its action. The Hardware keys demo declares a Hardware key trigger and fires it for each press. Document the manifest field, the four fires per second limit, the errors and the fallback for older Kiosk Satellite versions.

- Document the SDK 1 `setVolume` control and the `channel` argument of `getVolume`, covering the master, media, assistant and intercom volumes, and the `device.volume` event now firing for all four.

- Add a Hardware keys demo group that subscribes to `device.key` while Show hardware keys is on and shows the last key, its scan code and a press count under Readings. Document the SDK 1 `device.key` event, its payload, filtering of typed text and its queue limit.

- Add a Status tile demo group that publishes a Hello World demo tile on the Remote Admin Overview Status panel, with a toggle, a level selection and a text setting. Document the SDK 1 status tile API, its limits, lifecycle and the `getPluginStatusTiles` remote command.

- Keep each demo together using manifest display groups. Chart demo settings are followed by the chart and Chart readings. Home Assistant and Shizuku each have dedicated reading groups below their settings.

- Add a Home Assistant demo with the shared entity picker and live state and detail readings. Document SDK 1 entity reads, subscriptions, availability, reconnection and lifecycle rules.

- Document the expanded SDK 1 device snapshot with RAM, internal storage, IP addresses, battery and display readings, including units, null values and polling guidance.

- Document the SDK 1 device codename, board, manufacturer and ordered ABI fields available through `getDeviceInfo` without root or Shizuku.

- Add a Logo size slider to the DVD screensaver demo, from 50% to 200% with the original size at 100%. Size changes save automatically and keep the logo inside its available viewport.

- Bundle screensaver HTML, CSS, JavaScript, images and fonts under assets and load them on demand through the SDK. Move the DVD demo to separate files, retain its color settings and document asset validation and package limits. Raise the inline HTML limit to 512 KiB.

- Add SDK 1 screensaver rendering and a bouncing DVD Logo demo with Logo color and Background color settings. Document stock settings, lifecycle, document limits and fleet behavior.

- Add an opt-in Shizuku demo group to Hello World with process identity, Android version and kernel version diagnostics. Publish results as live readings, handle unavailable access and ignore stale callbacks without affecting the greeting or chart.

- Add optional SDK 1 Shizuku access, documentation and a separate read-only identity example.

- Demonstrate live readings in KS with numeric values, confirmed states, a history sample count and multiline text. Document automatic display of existing SDK 1 entities without an ESPHome connection.

- Document SDK 1 dashboard URL reads and change notifications, with component redaction and an updated read-only example.

- Add SDK 1 writable switches with boolean commands and confirmed states. Hello World exposes its chart toggle and the entity guide documents the protocol limits and migration steps.

### Changed

- Update the plugin description to explain that Hello World showcases SDK capabilities and serves as a starting point for other plugins.

## 1.2.0

### Fixed

- Take release package versions from the GitHub tag automatically. Generate matching manifests and package filenames without requiring a source manifest version bump. Local builds can use `--version` too.

- Handle dotted Android platform directories such as `android-37.0` without crashing. Release builds explicitly select Android 35 and tests cover mixed platform installations.

### Changed

- Lead the README with the plugin SDK, documentation and getting started steps before introducing the Hello World template.

- Document automatic setting saves and the on-device text edit dialog.

- Document the entry row update check and info modal, automatic stop and resume during updates and rollback after failed activation.

- Rename the settings feature to Plugin Manager and hide its follow-up controls while the master switch is off.

### Added

- Support SDK 1 grouped bar charts in regular and mini layouts and add a Chart type selector to Hello World.

- Add SDK 1 numeric, text and binary sensors plus writable selects, with validated metadata, unknown readings and confirmed select callbacks.
- Demonstrate all four entity types in Hello World and document repository update steps.

- Add SDK 1 regular and mini chart publication and removal with bounded history, sample inspection and an existing-repository migration guide.
- Expand Hello World to showcase every settings control, groups and a live simulated chart with a sampler that stops with its session.

- Consolidate all features into the first public SDK 1. Document KS reads, passive events and transient controls and add a buildable screen and screensaver observer.
- Add a release-triggered GitHub Actions build and document required Actions asset publication and developer-only ZIP testing.

- Document reusable plugin actions for gestures, optional drawer shortcuts and optional Home Assistant buttons.

- Document SDK 1 native files, rich settings, runtime status and RGB entities and vendor host interfaces.

- Document the persistent Enable Plugins master switch, paused plugin behavior and state commands.
- Document local ZIP testing through the Developer Tools group on the kiosk and remote admin.

## 1.0.1

### Changed

- Use `kiosk-satellite-plugin.json` as the single manifest in the repository, release assets and plugin ZIP.
- Discover plugins through the latest stable GitHub release with a separate checksum and README from the release tag.
- Consolidated plugin installation and SDK documentation in the Hello World repository.
- Included the SDK consistency check alongside the template's build and test tools.

## 1.0.0

- Floating Hello World window with a configurable greeting and button counter.
- Settings and commands for the Kiosk Satellite plugin subpage.
- Standalone source repository with compile-time SDK, tests and release descriptor generation.
- GitHub repository installation with a manifest and README preview.
