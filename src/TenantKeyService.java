import java.util.ArrayList;
import java.util.List;
import java.util.Map;

interface TenantTransport {
    ApiReply send(String method, String path, String body, String idempotencyKey);
}

record ApiReply(int status, String envelope) {}

record TenantRecord(String tenant, String email, String userId, String keyId, String plaintextKey) {}

public final class TenantKeyService {
    private final TenantTransport transport;
    private final String baseUrl = "https://api.infrai.cc/v1";

    public TenantKeyService(TenantTransport transport) {
        this.transport = transport;
    }

    public TenantRecord provision(String tenant, String email) {
        String user = call("POST", "/auth/user/create", json(Map.of(
                "email", email, "name", tenant, "idempotency_key", tenant + ":user")), tenant + ":user");
        String userId = required(user, "user_id");
        try {
            String key = call("POST", "/account/keys/create", json(Map.of(
                    "name", tenant + " media delivery", "scopes", List.of("media.asset.ingest", "media.processing", "creator.delivery"),
                    "idempotency_key", tenant + ":key")), tenant + ":key");
            return new TenantRecord(tenant, email, userId, required(key, "key_id"), required(key, "key_secret"));
        } catch (RuntimeException failure) {
            try {
                call("DELETE", "/auth/user/delete/" + userId, "", "");
            } catch (RuntimeException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }

    public void offboard(TenantRecord record) {
        call("DELETE", "/auth/user/delete/" + record.userId(), "", "");
        call("DELETE", "/account/keys/revoke/" + record.keyId(), "", "");
    }

    public void demonstrateTemporaryRotation(String tenant) {
        String created = call("POST", "/account/keys/create", json(Map.of(
                "name", tenant + " temporary rotation", "scopes", List.of("media.processing"),
                "idempotency_key", tenant + ":temporary")), tenant + ":temporary");
        String id = required(created, "id");
        call("POST", "/account/keys/rotate/" + id, json(Map.of("grace_hours", 1, "idempotency_key", tenant + ":rotate")), tenant + ":rotate");
        call("DELETE", "/account/keys/revoke/" + id, "", "");
    }

    private String call(String method, String path, String body, String idempotencyKey) {
        ApiReply reply = transport.send(method, baseUrl + path, body, idempotencyKey);
        String envelope = reply.envelope();
        if (!envelope.contains("\"ok\":true")) {
            throw new IllegalStateException("Infrai request rejected: " + envelope);
        }
        if (reply.status() >= 500) throw new IllegalStateException("Remote request failed");
        return envelope;
    }

    private static String required(String envelope, String field) {
        String marker = "\"" + field + "\":\"";
        int start = envelope.indexOf(marker);
        if (start < 0) throw new IllegalStateException("Response omitted " + field);
        int from = start + marker.length();
        int end = envelope.indexOf('"', from);
        if (end < 0) throw new IllegalStateException("Response omitted " + field);
        return envelope.substring(from, end);
    }

    private static String json(Map<String, ?> fields) {
        StringBuilder out = new StringBuilder("{");
        boolean first = true;
        for (var entry : fields.entrySet()) {
            if (!first) out.append(',');
            first = false;
            out.append('"').append(entry.getKey()).append("\":");
            Object value = entry.getValue();
            if (value instanceof List<?> list) {
                out.append('[');
                for (int i = 0; i < list.size(); i++) { if (i > 0) out.append(','); out.append('"').append(list.get(i)).append('"'); }
                out.append(']');
            } else if (value instanceof Number) out.append(value);
            else out.append('"').append(value).append('"');
        }
        return out.append('}').toString();
    }
}
