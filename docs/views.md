# Plugin views

A plugin that declares the `view` capability can offer up to four full-screen views alongside Calendar, To-do and Music Library. Users can place plugin views in the Compass cross, add them as Quick Controls tiles, open them from gestures or `ks://view/<pluginId>/<viewKey>` links and control access per role under Users & Roles.

Kiosk Satellite draws the outer chrome around every plugin view so it matches the built-in views automatically:

- The shared light and dark ground color (`KsTheme.groundColor()`).
- The top-left eyebrow with the view title, an optional breadcrumb trail and the live user profile switcher pill when manual profile switching is enabled.
- Optional centered mode tabs (dropping to a second header row on narrow portrait screens).
- Optional header action buttons (moving the primary action to a bottom-right floating action button on narrow portrait screens).
- A Back button whenever the view enters a sub-step, plus a Close button that hides automatically when the view sits at the Compass center.

A view's body can be built either in Java with Android views (`PluginViewFactory`) or declaratively in JSON (`template`), including in a plugin without code.

Plugin views need Kiosk Satellite 2026.12.29 or later.

## Manifest declaration

Add `"view"` to `capabilities` and list up to four views under `"views"`:

```json
{
  "capabilities": ["view"],
  "views": [
    {
      "key": "hello-board",
      "title": "Hello Board",
      "icon": "mdi:view-dashboard-outline",
      "layout": "standard",
      "quickControls": true,
      "tabs": [
        { "id": "overview", "label": "Overview", "icon": "mdi:compass-outline" },
        { "id": "tasks", "label": "Tasks", "icon": "mdi:checkbox-marked-circle-outline" }
      ],
      "actions": [
        { "id": "add", "label": "Add item", "icon": "mdi:plus", "primary": true },
        { "id": "reset", "label": "Reset", "icon": "mdi:refresh" }
      ]
    },
    {
      "key": "hello-template",
      "title": "Hello Pulse",
      "icon": "mdi:pulse",
      "layout": "standard",
      "template": "views/hello-template.json"
    }
  ]
}
```

| Field | Meaning |
| --- | --- |
| `key` | View key (`[a-z][a-z0-9_-]{0,39}`), unique within the plugin. Combined with the plugin ID as `<pluginId>/<key>` |
| `title` | Display title shown in the eyebrow, Compass picker, Quick Controls and Users & Roles (1 to 60 characters) |
| `icon` | Optional MDI icon name such as `mdi:compass-outline` |
| `layout` | Optional. `"standard"` (default) reserves the top header bar above the body. `"full_bleed"` extends the body edge to edge behind translucent floating header pills |
| `template` | Optional path under `assets/` to a JSON template file (up to 128 KB). Required for every view in a plugin without `entryClass` |
| `quickControls` | Optional boolean (`true` by default). When true, the view is offered as an item for Quick Controls |
| `tabs` | Optional list of up to 6 mode tabs (`{id, label, icon?}`). The first tab is selected initially |
| `actions` | Optional list of up to 3 header actions (`{id, label, icon?, primary?}`) |

## Java views

Register each non-template view during `KioskPlugin.start` with `host.registerView(key, factory)`:

```java
host.registerView("hello-board", new BoardFactory());
```

`PluginViewFactory.create(Context context, KsTheme theme, KsViewContext viewContext)` runs on Android's main thread when the view is mounted in Compass or opened over the dashboard. All lifecycle callbacks run on the main thread:

- `onShow(View view, List<String> args)` runs right after `create`, each time the user swipes to the view or opens it. It also runs when a view already on screen receives new deep-link arguments from `ks://view/<pluginId>/<viewKey>/<arg1>/...`.
- `onHide(View view)` runs when the user swipes away or closes the view, right before `onDestroy`. Pause animations or timers here.
- `onThemeChanged(View view, KsTheme theme)` runs live whenever the kiosk switches between light and dark themes or updates its palette.
- `onUserChanged(View view, Map<String, Object> user)` runs immediately when the active user changes from the eyebrow profile switcher, Vision Match or Voice Match.
- `onLayoutChanged(View view, KsViewContext viewContext)` runs when `viewContext.layoutClass()` (`"roomy"`, `"short"` or `"narrow"`) or `viewContext.headerInsetDp()` changes.
- `onTabSelected(View view, String tabId)` runs when the user picks a mode tab in the shared header.
- `onAction(View view, String actionId)` runs when the user taps a header action button or narrow-screen floating action button.
- `onBack(View view)` runs when `canGoBack` is set on the header and the user presses Back. Return `true` when your view handled a sub-step or `false` to let Kiosk Satellite close the view or return to the Compass center.
- `onDestroy(View view)` runs when the platform view is disposed. The next visit calls `create` again, so keep anything that must last in the plugin and not in the view.

