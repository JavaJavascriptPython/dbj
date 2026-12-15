package com.example.dashmock;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final MockStore store;
    private final boolean cookieSecure;

    public AuthController(MockStore store, @Value("${mock.cookie-secure:false}") boolean cookieSecure) {
        this.store = store;
        this.cookieSecure = cookieSecure;
    }

    /** POST {"code": "..."}  -> 200 + cookies, or 401 when the code is unknown, used or older than 60 s. */
    @PostMapping("/exchange")
    public ResponseEntity<Map<String, Object>> exchange(@RequestBody(required = false) Map<String, String> body,
                                                        HttpServletResponse response) {
        String code = body == null ? null : body.get("code");
        MockStore.Session session = store.redeemCode(code);
        if (session == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Collections.<String, Object>singletonMap("error", "invalid_or_expired_code"));
        }

        // Session cookie: HttpOnly (JavaScript cannot read it). Unique name, because cookies are
        // shared across ports on localhost and SDM already uses JSESSIONID there.
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(SessionFilter.SESSION_COOKIE, session.id, true,
                Duration.ofMillis(MockStore.SESSION_TTL_MS)).toString());
        // XSRF cookie: readable by JavaScript on purpose, path "/" so the Angular page can see it.
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(SessionFilter.XSRF_COOKIE, session.csrf, false,
                Duration.ofMillis(MockStore.SESSION_TTL_MS)).toString());

        return ResponseEntity.ok(userJson(session));
    }

    /** Lets Angular check at startup whether a valid session already exists. */
    @GetMapping("/me")
    public Map<String, Object> me(@RequestAttribute(SessionFilter.ATTR) MockStore.Session session) {
        return userJson(session);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestAttribute(SessionFilter.ATTR) MockStore.Session session,
                                       HttpServletResponse response) {
        store.endSession(session.id);
        response.addHeader(HttpHeaders.SET_COOKIE,
                cookie(SessionFilter.SESSION_COOKIE, "", true, Duration.ZERO).toString());
        response.addHeader(HttpHeaders.SET_COOKIE,
                cookie(SessionFilter.XSRF_COOKIE, "", false, Duration.ZERO).toString());
        return ResponseEntity.noContent().build();
    }

    private ResponseCookie cookie(String name, String value, boolean httpOnly, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(httpOnly)
                .secure(cookieSecure)
                .sameSite("Lax")     // localhost:4200 and localhost:8090 are the same site
                .path("/")
                .maxAge(maxAge)
                .build();
    }

    static Map<String, Object> userJson(MockStore.Session session) {
        Map<String, Object> user = new LinkedHashMap<String, Object>();
        user.put("username", session.account.username);
        user.put("roles", session.account.roles);
        return user;
    }
}
