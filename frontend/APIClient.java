import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.util.UUID;

public class APIClient {
    private static final String BASE_URL = "http://localhost:5001";
    private static final int MAX_WAIT_SECONDS = 60;

    /** Returns true if the backend is reachable. */
    public static boolean isBackendReady() {
        try {
            URL url = URI.create(BASE_URL + "/ping").toURL();
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(1500);
            conn.setReadTimeout(1500);
            conn.setRequestMethod("GET");
            return conn.getResponseCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }

    /** Blocks until backend is up, or throws after MAX_WAIT_SECONDS. */
    private static void waitForBackend() throws Exception {
        int waited = 0;
        while (!isBackendReady()) {
            if (waited >= MAX_WAIT_SECONDS)
                throw new Exception("Backend not reachable after " + MAX_WAIT_SECONDS + "s. Make sure app.py is running.");
            Thread.sleep(1000);
            waited++;
        }
    }

    public static String predictImage(File imageFile) throws Exception {
        waitForBackend();
        return sendMultipart(BASE_URL + "/predict_image", imageFile, "image");
    }

    public static String predictVideo(File videoFile) throws Exception {
        waitForBackend();
        return sendMultipart(BASE_URL + "/predict_video", videoFile, "video");
    }

    public static void startWebcam() throws Exception {
        waitForBackend();
        URL url = URI.create(BASE_URL + "/webcam_start").toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(2000);
        conn.setReadTimeout(5000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Length", "0");
        conn.getOutputStream().close();
        readResponse(conn);
    }

    public static void stopWebcam() {
        try {
            URL url = URI.create(BASE_URL + "/webcam_stop").toURL();
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(2000);
            conn.setReadTimeout(5000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Length", "0");
            conn.getOutputStream().close();
            readResponse(conn);
        } catch (Exception ignored) {}
    }

    public static String getLiveWebcamFrame() throws Exception {
        URL url = URI.create(BASE_URL + "/webcam_live_frame").toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(1000);
        conn.setReadTimeout(2000);
        return readResponse(conn);
    }

    public static String predictWebcam() throws Exception {
        waitForBackend();
        URL url = URI.create(BASE_URL + "/predict_webcam").toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(30000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Length", "0");
        conn.getOutputStream().close();
        return readResponse(conn);
    }

    public static String predictCCTV(String streamUrl) throws Exception {
        waitForBackend();
        URL url = URI.create(BASE_URL + "/predict_cctv").toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        String json = "{\"url\":\"" + streamUrl.replace("\"", "\\\"") + "\"}";
        byte[] body = json.getBytes("UTF-8");
        conn.setRequestProperty("Content-Length", String.valueOf(body.length));
        conn.getOutputStream().write(body);
        conn.getOutputStream().close();
        return readResponse(conn);
    }

    private static String sendMultipart(String endpoint, File file, String fieldName) throws Exception {
        String boundary = "---" + UUID.randomUUID().toString();
        URL url = URI.create(endpoint).toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setUseCaches(false);
        conn.setDoOutput(true);
        conn.setDoInput(true);
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(60000);
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

        try (OutputStream outputStream = conn.getOutputStream();
             PrintWriter writer = new PrintWriter(new OutputStreamWriter(outputStream, "UTF-8"), true)) {
            writer.append("--" + boundary).append("\r\n");
            writer.append("Content-Disposition: form-data; name=\"" + fieldName + "\"; filename=\"" + file.getName() + "\"").append("\r\n");
            String contentType = Files.probeContentType(file.toPath());
            if (contentType == null) contentType = "application/octet-stream";
            writer.append("Content-Type: " + contentType).append("\r\n");
            writer.append("\r\n").flush();
            Files.copy(file.toPath(), outputStream);
            outputStream.flush();
            writer.append("\r\n").flush();
            writer.append("--" + boundary + "--").append("\r\n").flush();
        }
        return readResponse(conn);
    }

    private static String readResponse(HttpURLConnection conn) throws Exception {
        int code = conn.getResponseCode();
        InputStream stream = (code == 200) ? conn.getInputStream() : conn.getErrorStream();
        if (stream == null) throw new Exception("HTTP " + code + " with no response body");
        BufferedReader in = new BufferedReader(new InputStreamReader(stream));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = in.readLine()) != null) sb.append(line);
        in.close();
        if (code != 200) throw new Exception("HTTP " + code + ": " + sb.toString());
        return sb.toString();
    }

    /** Parse "label" field from JSON string */
    public static String parseLabel(String json) {
        int idx = json.lastIndexOf("\"label\":");
        if (idx == -1) return "unknown";
        int sq = json.indexOf("\"", idx + 8);
        int eq = json.indexOf("\"", sq + 1);
        if (sq == -1 || eq == -1) return "unknown";
        return json.substring(sq + 1, eq);
    }

    /** Parse first "score" field from JSON string */
    public static double parseScore(String json) {
        int idx = json.lastIndexOf("\"score\":");
        if (idx == -1) return 0.0;
        int start = idx + 8;
        // find next comma or closing brace
        int endComma = json.indexOf(",", start);
        int endBrace = json.indexOf("}", start);
        int end = endComma;
        if (end == -1 || (endBrace != -1 && endBrace < end)) end = endBrace;
        if (end == -1) return 0.0;
        try {
            return Double.parseDouble(json.substring(start, end).trim());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    /** Parse base64 snapshot if present */
    public static String parseSnapshot(String json) {
        int idx = json.indexOf("\"snapshot\":\"");
        if (idx == -1) return null;
        int start = idx + 12;
        int end = json.indexOf("\"", start);
        if (end == -1) return null;
        return json.substring(start, end);
    }
}