### Matching Kiosk Satellite surfaces and typography

`KsTheme` exposes the same Material 3 color roles, Rubik display font and rounded card surfaces that Calendar and To-do use:

- `theme.groundColor()` returns the shared view ground color behind raised cards.
- `theme.raisedCard()` returns a 24 dp rounded card drawable (`surfaceContainer` in dark mode, `surfaceContainerLowest` with an `outlineVariant` border in light mode).
- `theme.panel()` returns a 16 dp rounded nested container drawable (`surfaceContainerHigh`).
- `theme.rowBackground()` and `theme.tappableRow(selected)` return 12 dp rounded row drawables with ripple feedback.
- `theme.styleText(...)`, `theme.stylePill(...)`, `theme.styleSlider(...)` and `theme.icon(...)` style text, buttons, sliders and MDI icons across light and dark themes.

### Sub-steps and dynamic headers

When a user drills into an item inside your view, update the shared eyebrow trail and reveal the header Back button with `KsViewHeader`:

```java
viewContext.setHeader(
    KsViewHeader.create()
        .trail(itemTitle)
        .canGoBack(true)
);
```

When `onBack` returns to the top level of your view, call `viewContext.setHeader(KsViewHeader.create())` to clear the trail and hide the Back button. `KsViewHeader` can also replace the manifest's `tabs` or `actions` dynamically at runtime.

### Touch handling inside Compass

Compass lets users swipe horizontally and vertically between views. Kiosk Satellite automatically inspects the Android view hierarchy under each touch down:

- A scrollable view such as `ScrollView`, `NestedScrollView`, `RecyclerView` or `ListView` scrolls normally until it reaches its top or bottom edge, where an outward swipe hands off to Compass cleanly.
- `SeekBar` and `AbsSeekBar` claim horizontal drags automatically.
- For custom interactive canvases, drag strips or pan surfaces, call `viewContext.claimTouch(targetView, claimHorizontal, claimVertical)` so drags starting on `targetView` stay with your view while drags elsewhere still swipe Compass.

In `"full_bleed"` layout mode, pad any top HUD controls by `theme.px(viewContext.headerInsetDp())` so they sit below the floating translucent header pills across tablet, Echo Show 5 and narrow portrait phone screens.

## Declarative template views

A view with `"template": "views/my-view.json"` renders through Kiosk Satellite's native Flutter template engine at display frame rate without Android platform views. If every declared view specifies `"template"`, the plugin needs no `entryClass` and no `plugin.jar`.

Template views use the same building blocks and `=expression` bindings as [native dashboard template cards](dashboard-cards.md), plus full-view extensions:

- `type: "scroll"` (`direction: "vertical"` or `"horizontal"`, `padding`, `gap`, `children` or `items` + `template`) and `scroll: "vertical"` on `row` or `column`.
- `type: "grid"` (`min_tile_width` or fixed `columns`, `gap`, `tile_height` or `aspect`, `children` or `items` + `template`) for responsive multi-column grids across tablet, compact and phone screens.
- `user` bindings: `user.id`, `user.name`, `user.isGuest`, `user.color`, `user.personEntity`, `user.role`, `user.roleName` and `user.isAdmin`, updating live when the eyebrow user switcher changes profiles.
- `view` bindings: `view.id`, `view.key`, `view.title`, `view.tab`, `view.trail`, `view.layout` (`"roomy"`, `"short"`, `"narrow"`), `view.dark`, `view.fullBleed`, `view.headerInset` and `view.args`.
- `state` bindings: local reactive variables updated by `{"action": "view-state", "vars": {...}, "trail": "Detail", "back": true}` without needing Java code. When `"back": true` is passed, the previous state and trail are pushed onto the view's Back stack and the shared header Back button pops them automatically.
- Root `"tabs"` and `"actions"` in the template JSON, where `"actions"` maps each header action ID to a declarative action object (including `"input"` prompts, `"view-state"`, `"view-tab"`, `"view-back"`, `"view-close"`, `"navigate"` and `"plugin-command"`).
- `config` bindings to the plugin's saved settings and `data.<key>` bindings to live data published from Java with `host.publishCardData(key, map)`.

