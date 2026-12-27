package bd.edu.seu.stockflow.platform.web;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
public class CsrfController {
    public record Token(String headerName, String token) {}

    @GetMapping("/api/v1/csrf")
    public ResponseEntity<Token> csrf(CsrfToken csrf) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Token(csrf.getHeaderName(), csrf.getToken()));
    }
}
