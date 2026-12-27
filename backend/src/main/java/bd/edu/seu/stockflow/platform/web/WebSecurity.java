package bd.edu.seu.stockflow.platform.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfException;

@Configuration
@EnableMethodSecurity
public class WebSecurity {
    @Bean
    SecurityFilterChain security(HttpSecurity http, ObjectMapper mapper, bd.edu.seu.stockflow.identity.application.StaffService staff) throws Exception {
        return http.addFilterBefore(new bd.edu.seu.stockflow.identity.web.SessionFilter(staff),
                        org.springframework.security.web.authentication.AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                    .requestMatchers(HttpMethod.POST,"/api/v1/sessions").permitAll()
                    .requestMatchers("/api/v1/reports/**","/api/v1/dashboard","/api/v1/suppliers/**","/api/v1/purchases/**")
                        .hasAnyRole("ADMIN","MANAGER")
                    .requestMatchers(HttpMethod.GET,"/api/v1/csrf","/api/v1/openapi").permitAll()
                    .requestMatchers("/api/**").authenticated()
                    .anyRequest().permitAll())
                .requestCache(cache -> cache.disable())
                .logout(logout -> logout.disable())
                .exceptionHandling(errors -> errors
                    .authenticationEntryPoint((req,res,e) -> write(mapper,req,res,
                            ApiError.of(401,"SESSION_EXPIRED","Sign in to continue.")))
                    .accessDeniedHandler((req,res,e) -> write(mapper,req,res,e instanceof CsrfException
                            ? ApiError.of(403,"CSRF_INVALID","Refresh the security token.")
                            : Rejection.forbidden().error)))
                .build();
    }

    public static void write(ObjectMapper mapper, HttpServletRequest request,
                             HttpServletResponse response, ApiError error) throws IOException {
        request.setAttribute("errorCode",error.code());
        response.setStatus(error.status());
        response.setContentType("application/json");
        mapper.writeValue(response.getOutputStream(),error);
    }
}

