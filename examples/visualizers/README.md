# KS Visualizers Example

Two music visualizers for Now Playing.

- **Bars** is an Android view ([BarsView.java](src/example/visualizers/BarsView.java)). It draws the spectrum of both channels as mirrored bars in the space the layout leaves free.
- **Wave** is a page with a canvas ([wave.js](assets/pulse/wave.js)). It draws the album art itself and bends the waveform around it.

Build it from the repository root:

```sh
python3 tools/build.py examples/visualizers
```

Install the ZIP, enable the plugin and pick one under **Media Player > Visualizer > Visualizer**. See [Music visualizers](../../docs/visualizers.md).
