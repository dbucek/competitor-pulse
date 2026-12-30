package com.competitorpulse.view;

import com.competitorpulse.model.User;
import com.competitorpulse.security.CurrentUser;
import com.competitorpulse.service.UserService;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;

@Route("accounts")
@PageTitle("Accounts | Competitor Pulse")
@PermitAll
public class AccountsView extends Div {

    private final UserService users;
    private final CurrentUser currentUser;
    private final Div list = new Div();

    public AccountsView(UserService users, CurrentUser currentUser) {
        this.users = users;
        this.currentUser = currentUser;
        addClassName("pulse-page");
        Button add = new Button("Add account", click -> edit(null));
        add.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Div title = new Div(new H2("Accounts"), add);
        title.addClassName("pulse-title");
        add(title, list);
        refresh();
    }

    private void refresh() {
        list.removeAll();
        users.all().forEach(user -> list.add(card(user)));
    }

    private Div card(User user) {
        Span name = new Span(user.name());
        name.addClassName("pulse-name");
        Span email = new Span(user.email());
        email.addClassName("pulse-muted");
        Button edit = new Button("Edit", click -> edit(user));
        edit.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        Div buttons = new Div(edit);
        buttons.addClassName("pulse-right");
        if (currentUser.find().filter(me -> me != user).isPresent()) {
            Button remove = new Button("Remove", click -> Ui.confirmRemoval("Remove " + user.name() + "?",
                    "They can no longer log in.", () -> {
                        users.remove(user, currentUser.get().id());
                        refresh();
                    }));
            remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_ERROR);
            buttons.add(remove);
        }
        Div head = new Div(name, email, buttons);
        head.addClassName("pulse-card-head");
        Div card = new Div(head);
        card.addClassName("pulse-card");
        return card;
    }

    private void edit(User user) {
        TextField name = new TextField("Name");
        EmailField email = new EmailField("Email");
        PasswordField password = new PasswordField(user == null ? "Password" : "New password");
        password.setHelperText(user == null ? "At least 8 characters" : "Leave empty to keep the current one");
        password.setMaxLength(64);
        if (user != null) {
            name.setValue(user.name());
            email.setValue(user.email());
        }
        Div form = new Div(name, email, password);
        form.addClassName("pulse-form");
        Dialog dialog = new Dialog(user == null ? "Add account" : "Edit account");
        dialog.add(form);
        Ui.saveButtons(dialog, () -> {
            users.save(user, name.getValue(), email.getValue(), password.getValue());
            refresh();
        });
        dialog.open();
        name.focus();
    }
}
