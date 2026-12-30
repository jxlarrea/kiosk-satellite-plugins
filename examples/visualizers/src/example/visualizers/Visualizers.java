// SPDX-License-Identifier: Apache-2.0
package example.visualizers;

import java.util.Map;
import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.PluginHost;
import me.jxl.kiosk.plugins.VisualizerSpec;

/** Offers two music visualizers. The user picks one under Media Player > Visualizer. */
public final class Visualizers implements KioskPlugin {
    @Override
    public void start(PluginHost host, Map<String, Object> settings) {
        host.publishVisualizer("bars", "Bars", new VisualizerSpec().bands(32), (context, theme) -> new BarsView(context));
        host.publishVisualizerAsset("wave", "Wave", "pulse/index.html",
            new VisualizerSpec().drawsCover(true).waveform(true).framesPerSecond(30));
    }

    @Override public void configure(Map<String, Object> settings) {}
    @Override public void execute(String command, Map<String, Object> arguments) {}
    @Override public void onEvent(String event, Map<String, Object> payload) {}
    @Override public void stop() {}
}
