// SPDX-License-Identifier: Apache-2.0
package me.jxl.kiosk.plugins.hello;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * Downloads a sample pack into the plugin's own storage, the way a plugin can offer optional sounds or pictures
 * without putting them in its package. Each file is checked against the size and SHA-256 written here, so a changed
 * or cut download never counts as part of the pack. The files stay on the kiosk across restarts and updates and work
 * offline. Delete removes the pack, and Clear on the plugin subpage deletes everything the plugin keeps.
 */
final class StorageDemo {
    /** One file of the pack: its name in storage, where it comes from, its size and its SHA-256. */
    static final class PackFile {
        final String name;
        final String url;
        final long bytes;
        final String sha256;

        PackFile(String name, String url, long bytes, String sha256) {
            this.name = name; this.url = url; this.bytes = bytes; this.sha256 = sha256;
        }
    }

    // Files of this repository at a fixed commit, so their contents and digests never change.
    private static final String BASE =
        "https://raw.githubusercontent.com/jxlarrea/kiosk-satellite-plugins/38d94fb35edf252510799a33dd985852078d2ecc/assets/";
    static final List<PackFile> PACK = Arrays.asList(
        new PackFile("icon.png", BASE + "icon.png", 8200, "022235c73f7b0d0831eaf7b7fa73fef6b555e4ee82b655a9540296f0fe7da8e8"),
        new PackFile("dvd.svg", BASE + "dvd/dvd.svg", 525, "e98ff023f33079a64fcce4940987337daf55ece26a2bb2cb2505a8831c949934"),
        new PackFile("voice-skin.webp", BASE + "voice-skin.webp", 8316, "217e0a9b7ee4e36b032d205db9ee290a72858a092b93a1f2bd7d91ce07535ea4"));
    /** The pack's folder inside the plugin's storage. */
    static final String FOLDER = "sample-pack";

    /** Opens a download. Tests serve the files themselves. */
    interface Fetcher {
        InputStream open(String url) throws IOException;
    }

    /** Runs a download off the callback thread. Tests run it at once. */
    interface Worker {
        void run(Runnable task);
        void stop();
    }

    private final Fetcher fetcher;
    private final Worker worker;
    private PluginHost host;
    // Null on Kiosk Satellite releases without plugin storage.
    private File folder;
    // Runs the host canceled, replaced or timed out. Their remaining steps do nothing.
    private final Set<String> ended = new HashSet<>();
    private volatile boolean stopped;

    StorageDemo() { this(StorageDemo::open, threadWorker()); }

    StorageDemo(Fetcher fetcher, Worker worker) { this.fetcher = fetcher; this.worker = worker; }

    synchronized void start(PluginHost host) {
        this.host = host;
        stopped = false;
        try {
            // KS creates the directory on the first call. An empty one does not show on the plugin subpage.
            folder = new File(host.dataDirectory(), FOLDER);
        } catch (UnsupportedOperationException | LinkageError olderApp) {
            folder = null;
        }
        publish();
    }

    /** Settings buttons arrive without a subscription, only for this plugin's own buttons. */
    synchronized void onEvent(String event, Map<String, Object> payload) {
        Object run = payload.get("run");
        if (!(run instanceof String)) return;
        String id = (String) run;
        if ("settings.button".equals(event) && "storageDownload".equals(payload.get("id"))) download(id);
        else if ("settings.button".equals(event) && "storageDelete".equals(payload.get("id"))) delete(id);
        else if ("settings.cancel".equals(event)) ended.add(id);
    }

    private void download(String run) {
        if (folder == null) { finish(run, "error", "Plugin storage needs a newer Kiosk Satellite release."); return; }
        report(run, "running", "Starting the download");
        worker.run(() -> fetchPack(run));
    }

    /**
     * Runs on the worker. A file already in the pack was checked when it arrived, so a second press only fetches
     * what is missing.
     */
    private void fetchPack(String run) {
        File dir = folder;
        if (dir == null || (!dir.isDirectory() && !dir.mkdirs())) {
            finish(run, "error", "Could not create the pack folder.");
            return;
        }
        int number = 0;
        for (PackFile file : PACK) {
            number++;
            File target = new File(dir, file.name);
            if (target.length() == file.bytes) continue;
            if (!report(run, "running", "Downloading " + file.name + " (" + number + " of " + PACK.size() + ")")) return;
            File partial = new File(dir, file.name + ".partial");
            try {
                String problem = save(file, partial);
                if (problem == null && !partial.renameTo(target)) problem = "Could not save " + file.name + ".";
                if (problem != null) {
                    partial.delete();
                    finish(run, "error", problem);
                    return;
                }
            } catch (IOException error) {
                partial.delete();
                finish(run, "error", "Could not download " + file.name + ": " + error.getMessage());
                return;
            } finally {
                publish();
            }
        }
        finish(run, "success", "Downloaded " + PACK.size() + " files, " + size(packBytes(dir)) + ".");
    }

