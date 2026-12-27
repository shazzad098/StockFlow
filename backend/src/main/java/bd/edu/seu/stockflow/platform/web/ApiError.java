package bd.edu.seu.stockflow.platform.web;

import java.util.Map;
import org.slf4j.MDC;

public record ApiError(int status, String code, String message, String requestId, Map<String, ?> details) {
    public static ApiError of(int status, String code, String message) {
        return new ApiError(status, code, message, MDC.get("requestId"), Map.of());
    }
}
