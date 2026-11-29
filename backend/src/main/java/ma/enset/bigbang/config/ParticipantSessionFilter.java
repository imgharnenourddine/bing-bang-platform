package ma.enset.bigbang.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import ma.enset.bigbang.auth.Role;
import ma.enset.bigbang.auth.SessionPrincipal;
import ma.enset.bigbang.participant.ParticipantRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Deny stale participant sessions, including registration/reset races. */
public final class ParticipantSessionFilter extends OncePerRequestFilter {
    private final ParticipantRepository participants;
    public ParticipantSessionFilter(ParticipantRepository participants) { this.participants=participants; }
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth!=null&&auth.isAuthenticated()&&auth.getPrincipal() instanceof SessionPrincipal principal&&principal.role()==Role.PARTICIPANT&&!participants.existsById(principal.id())) {
            SecurityContextHolder.clearContext();
            var session=request.getSession(false);if(session!=null)session.invalidate();
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"status\":401,\"error\":\"Authentication required\"}");
            return;
        }
        chain.doFilter(request,response);
    }
}
