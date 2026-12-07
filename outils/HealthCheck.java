import java.net.URI;
import java.net.HttpURLConnection;

/** Tiny dependency-free container probe; the runtime image does not need curl. */
public class HealthCheck {
    public static void main(String[] args) {
        try {
            var connection = (HttpURLConnection) URI.create(args[0]).toURL().openConnection();
            connection.setConnectTimeout(2000);
            connection.setReadTimeout(3000);
            System.exit(connection.getResponseCode() == 200 ? 0 : 1);
        } catch (Exception ignored) { System.exit(1); }
    }
}
