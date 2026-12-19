package journeys;

import static journeys.Journey.*;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.content.Context;
import java.io.File;
import java.nio.file.Files;
import java.util.*;
import org.moqui.models.ModelJob;

/**
 * Story DownloadModels on the host JVM: the released ModelJob and ModelStore against a local model server, with a
 * fake phone for the network type, the lock state and JobScheduler. Each step starts a new app process.
 */
public final class DownloadModels {
    public static final Step[] STEPS = {
        new Step("cdm1q On mobile data, opening the keyboard queues one persisted job that needs an unmetered network", "cdm1q"),
        new Step("cdm2c Matching saved files are checked and kept with no request; a bad copy is not used", "cdm2c"),
        new Step("cdm2d On unmetered Wi-Fi: Restoring typing models, Downloading voice, the MB progress, then Ready offline", "cdm2d"),
        new Step("cdm3w On mobile data the voice window shows Waiting for unmetered Wi-Fi and offers the one-time download", "cdm3wWaits"),
        new Step("cdm3w One tap shows Connecting… and downloads only the three voice files", "cdm3wTap"),
        new Step("cdm3w The tap saves no metered choice; the job still waits for unmetered Wi-Fi for the other files", "cdm3wJob"),
        new Step("cdm3s With the window open on mobile data and no tap, no request is sent and the text does not change", "cdm3s"),
        new Step("cdm4n With no network permission the window says Allow Network … · Tap to retry and sends nothing", "cdm4n"),
        new Step("cdm4h A voice file with one changed byte gives Verification failed · Tap to retry and is deleted", "cdm4h"),
        new Step("cdm4r A resume answered with a wrong Content-Range, then status 500, gives Invalid model response …", "cdm4r"),
        new Step("cdm5t Tap to retry runs the setup again at once and finishes it", "cdm5t"),
        new Step("cdm5r After a cut at half of the encoder and a force-stop, the next run asks for bytes=N- and verifies", "cdm5r"),
        new Step("cdm6o After a restart with no network, all saved files are ready and no request is sent", "cdm6o"),
    };

    static final String ENCODER = "voice/encoder.int8.onnx";
    static final List<String> VOICE = Arrays.asList("voice/decoder.int8.onnx", ENCODER, "voice/joiner.int8.onnx");

    static Context phone(ModelFixture f) { return new Context(f.device); }

    /** The keyboard or the settings opens: LatinIME and SettingsActivity call ModelJob.request. */
    static void open(ModelFixture f) throws Exception {
        ModelJob.request(phone(f));
        ModelFixture.drain(ModelJob.class);
    }

    /** The voice window watches ModelJob.status("voice/"), as RecognizerView does. */
    static List<String> watchVoice() {
        List<String> seen = Collections.synchronizedList(new ArrayList<>());
        ModelJob.watch(() -> {
            String s = ModelJob.status("voice/");
            synchronized (seen) { if (seen.isEmpty() || !seen.get(seen.size() - 1).equals(s)) seen.add(s); }
        });
        return seen;
    }

    /** JobScheduler starts the queued job. */
    static JobParameters runJob() throws Exception {
        JobParameters params = new JobParameters();
        new ModelJob().onStartJob(params);
        ModelFixture.drain(ModelJob.class);
        return params;
    }

    static void allInstalled(ModelFixture f) throws Exception {
        for (String path : ModelFixture.PATHS) {
            File file = f.installed(path);
            check(file.isFile(), path + " is installed");
            same(ModelFixture.sha(f.files.get(path)), ModelFixture.sha(Files.readAllBytes(file.toPath())), path + " digest");
        }
    }

    static void cdm1q() throws Exception {
        try (ModelFixture f = new ModelFixture()) {
            f.device.unmetered = false;
            open(f);
            open(f);
            same(1, f.device.jobs.size(), "queued jobs");
            JobInfo job = f.device.jobs.get(0);
            same(JobInfo.NETWORK_TYPE_UNMETERED, job.getNetworkType(), "required network");
            check(job.isPersisted(), "the job survives a restart");
            same(ModelJob.class.getName(), job.getService().className, "job service");
            same(Collections.emptyList(), f.requests, "requests on mobile data");
        }
    }

