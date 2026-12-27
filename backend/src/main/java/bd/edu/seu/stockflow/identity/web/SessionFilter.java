package bd.edu.seu.stockflow.identity.web;

import bd.edu.seu.stockflow.identity.application.StaffService;
import bd.edu.seu.stockflow.identity.domain.Actor;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class SessionFilter extends OncePerRequestFilter {
    private static final String KEY=SessionFilter.class.getName();
    private record Ticket(long id,long stamp) implements Serializable {}
    private final StaffService service;

    public SessionFilter(StaffService service) { this.service=service; }

    static void signIn(HttpServletRequest request, Actor actor) {
        var previous=request.getSession(false);
        if (previous!=null) previous.invalidate();
        request.getSession(true).setAttribute(KEY,new Ticket(actor.id(),actor.securityVersion()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
            throws IOException, ServletException {
        var session=request.getSession(false);
        if (session!=null && session.getAttribute(KEY) instanceof Ticket ticket) {
            var current=service.current(ticket.id(),ticket.stamp());
            if (current.isEmpty()) {
                session.invalidate();
                service.event(ticket.id(),"REVOKED");
            } else {
                var actor=current.get();
                var authorities=actor.roles().stream().map(r -> new SimpleGrantedAuthority("ROLE_"+r)).toList();
                SecurityContextHolder.getContext().setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(actor,null,authorities));
            }
        }
        chain.doFilter(request,response);
    }
}
