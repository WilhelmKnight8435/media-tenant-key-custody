import java.util.ArrayList;
import java.util.List;

public final class TenantKeyServiceTest {
    public static void main(String[] args) {
        List<String> calls = new ArrayList<>();
        TenantTransport fake = (method, path, body, key) -> {
            calls.add(method + " " + path);
            if (path.endsWith("/auth/user/create")) return new ApiReply(201, "{\"ok\":true,\"data\":{\"user_id\":\"user-17\"}}");
            if (path.endsWith("/account/keys/create")) return new ApiReply(201, "{\"ok\":true,\"data\":{\"key_id\":\"key-17\",\"key_secret\":\"new-secret\"}}");
            return new ApiReply(204, "{\"ok\":true,\"data\":{}}");
        };
        TenantKeyService service = new TenantKeyService(fake);
        TenantRecord record = service.provision("tenant-17", "creator@example.com");
        service.offboard(record);
        String expected = "DELETE https://api.infrai.cc/v1/auth/user/delete/user-17";
        if (!calls.get(2).equals(expected) || !calls.get(3).endsWith("/account/keys/revoke/key-17")) throw new AssertionError(calls);
        if (calls.get(2).contains("account/keys/revoke")) throw new AssertionError("owner removal must precede key revocation");

        List<String> failedCalls = new ArrayList<>();
        TenantTransport failingKey = (method, path, body, key) -> {
            failedCalls.add(method + " " + path);
            if (path.endsWith("/auth/user/create")) return new ApiReply(201, "{\"ok\":true,\"data\":{\"user_id\":\"user-failed\"}}");
            return new ApiReply(400, "{\"ok\":false,\"error\":{\"message\":\"key rejected\"}}");
        };
        try {
            new TenantKeyService(failingKey).provision("tenant-failed", "creator@example.com");
            throw new AssertionError("key failure should propagate");
        } catch (IllegalStateException expectedFailure) {
            if (!failedCalls.get(2).endsWith("/auth/user/delete/user-failed")) throw new AssertionError(failedCalls);
        }
        System.out.println("TenantKeyServiceTest: PASS");
    }
}