    static void cdm2c() throws Exception {
        try (ModelFixture f = new ModelFixture()) {
            f.device.unmetered = false;
            // An earlier installer left its files in the code cache and the files folder.
            File[] old = {f.device.codeCache, f.device.files, f.device.cache};
            int i = 0;
            for (String path : ModelFixture.PATHS) {
                File copy = new File(old[i++ % 3], path);
                copy.getParentFile().mkdirs();
                byte[] data = f.files.get(path).clone();
                if (path.equals(ENCODER)) data[7] ^= 1;
                Files.write(copy.toPath(), data);
            }
            List<String> seen = watchVoice();
            open(f);
            check(seen.stream().anyMatch(s -> s.endsWith(" · Checking saved files")), "Checking saved files shows: " + seen);
            for (String path : ModelFixture.PATHS)
                same(!path.equals(ENCODER), f.installed(path).isFile(), path + " kept");
            check(new File(f.device.files, ModelFixture.PATHS[1]).isFile(), "the original copy is left in place");
            same(Collections.emptyList(), f.requests, "requests");
        }
    }

    static void cdm2d() throws Exception {
        try (ModelFixture f = new ModelFixture()) {
            List<String> seen = watchVoice();
            open(f);
            allInstalled(f);
            boolean typing = false;
            Set<String> voiceProgress = new TreeSet<>();
            for (String s : seen) {
                if (s.matches("(<1|\\d+) of \\d+ MB · Restoring typing models")) typing = true;
                if (s.matches("(<1|\\d+) of \\d+ MB · Downloading voice")) voiceProgress.add(s);
            }
            check(typing, "Restoring typing models with MB progress: " + seen);
            // The voice files are 3.9 MB: each whole MB shows on the way.
            for (int mb = 1; mb <= 3; mb++)
                check(voiceProgress.contains(mb + " of 4 MB · Downloading voice"), "Downloading voice progress at " + mb + " MB: " + voiceProgress);
            same("Ready offline", ModelJob.status("voice/"), "final state");
            same(7, f.requests.size(), "one request per file");
            for (String r : f.requests) check(r.endsWith(" -"), "a fresh download has no Range: " + r);
        }
    }

    static void cdm3wWaits() throws Exception {
        try (ModelFixture f = new ModelFixture()) {
            f.device.unmetered = false;
            open(f);
            String status = ModelJob.status("voice/");
            check(status.endsWith(" MB · Waiting for unmetered Wi-Fi"), "voice window state: " + status);
            check(ModelJob.offerDownload(), "the one-time download is offered");
            same(Collections.emptyList(), f.requests, "requests");
        }
    }

    static void cdm3wTap() throws Exception {
        try (ModelFixture f = new ModelFixture()) {
            f.device.unmetered = false;
            open(f);
            List<String> seen = watchVoice();
            ModelJob.downloadOnce(phone(f));
            check(seen.stream().anyMatch(s -> s.endsWith("Connecting…")), "Connecting… shows at once: " + seen);
            ModelFixture.drain(ModelJob.class);
            same(VOICE, f.requestedPaths(), "requested files");
            same("Ready offline", ModelJob.status("voice/"), "voice state");
            check(ModelJob.ready("voice/"), "voice is ready");
            check(!ModelJob.ready("futo-swipe/") && !ModelJob.ready("transformer-models/"), "other files still missing");
        }
    }

    static void cdm3wJob() throws Exception {
        try (ModelFixture f = new ModelFixture()) {
            f.device.unmetered = false;
            open(f);
            ModelJob.downloadOnce(phone(f));
            ModelFixture.drain(ModelJob.class);
            same(Collections.emptyList(), f.device.prefsOpened, "preferences opened by the tap");
            same(1, f.device.jobs.size(), "the scheduled job is still there");
            same(JobInfo.NETWORK_TYPE_UNMETERED, f.device.jobs.get(0).getNetworkType(), "it still needs unmetered Wi-Fi");
            f.requests.clear();
            JobParameters stillMetered = runJob();
            same(Collections.emptyList(), f.requests, "a job run on mobile data sends nothing");
            same(Boolean.TRUE, stillMetered.finishedWithRetry, "the job asks to run again");
            f.device.unmetered = true;
            runJob();
            same(Arrays.asList(ModelFixture.PATHS).subList(0, 4), f.requestedPaths(), "on Wi-Fi the job fetches the other files");
            allInstalled(f);
        }
    }