    /**
     * Writes one download to the partial file and checks it. Null when it matches, otherwise what went wrong. It
     * stops at the expected size, so a wrong URL cannot fill the kiosk's storage.
     */
    private String save(PackFile file, File partial) throws IOException {
        MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException error) { throw new IOException("SHA-256 is unavailable", error); }
        long total = 0;
        try (InputStream input = fetcher.open(file.url); OutputStream output = new FileOutputStream(partial)) {
            byte[] buffer = new byte[16384];
            int count;
            while ((count = input.read(buffer)) >= 0) {
                // A plugin that stops writes nothing more, so Clear finds every file.
                if (stopped) return "The plugin stopped.";
                total += count;
                if (total > file.bytes) return file.name + " is larger than expected.";
                digest.update(buffer, 0, count);
                output.write(buffer, 0, count);
            }
        }
        if (total != file.bytes || !hex(digest.digest()).equals(file.sha256)) return file.name + " failed its integrity check.";
        return null;
    }

    private void delete(String run) {
        File dir = folder;
        if (dir == null) { finish(run, "error", "Plugin storage needs a newer Kiosk Satellite release."); return; }
        // After any download still running, so nothing writes while the files go.
        worker.run(() -> {
            File[] files = dir.listFiles();
            if (files != null) for (File file : files) file.delete();
            publish();
            if (dir.exists() && !dir.delete()) finish(run, "error", "Could not delete every file.");
            else finish(run, "success", "Deleted the sample pack.");
        });
    }

    /** The pack's state, under Storage readings. */
    private synchronized void publish() {
        if (host == null) return;
        String state;
        if (folder == null) state = "Plugin storage needs a newer Kiosk Satellite release.";
        else {
            int present = 0;
            for (PackFile file : PACK) if (new File(folder, file.name).length() == file.bytes) present++;
            state = present == 0 ? "Not downloaded" : present + " of " + PACK.size() + " files, " + size(packBytes(folder))
                + "\nFolder: " + folder.getAbsolutePath();
        }
        host.publishTextSensor("storage_pack", "Sample pack", state);
    }

    private static long packBytes(File dir) {
        long bytes = 0;
        for (PackFile file : PACK) bytes += new File(dir, file.name).length();
        return bytes;
    }

    private synchronized boolean report(String run, String state, String message) {
        if (ended.contains(run) || host == null) return false;
        // False means the run is over. Stop its work.
        if (!host.setupResult(run, state, message)) { ended.add(run); return false; }
        return true;
    }

    private synchronized void finish(String run, String state, String message) {
        report(run, state, message);
        ended.add(run);
    }

    synchronized void stop() {
        stopped = true;
        worker.stop();
        ended.clear();
        host = null;
        folder = null;
    }

    static String size(long bytes) {
        return bytes < 1024 ? bytes + " B" : String.format(Locale.US, "%.1f KB", bytes / 1024.0);
    }

    private static String hex(byte[] bytes) {
        StringBuilder text = new StringBuilder();
        for (byte value : bytes) text.append(String.format(Locale.US, "%02x", value & 255));
        return text.toString();
    }

    private static InputStream open(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(15000);
        int code = connection.getResponseCode();
        if (code != 200) {
            connection.disconnect();
            throw new IOException("HTTP " + code);
        }
        return connection.getInputStream();
    }

    private static Worker threadWorker() {
        return new Worker() {
            private ExecutorService executor;
            @Override public synchronized void run(Runnable task) {
                if (executor == null) executor = Executors.newSingleThreadExecutor(work -> {
                    Thread thread = new Thread(work, "hello-world-storage");
                    thread.setDaemon(true);
                    return thread;
                });
                executor.execute(task);
            }
            @Override public synchronized void stop() {
                if (executor != null) executor.shutdownNow();
                executor = null;
            }
        };
    }
}
