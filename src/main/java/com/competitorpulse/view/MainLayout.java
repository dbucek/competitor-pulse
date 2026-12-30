package com.competitorpulse.view;

import com.competitorpulse.security.CurrentUser;
import com.vaadin.flow.component.applayout.AppLayout;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Nav;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HighlightConditions;
import com.vaadin.flow.router.Layout;
import com.vaadin.flow.router.RouterLink;
import jakarta.annotation.security.PermitAll;

/** The frame of every page: name, the three pages, who is logged in. */
@Layout
@PermitAll
public class MainLayout extends AppLayout implements BeforeEnterObserver {

    private final CurrentUser currentUser;

    public MainLayout(CurrentUser currentUser) {
        this.currentUser = currentUser;
        Span brand = new Span("Competitor Pulse");
        brand.addClassName("pulse-brand");
        RouterLink feed = new RouterLink("Feed", FeedView.class);
        feed.setHighlightCondition(HighlightConditions.sameLocation());
        Nav pages = new Nav(feed, new RouterLink("Settings", SettingsView.class),
                new RouterLink("Accounts", AccountsView.class));
        Span name = new Span(currentUser.find().map(user -> user.name()).orElse(""));
        name.addClassName("pulse-user");
        Button logOut = new Button("Log out", click -> currentUser.logOut());
        logOut.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        Div header = new Div(brand, pages, name, logOut);
        header.addClassName("pulse-header");
        addToNavbar(header);
    }

    /** Someone may have removed this account while its session was open. */
    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (currentUser.find().isEmpty()) {
            currentUser.logOut();
        }
    }
}
