package android.app.job;

import android.content.ComponentName;

public final class JobInfo {
    public static final int NETWORK_TYPE_ANY = 1;
    public static final int NETWORK_TYPE_UNMETERED = 2;
    private final int id, network;
    private final boolean persisted;
    private final ComponentName service;
    private JobInfo(Builder b) { id = b.id; network = b.network; persisted = b.persisted; service = b.service; }
    public int getId() { return id; }
    public int getNetworkType() { return network; }
    public boolean isPersisted() { return persisted; }
    public ComponentName getService() { return service; }
    public static final class Builder {
        private final int id;
        private final ComponentName service;
        private int network;
        private boolean persisted;
        public Builder(int id, ComponentName service) { this.id = id; this.service = service; }
        public Builder setRequiredNetworkType(int type) { network = type; return this; }
        public Builder setPersisted(boolean value) { persisted = value; return this; }
        public JobInfo build() { return new JobInfo(this); }
    }
}
