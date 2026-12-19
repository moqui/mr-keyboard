package android.content;

import android.content.res.AssetManager;
import fake.Device;
import java.io.File;

public class Context {
    protected Device device;
    public Context() { this.device = Device.current; }
    public Context(Device device) { this.device = device; }
    public Context getApplicationContext() { return this; }
    @SuppressWarnings("unchecked")
    public final <T> T getSystemService(Class<T> type) {
        if (type == android.os.UserManager.class) return (T) new android.os.UserManager(device);
        if (type == android.net.ConnectivityManager.class) return (T) new android.net.ConnectivityManager(device);
        if (type == android.app.job.JobScheduler.class) return (T) new android.app.job.JobScheduler(device);
        throw new UnsupportedOperationException("No fake for " + type);
    }
    public int checkSelfPermission(String permission) { return device.internet ? 0 : -1; }
    public File getFilesDir() { return device.files; }
    public File getCacheDir() { return device.cache; }
    public File getCodeCacheDir() { return device.codeCache; }
    public File getNoBackupFilesDir() { return device.noBackup; }
    public AssetManager getAssets() { return new AssetManager(device); }
    public SharedPreferences getSharedPreferences(String name, int mode) { return device.prefs(name); }
}
