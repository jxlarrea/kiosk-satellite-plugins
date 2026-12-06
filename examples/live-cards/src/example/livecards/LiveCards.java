// SPDX-License-Identifier: Apache-2.0
package example.livecards;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * Publishes twelve bars every two seconds as card data, which the Live Meter card's vector drawing reads as
 * {@code data.meter}, and the renderer that draws the Particles card's texture.
 */
public final class LiveCards implements KioskPlugin {
    private ScheduledExecutorService timer;
    private final Random random = new Random();
    private final double[] bars = new double[12];
    private int published;

    @Override public void start(PluginHost host, Map<String, Object> settings) {
        host.publishCardRenderer("particles", Particles::new);
        timer = Executors.newSingleThreadScheduledExecutor();
        // Changes of state, not frames: the card's own channels animate between them.
        timer.scheduleAtFixedRate(() -> {
            try {
                List<Object> values = new ArrayList<>();
                for (int i = 0; i < bars.length; i++) {
                    bars[i] = Math.max(0.05, Math.min(1, bars[i] * 0.6 + random.nextDouble() * 0.5));
                    values.add(bars[i]);
                }
                Map<String, Object> meter = new HashMap<>();
                meter.put("bars", values);
                meter.put("count", ++published);
                host.publishCardData("meter", meter);
            } catch (Throwable error) {
                host.status(String.valueOf(error.getMessage()), true);
            }
        }, 0, 2, TimeUnit.SECONDS);
    }

    @Override public void configure(Map<String, Object> settings) {}
    @Override public void execute(String command, Map<String, Object> arguments) {}
    @Override public void onEvent(String event, Map<String, Object> payload) {}
    @Override public void stop() { if (timer != null) timer.shutdownNow(); }
}
