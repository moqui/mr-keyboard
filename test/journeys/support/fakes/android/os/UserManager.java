package android.os;

public final class UserManager {
    private final fake.Device device;
    public UserManager(fake.Device device) { this.device = device; }
    public boolean isUserUnlocked() { return device.unlocked; }
}
