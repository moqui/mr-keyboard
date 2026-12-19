package android.app.job;

public final class JobScheduler {
    private final fake.Device device;
    public JobScheduler(fake.Device device) { this.device = device; }
    public JobInfo getPendingJob(int id) { return device.pending(id); }
    public int schedule(JobInfo job) {
        JobInfo old = device.pending(job.getId());
        if (old != null) device.jobs.remove(old);
        device.jobs.add(job);
        return 1;
    }
}
