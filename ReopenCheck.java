import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;

/** Run from LiteTV with pair.png. Add "video" to exercise app switching. */
public final class ReopenCheck {
    private static final String BASE = "http://" + System.getenv("LITETV_HOST") + ":8765/";
    private static final Pattern ID = Pattern.compile(
        "(?i)[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}");

    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalStateException(message);
    }

    private static String readQr() throws Exception {
        ImageIO.setUseCache(false);
        BufferedImage image = ImageIO.read(new File("pair.png"));
        require(image != null, "Invalid pair.png");
        int w = image.getWidth(), h = image.getHeight();
        RGBLuminanceSource source = new RGBLuminanceSource(
            w, h, image.getRGB(0, 0, w, h, null, 0, w));
        String text = new MultiFormatReader().decode(
            new BinaryBitmap(new HybridBinarizer(source))).getText();
        require(text.startsWith(BASE + "#"), "Unexpected QR destination");
        String qr = text.substring(BASE.length() + 1);
        require(ID.matcher(qr).matches(), "Invalid QR format");
        return qr;
    }

    // Every request starts a fresh connection. Never use a URL from the QR.
    private static String request(String path, String key) throws IOException {
        return request(path,key,key==null && !path.isEmpty());
    }
    private static String request(String path, String key, boolean reject) throws IOException {
        HttpURLConnection c = (HttpURLConnection)
            new URL(BASE + path).openConnection(Proxy.NO_PROXY);
        try {
            c.setConnectTimeout(3000);
            c.setReadTimeout(4000);
            c.setUseCaches(false);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Connection", "close");
            if (!path.isEmpty()) c.setRequestMethod("POST");
            if (key != null) c.setRequestProperty("X-Pair", key);
            int status = c.getResponseCode();
            if (reject) {
                require(status == 403 || status == 401,
                        "Unpaired request was not rejected as expected");
                return "";
            }
            require(status == 200, "/" + path + " HTTP " + status);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[2048];
                int n;
                while ((n = in.read(buf)) != -1) {
                    require(out.size() + n <= 262144, "Unexpected response size");
                    out.write(buf, 0, n);
                }
                return out.toString("UTF-8").trim();
            }
        } finally {
            c.disconnect();
        }
    }

    private static String pair() throws Exception {
        String qr = readQr();
        request("ping", qr);
        String device = request("pair", qr);
        require(ID.matcher(device).matches() && !device.equalsIgnoreCase(qr),
                "Expected a distinct device credential");
        return device;
    }

    private static void reopen(String device, boolean video) throws Exception {
        String html = request("", null);
        require(html.contains("轻伴 1.9") &&
                Pattern.compile("\\bid=['\"]?ok['\"]?[\\s>]").matcher(html).find(),
                "Unexpected remote page");
        request("ping", null);
        request("ping", device);
        for (int i = 0; i < 12; i++) {
            String mode = request("state", device);
            require(mode.matches("video|search|ad|hdmi|other"), "Unknown state");
            if (!video || mode.matches("video|search|ad")) {
                System.out.println("Reopen OK, state=" + mode);
                return;
            }
            Thread.sleep(1000);
        }
        throw new IllegalStateException("Tencent did not become active");
    }

    public static void main(String[] args) {
        try {
            require(args.length == 0 || (args.length == 1 && "video".equals(args[0])),
                    "Usage: ReopenCheck [video]");
            // Only the device credential survives beyond pair().
            String device = pair();
            try {
                reopen(device, false);
                if (args.length == 1) {
                    // Rotate the QR, then simulate closing and reopening the remote during Tencent.
                    String old=readQr();
                    request("up",device);
                    request("left",device);
                    request("left",device);
                    require(request("down",device).contains("手机遥控"), "QR tile not selected");
                    require(request("ok",device).contains("手机遥控"), "Unable to refresh QR");
                    request("ping",old,true);
                    require(request("up",device).contains("有线电视"), "Home focus not restored");
                    System.out.println("Old QR refused, paired device still active");
                    try {
                        request("video", device);
                        Thread.sleep(3500);
                        reopen(device, true);
                    } finally {
                        request("home", device);
                        System.out.println("Home request accepted");
                    }
                }
            } finally {
                request("forget",device);
                request("ping",device,true);
                System.out.println("Temporary browser revoked and rejected");
            }
        } catch (IllegalStateException failed) {
            System.err.println("FAIL: " + failed.getMessage());
            System.exit(1);
        } catch (Exception failed) {
            System.err.println("FAIL: " + failed.getClass().getSimpleName());
            System.exit(1);
        }
    }
}
