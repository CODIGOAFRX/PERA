package com.peraerp.identity.auth;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/** Store counters outside the login transaction so failures survive rollbacks and restarts. */
@Component
public class LoginAttemptLimiter {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_TRACKED_USERNAMES = 10_000;

    private record Attempts(int failures, Instant firstFailure) {
    }

    private final ConcurrentHashMap<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final Clock clock;
    private Instant nextCleanup = Instant.MIN;

    private org.springframework.jdbc.core.JdbcTemplate db;

    @org.springframework.beans.factory.annotation.Autowired
    public LoginAttemptLimiter(org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this(Clock.systemUTC());
        this.db = jdbc;
    }

    LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    public boolean isBlocked(String username) {
        if (db != null) return Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS (SELECT FROM auth_attempts WHERE bucket=? AND failures>=? AND expires_at>now())
            """,Boolean.class,digest(username),MAX_FAILURES));
        Attempts current = attempts.get(key(username));
        if (current == null) {
            return false;
        }
        if (expired(current)) {
            attempts.remove(key(username), current);
            return false;
        }
        return current.failures() >= MAX_FAILURES;
    }

    private String digest(String username) {
        return org.apache.commons.codec.digest.DigestUtils.sha256Hex(key(username));
    }

    @org.springframework.transaction.annotation.Transactional(propagation=org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public void recordFailure(String username) {
        if (db != null) {
            db.update("DELETE FROM auth_attempts WHERE expires_at<=now()");
            db.update("""
                INSERT INTO auth_attempts VALUES(?,1,now()+interval '15 minutes')
                ON CONFLICT(bucket) DO UPDATE SET failures=auth_attempts.failures+1
                """,digest(username));
            return;
        }
        localFailure(username);
    }

    private synchronized void localFailure(String username) {
        Instant now = clock.instant();
        if (attempts.size() >= MAX_TRACKED_USERNAMES && !attempts.containsKey(key(username))) {
            if (!now.isBefore(nextCleanup)) {
                attempts.values().removeIf(this::expired);
                nextCleanup = now.plusSeconds(30);
            }
            if (attempts.size() >= MAX_TRACKED_USERNAMES) return;
        }
        attempts.merge(key(username), new Attempts(1, now), (previous, ignored) -> expired(previous)
                ? new Attempts(1, now)
                : new Attempts(previous.failures() + 1, previous.firstFailure()));
    }

    public void recordSuccess(String username) {
        if (db != null) db.update("DELETE FROM auth_attempts WHERE bucket=?",digest(username));
        else attempts.remove(key(username));
    }

    private boolean expired(Attempts value) {
        return !value.firstFailure().plus(WINDOW).isAfter(clock.instant());
    }

    private static String key(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }
}
