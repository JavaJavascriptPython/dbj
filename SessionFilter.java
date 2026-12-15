package com.example.dashmock;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;

/**
 * Guards every /api/** call except the exchange endpoint:
 *  1. needs a valid DASH_SESSION cookie            -> else 401
 *  2. POST/PUT/PATCH/DELETE need X-XSRF-TOKEN      -> else 403
 *     (must equal the token issued with the session; Angular copies it from the XSRF-TOKEN cookie)
 */
@Component
public class SessionFilter extends OncePerRequestFilter {

    public static final String ATTR = "dash.session";
    public static final String SESSION_COOKIE = "DASH_SESSION";
    public static final String XSRF_COOKIE = "XSRF-TOKEN";
    public static final String XSRF_HEADER = "X-XSRF-TOKEN";

    private static final List<String> MUTATING = Arrays.asList("POST", "PUT", "PATCH", "DELETE");

    private final MockStore store;

    public SessionFilter(MockStore store) {
        this.store = store;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !path.startsWith("/api/")
                || path.equals("/api/auth/exchange")        // no session yet: the code is the secret
                || "OPTIONS".equals(request.getMethod());   // preflight
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        MockStore.Session session = store.findSession(cookieValue(request, SESSION_COOKIE));
        if (session == null) {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "no_session");
            return;
        }

        if (MUTATING.contains(request.getMethod())) {
            String header = request.getHeader(XSRF_HEADER);
            boolean ok = header != null && MessageDigest.isEqual(
                    header.getBytes(StandardCharsets.UTF_8), session.csrf.getBytes(StandardCharsets.UTF_8));
            if (!ok) {
                writeError(response, HttpServletResponse.SC_FORBIDDEN, "csrf_token_invalid");
                return;
            }
        }

        request.setAttribute(ATTR, session);
        chain.doFilter(request, response);
    }

    private static String cookieValue(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie c : cookies) {
            if (name.equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }

    private static void writeError(HttpServletResponse response, int status, String error) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"error\":\"" + error + "\"}");
    }
}
