package com.example.dashmock;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory stand-in for the real backend's Redis + user data.
 *  - one-time codes: 60 seconds, single use
 *  - sessions: 15 minutes (the real backend would issue a JWT cookie instead)
 */
@Component
public class MockStore {

    public static final class Account {
        public final String username;
        public final List<String> roles;

        Account(String username, String... roles) {
            this.username = username;
            this.roles = Collections.unmodifiableList(Arrays.asList(roles));
        }
    }

    public static final class Session {
        public final String id;
        public final Account account;
        public final String csrf;
        final long expiresAt;

        Session(String id, Account account, String csrf, long expiresAt) {
            this.id = id;
            this.account = account;
            this.csrf = csrf;
            this.expiresAt = expiresAt;
        }
    }

    private static final class CodeEntry {
        final Account account;
        final long expiresAt;

        CodeEntry(Account account, long expiresAt) {
            this.account = account;
            this.expiresAt = expiresAt;
        }
    }

    private static final long CODE_TTL_MS = 60_000L;
    public static final long SESSION_TTL_MS = 15 * 60_000L;

    private final SecureRandom random = new SecureRandom();
    private final Map<String, Account> accounts = new HashMap<String, Account>();
    private final Map<String, CodeEntry> codes = new ConcurrentHashMap<String, CodeEntry>();
    private final Map<String, Session> sessions = new ConcurrentHashMap<String, Session>();

    public MockStore() {
        accounts.put("bilal", new Account("bilal", "ADMIN", "DASHBOARD_USER"));
        accounts.put("ravi", new Account("ravi", "DASHBOARD_USER"));
        accounts.put("asha", new Account("asha", "VIEWER")); // no dashboard right
    }

    /** What SDM does in the real flow: ask the backend for a code for this user. */
    public String issueCode(String username) {
        Account account = username == null ? null : accounts.get(username);
        if (account == null) {
            return null;
        }
        purgeExpiredCodes();
        String code = randomToken();   // 32 random bytes -> 43 URL-safe characters
        codes.put(code, new CodeEntry(account, System.currentTimeMillis() + CODE_TTL_MS));
        return code;
    }

    /** Single use: remove() is atomic, so a second attempt with the same code gets null. */
    public Session redeemCode(String code) {
        if (code == null) {
            return null;
        }
        CodeEntry entry = codes.remove(code);
        if (entry == null || entry.expiresAt < System.currentTimeMillis()) {
            return null;
        }
        Session session = new Session(randomToken(), entry.account, randomToken(),
                System.currentTimeMillis() + SESSION_TTL_MS);
        sessions.put(session.id, session);
        return session;
    }

    public Session findSession(String id) {
        if (id == null) {
            return null;
        }
        Session session = sessions.get(id);
        if (session != null && session.expiresAt < System.currentTimeMillis()) {
            sessions.remove(id);
            return null;
        }
        return session;
    }

    public void endSession(String id) {
        if (id != null) {
            sessions.remove(id);
        }
    }

    private void purgeExpiredCodes() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<String, CodeEntry>> it = codes.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().expiresAt < now) {
                it.remove();
            }
        }
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
