package fake;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/** The state of one test phone: storage, network, lock state, scheduled jobs and saved preferences. */
public final class Device {
    public static volatile Device current;
    public final File root, files, cache, codeCache, noBackup;
    public final Map<String, byte[]> assets = new HashMap<>();
    public volatile boolean unlocked = true, internet = true, validated = true, unmetered = true;
    public final List<android.app.job.JobInfo> jobs = new CopyOnWriteArrayList<>();
    public final List<String> prefsOpened = new CopyOnWriteArrayList<>();
    public final Map<String, FakePrefs> prefs = new HashMap<>();

    public Device(File root) throws IOException {
        this.root = root;
        files = dir("files"); cache = dir("cache"); codeCache = dir("code_cache"); noBackup = dir("no_backup");
        current = this;
    }
    private File dir(String name) throws IOException { return Files.createDirectories(new File(root, name).toPath()).toFile(); }
    public synchronized FakePrefs prefs(String name) {
        prefsOpened.add(name);
        return prefs.computeIfAbsent(name, n -> new FakePrefs());
    }
    public android.app.job.JobInfo pending(int id) {
        for (android.app.job.JobInfo job : jobs) if (job.getId() == id) return job;
        return null;
    }
}
