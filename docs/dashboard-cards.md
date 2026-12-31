# Native dashboard cards

A plugin with the `dashboard.card` capability brings cards for Kiosk Satellite's native dashboards. They join **Add card** on the kiosk and in Remote Admin, next to the built-in cards of their kind, with settings the card editors draw from the manifest.

A card is drawn from a **template**: a tree of building blocks whose values bind to Home Assistant state, the card's settings, the skin and the time. Flutter draws templates at the display's frame rate. There are three ways to draw a card, from no code to full control:

| Way | Code | What it draws |
| --- | --- | --- |
| [Template blocks](#templates) | None | Text, icons, boxes, rows, rings, sliders and the rest, animated |
| [Vector drawings](#vector-drawings) | None | Shapes, paths and text you place yourself, with animation channels and touch |
| [Texture cards](#texture-cards) | Java | Anything, drawn by your code into a surface |

A code plugin can also [publish data](#card-data) its templates read, such as values to show or a whole drawing.

Skins use the same templates to replace the look of built-in cards. See [Card looks](dashboard-skins.md#card-looks).

[examples/neon-dashboard](../examples/neon-dashboard) brings a template card and a vector card without code. [examples/live-cards](../examples/live-cards) publishes card data and draws a texture card.

Native dashboard cards need Kiosk Satellite 2026.12.3 or later. Older releases refuse a manifest that declares `dashboard.card`.

## Manifest

```json
"capabilities": ["dashboard.card"],
"dashboard": {
  "cards": [
    {
      "key": "fan-ring",
      "name": "Fan Ring",
      "description": "A ring that fills with the level and a spinning icon while on.",
      "icon": "mdi:fan",
      "group": "controls",
      "template": "cards/fan-ring.json",
      "size": {"columns": 4, "rows": 3},
      "settings": [
        {"key": "entity", "type": "entity", "name": "Entity", "domains": ["fan", "light"]},
        {"key": "label", "type": "text", "name": "Label", "placeholder": "From the entity"},
        {"key": "speed", "type": "number", "name": "Spin speed", "min": 30, "max": 720, "step": 30, "default": 240},
        {"key": "spin", "type": "switch", "name": "Spin while on", "default": true}
      ]
    }
  ]
}
```

| Field | Meaning |
| --- | --- |
| `key` | Lowercase letters, digits and hyphens, starting with a letter. Unique in the plugin. A card's type on a dashboard is `plugin:PLUGIN_ID/KEY` |
| `name` | The card's name in Add card and at the top of its settings, at most 40 characters |
| `description` | Optional, under the name in Add card, at most 120 characters |
| `icon` | Optional `mdi:` icon for Add card |
| `group` | Optional. `controls`, `information` (the default) or `layout`: where Add card lists it |
| `template` | The card's [template](#templates) under `assets/`, a JSON object of at most 64 KB |
| `size` | Optional `columns` and `rows`, 1 to 12, on a section's 12 column grid when the card is added. `rows` can be `"auto"` for a card [as tall as what it draws](#size-to-content) |
| `settings` | Optional. Up to 24 [settings](#settings) |
| `popup` | Optional. The card's [own popup](#the-cards-own-popup): `template`, and a `name` and an `icon` for its header |

A card's `name` is separate from the plugin's own `name` at the top of the manifest, which the Plugin Manager and the plugins directory show. Name the card the way the built-in cards are named, after what it shows and without the word "card": `Leak` stands beside `Light` and `Thermostat`. The plugin's name can say more, such as `Leak Card`.

A plugin brings up to 16 cards. A card whose plugin is off or removed shows its type name on the dashboard, as an unknown card does, and comes back when the plugin does.

### Settings

Each setting is a row in the card's settings, on the kiosk and in Remote Admin, in a group named after the card or in [one you name](#settings-groups). Its value is stored on the card under its `key` and reads as `config.KEY` in the template. A setting the card has not stored yet reads as its `default`.

| `type` | Row | `default` |
| --- | --- | --- |
| `text` | A text field | Text |
| `template` | A Home Assistant template field, several lines | Text |
| `number` | A stepper. `min`, `max` and `step` are whole numbers | A whole number |
| `switch` | A switch | `true` or `false` |
| `entity` | An entity picker. `domains` lists up to 8 domains it offers | An entity ID |
| `entities` | A list of entities, each stored as `{"entity": "light.desk"}` | A list of entity IDs |
| `select` | A dropdown of 1 to 24 `options`, each `{"value": "ring", "label": "Ring"}` | An option's value |
| `color` | Default or a color | A color name or `#rrggbb` |
| `icon` | An icon picker | An `mdi:` name |
| `list` | Rows the user adds, orders and removes, each with [fields of its own](#list-settings) | None |

Keys are lowercase letters, digits and underscores. `type`, `grid_options`, `visibility`, `tap_action`, `hold_action`, `double_tap_action`, `view_layout`, `layout_options` and `background_color` belong to the dashboard and cannot be setting keys. A setting named `entity` is the card's entity: Kiosk Satellite subscribes to it, the template reads it as `entity` and the card's own tap and hold act on it unless the template sets its own.

Every plugin card also gets the Actions, Visibility and Size every card has.

### Settings groups

A card with many settings can sort them into groups, the collapsible ones the built-in cards have. Give a setting a `group`, the title of the group it goes in:

```json
"settings": [
  {"key": "entity", "type": "entity", "name": "Entity", "group": "Data source"},
  {"key": "attribute", "type": "text", "name": "Attribute", "group": "Data source"},
  {"key": "series_color", "type": "color", "name": "Series color", "group": "Chart style"},
  {"key": "show_legend", "type": "switch", "name": "Show legend", "group": "Chart style"}
]
```

- A title is at most 40 characters. Settings with the same `group` share one group, wherever they are in the list.
- Groups show in the order their first settings come in the manifest. The first group is open when the card's settings open and one group is open at a time.
- A setting without a `group` goes in the group named after the card, which takes its place in the same order.
- Actions, Visibility and Size follow your groups, so pick other titles for yours.
- The group is not stored on the card. You can add, rename or remove groups in an update and the cards on people's dashboards keep their settings.

Kiosk Satellite releases up to 2026.12.45 refuse a manifest with a `group` on a card setting, so set `minAppVersion` to `2026.12.46` or later.

### List settings

A `list` setting keeps rows on the card, each with the same fields, such as the doors a Door card watches:

```json
{
  "key": "doors",
  "type": "list",
  "name": "Doors",
  "addTitle": "Add door",
  "maxItems": 24,
  "row": {"title": "label", "subtitle": ["contact", "lock"]},
  "fields": [
    {"key": "label", "type": "string", "title": "Name", "required": true},
    {"key": "contact", "type": "entity", "title": "Open/close sensor", "domains": ["binary_sensor"]},
    {"key": "lock", "type": "entity", "title": "Lock", "domains": ["lock"]}
  ]
}
```

Its `fields`, `row`, `addTitle`, `maxItems`, `minItems` and `duplicate` are those of a plugin's own [list setting](creating-plugins.md#pickers-lists-and-conditions), and both card editors draw it with the same row editor. So the fields say `title` where a card setting says `name`, and their types are `string`, `boolean`, `number`, `select`, `color`, `entity`, `icon`, `dashboard` and `cameraView`. A row takes no `action`, no `choices` from code and no list inside it. A list holds up to 32 rows.

The template reads the rows as a list of objects, `config.doors`, with each field under its key. A field the user left empty reads as empty text or is missing. Each card on a dashboard keeps its own rows, and they travel with the dashboard: to the fleet, into an exported file and back.

Kiosk Satellite releases before 2026.12.10 refuse a manifest with a `list` card setting, so set `minAppVersion` to `2026.12.10` or later.

### The card's own popup

A card can bring a popup of its own: a second template that opens in the sheet a Popup card uses, drawn with the same card's settings as `config`.

```json
{
  "key": "door",
  "name": "Door",
  "template": "cards/door.json",
  "popup": {"template": "cards/door-details.json", "name": "Doors", "icon": "mdi:door"}
}
```

A tap on the card opens it, unless the card's template or the user's **Tap** setting picks another action. The editors show it as **Default (Popup)**. A block opens it with `{"action": "popup"}`, which also takes a [`confirmation`](#actions). `name` and `icon` go in the sheet's header, the card's own when left out.

The popup is as tall as what its template draws, as a card [sized to its content](#size-to-content) is, and the sheet scrolls once it is taller than the screen. So the rules for such a card hold: a `texture` block needs a `height` and a column's `flex` children take the height of their content. Nobody adds the popup to a dashboard or links it. It closes like any popup, and [`navigation.view`](ks-api.md#navigation-view) reports it as `popup`.

Kiosk Satellite releases before 2026.12.10 refuse a manifest with `popup`, so set `minAppVersion` to `2026.12.10` or later.

#### Open it on the row that was tapped

A `popup` action can name values for the popup in `let`. In a `repeat`, that hands it the row under the finger:

```json
{
  "type": "repeat",
  "items": "=data.announcements",
  "template": {
    "type": "text",
    "text": "=item.title",
    "tap": {
      "action": "popup",
      "let": {"selected": "=item", "position": "=index", "mode": "details"}
    }
  }
}
```

The popup's template reads them by name, as it does the names of a block's [`let`](#blocks):

```json
{
  "type": "column",
  "children": [
    {"type": "text", "text": "=selected.title", "visible": "=selected != null"},
    {"type": "text", "text": "=selected.body", "visible": "=selected != null"},
    {"type": "text", "text": "Pick an announcement on the card", "visible": "=selected == null"}
  ]
}
```

- You pick the names. A value is a constant, an expression or a map or list of them, and each can read those before it. The action's `confirmation` can read them too.
- The values are worked out at the tap and copied. The popup keeps the row it was opened with when the list changes order or the row goes away. `data`, `config` and entity states in the popup still follow what is live.
- A value is plain data: text, a number, `true` or `false`, null, a list or a map. A color arrives as `#rrggbbaa`, which every color key reads.
- They are gone once the popup closes. A name the popup was not given reads as null, as when the user's **Tap** setting opens the popup from the whole card, so draw something for that case.
- It works on a block's `tap`, `hold` and `double_tap` and on a `hit` in a [vector drawing](#touch). With [`input`](#ask-for-a-text-a-date-or-a-time), the values can read the answer as `value`.

Kiosk Satellite releases up to 2026.12.45 ignore `let` on an action and open the popup without the values. Set `minAppVersion` to the release after it when the popup needs them.

### Size to content

A card whose content grows and shrinks, such as a list of the doors left open, can be as tall as what its template draws:

```json
"size": {"columns": 12, "rows": "auto"}
```

The card measures its template each time it draws. The view, a stack or a popup then lays out around that height, as around a Markdown card. A popup's sheet grows with the card and scrolls once it is taller than the screen, so a long list needs no paging. The card takes two rows until it has drawn once.

The card's **Size** settings show **Fit to content**, on from the start. Someone who turns it off gives the card a fixed number of **Rows**, and what does not fit is cut off.

The template gets no height to fill in such a card:

- A column's `flex` children and spacers take the height of their own content.
- A `texture` block needs a `height`. A `vector` block without one draws at its `view_box` size, and an `image` without one at its own size.
- A `stack` is as tall as its largest child.

Kiosk Satellite releases before 2026.12.10 refuse a manifest with `"rows": "auto"`, so set `minAppVersion` to `2026.12.10` or later.

## Templates

A template is a JSON object: one block, which may hold others. The card's material comes from the skin, and the card's own tap and hold run unless the root block sets its own.

```json
{
  "type": "row",
  "fill": true,
  "gap": 12,
  "children": [
    {"type": "icon", "icon": "=card.icon", "color": "=card.active ? card.color : skin.muted"},
    {
      "type": "column",
      "flex": 1,
      "align": "start",
      "children": [
        {"type": "text", "text": "=card.name", "weight": "medium"},
        {"type": "text", "text": "=card.state", "size": "=size.state", "color": "skin.muted"}
      ]
    }
  ]
}
```

Any value can be an [expression](#expressions): text that starts with `=`. Text with `{{ }}` in a `text` block is a Home Assistant template, rendered by Home Assistant as on the Markdown card.

### Blocks

| `type` | Keys |
| --- | --- |
| `box` | `child` or `children`, `width`, `height`, `padding`, `margin`, `align`, `fill` (a color or `{"gradient": {"type": "linear", "begin": "left", "end": "right", "colors": [...], "stops": [...]}}`, `radial` or `sweep`), `radius`, `border`, `border_width`, `clip` |
| `row`, `column` | `children`, `gap`, `justify` (`start`, `center`, `end`, `between`, `around`), `align` (`start`, `center`, `end`, `stretch`), `fill` (take the whole width or height). A child with `flex` shares the room left |
| `stack` | `children` drawn over each other. A child with `position` `{left, top, right, bottom}` sits there, else at its `align`. A stack fills its space. In a row or column it takes the size of its largest child, or its own `width` and `height` |
| `text` | `text`, `size`, `weight` (`light`, `medium`, `semibold`, `bold`), [`font`](#fonts), `color`, `align` (`start`, `center`, `end`), `max_lines`, `line_height`, `spacing`. `items`, `separator` and `more` draw [a list that fits](#a-list-that-fits) |
| `icon` | `icon` (an `mdi:` name), `size`, `color` |
| `image` | `src` (`asset:FILE` under `assets/`, a Home Assistant image path or URL, or `player.artwork`), `width`, `height`, `fit` (`cover`, `contain`, `fill`), `radius` |
| `path` | `d` (SVG path data), `view_box` `[width, height]` (24 by 24 by default), `fill`, `stroke`, `stroke_width`, `width`, `height` |
| `arc` | A ring: `value` (0 to 1), `size`, `width`, `start` and `sweep` in degrees clockwise from 3 o'clock (135 and 270 by default), `color`, `track` |
| `progress` | A bar: `value` (0 to 1), `direction` (`up` for a vertical bar), `width`, `height`, `radius`, `color`, `track` |
| `slider` | `value`, `min`, `max`, `step`, `direction`, `height`, `radius`, `color`, `track` and `on_change`, an action run with `value` when the finger lifts |
| `toggle` | A switch: `value`, `color` and `on_change`, an action run with the new `value`. Without `on_change` it toggles the card's entity |
| `checkbox` | A checkbox the skin draws: `value`, `size` (its width and height, an icon's by default), `color` and `on_change`, an action run with the new `value`. Without `on_change` it only shows its value, and a touch goes to the block's own `tap` or to the card |
| `spacer` | Room: `size`, or the room left in a row or column |
| `repeat` | `items` (a list), `as` (the name each item reads as, `item` by default), `template` (a block drawn for each item, with `index`), `direction` (`column`, `row` or `wrap`), `gap`. At most 50 items |
| `vector` | A [vector drawing](#vector-drawings) |
| `texture` | A [texture card](#texture-cards) surface |

Every block also takes:

| Key | Meaning |
| --- | --- |
| `visible` | Drawn only while true. A hidden block takes no room: a `row`, a `column` and a `repeat` leave out the `gap` before it and its `flex` share. Kiosk Satellite releases up to 2026.12.21 keep both, so optional blocks leave empty bands there |
| `opacity` | 0 to 1 |
| `animate` | `true`, milliseconds or `{"duration": 300}`: changes of size, color, fill, opacity and an `arc`'s or `progress`'s value ease into place |
| `spin` | `{"speed": 240, "while": "=card.active"}`: turns at that many degrees a second while `while` holds |
| `tap`, `hold`, `double_tap` | An action for that block alone |
| `let` | Names values for the block and everything in it: `{"open": "=filter(config.doors, d => state(d.contact) == 'on')"}`. Each is worked out once per draw and can read those before it. Read them by name, such as `=len(open)` |

The root block can set `"shell": false` to draw without the card's material.

A `toggle` and a `checkbox` are drawn by the skin, so they match the dashboard the card is on: a box that fills with a tick on Default, a frosted box on Glass, an ink box ticked by hand on Notebook and a square cut into the panel on Wood. A plugin's skin gives the checkbox the corners, the rim and the colors of its [controls](dashboard-skins.md). Use them in place of an `icon` with a checkbox glyph, which looks the same on every skin:

```json
{
  "type": "checkbox",
  "value": "=item.status == 'completed'",
  "on_change": {
    "action": "perform-action",
    "perform_action": "todo.update_item",
    "target": {"entity_id": "=config.entity"},
    "data": {"item": "=item.uid", "status": "=value ? 'completed' : 'needs_action'"}
  }
}
```

Kiosk Satellite releases up to 2026.12.17 draw nothing for a `checkbox`, so set `minAppVersion` to the release after it.

### A list that fits

A `text` block with `items` draws as many names of a list as fit its width and its `max_lines`, then a count of the rest, such as **Garage, Patio +2**:

```json
{
  "type": "text",
  "flex": 1,
  "items": "=map(open, d => d.label)",
  "text": "=len(open) == 0 ? 'All closed' : join(map(open, d => d.label), ', ')",
  "max_lines": 2
}
```

| Key | Meaning |
| --- | --- |
| `items` | The names, a list. Empty ones are left out |
| `separator` | What goes between two names, a comma and a space by default |
| `more` | The count, which reads `rest`: how many names are not shown. `"='+' + rest"` by default. `"='and ' + rest + ' more'"` writes it in words |

The names are measured on the kiosk with the card's width, the font, the text size and the UI scale in use there, so one template fits an Echo Show 5, a phone and a tablet. The fit is worked out again whenever the card's size or the list changes.

- When every name fits, no count is drawn.
- When the first name does not fit beside the count, the name is cut with an ellipsis and the count stays whole: **Garage si… +2**. When no part of the name fits, the count stands alone and covers every name: **+3**.
- A list of one name has nothing to count. The name is cut with an ellipsis like any text.
- The block needs a width to fit into. In a row, give it `flex`. Without it the row sets no limit and every name is drawn.
- At most 50 names are drawn. The count covers the names past them too.
- With no names the block draws its `text`.

Kiosk Satellite releases before 2026.12.11 do not read `items` and draw the block's `text`. Put the whole list in `text`, as above, and the card shows it there cut with an ellipsis.

### Fonts

Text is drawn in the font of the dashboard's skin. `font` picks another one for a `text` block or for a `text` operation in a [vector drawing](#vector-drawings), with the same choices as **Font Family** on the Digital clock card:

| Value | Font |
| --- | --- |
| `rubik`, `nunito`, `inter`, `oswald`, `roboto_slab`, `lcd` | Comes with Kiosk Satellite and looks the same on every device. `lcd` is the segmented display of an alarm clock and has one weight |
| `system`, `serif`, `condensed`, `monospace`, `casual`, `cursive` | Comes from Android, so its look depends on the device. `casual` and `cursive` are handwriting on most of them |

An expression can pick the font, such as handwriting for the playlists a person made and print for the rest:

```json
{
  "type": "text",
  "text": "=item.name",
  "font": "=item.editable ? 'casual' : 'oswald'"
}
```

Any other value draws in the skin's font. Kiosk Satellite releases up to 2026.12.36 do not read `font` and draw all text in the skin's font.

### Colors

A color is a Home Assistant color name such as `amber`, CSS (`#22d3ee`, `rgba(34, 211, 238, .45)`) or a skin color: `skin.text`, `skin.muted`, `skin.primary`, `skin.card`, `skin.box`, `skin.background`, `skin.border`, `skin.fill` or `skin.inactive`.

### Actions

Actions are Home Assistant's dashboard actions, and their values can be expressions, worked out when the action runs:

```json
"tap": {
  "action": "perform-action",
  "perform_action": "climate.set_temperature",
  "target": {"entity_id": "=entity.id"},
  "data": {"temperature": "=entity.attributes.temperature + 0.5"}
}
```

`toggle`, `more-info`, `navigate`, `url`, `perform-action` and `none` work as on built-in cards. `player` steers [the kiosk's player](#the-kiosks-player). `popup` opens [the card's own popup](#the-cards-own-popup) and can [give it values](#open-it-on-the-row-that-was-tapped) such as the row that was tapped. Any of them can [ask for a text, a date or a time](#ask-for-a-text-a-date-or-a-time) first.

Any action can ask before it runs, with Home Assistant's `confirmation`:

```json
"tap": {
  "action": "perform-action",
  "perform_action": "lock.lock",
  "target": {"entity_id": "=data.doors.unlocked"},
  "confirmation": {"text": "='Lock ' + len(data.doors.unlocked) + ' doors?'"}
}
```

`"confirmation": true` asks **Are you sure?** in the app's language, and `{"text": "..."}` asks a question of the card's own. Kiosk Satellite shows it with **Cancel** and **Confirm**, over the view, a popup or a more info dialog, and runs the action only on **Confirm**. The question closes unanswered after a minute, when the view changes or when the popup it was asked over closes. A plugin needs no code and no command for it. The same works on a `ks://plugin/` link, so a command can run only once it is confirmed.

Kiosk Satellite releases before 2026.12.10 ignore `confirmation` and run the action at once. Set `minAppVersion` to `2026.12.10` or later when the action must not run without it.

### Ask for a text, a date or a time

An action can ask for a text, a date or a time before it runs, with `input`. The action reads the answer as `value`:

```json
"tap": {
  "action": "perform-action",
  "perform_action": "todo.update_item",
  "target": {"entity_id": "=config.entity"},
  "data": {"item": "=item.uid", "due_date": "=value"},
  "input": {"type": "date", "title": "='Due date of ' + item.summary", "value": "=item.due", "clear": true}
}
```

Kiosk Satellite shows a dialog in the skin's look with **Cancel** and **Confirm**, over the view, a popup or a more info dialog. The action runs only on **Confirm**, and its expressions are worked out then. A plugin needs no code for it.

| `type` | The dialog shows | `value` |
| --- | --- | --- |
| `text` | A text field. This is the type when `type` is left out | The text typed, without the spaces around it |
| `date` | A month calendar | The day as `2026-12-14` |
| `time` | An hour and a minute on a 24 hour clock, typed or stepped with arrows | The time as `14:30` |
| `datetime` | The calendar and the time | Both as `2026-12-14T14:30:00`, in the kiosk's own time |

| Key | Meaning |
| --- | --- |
| `title` | The dialog's heading. The dialog has none without it |
| `value` | What the dialog starts on. For a text it is the text in the field. For a date or a time it is ISO text such as `2026-12-14` or `2026-12-14T14:30:00+01:00`, a time of day such as `14:30` or a number of seconds or milliseconds since 1970. Without it the field is empty and a date or a time starts at now |
| `placeholder` | What an empty text field says |
| `max_length` | The longest text the field takes, 255 by default and at most 4096 |
| `required` | `false` lets **Confirm** send an empty text. Without it **Confirm** waits for some text |
| `clear` | `true` adds **Clear** to a `date` or a `datetime`. It runs the action with a `value` of null, such as to remove a due date |
| `min`, `max` | The first and the last day the calendar offers |

Every key can be an expression. They are worked out when the dialog opens, so a row of a `repeat` asks about its own `item`.

- `input` works on a block's `tap`, `hold` and `double_tap` and on the `tap` and `hold` of a `hit` in a [vector drawing](#touch). A `slider`'s, a `toggle`'s, a `checkbox`'s and a drag's `on_change` have a `value` of their own and ignore it.
- An action with `input` and `confirmation` asks for the input first. The question can then read `value`, as in `{"text": "='Rename it to ' + value + '?'}`.
- The dialog closes unanswered a minute after the last key or touch, when the view changes or when the popup it was asked over closes. An `input` with another `type` runs nothing. No dialog shows while the dashboard is being edited.
- [`navigation.view`](ks-api.md#navigation-view) reports the dialog as `confirmation`.

To hand the answer to the plugin's code, run a command of the plugin with a [`ks://plugin/` link](creating-plugins.md#dashboard-links) and put the answer in it with `encode`:

```json
"tap": {
  "action": "navigate",
  "navigation_path": "='ks://plugin/chores/rename/' + encode(item.uid) + '/' + encode(value)",
  "input": {"type": "text", "title": "Rename", "value": "=item.summary", "max_length": 200}
}
```

The command gets `["a1", "Hooks for the dustpan"]` as `args`. A link takes at most 8 arguments of up to 256 characters each and none of them empty, so keep `max_length` at 256 or under and leave `required` as it is.

Kiosk Satellite releases up to 2026.12.17 ignore `input` and run the action at once with a `value` of null. Set `minAppVersion` to the release after it, since an action meant to set a date would clear it there.

## Expressions

An expression is text that starts with `=`.

```text
=card.name
=round(card.level * 100) + "%"
=state("sensor.outside") + "°"
=entity.state == "on" ? "#22d3ee" : skin.muted
=config.label ?? card.name
=forecast[0].temperature
```

Strings take single or double quotes. Numbers, `true`, `false`, `null` and lists `[1, 2]` are literals. Read keys with `a.b` or `a["b"]`, list items with `a[0]` and a list's or text's `length`. Operators are `!`, `-`, `* / %`, `+ -` (`+` joins text), `< <= > >=`, `== !=` (numbers compare as numbers, so `"5" == 5`), `&&`, `||`, `??` (the right side when the left is null) and `a ? b : c`. An expression that fails gives null instead of an error. Text `on` and `off` count as true and false.

There are no map literals. A key read from null is null, so `=data.uptime.total ?? 0` works while `data.uptime` is missing. A list that may be missing can fall back on `[]`.

An expression that does not parse, such as `=data.uptime ?? {}`, is null wherever the template uses it, so the card looks as it does with no data. While the dashboard is being edited, the card shows the first expression that failed in red with the reason, such as `Unexpected "{"`. The app log has each one once with the card's type. Kiosk Satellite releases up to 2026.12.16 show and log nothing.

### Names

| Name | What it reads |
| --- | --- |
| `card` | What the built-in card would show: `name`, `icon`, `color`, `active`, `unavailable`, `state` (in words) and `level`, 0 to 1 (a light's brightness, a cover's position, a fan's speed, a media player's volume or a number's place in its range) |
| `entity` | The card's entity: `id`, `state`, `attributes`, `domain`, `name`, `icon`, `active`, `unavailable`, `text` (the state in words) and `last_changed` |
| `config` | The card's settings |
| `skin` | The skin's colors, and `dark` |
| `size` | The dashboard's sizes on this screen: `title`, `name`, `state`, `disc`, `inset`, `pad`, `gap`, `radius`, `row`, `feature`. `inset` is the room a built-in card keeps around a disc, a control or a picture and `pad` the room it keeps around text |
| `now` | `second`, `minute`, `hour`, `day`, `month`, `year`, `weekday`, `iso`, `ms`. Reading `now` draws the card again each minute, and reading `now.second` each second |
| `views`, `view` | The dashboard's views (`path`, `title`, `icon`, `current`) and the one on screen. `current` follows each switch, and marks the first view while none is picked |
| `forecast` | The daily forecast of the card's weather entity, or of the `forecast_entity` setting |
| `data` | What the plugin [publishes](#card-data) |
| `player` | What the kiosk's own player plays. See [The kiosk's player](#the-kiosks-player) |
| `calendars` | The calendars under **Settings > Calendar**. See [The kiosk's calendars](#the-kiosks-calendars) |
| `todo_lists` | Home Assistant's to-do lists as **Settings > To-do** lists them. See [The kiosk's to-do lists](#the-kiosks-to-do-lists) |
| `item`, `index` | In a `repeat`, the item at hand and its place |
| `value` | In a `slider`'s, `toggle`'s or `checkbox`'s `on_change`, the new value. In an action with [`input`](#ask-for-a-text-a-date-or-a-time), what was typed or picked |

Reading another entity, such as `state("sensor.outside")`, subscribes to it while the card shows.

### Functions

| Function | Result |
| --- | --- |
| `state(id)`, `attr(id, name)`, `entity(id)` | Another entity's state, attribute or the same fields as `entity` |
| `name(id)`, `icon(id)`, `text(id)`, `active(id)` | Another entity's name, icon, state in words and whether it is on |
| `color(v)`, `domain_color(id)` | A color by name or CSS, and the color Home Assistant gives an entity's state |
| `mix(a, b, t)`, `alpha(c, v)` | A color between two, and a color at an opacity |
| `date(t, pattern)`, `time(t)`, `ago(t)` | A time as a date in the app's language (`yMMMd` by default), as a clock time, and as "5 minutes ago" |
| `minutes_until(t)`, `hours_until(t)`, `days_until(t)` | Whole minutes, hours or days until a time |
| `minutes_since(t)`, `hours_since(t)`, `days_since(t)` | Whole minutes, hours or days since a time |
| `round(x, digits)`, `floor`, `ceil`, `abs`, `min`, `max`, `clamp(x, lo, hi)` | Math |
| `sin`, `cos`, `tan`, `atan2(y, x)` | Trigonometry in degrees |
| `sqrt`, `pow(x, y)` | Roots and powers |
| `num`, `str`, `lower`, `upper`, `trim`, `len` | Conversions and lengths |
| `contains(v, x)`, `join(list, sep)`, `fixed(x, digits)`, `pad(x, width)` | Text and lists. `fixed(21.456, 1)` is `21.5` and `pad(7, 2)` is `07` |
| `replace(text, find, with)`, `split(text, sep)` | Plain text replacement and splitting. `replace(fixed(13.6, 1), '.', ',')` is `13,6` and `split('a,b', ',')` is `['a', 'b']` |
| `slice(v, start, end)` | Part of a list or text, from `start` up to `end`, which can be left out. A negative place counts from the end. `slice(player.queue, 1, 4)` is the next three tracks |
| `sort(list, x => key, 'desc')`, `reverse(list)` | A sorted or reversed copy of a list. `key` and `'desc'` can be left out. Numbers and numeric strings sort by value, strings sort naturally and `null` sorts last |
| `filter(list, x => test)`, `find(list, x => test)` | The items the test holds for, and the first of them or null |
| `map(list, x => value)` | A list of the value for each item |
| `count(list, x => test)`, `any(list, x => test)`, `all(list, x => test)` | How many items the test holds for, whether it holds for one and whether it holds for all |
| `sum(list, x => value)` | The values added up, with what is no number as 0 |
| `encode(x)` | Text as one part of a link: `encode('a/b c')` is `a%2Fb%20c`. See [Ask for a text, a date or a time](#ask-for-a-text-a-date-or-a-time). Kiosk Satellite releases up to 2026.12.17 do not have it and give null |

The list functions take a small function of one item, written `name => expression`. It reads everything the template reads, so it can look up the state of an entity a row names:

```text
=count(config.doors, d => state(d.contact) == 'on')
=join(map(filter(config.doors, d => state(d.lock) == 'unlocked'), d => d.label), ', ')
=any(config.entities, e => state(e.entity) == 'on') ? 'red' : skin.muted
```

The card follows every entity such a function reads, as with any other read. Without the function they go by the items themselves: `count(list)` counts the ones that are not empty, false or 0. Such a function is only an argument of these functions. Kiosk Satellite releases before 2026.12.10 do not have them, read `=>` as an error and give null, so set `minAppVersion` to `2026.12.10` or later.

Times are ISO text, a `now` value or a number of seconds or milliseconds since 1970. `minutes_since`, `hours_since`, `days_since`, `replace`, `split`, `trim`, `sort` and `reverse` need a Kiosk Satellite release after 2026.12.44 and return `null` on older releases.

### The kiosk's player

`player` is what the kiosk's own player plays, the one picked under **Settings > Media Player > Player**, as the built-in Mini media player card shows it. A card that reads it needs no entity, so one dashboard shows each kiosk's own speaker. The card draws again each time the player reports a change.

| Field | Meaning |
| --- | --- |
| `active` | True while a track is loaded, playing or paused |
| `title`, `artist`, `album` | The track, or null |
| `artwork` | The track's artwork for an `image` block's `src`, or null. It can come from Music Assistant or another player, not only Home Assistant |
| `state` | `playing`, `paused` or `idle` |
| `playing` | True while it plays |
| `position`, `duration` | Seconds into the track and its length. Reading `position` while it plays draws the card again each second |
| `progress` | 0 to 1, how far the track has played, or null when its length is unknown |
| `volume` | 0 to 1, or null when the player takes no volume |
| `muted` | True while it is muted |
| `name` | The speaker it plays on, such as `Living Room` |
| `commands` | What the player takes, such as `play`, `pause`, `next`, `previous` and `volume`. Empty when it does not say |
| `library` | True when the Music Library can open on this kiosk |
| `queue` | The queue from the playing item on, as the Now Playing view lists it. Each item has `id`, `title`, `artist`, `artwork`, `duration` in seconds and `current`, true for the playing one. Empty for a player with no queue, such as a Home Assistant speaker |
| `up_next` | How many items follow the playing one |

A card that reads `queue` keeps it fetched while it shows, and draws again when the queue changes. A `repeat` block lists up to 50 items.

The `player` action steers it. `command` is one of:

| `command` | What it does |
| --- | --- |
| `play`, `pause`, `play_pause` | Plays, pauses, or plays or pauses by the state |
| `next`, `previous` | Skips to the next or previous track |
| `mute` | Mutes or unmutes |
| `volume` | Sets the volume to `volume`, 0 to 1 |
| `now_playing` | Opens the full screen Now Playing view |
| `play_item` | Plays the queue's item `id` |

```json
{
  "type": "column",
  "tap": {"action": "player", "command": "now_playing"},
  "children": [
    {"type": "image", "src": "=player.artwork", "height": 160, "radius": 12, "visible": "=player.artwork != null"},
    {"type": "text", "text": "=player.title ?? 'Nothing playing'"},
    {"type": "progress", "value": "=player.progress ?? 0"},
    {
      "type": "slider", "min": 0, "max": 1, "value": "=player.volume ?? 0",
      "visible": "=player.volume != null",
      "on_change": {"action": "player", "command": "volume", "volume": "=value"}
    },
    {"type": "icon", "icon": "=player.playing ? 'mdi:pause' : 'mdi:play'",
     "tap": {"action": "player", "command": "play_pause"}},
    {
      "type": "repeat", "items": "=player.queue", "gap": 4,
      "template": {
        "type": "text", "text": "=item.title",
        "tap": {"action": "player", "command": "play_item", "id": "=item.id"}
      }
    }
  ]
}
```

A plugin with code reads the same player with [`getNowPlaying` and `getPlayerQueue`](ks-api.md#now-playing) and can publish what it makes of it as `data`.

`{"action": "navigate", "navigation_path": "ks://music-library"}` opens the Music Library. Kiosk Satellite releases before 2026.12.8 read `player` as null and ignore the `player` action.

### The kiosk's calendars

`calendars` lists the calendars under **Settings > Calendar** that are on, in the order Settings lists them. Use it to draw a calendar or its events in the color the kiosk gives it. The card draws again when a calendar is added, removed or changed and when a chip hides or shows one on this kiosk.

| Field | Meaning |
| --- | --- |
| `entity` | The calendar's entity ID, such as `calendar.sam` |
| `name` | The name on its chip |
| `color` | Its color as `#rrggbb` |
| `person` | The person entity it belongs to, such as `person.sam`, or null |
| `hidden` | True while its chip hides it on this kiosk |

```text
=find(calendars, c => c.entity == config.calendar).color ?? skin.primary
```

`calendars` holds no events. A calendar entity's own state has only its current or next event. A plugin with code reads more with `calendar.get_events` through [`host.haCall`](home-assistant.md#call-services-and-other-commands) and [publishes](#card-data) them as `data`. A plugin with code reads the calendars with [`getCalendars`](ks-api.md#calendars).

Kiosk Satellite 2026.12.16 and earlier read `calendars` as null. Set `minAppVersion` to the release after it when the card needs it.

### The kiosk's to-do lists

`todo_lists` lists Home Assistant's to-do lists that are on under **Settings > To-do**, in the order Settings lists them. Use it to draw a list with the name, color and icon the kiosk gives it, or to offer the kiosk's lists in a card. The card draws again when a list is added, removed or changed, when it is hidden or shown on this kiosk and when its count of open items changes.

| Field | Meaning |
| --- | --- |
| `entity` | The list's entity ID, such as `todo.groceries` |
| `name` | The name the To-do view shows: the one set in Settings, or Home Assistant's |
| `color` | Its color as `#rrggbb` |
| `icon` | Its icon, such as `mdi:cart-outline`. A list with no icon of its own has `mdi:format-list-checks` |
| `person` | The person entity it belongs to, such as `person.sam`, or null |
| `hidden` | True while **Hide on this kiosk** is on for it |
| `open` | How many of its items are not completed, or null when Home Assistant gives no count |

```json
{
  "type": "repeat",
  "items": "=filter(todo_lists, l => !l.hidden)",
  "template": {
    "type": "row",
    "gap": 8,
    "tap": {"action": "navigate", "navigation_path": "='ks://todo/' + item.entity"},
    "children": [
      {"type": "icon", "icon": "=item.icon", "color": "=item.color"},
      {"type": "text", "text": "=item.name", "flex": 1},
      {"type": "text", "text": "=item.open ?? ''"}
    ]
  }
}
```

`todo_lists` holds no items. A plugin with code reads them with `todo.get_items` through [`host.haCall`](home-assistant.md#call-services-and-other-commands), or follows them with `todo/item/subscribe`, and [publishes](#card-data) them as `data`. A plugin with code reads the lists with [`getTodoLists`](ks-api.md#to-do-lists).

Kiosk Satellite 2026.12.21 and earlier read `todo_lists` as null. Set `minAppVersion` to the release after it when the card needs it.

## Vector drawings

A `vector` block is a drawing: shapes, paths and text you place yourself, in a box of your own coordinates. Flutter paints it at the display's frame rate. The parts of a drawing that do not move are recorded once and played back each frame, and nothing runs while nothing moves.

```json
{
  "type": "vector",
  "view_box": [200, 200],
  "channels": {
    "level": {"follow": "=card.level ?? 0", "duration": 500},
    "spin": {"from": 0, "to": 360, "period": 1200, "while": "=card.active"}
  },
  "ops": [
    {"type": "arc", "cx": 100, "cy": 100, "r": 80, "start": 135, "sweep": 270, "stroke": "skin.box", "width": 14},
    {"type": "arc", "cx": 100, "cy": 100, "r": 80, "start": 135, "sweep": "=270 * anim.level", "stroke": "=card.color", "width": 14},
    {"type": "group", "rotate": "=anim.spin", "origin": [100, 100], "ops": [
      {"type": "icon", "cx": 100, "cy": 100, "size": 56, "icon": "=card.icon", "fill": "=card.color"}
    ]},
    {"type": "hit", "cx": 100, "cy": 100, "r": 36, "tap": {"action": "toggle"}}
  ]
}
```

| Key | Meaning |
| --- | --- |
| `view_box` | `[width, height]` the drawing uses, fitted to the block by `fit` (`contain`, `cover` or `fill`). Without it the drawing uses the block's own logical pixels, `box.w` by `box.h` |
| `ops` | The drawing, in order, or an expression that gives it, such as `=data.scene` |
| `channels` | Animations the app runs, read as `anim.NAME` |
| `width`, `height` | The block's size, else the room it is given |

### Operations

Every operation has a `type` and may have `visible` and `opacity`.

| `type` | Keys |
| --- | --- |
| `rect` | `x`, `y`, `w`, `h`, `r` (corner radius) |
| `circle` | `cx`, `cy`, `r` |
| `arc` | `cx`, `cy`, `r`, `start`, `sweep`: degrees clockwise from 3 o'clock. Draws its `stroke` |
| `line` | `x1`, `y1`, `x2`, `y2` |
| `poly` | `points` (`[x, y, x, y, ...]` or `[[x, y], ...]`), `closed`, `smooth` for curves through the points |
| `path` | `d`, SVG path data |
| `text` | `x`, `y`, `text`, `size`, `weight`, [`font`](#fonts), `align` (`start`, `center`, `end`), `baseline` (`top`, `middle`, `bottom`), `fill` |
| `icon` | `cx`, `cy`, `size`, `icon`, `fill` |
| `image` | `x`, `y`, `w`, `h`, `src` (`asset:FILE`), `fit`, `r` |
| `group` | `ops`, `translate` `[x, y]`, `rotate` (degrees), `scale`, `origin` `[x, y]` for rotate and scale, `clip` (`{x, y, w, h, r}` or `{cx, cy, r}`), `scroll` (`{axis, height}` or `{axis: "x", width}`) and `name` |
| `repeat` | `items`, `as`, `ops`: once per item, with the item and `index`. Up to 200 items |
| `hit` | A place to touch: `x`, `y`, `w`, `h` or `cx`, `cy`, `r`, with `tap`, `hold` and `drag` |

Shapes take `fill` (a color or `{"gradient": {"type": "linear", "colors": [...], "stops": [...], "x1": 0, "y1": 0, "x2": 0, "y2": 100}}` or `radial` with `cx`, `cy` and `r`), `stroke`, `width` (the stroke's), `cap` (`round`, `butt` or `square`) and `blur` for a soft glow. Gradients can use two or more colors and spread them evenly when `stops` is omitted (releases up to 2026.12.44 require `stops` when a vector gradient has more than two colors). Glows are left out on devices with about 1 GB of memory. A drawing draws at most 2000 operations a frame.

### Channels

| Channel | Keys | Value |
| --- | --- | --- |
| Loop | `from`, `to`, `period` (milliseconds), `while` | Goes from `from` to `to` every period while `while` holds, then holds still where it stopped |
| Wave | `"wave": true`, `min`, `max`, `period`, `while` | Rises and falls smoothly between `min` and `max` |
| Follow | `follow` (an expression), `duration` | Eases to each new value of `follow`, such as a level that changes |

The app runs a channel on the display's clock and stops drawing frames once nothing moves. Keep `while` honest: a loop that always runs draws every frame for as long as the card shows.

### Touch

A `hit` with `tap` or `hold` runs that action. Touches outside every hit reach the card's own tap. A `hit` with a `name` and `drag` sets a value with the finger:

```json
{"type": "hit", "name": "dial", "cx": 100, "cy": 100, "r": 90,
 "drag": {"axis": "angle", "start": 135, "sweep": 270, "min": 1, "max": 100, "step": 1,
          "on_change": {"action": "perform-action", "perform_action": "light.turn_on",
                        "target": {"entity_id": "=entity.id"}, "data": {"brightness_pct": "=value"}}}}
```

`axis` is `x`, `y` (bottom is `min`) or `angle` around the hit's center over `start` and `sweep`. While the finger moves the drawing reads the value as `input.dial`, so a ring can follow it: `"sweep": "=270 * (input.dial != null ? input.dial / 100 : anim.level)"`. `on_change` runs with `value` when the finger lifts, and the drawing keeps the finger's value for 2 seconds while the state catches up.

Set `"mode": "relative"` on `drag` to adjust from `value` without jumping where the finger lands, continuing even after the finger leaves the hit's bounds. Without `scale`, dragging across the hit's width, height or `sweep` covers `max - min`. With `scale`, the finger's movement in drawing units (or degrees for `angle`) is multiplied by `scale` (`-1` on `y` moves up to increase the value) and clamped between `min` and `max`.

A `group` with `clip` clips child `hit` targets to the same bounds as its drawing. Add `scroll` to scroll a clipped group locally in the app with momentum and overscroll, without a round trip to Home Assistant or the plugin:

```json
{
  "type": "group",
  "name": "rows",
  "clip": {"x": 0, "y": 28, "w": 200, "h": 172},
  "scroll": {"axis": "y", "height": "=len(data.items) * 28"},
  "ops": [
    {
      "type": "repeat",
      "items": "=data.items",
      "ops": [
        {"type": "text", "x": 8, "y": "=28 + index * 28 + 14", "baseline": "middle", "text": "=item.title", "fill": "skin.text"},
        {"type": "hit", "x": 0, "y": "=28 + index * 28", "w": 200, "h": 28, "tap": {"action": "player", "command": "play_item", "id": "=item.id"}}
      ]
    }
  ]
}
```

`axis` is `y` (the default, with `height` for the content height) or `x` (with `width` for the content width). When the group has a `name`, its clamped scroll offset reads as `input.NAME` (starting at `0`) anywhere in the drawing, such as to draw a scrollbar thumb or fade an edge. Child `hit` taps fire when the finger does not drag, touching a moving fling halts it without firing a tap and when the content fits inside `clip` drags pass through to the dashboard. Kiosk Satellite releases up to 2026.12.27 ignore `scroll` on `group` and `mode` on `drag`, so set `minAppVersion` to the release after it when the card needs them.

## Card data

A plugin with code publishes data its cards and skin card looks read as `data`:

```java
Map<String, Object> meter = new HashMap<>();
meter.put("bars", Arrays.asList(0.4, 0.8, 0.6));
meter.put("count", 12);
host.publishCardData("meter", meter);
```

A template reads it as `data.meter.bars`. Data holds maps, lists, strings, numbers, booleans and null. Cards draw new data at once. `host.removeCardData(key)` takes a key away, and the data ends with the plugin's session.

| Limit | Value |
| --- | --- |
| Keys | 16 for a plugin. A key is the first argument of `publishCardData`, `meter` above: a lowercase letter, then up to 39 lowercase letters, digits or underscores |
| Size | 64 KB for all of a plugin's keys together |
| Map | 256 entries, each under a key of up to 64 characters |
| List | 4096 items |
| String | 4096 characters |
| Nesting | 8 deep |
| Changes | 10 a second, `removeCardData` calls included |

A call past a limit throws `IllegalArgumentException` and the data stays as it was. A change too many in a second throws `IllegalStateException`.

Publish changes of state, not frames. A drawing animates with its own channels. Data that changes ten times a second redraws the card ten times a second and records its still parts again each time.

`publishCardData` needs `dashboard.card` or `dashboard.skin`. Older releases throw `UnsupportedOperationException`.

### Know when the cards show

Work that only feeds the cards, such as polling a service for their data, can wait while none of them is on screen. `getCardState` and the `dashboard.cards` event say where the plugin's cards are on this kiosk:

| Field | Meaning |
| --- | --- |
| `placed` | How many of the plugin's cards its native dashboards hold, in views, docks and popups, whether they show or not |
| `shown` | How many are on screen now. A card on a view out of sight, in a popup that is closed, under the screensaver or with the app in the background does not count |
| `cards` | The same two counts for each card `key` of the plugin |

```java
host.subscribe("dashboard.cards");
host.executeCommand("getCardState", Collections.emptyMap(), (ok, data, error) -> {
    if (ok) follow(((Number) ((Map<?, ?>) data).get("shown")).intValue());
});

@Override public void onEvent(String event, Map<String, Object> payload) {
    if (event.equals("ks.dashboard.cards")) follow(((Number) payload.get("shown")).intValue());
}

void follow(int shown) {
    if (shown > 0) startPolling(); // and publish fresh data at once
    else stopPolling();
}
```

The event fires when one of the counts changes. Publish fresh data when `shown` rises from 0, since what the cards show may be old by then. Texture cards follow the same rule on their own: their frames stop while they do not show. Overlays, entities and the rest of the plugin are not affected. Both need `host.read`. Kiosk Satellite releases before 2026.12.8 refuse them.

Follow `shown` for work the plugin runs itself, such as polling or an animation. Follow `placed` for a [Home Assistant](home-assistant.md) or Music Assistant subscription that feeds the cards: keep it while `placed` is above 0 and end it at 0. A subscription that ends under the screensaver has to start again when the kiosk wakes. By then the shared Home Assistant connection has usually closed, which it does after a minute without requests or subscriptions, so the cards show old data for the seconds it takes to connect and get a first event. A subscription that waits costs little. Home Assistant sends a new `render_template` result only when something the template reads changes.

### Read what the cards are set to

A template reads its card's settings as `config`. The plugin's code draws no card, so it reads them with `getCardSettings`: the settings of every card of the plugin on this kiosk's native dashboards. Use it to fetch what the cards ask for, such as the items of the to-do list each card picked.

```json
{
  "cards": {
    "todo": [
      {"entity": "todo.chores", "show_done": false},
      {"entity": "todo.shopping", "show_done": true, "title": "Shopping"}
    ],
    "summary": []
  }
}
```

- `cards` has every card `key` of the manifest. Each lists one map for each such card the dashboards hold, in views, docks and popups, as many as `placed` counts in [`getCardState`](#know-when-the-cards-show).
- A map holds the settings the manifest names for the card, as its template reads them: one the card has not stored reads as its `default`, and one with no value and no `default` is left out. A `list` setting is a list of its rows and an `entities` setting a list of `{"entity": "light.desk"}`.
- What belongs to the dashboard is left out, such as the card's size, actions and visibility. The maps do not say which dashboard or view a card is on.

The `cards.settings` event fires when one of the plugin's cards is added to a dashboard, removed from one or set to something else. It carries only `time`, so read `getCardSettings` again:

```java
host.subscribe("cards.settings");
readCards();

@Override public void onEvent(String event, Map<String, Object> payload) {
    if (event.equals("ks.cards.settings")) readCards();
}

void readCards() {
    host.executeCommand("getCardSettings", Collections.emptyMap(), (ok, data, error) -> {
        if (!ok) return;
        Map<?, ?> cards = (Map<?, ?>) ((Map<?, ?>) data).get("cards");
        Set<String> lists = new HashSet<>();
        for (Object card : (List<?>) cards.get("todo")) {
            Object entity = ((Map<?, ?>) card).get("entity");
            if (entity instanceof String) lists.add((String) entity);
        }
        follow(lists); // Subscribe to the new lists and drop the ones no card shows.
    });
}
```

Publish what the code fetched under a key each card can find, such as a map by entity ID that the template reads as `data.lists[config.entity]`.

Both need `host.read`. `getCardSettings` fails with `Read response is too large` when the settings of all the plugin's cards pass 32 KB. Kiosk Satellite releases up to 2026.12.17 refuse both.

## Texture cards

A texture card is drawn by your code. A `texture` block in a card's template names a renderer, and the app shows a surface the renderer draws into:

```json
{"type": "texture", "renderer": "particles", "touch": true,
 "args": {"level": "=card.level ?? 0", "accent": "=config.accent ?? '#22d3ee'"}}
```

Publish the renderer from `start`:

```java
host.publishCardRenderer("particles", (surface, args) -> new Particles(surface, args));
```

```java
final class Particles implements CardRenderer {
    @Override public void onFrame(CardSurface surface, long frameTimeNanos) {
        Canvas canvas = surface.lockCanvas();
        if (canvas == null) return;
        try {
            canvas.drawColor(Color.BLACK);
            // Draw the frame.
        } finally {
            surface.unlockCanvasAndPost(canvas);
        }
        surface.requestFrame(); // Animate: ask for the next frame.
    }
}
```

| `CardRenderer` | When |
| --- | --- |
| `Factory.create(surface, args)` | A card that shows the renderer appeared. One renderer for each card |
| `onFrame(surface, frameTimeNanos)` | Draw a frame. Called once the card appears and after each `requestFrame()` |
| `onResize(surface, width, height)` | The card's size in pixels changed, or its surface was made again |
| `onArgs(surface, args)` | The block's `args` changed, such as with the state they read |
| `onTouch(surface, action, x, y)` | A touch on a block with `touch` on, in the surface's pixels. `action` is `CardSurface.TOUCH_DOWN`, `TOUCH_MOVE`, `TOUCH_UP` or `TOUCH_CANCEL` |
| `onDestroy()` | The card left the dashboard |

| `CardSurface` | Meaning |
| --- | --- |
| `width()`, `height()`, `density()` | The size in pixels, and pixels per dp with the kiosk's UI scale |
| `lockCanvas()`, `unlockCanvasAndPost(canvas)` | A hardware canvas over the whole surface. `lockCanvas()` is null while the surface is gone, such as while the app is in the background. Draw everything each frame |
| `surface()` | The `Surface` itself for OpenGL ES. Make the EGL surface again after `onResize` |
| `requestFrame()` | Asks for another `onFrame` |
| `frameIntervalNanos()` | The shortest time between frames the card's CPU share allows now |

Every callback runs on a render thread of the plugin's own, never the main thread. The app shows the card's surface as a Flutter texture, with the card's material and anything else the template puts over it.

**Frames are on request.** A renderer that does not call `requestFrame()` draws once and then costs nothing.

**The CPU budget.** The app times each frame and spaces frames out so a card keeps to a share of a CPU core: 30% for a card and 60% for all texture cards together, or 15% and 30% on devices with about 1 GB of memory. A renderer that takes 2 ms a frame draws at the display's rate. One that takes 20 ms gets about 15 frames a second on a tablet. The kiosk stays smooth either way.

**Off screen, no frames.** Frames stop while the card's view is not on screen and while the screensaver covers it, and start again when it shows.

**Failures.** A renderer that throws, or spends 3 seconds in one call, turns its plugin off, as overlays do.

The Remote API command `dashboardTextureStats` lists each texture card with its size, frames in the last second, frame time and share. `publishCardRenderer` and `removeCardRenderer` need `dashboard.card`. A plugin publishes up to 8 renderers. Older releases throw `UnsupportedOperationException`.

## Test a card

The remote admin's command API shows a dashboard on the kiosk while you work on a card, with no touch on the kiosk. Send `POST /api/commands/<command>` with the remote admin's authentication:

| Command | What it does |
| --- | --- |
| `openNativeDashboard` | Shows the native dashboard at `path`, on its `view` when the call names one. Fails with `kiosk_editing` while the dashboard editor is open on the kiosk |
| `nativeDashboardShown` | Returns the `ks://dashboard/<path>/<view>` link of the native view on screen as `link`, which is null when none shows |
| `closeNativeDashboard` | Closes the native dashboard on screen |
| `screenshot` | Returns what the display shows as a base64 JPEG |

## Performance

- Templates draw at the display's frame rate on every kiosk, including the Echo Show 5. Prefer them to texture cards when they can do the job.
- A drawing animates only while a channel moves. Gate loops with `while`.
- Read `now.second` only on a card that shows seconds.
- Glows (`blur`) and many large shadows are the costly parts on slow devices.
- Keep images small. They are decoded once, at their full size.
