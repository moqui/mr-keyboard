package org.moqui.mobile;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Records the diagnostic codes that the sliced methods send. */
public final class IssueReport {
    public static final List<String> traces = new CopyOnWriteArrayList<>();
    public static void trace(String code) { traces.add(code); }
}
