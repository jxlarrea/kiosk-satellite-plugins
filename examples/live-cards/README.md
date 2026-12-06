# KS Live Cards Example

Two native dashboard cards drawn with plugin code.

- **Live Meter** is a vector drawing (`assets/cards/meter.json`). Its bars come from the plugin, which publishes twelve values every two seconds with `host.publishCardData("meter", ...)` ([LiveCards.java](src/example/livecards/LiveCards.java)). Its dial follows a light's level and its icon spins while the light is on, both animated by the card itself.
- **Particles** is a texture card (`assets/cards/particles.json`). [Particles.java](src/example/livecards/Particles.java) draws 160 particles with an Android canvas, quicker as the light gets brighter. Touch the card to throw a burst. **Extra work a frame** adds busy time to each frame, to watch the CPU budget slow the card's frames instead of the kiosk.

Build it from the repository root:

```sh
python3 tools/build.py examples/live-cards
```

It needs the Kiosk Satellite release after 2026.12.2. See [Native dashboard cards](../../docs/dashboard-cards.md).
