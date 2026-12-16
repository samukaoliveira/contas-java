package br.com.contas.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.context.annotation.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;

@Configuration
public class SecurityConfig {
    @Bean SecurityFilterChain security(HttpSecurity http,WorkspaceRegistry registry) throws Exception {
        var filter=new OncePerRequestFilter() {
            @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,
                                                        FilterChain chain) throws ServletException,IOException {
                String header=request.getHeader("Authorization");
                WorkspaceRegistry.Identity identity=null;
                try {
                    if (header!=null && header.startsWith("Bearer "))
                        identity=registry.authenticate(header.substring(7),request.getHeader("X-Contas-Space"));
                } catch (SecurityException ex) { response.sendError(403); return; }
                if (identity!=null) {
                    registry.enter(identity.space());
                    request.setAttribute("contas.identity",identity);
                    SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(identity.user(),null,List.of()));
                }
                try { chain.doFilter(request,response); } finally { registry.leave(); }
            }
        };
        return http.csrf(c->c.disable())
            .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a->a.requestMatchers("/api/**").authenticated()
                .requestMatchers("/","/index.html","/app.js","/ledger.js","/app.css","/health").permitAll()
                .anyRequest().denyAll())
            .exceptionHandling(e->e.authenticationEntryPoint((req,res,ex)->res.sendError(401)))
            .addFilterBefore(filter,AnonymousAuthenticationFilter.class).build();
    }
}
