import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public final class MediaTenantCommand {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("tenant and creator email are required");
        String apiKey = System.getenv("INFRAI_API_KEY");
        if (apiKey == null || apiKey.isBlank()) throw new IllegalStateException("INFRAI_API_KEY is required");
        HttpClient http = HttpClient.newHttpClient();
        TenantTransport transport = (method, url, body, key) -> {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                        .header("Authorization", "Bearer " + apiKey)
                        .header("Content-Type", "application/json")
                        .method(method, body.isEmpty() ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                        .build();
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                return new ApiReply(response.statusCode(), response.body());
            } catch (Exception error) { throw new IllegalStateException("HTTP request failed", error); }
        };
        TenantKeyService service = new TenantKeyService(transport);
        TenantRecord record = service.provision(args[0], args[1]);
        System.out.println("tenant=" + record.tenant() + " user_id=" + record.userId() + " key_id=" + record.keyId());
        System.out.println("created_key=" + record.plaintextKey() + " (store it; it cannot be retrieved a second time)");
    }
}
