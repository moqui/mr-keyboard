package android.net;

public final class ConnectivityManager {
    private final fake.Device device;
    public ConnectivityManager(fake.Device device) { this.device = device; }
    public Network getActiveNetwork() { return new Network(); }
    public NetworkCapabilities getNetworkCapabilities(Network network) {
        return network == null ? null : new NetworkCapabilities(device.validated, device.unmetered);
    }
}
