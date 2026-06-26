import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.util.UUID;

public class APIClient {
    private static final String BASE_URL = "http://localhost:5001";
    private static final int MAX_WAIT_SECONDS = 60;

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

    private static void waitForBackend() throws Exception {
        int secondsWaited = 0;
        while (!isBackendReady()) {
            if (secondsWaited >= MAX_WAIT_SECONDS) {
                throw new Exception("Backend not reachable after " + MAX_WAIT_SECONDS
                        + " seconds. Please verify that app.py is running.");
            }
            Thread.sleep(1000);
            secondsWaited++;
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
        } catch (Exception ignored) {
        }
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

        String escapedUrl = streamUrl.replace("\"", "\\\"");
        String jsonPayload = "{\"url\":\"" + escapedUrl + "\"}";
        byte[] requestBodyBytes = jsonPayload.getBytes("UTF-8");

        conn.setRequestProperty("Content-Length", String.valueOf(requestBodyBytes.length));
        try (OutputStream os = conn.getOutputStream()) {
            os.write(requestBodyBytes);
            os.flush();
        }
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
            writer.append(
                    "Content-Disposition: form-data; name=\"" + fieldName + "\"; filename=\"" + file.getName() + "\"")
                    .append("\r\n");

            String contentType = Files.probeContentType(file.toPath());
            if (contentType == null) {
                contentType = "application/octet-stream";
            }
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
        int responseCode = conn.getResponseCode();
        InputStream stream = (responseCode == 200) ? conn.getInputStream() : conn.getErrorStream();
        if (stream == null) {
            throw new Exception("HTTP " + responseCode + " with no response body");
        }

        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }

        if (responseCode != 200) {
            throw new Exception("HTTP " + responseCode + ": " + sb.toString());
        }
        return sb.toString();
    }

    public static String parseLabel(String json) {
        int labelIndex = json.lastIndexOf("\"label\":");
        if (labelIndex == -1) {
            return "unknown";
        }

        int startQuote = json.indexOf("\"", labelIndex + 8);
        int endQuote = json.indexOf("\"", startQuote + 1);
        if (startQuote == -1 || endQuote == -1) {
            return "unknown";
        }
        return json.substring(startQuote + 1, endQuote);
    }

    public static double parseScore(String json) {
        int scoreIndex = json.lastIndexOf("\"score\":");
        if (scoreIndex == -1) {
            return 0.0;
        }

        int startPos = scoreIndex + 8;
        int nextComma = json.indexOf(",", startPos);
        int nextBrace = json.indexOf("}", startPos);
        int endPos = nextComma;

        if (endPos == -1 || (nextBrace != -1 && nextBrace < endPos)) {
            endPos = nextBrace;
        }
        if (endPos == -1) {
            return 0.0;
        }

        try {
            return Double.parseDouble(json.substring(startPos, endPos).trim());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    public static String parseSnapshot(String json) {
        int snapshotIndex = json.indexOf("\"snapshot\":\"");
        if (snapshotIndex == -1) {
            return null;
        }

        int startPos = snapshotIndex + 12;
        int endPos = json.indexOf("\"", startPos);
        if (endPos == -1) {
            return null;
        }
        return json.substring(startPos, endPos);
    }
}
