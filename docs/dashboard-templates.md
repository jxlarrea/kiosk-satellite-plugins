# Native dashboard templates

A plugin with the `dashboard.template` capability offers whole dashboards to start from. A skin and a few cards make a look, but a user would still build every view by hand. A template is a dashboard with **slots**: what to pick from the user's Home Assistant. **Start from template** fills the slots with the user's own entities and areas and lays the dashboard out for the screen.

The user picks a template in the Start from template wizard, on the kiosk and in Remote Admin, under **Plugins**, with its preview, its description and the plugin's name. A template made for one of the plugin's skins offers to switch **Skin** to it once the dashboard is made.

Kiosk Satellite's own Tablet, Small screen and Extra small screen templates use the same format. [examples/neon-dashboard](../examples/neon-dashboard) brings a template made for its skin, and [examples/wall-panels](../examples/wall-panels) two whole wall panels, each with a skin, cards of its own and a dock.

Native dashboard templates need Kiosk Satellite 2026.12.3 or later. Older releases refuse a manifest that declares `dashboard.template`.

## Manifest

```json
"capabilities": ["dashboard.skin", "dashboard.template"],
"dashboard": {
  "skins": [{"key": "neon", "name": "Neon", "skin": "skins/neon.json"}],
  "templates": [
    {
      "key": "neon-panel",
      "name": "Neon Panel",
      "description": "Lights as glowing rings, scenes and climate.",
      "template": "templates/neon-panel.json",
      "preview": "templates/neon-panel.webp",
      "skin": "neon"
    }
  ]
}
```

| Field | Meaning |
| --- | --- |
| `key` | Lowercase letters, digits and hyphens, starting with a letter. Unique in the plugin |
| `name` | What the wizard shows, at most 40 characters |
| `description` | Optional, at most 120 characters |
| `template` | The template file under `assets/`, a JSON object of at most 128 KB |
| `preview` | Optional. A PNG, JPEG or WebP under `assets/`, at most 512 KB, shown at 96 by 60 dp. A 480 by 300 picture is plenty |
| `skin` | Optional. The key of one of the plugin's own skins the template is made for |

A plugin offers up to 8 templates.

## The template file

A template is a native dashboard document, its `views` with their `sections` and `cards` and its `docks`, plus `slots`, `screen` and an `icon`:

```json
{
  "icon": "mdi:home",
  "screen": [961, 601],
  "slots": {
    "weather": {"domain": "weather"},
    "climates": {"domain": "climate", "count": 2},
    "scenes": {"domain": ["scene", "script"], "count": 4, "recent": true},
    "lights": {"domain": "light", "count": 12, "avoid": ["screen", "display", "backlight"]}
  },
  "views": [
    {
      "path": "overview",
      "title": "Overview",
      "icon": "mdi:home",
      "max_columns": 2,
      "fit": true,
      "sections": [
        {"cards": [{"type": "clock-weather", "entity": "@weather.0"}]},
        {"cards": [
          {"type": "heading", "heading": "Scenes"},
          {"for_each": "scenes", "type": "button", "entity": "@item", "grid_options": {"columns": 6}}
        ]}
      ]
    },
    {
      "path": "lights",
      "title": "Lights",
      "icon": "mdi:lightbulb-group",
      "sections": [
        {"for_each": "lights", "by": "area", "cards": [
          {"type": "heading", "heading": "@area"},
          {"for_each": "@group", "type": "plugin:neon-dashboard/fan-ring", "entity": "@item",
           "grid_options": {"columns": 6, "rows": 3}}
        ]}
      ]
    }
  ],
  "docks": [{"id": "navigation", "edge": "bottom", "cards": [{"type": "navigation"}]}]
}
```

Cards are the cards of native dashboards, with their settings as the editors store them. A plugin template can use its own cards by their type, `plugin:PLUGIN_ID/KEY`. The fastest way to write one is to build the dashboard in the editor, copy its JSON from the kiosk with the `dashboardGet` command, then swap entity IDs for slots.

### Slots

| Key | Meaning |
| --- | --- |
| `domain` | A domain or a list of them |
| `device_class` | Optional. A device class or a list of them |
| `numeric` | Optional. `true` for states that are numbers, such as sensors with readings |
| `count` | How many to pick, 1 by default, at most 48 |
| `match` | Optional. Words of which the name, ID or area must hold one, such as `["processor_use", "cpu"]` |
| `prefer` | Optional. Words in the name, ID, area or state that put an entity first, the earlier words first. `["playing"]` puts a media player that plays first |
| `avoid` | Optional. Words in the name or ID that leave an entity out |
| `recent` | Optional. `true` to put scenes, scripts and automations used last first |
| `diagnostic` | Optional. `true` to also pick entities Home Assistant files under settings or diagnostics, such as System Monitor's processor use |
| `unique` | Optional. `true` to leave out what an earlier `unique` slot picked, so slots of the same kind get different entities, such as one slot for each of three light tiles |

Picks leave out those Home Assistant hides, and without `diagnostic` those it files under settings or diagnostics. They also leave out entities that cannot be reached, unless the entity dropped out less than 15 minutes ago, as a camera that reconnects does. Those come after every entity that can be reached. Scenes and scripts that never ran still count. Then picks come in this order: preferred words, used last (with `recent`), entities in an area before those in none, then by area and name. A handful of lights then comes room by room.

### References

| Value | Becomes |
| --- | --- |
| `"@lights"` | Every entity the slot picked, as a list of IDs |
| `"@lights.0"` | The first entity it picked, `"@lights.1"` the second |
| `"@item"` | The entity at hand in a `for_each` |
| `"@name"` | That entity's name without its area's, such as `Main Light` for Balcony Main Light, for a card's `name` under a heading that names the area |
| `"@area"` | The area's name in a section repeated `by` area |
| `"@group"` | That area's entities, for a card inside to repeat over |

Text that names no slot, such as `"Light @ home"`, stays as written.

### Repeats

A card with `for_each` is repeated for each entity of a slot, with `skip` and `limit` to take part of them:

```json
{"for_each": "scenes", "skip": 1, "limit": 4, "type": "button", "entity": "@item"}
```

A section with `for_each` is repeated for each entity, or with `"by": "area"` for each area of the slot's entities, by name, with entities in no area last under **Other**. An item of a list with `for_each`, such as `{"for_each": "temps", "entity": "@item"}` in a graph's `entities`, repeats inside the list.

### What a home does not have

A template should work in any home. What refers to nothing goes:

- An item of a list that names a missing entity leaves the list.
- A card or other part that names one leaves the dashboard, and so does a list left empty.
- A section left with headings only goes, then a view left with no sections.

A climate section with no climate entities leaves no empty heading behind, and a template for a home with no cameras has no camera card.

### Screens

`screen` is the logical size the template is made for, `[width, height]`, such as `[788, 394]` for an Echo Show 5, `[961, 601]` for an Echo Show 8 and `[1280, 720]` for a 1920 by 1080 tablet. The dashboard is laid out and trimmed for that screen whichever kiosk makes it, and the editor opens it at that size. Without `screen` it fits the kiosk that makes it.

A view with `"fit": true` keeps only what fits on the screen without scrolling: the last card of the section reaching lowest goes first, then that whole section once only its heading and one card are left. Put what matters most first in each section. `"max_columns": "auto"` takes two columns on screens up to 1024 wide and three on wider ones.

## Checks

Kiosk Satellite checks each template when the plugin installs: the manifest entry, the template file as a JSON object of at most 128 KB, the preview and that `skin` names one of the plugin's own skins. Card types the app does not know stay on the dashboard and show their type name.
