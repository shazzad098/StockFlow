package bd.edu.seu.stockflow.platform.web;

import java.util.Map;
import org.slf4j.MDC;

public class Rejection extends RuntimeException {
    public final ApiError error;

    public Rejection(int status, String code, String message, Map<String, ?> details) {
        super(code);
        error = new ApiError(status, code, message, MDC.get("requestId"), details);
    }

    public Rejection(int status, String code, String message) {
        this(status, code, message, Map.of());
    }

    public static Rejection invalid() {
        return new Rejection(422, "VALIDATION_FAILED", "Check the submitted values.");
    }

    public static Rejection missing() {
        return new Rejection(404, "NOT_FOUND", "Record unavailable.");
    }

    public static Rejection stale(long version) {
        return new Rejection(409, "STALE_VERSION", "Refresh this record.", Map.of("currentVersion",version));
    }

    public static Rejection forbidden() {
        return new Rejection(403, "FORBIDDEN", "Access denied.");
    }
}
