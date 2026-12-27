package bd.edu.seu.stockflow.identity.web;

import bd.edu.seu.stockflow.identity.application.StaffService;
import bd.edu.seu.stockflow.identity.application.StaffService.*;
import bd.edu.seu.stockflow.identity.domain.*;
import bd.edu.seu.stockflow.platform.web.PageResponse;
import bd.edu.seu.stockflow.platform.web.PageResponse.Window;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class SessionController {
    private final StaffService staff;

    public SessionController(StaffService staff) { this.staff=staff; }

    @PostMapping("/sessions")
    public View login(@RequestBody @Valid Login body,HttpServletRequest request) {
        Actor actor=staff.login(body);
        SessionFilter.signIn(request,actor);
        return staff.view(actor);
    }

    @GetMapping("/sessions/current")
    public View current(@AuthenticationPrincipal Actor actor) { return staff.view(actor); }

    @DeleteMapping("/sessions/current")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@AuthenticationPrincipal Actor actor,HttpServletRequest request) {
        request.getSession().invalidate();
        staff.event(actor.id(),"LOGOUT");
    }

    @PatchMapping("/profile")
    public View profile(@AuthenticationPrincipal Actor actor,@RequestBody @Valid Profile body) {
        return staff.profile(actor,body);
    }

    @PostMapping("/profile/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@AuthenticationPrincipal Actor actor,@RequestBody @Valid Password body,
                         HttpServletRequest request) {
        staff.password(actor,body);
        request.getSession().invalidate();
    }

    @PostMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<View> create(@AuthenticationPrincipal Actor actor,@RequestBody @Valid NewUser body) {
        var user=staff.create(actor.id(),body);
        return ResponseEntity.created(URI.create("/api/v1/users/"+user.id())).body(user);
    }

    @PatchMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public View change(@AuthenticationPrincipal Actor actor,@PathVariable long id,@RequestBody @Valid Access body) {
        return staff.changeAccess(actor,id,body);
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<View> users(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,
           @RequestParam(required=false) Role role,@RequestParam(required=false) Boolean enabled,
           @RequestParam(required=false) String q) {
        return staff.users(new Window(page,size),role,enabled,q);
    }

    @GetMapping("/login-events")
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<Event> events(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,
           @RequestParam(required=false) Long userId,@RequestParam(required=false) LocalDate from,
           @RequestParam(required=false) LocalDate to) {
        return staff.events(new Window(page,size),userId,from,to);
    }
}
