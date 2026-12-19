package journeys;

import fake.Device;
import java.io.*;
import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/**
 * A phone with the released ModelJob and a local model server. The seven files have the paths of models.txt and
 * synthetic bytes from a fixed seed. The server serves models.txt's naming (path with '-' for '/').
 */
public final class ModelFixture implements Closeable {
    public static final String[] PATHS = {
        "futo-swipe/chosen_planarian/context_lm.pte", "futo-swipe/honorable_sturgeon/model_fp32.pte",
        "futo-swipe/magic_macaw/model_fp32.pte", "transformer-models/ml4_q6_k.gguf",
        "voice/decoder.int8.onnx", "voice/encoder.int8.onnx", "voice/joiner.int8.onnx"};
    static final int[] SIZES = {1_200_000, 600_000, 300_000, 2_500_000, 700_000, 3_000_000, 200_000};

    public final Map<String, byte[]> files = new LinkedHashMap<>();
    /** Every request as "path range" (range "-" when absent), in order. */
    public final List<String> requests = new CopyOnWriteArrayList<>();
    /** Per path: what the server does on its next request. Consumed once. */
    public final Map<String, String> next = new ConcurrentHashMap<>();
    public final List<String> states = new CopyOnWriteArrayList<>();
    public final Device device;
    final ServerSocket socket;
    final File root;

    public ModelFixture() throws Exception { this(Files.createTempDirectory("journey-phone").toFile()); }

    public ModelFixture(File root) throws Exception {
        this.root = root;
        Random random = new Random(20261219L);
        for (int i = 0; i < PATHS.length; i++) {
            byte[] data = new byte[SIZES[i]];
            random.nextBytes(data);
            files.put(PATHS[i], data);
        }
        socket = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        Thread server = new Thread(this::accept, "model-server");
        server.setDaemon(true);
        server.start();
        device = new Device(root);
        StringBuilder manifest = new StringBuilder("http://127.0.0.1:" + socket.getLocalPort() + "/\n");
        for (Map.Entry<String, byte[]> e : files.entrySet())
            manifest.append(sha(e.getValue())).append(' ').append(e.getValue().length).append(' ').append(e.getKey()).append('\n');
        device.assets.put("models.txt", manifest.toString().getBytes(StandardCharsets.UTF_8));
        device.assets.put("voice/tokens.txt", "<blk> 0\n".getBytes(StandardCharsets.UTF_8));
    }

    /** The same phone storage after a force-stop or an app update: new app process, same files and preferences. */
    public ModelFixture restart() throws Exception {
        close();
        return new ModelFixture(root);
    }

    public File installed(String path) { return new File(device.noBackup, "models-v1/" + path); }
    public File part(String path) { return new File(device.noBackup, "models-v1/" + path + ".part"); }

    /** Puts a complete, matching file in the model folder, as a finished earlier download. */
    public void preinstall(String path) throws IOException {
        File f = installed(path);
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), files.get(path));
    }

    public List<String> requestedPaths() {
        List<String> paths = new ArrayList<>();
        for (String r : requests) paths.add(r.split(" ")[0]);
        return paths;
    }

    /** Waits until every task queued on ModelJob's serial worker has finished. Event wait, no timer. */
    public static void drain(Class<?> modelJob) throws Exception {
        Field io = modelJob.getDeclaredField("IO");
        io.setAccessible(true);
        ((ExecutorService) io.get(null)).submit(() -> {}).get();
    }

    /** One request per connection: read it, answer it, close the socket. A cut closes it in the body at once. */
    private void accept() {
        while (!socket.isClosed()) {
            try (Socket client = socket.accept()) {
                serve(client);
            } catch (IOException closedOrDropped) {
                // The fixture closed, or the app went away.
            }
        }
    }

    private void serve(Socket client) throws IOException {
        BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream(), StandardCharsets.ISO_8859_1));
        String line = in.readLine();
        if (line == null) return;
        String name = line.split(" ")[1].substring(1), range = null;
        for (String h; (h = in.readLine()) != null && !h.isEmpty();)
            if (h.toLowerCase(Locale.ROOT).startsWith("range:")) range = h.substring(6).trim();
        String path = null;
        for (String p : PATHS) if (p.replace('/', '-').equals(name)) path = p;
        requests.add((path == null ? name : path) + " " + (range == null ? "-" : range));
        OutputStream out = client.getOutputStream();
        if (path == null) { head(out, 404, null, 0); return; }
        byte[] data = files.get(path).clone();
        String mode = next.remove(path);
        if (mode == null) mode = "";
        if (mode.startsWith("status:")) { head(out, Integer.parseInt(mode.substring(7)), null, 0); return; }
        if (mode.equals("corrupt")) data[data.length / 2] ^= 1;
        int start = 0;
        if (range != null && range.startsWith("bytes=") && range.endsWith("-")) start = Integer.parseInt(range.substring(6, range.length() - 1));
        if (start > 0) {
            String header = mode.equals("bad-range") ? "bytes 0-" + (data.length - 1) + "/" + data.length
                    : "bytes " + start + "-" + (data.length - 1) + "/" + data.length;
            head(out, 206, header, data.length - start);
        } else {
            head(out, 200, null, data.length);
        }
        int end = mode.startsWith("cut:") ? Integer.parseInt(mode.substring(4)) : data.length;
        out.write(data, start, end - start);
        out.flush();
    }

    private static void head(OutputStream out, int status, String contentRange, long length) throws IOException {
        StringBuilder h = new StringBuilder("HTTP/1.1 " + status + " X\r\nConnection: close\r\nContent-Length: " + length + "\r\n");
        if (contentRange != null) h.append("Content-Range: ").append(contentRange).append("\r\n");
        out.write(h.append("\r\n").toString().getBytes(StandardCharsets.ISO_8859_1));
    }

    public static String sha(byte[] data) throws Exception {
        StringBuilder hex = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(data)) hex.append(String.format(Locale.ROOT, "%02x", b));
        return hex.toString();
    }

    @Override public void close() {
        try { socket.close(); } catch (IOException ignored) { }
    }
}
