package android.os;

/** Runs a posted task at once, on the posting thread. */
public class Handler {
    public Handler(Looper looper) {}
    public final boolean post(Runnable task) { task.run(); return true; }
}
