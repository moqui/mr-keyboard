package android.content.res;

import fake.Device;
import java.io.*;

public final class AssetManager {
    private final Device device;
    public AssetManager(Device device) { this.device = device; }
    public InputStream open(String name) throws IOException {
        byte[] data = device.assets.get(name);
        if (data == null) throw new FileNotFoundException(name);
        return new ByteArrayInputStream(data);
    }
}
