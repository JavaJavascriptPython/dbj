package com.example.dashmock;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    /** Needs a session (SessionFilter) AND a dashboard role (checked here). */
    @GetMapping("/summary")
    public ResponseEntity<Map<String, Object>> summary(
            @RequestAttribute(SessionFilter.ATTR) MockStore.Session session) {

        boolean allowed = session.account.roles.contains("DASHBOARD_USER")
                || session.account.roles.contains("ADMIN");
        if (!allowed) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Collections.<String, Object>singletonMap("error", "no_dashboard_role"));
        }

        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("user", session.account.username);
        data.put("generatedAt", Instant.now().toString());
        data.put("totalRequests", 128450);
        data.put("activeUsers", 342);
        data.put("failedLogins", 17);
        data.put("regions", Arrays.asList(
                region("Mumbai", 52310), region("Delhi", 41275), region("Bengaluru", 34865)));
        return ResponseEntity.ok(data);
    }

    private static Map<String, Object> region(String name, int requests) {
        Map<String, Object> r = new LinkedHashMap<String, Object>();
        r.put("name", name);
        r.put("requests", requests);
        return r;
    }
}
