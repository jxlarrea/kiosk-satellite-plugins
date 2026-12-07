# Neon Dashboard

A plugin without code for Kiosk Satellite's native dashboards. It has no `entryClass`, no `src/` and no `plugin.jar`: only a manifest, a license and files under `assets/`.

- **Neon**, a dark skin with glowing gradient borders and soft shadows (`assets/skins/neon.json`). It also gives the built-in Tile and Button cards a look of its own (`assets/cards/neon-tile.json` and `assets/cards/neon-button.json`).
  Its `textShadow` has a `blur` of 6 on purpose, for the neon glow around the text. A blurred shadow is drawn again for every line of text on every frame, so the glow costs some speed on slower kiosks. A skin of your own that only needs readable text should leave `blur` at 0. See [Native dashboard skins](../../docs/dashboard-skins.md).
- **Fan Ring**, a card drawn from template blocks: a ring that fills with the entity's level and an icon that spins while it is on (`assets/cards/fan-ring.json`).
- **Light Dial**, a vector drawing: drag around the ring to set a light's brightness, tap the middle to toggle it (`assets/cards/light-dial.json`).
- **Neon Panel**, a dashboard to start from, made for the Neon skin, with Fan Rings for four lights (`assets/templates/neon-panel.json`).

Build it from the repository root:

```sh
python3 tools/build.py examples/neon-dashboard
```

It needs Kiosk Satellite 2026.12.3 or later. See [Native dashboard skins](../../docs/dashboard-skins.md), [cards](../../docs/dashboard-cards.md) and [templates](../../docs/dashboard-templates.md).
