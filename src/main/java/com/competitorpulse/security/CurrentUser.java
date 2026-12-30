package com.competitorpulse.security;

import com.competitorpulse.model.User;
import com.competitorpulse.service.UserService;
import com.vaadin.flow.spring.security.AuthenticationContext;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class CurrentUser {

    private final AuthenticationContext authentication;
    private final UserService users;

    public CurrentUser(AuthenticationContext authentication, UserService users) {
        this.authentication = authentication;
        this.users = users;
    }

    /** Empty when the account was removed while its session was open. */
    public Optional<User> find() {
        return authentication.getPrincipalName().flatMap(users::byId);
    }

    public User get() {
        return find().orElseThrow(() -> new IllegalStateException("This account no longer exists"));
    }

    public void logOut() {
        authentication.logout();
    }
}
