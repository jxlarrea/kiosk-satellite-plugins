# Wall Panels

A plugin without code that brings two complete wall panel looks for Kiosk Satellite's native dashboards. Each has a skin, cards of its own and a dashboard to start from, so Start from template builds the whole panel from the user's own entities.

## Evening

A warm, blurred photo behind dark cards, with a rail of shortcuts on the left.

- **Evening** skin (`assets/skins/evening.json`), with its own look for the built-in Tile card, a light that fills with its brightness (`assets/cards/evening-tile.json`), and for the Thermostat card, a big set point between round minus and plus buttons (`assets/cards/evening-thermostat.json`).
- **Greeting**, good afternoon and a person's name with the date and time (`assets/cards/greeting.json`).
- **Weather Chips**, the weather now, the wind and the day's high and low (`assets/cards/weather-chips.json`).
- **Room Pills**, the dashboard's views as pills (`assets/cards/room-tabs.json`).
- **Evening Panel**, a dashboard with Living Area, All Lights and Climate views (`assets/templates/evening-panel.json`).

## Vivid

A bright gradient with a side panel and bold room headings.

- **Vivid** skin (`assets/skins/vivid.json`), with its own look for the Tile card, white while it is on (`assets/cards/vivid-tile.json`), and for the Heading card (`assets/cards/vivid-heading.json`).
- **Side Clock**, **Side Weather**, **Next Event**, **View List** and **System Load**, the parts of the side panel (`assets/cards/side-*.json`).
- **View Tabs**, the dashboard's views as underlined tabs (`assets/cards/view-tabs.json`).
- **Now Playing Poster**, what a media player plays over its artwork (`assets/cards/poster.json`).
- **Vivid Panel**, a dashboard with Home and Climate views and the side panel in a dock (`assets/templates/vivid-panel.json`).

## Credits

Both looks recreate dashboards made by members of the Home Assistant community, with cards built from scratch for Kiosk Satellite's native dashboards:

- **Evening** follows u/ElementZoom's [tablet dashboard for Home Assistant](https://www.reddit.com/r/homeassistant/comments/1qq2xyi/new_tablet_dashboard_for_home_assistant_clean/) on Reddit.
- **Vivid** follows matt8707's [ha-fusion](https://github.com/matt8707/ha-fusion).

Build it from the repository root:

```sh
python3 tools/build.py examples/wall-panels
```

It needs Kiosk Satellite 2026.12.3 or later. See [Native dashboard skins](../../docs/dashboard-skins.md), [cards](../../docs/dashboard-cards.md) and [templates](../../docs/dashboard-templates.md).
