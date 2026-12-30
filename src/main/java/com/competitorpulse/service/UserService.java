package com.competitorpulse.service;

import com.competitorpulse.model.User;
import com.competitorpulse.store.Store;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** The accounts. All have the same rights. */
@Service
public class UserService {

    private static final int MIN_PASSWORD = 8;

    private final Store store;
    private final PasswordEncoder encoder;

    public UserService(Store store, PasswordEncoder encoder) {
        this.store = store;
        this.encoder = encoder;
    }

    public List<User> all() {
        return store.locked(() -> store.users().stream()
                .sorted(Comparator.comparing(User::name, String.CASE_INSENSITIVE_ORDER)).toList());
    }

    public Optional<User> byId(String id) {
        return store.locked(() -> store.users().stream().filter(user -> user.id().toString().equals(id)).findFirst());
    }

    public Optional<User> byEmail(String email) {
        return store.locked(() -> store.users().stream()
                .filter(user -> user.email().equalsIgnoreCase(email.strip())).findFirst());
    }

    /**
     * Creates ({@code existing} is null) or changes an account; a blank password keeps the current one. Throws
     * {@link IllegalArgumentException} with a message for people.
     */
    public void save(User existing, String name, String email, String password) {
        if (name.isBlank()) {
            throw new IllegalArgumentException("Enter a name");
        }
        if (!email.strip().matches("[^@\\s]+@[^@\\s]+")) {
            throw new IllegalArgumentException("Enter a valid email");
        }
        boolean newPassword = existing == null || !password.isEmpty();
        if (newPassword && password.length() < MIN_PASSWORD) {
            throw new IllegalArgumentException("The password needs at least " + MIN_PASSWORD + " characters");
        }
        String hash = newPassword ? encoder.encode(password) : null;
        store.locked(() -> {
            if (byEmail(email).filter(other -> other != existing).isPresent()) {
                throw new IllegalArgumentException("There already is an account with this email");
            }
            User user = existing == null ? new User() : existing;
            user.setName(name.strip());
            user.setEmail(email.strip());
            if (newPassword) {
                user.setPasswordHash(hash);
            }
            if (existing == null) {
                store.users().add(user);
                store.save(store.users());
            } else {
                store.save(user);
            }
        });
    }

    /** People cannot remove themselves, so at least one account always remains. */
    public void remove(User user, UUID removedBy) {
        if (user.id().equals(removedBy)) {
            throw new IllegalArgumentException("You cannot remove your own account");
        }
        store.locked(() -> {
            store.users().remove(user);
            store.save(store.users());
        });
    }
}
