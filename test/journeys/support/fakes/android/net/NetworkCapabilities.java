package android.net;

public final class NetworkCapabilities {
    public static final int NET_CAPABILITY_NOT_METERED = 11;
    public static final int NET_CAPABILITY_VALIDATED = 16;
    private final boolean validated, unmetered;
    NetworkCapabilities(boolean validated, boolean unmetered) { this.validated = validated; this.unmetered = unmetered; }
    public boolean hasCapability(int capability) {
        if (capability == NET_CAPABILITY_VALIDATED) return validated;
        if (capability == NET_CAPABILITY_NOT_METERED) return unmetered;
        return false;
    }
}
