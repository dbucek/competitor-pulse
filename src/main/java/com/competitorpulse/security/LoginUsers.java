package com.competitorpulse.security;

import com.competitorpulse.service.UserService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * People log in with their email; the session then carries the account's id, so changing the email does not break it.
 * Five wrong passwords in a row lock the account for 15 minutes.
 */
@Service
public class LoginUsers implements UserDetailsService {

    private record Failures(int count, Instant last) {
    }

    private static final int MAX_FAILURES = 5;
    private static final Duration LOCK = Duration.ofMinutes(15);

    private final UserService users;
    private final Clock clock;
    /** By account id, so made-up emails cannot fill it. */
    private final Map<String, Failures> failures = new ConcurrentHashMap<>();

    public LoginUsers(UserService users, Clock clock) {
        this.users = users;
        this.clock = clock;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        var user = users.byEmail(email).orElseThrow(() -> new UsernameNotFoundException("Unknown email"));
        String id = user.id().toString();
        return User.withUsername(id).password(user.passwordHash()).roles("ADMIN").accountLocked(locked(id)).build();
    }

    private boolean locked(String id) {
        Failures failed = failures.get(id);
        return failed != null && failed.count() >= MAX_FAILURES && failed.last().plus(LOCK).isAfter(clock.instant());
    }

    @EventListener
    void onFailure(AuthenticationFailureBadCredentialsEvent event) {
        users.byEmail(event.getAuthentication().getName()).ifPresent(user ->
                failures.compute(user.id().toString(), (id, before) -> {
                    boolean recent = before != null && before.last().plus(LOCK).isAfter(clock.instant());
                    return new Failures(recent ? before.count() + 1 : 1, clock.instant());
                }));
    }

    @EventListener
    void onSuccess(AuthenticationSuccessEvent event) {
        failures.remove(event.getAuthentication().getName());
    }
}