## Links, commands and permissions

Every plugin view has a kiosk link:

```text
ks://view/<pluginId>/<viewKey>
ks://view/<pluginId>/<viewKey>/<arg1>/<arg2>
```

When the view is placed in the Compass layout, opening its link or tapping its Quick Controls tile slides Compass directly to that slot. Otherwise the view opens over the active screen with its Close button and dismisses back to where the user was.

Plugins with `host.read` can list available views via `getPluginViews`. Plugins with `host.control` can open or close views via `openPluginView` (`{id: "<pluginId>/<viewKey>", args?: [...]}`), `hidePluginView` or `openKioskLink`.

Under **Settings > Users & Roles**, each role has a **Plugin views** permission (enabled by default for Admin and Household, off for Restricted and Guest) and an **Allow all plugin views** toggle that can narrow access to specific `<pluginId>/<viewKey>` views per role. Disallowed Compass slots and Quick Controls tiles collapse automatically for that user.

### In the Compass layout

Only the user can add a view to Compass. `getPluginViews` says whether they did, with `inCompass` true for a view in the center or on a side:

```java
host.executeCommand("getPluginViews", Collections.emptyMap(), (ok, data, error) -> {
    if (!ok) return;
    for (Object item : (List<?>) data) {
        Map<?, ?> view = (Map<?, ?>) item;
        if ("hello-world/hello-board".equals(view.get("id"))) {
            showCompassHint(!Boolean.TRUE.equals(view.get("inCompass")));
        }
    }
});
```

`inCompass` follows the active user. A view on a side that their role cannot open is false. Kiosk Satellite fires no event when the layout changes, so read it again when you need it, such as in `onShow` or on the `user.state` event. Kiosk Satellite releases up to 2026.12.29 leave `inCompass` out.

### Know when the user comes and goes

A Java view has `onShow` and `onHide`. They run the same way for a Compass swipe and for a view opened from a link, gesture or Quick Controls tile.

A plugin with `host.read` can also subscribe to `navigation.view`, which is the way to follow a template view. The user is on your view while `view` is `plugin_view` and `id` is your view's `<pluginId>/<viewKey>`. They left it when the next event names anything else. `getNavigationView` reads the same thing at any time.

The two differ when something covers the view. A camera view or Now Playing on top changes `navigation.view` but does not run `onHide`, since your view is still open under it. The screensaver changes neither. Follow `screensaver.state` for that.

## Hello World examples

Hello World ships three complete views in [ViewDemo.java](../src/example/hello/ViewDemo.java) and [assets/views/hello-template.json](../assets/views/hello-template.json):

- **Hello Board** (`hello-world/hello-board`): standard Java view with three mode tabs, primary and secondary header actions, live user profile banner, responsive two-column and narrow single-column layouts, checklist sub-step navigation with `KsViewHeader` and a custom `claimTouch` scrub strip.
- **Hello Canvas** (`hello-world/hello-canvas`): full-bleed animated Java canvas behind floating translucent header pills, using `headerInsetDp()` for its HUD card and claiming touches only on its center control pad.
- **Hello Pulse** (`hello-world/hello-template`): declarative JSON template view with responsive `grid` tiles, `arc` and `progress` gauges, an `"input"` note prompt, `view-state` sub-step drill-down, interactive `slider`, `toggle` and `checkbox` controls and live data from `publishCardData("pulse", ...)`.
