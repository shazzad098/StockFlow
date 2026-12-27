package bd.edu.seu.stockflow.platform.web;

import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class Errors {
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handle(Exception ex, HttpServletRequest request) {
        var error = decode(ex);
        request.setAttribute("errorCode",error.code());
        return ResponseEntity.status(error.status()).body(error);
    }

    private ApiError decode(Exception ex) {
        if (ex instanceof Rejection rejection) return rejection.error;
        if (ex instanceof HttpMessageNotReadableException)
            return ApiError.of(400,"MALFORMED_JSON","Check JSON fields and types.");
        if (ex instanceof MethodArgumentNotValidException validation) {
            var fields = new TreeMap<String,String>();
            validation.getFieldErrors().forEach(e -> fields.put(e.getField(),"Invalid value"));
            return new ApiError(422,"VALIDATION_FAILED","Check the marked fields.",MDC.get("requestId"),fields);
        }
        if (ex instanceof AccessDeniedException) return Rejection.forbidden().error;
        if (ex instanceof MethodArgumentTypeMismatchException)
            return ApiError.of(400,"INVALID_FILTER","Check request parameters.");
        if (ex instanceof DataIntegrityViolationException)
            return ApiError.of(409,"CONFLICT","The change conflicts with an existing record.");
        if (ex instanceof ErrorResponse response) {
            int status = response.getStatusCode().value();
            if (status == 404) return Rejection.missing().error;
            return ApiError.of(status,"INVALID_REQUEST","Check the request.");
        }
        return ApiError.of(500,"INTERNAL_ERROR","Request failed. Use the request ID for support.");
    }
}
