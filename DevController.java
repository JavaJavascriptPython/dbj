package com.example.dashmock;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * DEV ONLY - plays the part of SDM so you can test Angular before the real SDM call exists.
 * Remove this class (or set mock.dev-endpoints=false) outside local testing.
 */
@RestController
@RequestMapping("/dev")
@ConditionalOnProperty(name = "mock.dev-endpoints", havingValue = "true")
public class DevController {

    private final MockStore store;
    private final String angularUrl;

    public DevController(MockStore store, @Value("${mock.angular-url}") String angularUrl) {
        this.store = store;
        this.angularUrl = angularUrl;
    }

    /** Open in the browser: /dev/launch?user=bilal  ->  302 to http://localhost:4200/#code=... */
    @GetMapping("/launch")
    public void launch(@RequestParam("user") String user, HttpServletResponse response) throws java.io.IOException {
        String code = store.issueCode(user);
        if (code == null) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "unknown user (bilal, ravi, asha)");
            return;
        }
        response.setStatus(HttpServletResponse.SC_FOUND);
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader("Location", angularUrl + "#code=" + code);   // fragment, as in the real design
    }

    /** For curl / manual tests: /dev/code?user=ravi  ->  {"code": "...", "url": "..."} */
    @GetMapping("/code")
    public ResponseEntity<Map<String, Object>> code(@RequestParam("user") String user) {
        String code = store.issueCode(user);
        if (code == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("code", code);
        body.put("expiresInSeconds", 60);
        body.put("url", angularUrl + "#code=" + code);
        return ResponseEntity.ok(body);
    }
}
