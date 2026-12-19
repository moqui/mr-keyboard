package journeys;

import static journeys.Journey.*;

import java.io.File;
import java.util.Collections;
import org.moqui.models.ModelJob;

/**
 * Story InstallKeyboard: what an app update keeps. The update is a new app process on the same app storage, as
 * Android does for an update signed with the same key.
 */
public final class InstallKeyboard {
    public static final Step[] STEPS = {
        new Step("cin4u After an update with all models saved, no model downloads again and no job is queued", "cin4uModels"),
    };

    static void cin4uModels() throws Exception {
        File root;
        try (ModelFixture f = new ModelFixture()) {
            DownloadModels.open(f);
            DownloadModels.allInstalled(f);
            root = f.device.root;
        }
        inNewProcess(InstallKeyboard.class, "cin4uModelsUpdated", root.getPath());
    }

    static void cin4uModelsUpdated(String root) throws Exception {
        try (ModelFixture f = new ModelFixture(new File(root))) {
            DownloadModels.open(f);
            same(Collections.emptyList(), f.requests, "requests after the update");
            same(Collections.emptyList(), f.device.jobs, "queued jobs after the update");
            same("Ready offline", ModelJob.status("voice/"), "voice window");
            DownloadModels.allInstalled(f);
        }
    }
}