    static void cdm3s() throws Exception {
        try (ModelFixture f = new ModelFixture()) {
            f.device.unmetered = false;
            open(f);
            List<String> seen = watchVoice();
            String before = ModelJob.status("voice/");
            for (int i = 0; i < 10; i++) open(f);
            same(Collections.singletonList(before), seen, "voice window text");
            same(Collections.emptyList(), f.requests, "requests");
        }
    }

    static void cdm4n() throws Exception {
        try (ModelFixture f = new ModelFixture()) {
            f.device.internet = false;
            open(f);
            same("Allow Network in Android app permissions · Tap to retry", messageOf(ModelJob.status("voice/")), "state");
            same(Collections.emptyList(), f.requests, "requests");
        }
    }

    /** The state after "… of … MB · ". */
    static String messageOf(String status) { int at = status.indexOf(" MB · "); return at < 0 ? status : status.substring(at + 6); }

    static void cdm4h() throws Exception {
        try (ModelFixture f = new ModelFixture()) {
            f.next.put(ENCODER, "corrupt");
            open(f);
            same("Verification failed · Tap to retry", messageOf(ModelJob.status("voice/")), "state");
            check(!f.part(ENCODER).exists() && !f.installed(ENCODER).exists(), "the bad file is deleted");
            check(!ModelJob.ready("voice/"), "voice is not ready");
        }
    }

    static void cdm4r() throws Exception {
        try (ModelFixture f = new ModelFixture()) {
            for (String p : ModelFixture.PATHS) if (!p.equals(ENCODER)) f.preinstall(p);
            f.part(ENCODER).getParentFile().mkdirs();
            Files.write(f.part(ENCODER).toPath(), Arrays.copyOf(f.files.get(ENCODER), 1000));
            f.next.put(ENCODER, "bad-range");
            open(f);
            same("Invalid model response 206 · Tap to retry", messageOf(ModelJob.status("voice/")), "wrong Content-Range");
            f.next.put(ENCODER, "status:500");
            open(f);
            same("Invalid model response 500 · Tap to retry", messageOf(ModelJob.status("voice/")), "status 500");
            same(Arrays.asList(ENCODER + " bytes=1000-", ENCODER + " bytes=1000-"), f.requests, "requests");
        }
    }

    static void cdm5t() throws Exception {
        try (ModelFixture f = new ModelFixture()) {
            f.next.put(ENCODER, "status:503");
            open(f);
            check(messageOf(ModelJob.status("voice/")).endsWith(" · Tap to retry"), "a retry state");
            // RecognizerView: a tap on a state that is not waiting for Wi-Fi calls ModelJob.request.
            open(f);
            same("Ready offline", ModelJob.status("voice/"), "after the tap");
            allInstalled(f);
        }
    }

    static void cdm5r() throws Exception {
        File root;
        try (ModelFixture f = new ModelFixture()) {
            f.next.put(ENCODER, "cut:1500000");
            open(f);
            same(1_500_000L, f.part(ENCODER).length(), "saved part");
            check(!ModelJob.ready("voice/"), "voice not ready after the cut");
            root = f.device.root;
        }
        inNewProcess(DownloadModels.class, "cdm5rAfterForceStop", root.getPath());
    }

    static void cdm5rAfterForceStop(String root) throws Exception {
        try (ModelFixture f = new ModelFixture(new File(root))) {
            open(f);
            same(Collections.singletonList(ENCODER + " bytes=1500000-"), f.requests, "requests after the force-stop");
            allInstalled(f);
            check(!f.part(ENCODER).exists(), "no part file left");
        }
    }

    static void cdm6o() throws Exception {
        File root;
        try (ModelFixture f = new ModelFixture()) {
            open(f);
            allInstalled(f);
            root = f.device.root;
        }
        inNewProcess(DownloadModels.class, "cdm6oOffline", root.getPath());
    }

    static void cdm6oOffline(String root) throws Exception {
        ModelFixture f = new ModelFixture(new File(root));
        f.close();
        f.device.validated = false;
        f.device.unmetered = false;
        open(f);
        ModelJob.schedule(phone(f));
        ModelFixture.drain(ModelJob.class);
        check(ModelJob.ready(""), "all files ready offline");
        same("Ready offline", ModelJob.status("voice/"), "voice window");
        check(new File(ModelJob.path(ENCODER)).isFile(), "the recognizer path points at the saved file");
        same(Collections.emptyList(), f.requests, "requests");
        same(Collections.emptyList(), f.device.jobs, "no job is queued");
    }
}
