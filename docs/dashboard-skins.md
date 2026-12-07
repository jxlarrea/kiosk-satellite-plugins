# Native dashboard skins

A plugin with the `dashboard.skin` capability brings skins for Kiosk Satellite's native dashboards. A skin sets the colors for light and dark, the font, the card corners, how buttons and sliders look, the material every card is drawn in and the page background. It can also replace the look of built-in cards with [card templates](dashboard-cards.md#templates). The user picks it under **Settings > Native Dashboards > User Interface > Skin**, on the kiosk and in Remote Admin.

A skin is files only. It needs no Java code, so a plugin that brings nothing else can leave out `entryClass` and `src/`. See [Plugins without code](creating-plugins.md#plugins-without-code). [examples/neon-dashboard](../examples/neon-dashboard) is a complete skin.

Native dashboard skins need Kiosk Satellite 2026.12.3 or later. Older releases refuse a manifest that declares `dashboard.skin`.

## Manifest

```json
"capabilities": ["dashboard.skin"],
"dashboard": {
  "skins": [
    {"key": "neon", "name": "Neon", "skin": "skins/neon.json", "fonts": ["fonts/Oswald.ttf"]}
  ]
}
```

| Field | Meaning |
| --- | --- |
| `key` | Lowercase letters, digits and hyphens, starting with a letter. Unique in the plugin |
| `name` | What the Skin picker shows, at most 40 characters |
| `skin` | The skin file under `assets/`, a `.json` file of at most 64 KB |
| `fonts` | Optional. Up to 4 `.ttf` or `.otf` files under `assets/` the skin writes in |

A plugin brings up to 8 skins. The capability and the list go together: a plugin that lists skins declares `dashboard.skin` and one that declares it lists at least one. The Skin setting stores `plugin:PLUGIN_ID/KEY`. While the plugin is off or removed, dashboards fall back to the Default skin.

## The skin file

The file sets values for both modes, and an optional `light` or `dark` section overrides them for that mode. A value the skin leaves out comes from the Default skin of that mode.

```json
{
  "font": "Oswald",
  "radius": 20,
  "colors": {"primary": "#22d3ee", "border": "#22d3ee55"},
  "material": {"fill": "#101820", "border": {"width": 1.4, "color": "#22d3ee"}},
  "dark": {
    "colors": {"background": "#05070d", "card": "#101820", "text": "#e8f7ff", "muted": "#8fb0c4"}
  },
  "light": {
    "colors": {"background": "#eef6fb", "card": "#ffffff", "text": "#0b1118", "muted": "#4b6475"},
    "textOnDark": false
  }
}
```

`colors` in a mode's section add to the shared ones rather than replacing them all.

| Key | Meaning |
| --- | --- |
| `colors` | `background`, `card`, `border`, `box` (the inside of buttons and controls), `text`, `muted`, `primary`, `fill` (a slider's fill), `inactive` (an icon that is off) and `dialog` (more info dialogs) |
| `font` | The base name of one of the skin's `fonts`, without folder or extension |
| `radius` | Card corners in logical pixels. The screen's own size is kept without it |
| `textOnDark` | `true` for light text, as on a dark page. Defaults to `true` in `dark` and `false` in `light` |
| `stateColors` | `"home-assistant"` to color icons by state and domain as Home Assistant does, with solid controls |
| `controls` | How buttons and sliders inside cards look: `roundness` (0 to 0.5 of their height), `maxRadius` (0 to 64), `rim` (a color) and `rimWidth` (0 to 4) |
| `textShadow` | A shadow under all text, so it reads on a busy background: `color`, `blur`, `offset`. Leave `blur` at 0 where you can: a blurred shadow is drawn again for every line of text on every frame, which slows scrolling and view switches even on fast tablets. A 1 px `offset` with no blur keeps text readable at no cost |
| `tapSound` | `"tock"` for the At a Glance sound on taps |
| `material` | The card material. See [Materials](#materials) |
| `background` | The page background. See [Backgrounds](#backgrounds) |
| `cards` | Looks for built-in cards. See [Card looks](#card-looks) |

### Colors

A color is CSS: `#rgb`, `#rrggbb`, `#rrggbbaa`, `rgb(34, 211, 238)` or `rgba(34, 211, 238, .45)`.

### Paints and gradients

A fill, a highlight or a background is a paint: a color, or an object.

```json
{"gradient": {"type": "linear", "begin": "top-left", "end": "bottom-right", "colors": ["#18283a", "#0c131b"]}}
{"image": "images/paper.png", "fit": "tile", "opacity": 0.6, "blend": "multiply"}
{"color": "#22d3ee", "opacity": 0.2, "blend": "screen"}
```

A gradient has `colors` (at least 2) and optional `stops` (one for each color, 0 to 1). Its `type` is `linear` (`begin` and `end`), `radial` (`center` and `radius`) or `sweep` (`center`, `startAngle` and `endAngle` in degrees). A place is `top-left`, `top`, `top-right`, `left`, `center`, `right`, `bottom-left`, `bottom` or `bottom-right`, or `[x, y]` from -1 to 1.

An image paint names a PNG, JPEG or WebP under `assets/`, with `fit` `cover` or `tile`. `opacity` is 0 to 1. `blend` is `screen`, `overlay`, `multiply`, `soft-light` or `plus`.

## Materials

A material is the layers a card is drawn with, from its shadows up to its border. Plugins cannot bring shaders, so these layers are how a skin draws cards of its own.

```json
"material": {
  "shape": {"squircle": true},
  "fill": {"gradient": {"begin": "top-left", "end": "bottom-right", "colors": ["#18283a", "#0c131b"]}},
  "blur": {"sigma": 18, "tint": "#ffffff14"},
  "border": {"width": 1.4, "gradient": {"begin": "top-left", "end": "bottom-right", "colors": ["#22d3ee", "#a855f7"]}},
  "shadows": [{"color": "#22d3ee30", "blur": 16}, {"color": "#00000040", "blur": 6, "offset": [0, 2], "inset": true}],
  "highlights": [{"gradient": {"type": "radial", "center": "top-left", "radius": 1.2, "colors": ["#22d3ee1f", "#22d3ee00"]}}],
  "on": {"shadows": [{"color": "#22d3ee70", "blur": 22}]},
  "pressed": {"opacity": 0.85},
  "unavailable": {"opacity": 0.5}
}
```

| Key | Meaning |
| --- | --- |
| `shape` | `radius`: four corners `[top-left, top-right, bottom-right, bottom-left]`, 0 to 64. `squircle`: smooth corners |
| `fill` | A paint. Without one the card's own color fills it |
| `blur` | Frosted glass over what is behind the card: `sigma` (0 to 40) and an optional `tint` |
| `border` | `width` (0 to 8) and a `color` or a `gradient` |
| `shadows` | Up to 4: `color`, `blur` (0 to 48), `offset` `[x, y]`, `spread` (-24 to 24) and `inset` for a shadow inside the card |
| `highlights` | Up to 4 paints drawn over the fill, such as a sheen |
| `opacity` | 0 to 1 for the whole card |
| `on`, `pressed`, `unavailable` | Changes while the card's entity is on, while it is pressed and while it cannot be reached. Each takes the keys above and adds to the material |

Small devices such as the Echo Show 5 draw smooth corners as round corners, leave out `blur` and draw outer shadows from a picture made once at half resolution. Keep shadows soft and few. A skin with many layers of blur costs every frame on slower kiosks.

## Backgrounds

```json
"background": {
  "gradient": {"type": "linear", "begin": "top-left", "end": "bottom-right", "colors": ["#05070d", "#0b1a2a", "#120a24"]},
  "glows": [{"at": "top-right", "radius": 0.55, "color": "#a855f733"}],
  "tint": "#00000033"
}
```

The background is a paint, a color, gradient or image, with optional `blur` (0 to 60) for an image, up to 6 `glows` (`at`, `radius` and `color`) and a `tint` over everything. A blurred image is blurred once, not every frame.

## Card looks

A skin can give built-in cards a look of its own. `cards` names a [card template](dashboard-cards.md#templates) for each card type it replaces:

```json
"cards": {"tile": "cards/neon-tile.json", "button": "cards/neon-button.json"}
```

The app draws that type of card from the template. The card keeps its tap and hold actions, its settings and the skin's material. The template reads what the built-in card would show through `card` (its name, icon, color, state and a level from 0 to 1) and the card's settings through `config`. A template for a `tile` should read `config.hide_state`, for example. Types are those of native dashboard cards: `tile`, `button`, `light`, `sensor`, `thermostat` and the rest. Up to 32 types, each template a JSON object of at most 64 KB.

## Images

Images a skin names, in paints and in its card templates, are read from the package once and decoded the first time the skin draws with them. Only the skin in use keeps its pictures in memory.

## Checks

Kiosk Satellite checks a skin when the plugin installs: the manifest entry, each file it names, the skin file as a JSON object of at most 64 KB, its fonts and the card templates it names. Values it cannot read are left out and the Default skin's stand in, so a misspelled key draws the Default look rather than failing.
