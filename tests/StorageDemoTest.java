// SPDX-License-Identifier: Apache-2.0
package me.jxl.kiosk.plugins.hello;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import me.jxl.kiosk.plugins.PluginHost;

public final class StorageDemoTest {
    static final class Host implements PluginHost {
        final File storage;
        final Map<String, String> runs = new HashMap<>();
        final Set<String> over = new HashSet<>();
        String pack;
        // How many more running reports a run gets before KS calls it over.
        int reportsLeft = Integer.MAX_VALUE;

        Host(File storage) { this.storage = storage; }

        public String dataDirectory() {
            if (storage == null) throw new UnsupportedOperationException("Plugin storage is unavailable");
            storage.mkdirs();
            return storage.getAbsolutePath();
        }
        public boolean setupResult(String run, String state, String message) {
            if (over.contains(run)) return false;
            if ("running".equals(state) && reportsLeft-- <= 0) { over.add(run); return false; }
            runs.put(run, state + ": " + message);
            if (!"running".equals(state)) over.add(run);
            return true;
        }
        public void publishTextSensor(String key, String name, String state) {
            assert "storage_pack".equals(key) && "Sample pack".equals(name);
            pack = state;
        }
        public void showWindow(String title, String message, String button) {}
        public void hideWindow() {}
        public void log(String message) {}
    }

    /** Serves the pack from this repository's assets, the files the URLs pin. */
    static final class Files_ implements StorageDemo.Fetcher {
        final Path assets = Paths.get("assets");
        final List<String> fetched = new ArrayList<>();
        String corrupt;
        String oversize;
        Runnable duringRead;

        public InputStream open(String url) throws IOException {
            fetched.add(url);
            String path = url.substring(url.indexOf("/assets/") + "/assets/".length());
            byte[] bytes = Files.readAllBytes(assets.resolve(path));
            if (path.equals(corrupt)) bytes[0] ^= 1;
            if (path.equals(oversize)) bytes = Arrays.copyOf(bytes, bytes.length + 1);
            Runnable hook = duringRead;
            return new ByteArrayInputStream(bytes) {
                @Override public synchronized int read(byte[] buffer, int offset, int length) {
                    if (hook != null) hook.run();
                    return super.read(buffer, offset, length);
                }
            };
        }
    }

    static final class Inline implements StorageDemo.Worker {
        public void run(Runnable task) { task.run(); }
        public void stop() {}
    }

    static Map<String, Object> button(String id, String run) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("id", id);
        payload.put("run", run);
        return payload;
    }

    static boolean anyPartial(File dir) {
        File[] files = dir.listFiles();
        if (files != null) for (File file : files) if (file.getName().endsWith(".partial")) return true;
        return false;
    }

    public static void main(String[] args) throws Exception {
        File root = Files.createTempDirectory("hello-storage").toFile();
        try {
            // An older Kiosk Satellite has no storage. The demo says so instead of failing.
            Host old = new Host(null);
            StorageDemo legacy = new StorageDemo(new Files_(), new Inline());
            legacy.start(old);
            assert old.pack.contains("newer Kiosk Satellite") : old.pack;
            legacy.onEvent("settings.button", button("storageDownload", "o1"));
            assert old.runs.get("o1").startsWith("error: Plugin storage needs") : old.runs;
            legacy.stop();

            File storage = new File(root, "files");
            File pack = new File(storage, StorageDemo.FOLDER);
            Host host = new Host(storage);
            Files_ fetcher = new Files_();
            StorageDemo demo = new StorageDemo(fetcher, new Inline());
            demo.start(host);
            assert "Not downloaded".equals(host.pack) : host.pack;

            // A changed file is refused and nothing of it stays.
            fetcher.corrupt = "dvd/dvd.svg";
            demo.onEvent("settings.button", button("storageDownload", "d1"));
            assert "error: dvd.svg failed its integrity check.".equals(host.runs.get("d1")) : host.runs.get("d1");
            assert !new File(pack, "dvd.svg").exists() && !anyPartial(pack);
            assert new File(pack, "icon.png").length() == 8200;
            assert host.pack.startsWith("1 of 3 files") : host.pack;

            // A file past its expected size stops at once.
            fetcher.corrupt = null;
            fetcher.oversize = "dvd/dvd.svg";
            demo.onEvent("settings.button", button("storageDownload", "d2"));
            assert "error: dvd.svg is larger than expected.".equals(host.runs.get("d2")) : host.runs.get("d2");
            assert !anyPartial(pack);

            // The rest arrives without fetching what is already there.
            fetcher.oversize = null;
            fetcher.fetched.clear();
            demo.onEvent("settings.button", button("storageDownload", "d3"));
            assert "success: Downloaded 3 files, 16.6 KB.".equals(host.runs.get("d3")) : host.runs.get("d3");
            assert fetcher.fetched.size() == 2 : fetcher.fetched;
            assert host.pack.startsWith("3 of 3 files, 16.6 KB\nFolder: " + pack.getAbsolutePath()) : host.pack;
            assert Arrays.equals(Files.readAllBytes(new File(pack, "voice-skin.webp").toPath()),
                Files.readAllBytes(Paths.get("assets/voice-skin.webp")));

            // A complete pack fetches nothing again.
            fetcher.fetched.clear();
            demo.onEvent("settings.button", button("storageDownload", "d4"));
            assert fetcher.fetched.isEmpty() && host.runs.get("d4").startsWith("success:");

            // Delete removes the pack.
            demo.onEvent("settings.button", button("storageDelete", "x1"));
            assert "success: Deleted the sample pack.".equals(host.runs.get("x1")) : host.runs.get("x1");
            assert !pack.exists() && "Not downloaded".equals(host.pack);

            // A run KS ends stops before its next file.
            host.reportsLeft = 2;
            demo.onEvent("settings.button", button("storageDownload", "d5"));
            assert new File(pack, "icon.png").isFile() && !new File(pack, "dvd.svg").exists();
            assert host.runs.get("d5").startsWith("running:") : host.runs.get("d5");
            host.reportsLeft = Integer.MAX_VALUE;

            // A plugin that stops mid-download writes nothing more and leaves no partial file.
            demo.onEvent("settings.button", button("storageDelete", "x2"));
            fetcher.duringRead = demo::stop;
            demo.onEvent("settings.button", button("storageDownload", "d6"));
            assert !anyPartial(pack) && !new File(pack, "icon.png").exists();
            System.out.println("Storage demo checks passed.");
        } finally {
            deleteTree(root);
        }
    }

    static void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        file.delete();
    }
}
