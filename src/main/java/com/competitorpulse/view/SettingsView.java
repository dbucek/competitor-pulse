package com.competitorpulse.view;

import com.competitorpulse.apify.ApifyClient;
import com.competitorpulse.apify.ApifyException;
import com.competitorpulse.model.Competitor;
import com.competitorpulse.model.Source;
import com.competitorpulse.service.CompetitorService;
import com.competitorpulse.service.MonitorService;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Route("settings")
@PageTitle("Settings | Competitor Pulse")
@PermitAll
public class SettingsView extends Div {

    private final CompetitorService competitors;
    private final MonitorService monitor;
    private final ApifyClient apify;
    private final Ui ui;
    private final Div list = new Div();
    private final Paragraph usage = new Paragraph();
    private final Button check = new Button("Check now", click -> checkNow());

    public SettingsView(CompetitorService competitors, MonitorService monitor, ApifyClient apify, Ui ui) {
        this.competitors = competitors;
        this.monitor = monitor;
        this.apify = apify;
        this.ui = ui;
        addClassName("pulse-page");
        Button add = new Button("Add competitor", click -> edit(null));
        add.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        check.setDisableOnClick(true);
        check.setEnabled(apify.configured());
        Div title = new Div(new H2("Competitors"), check, add);
        title.addClassName("pulse-title");
        usage.addClassName("pulse-muted");
        add(title, usage, list);
        refresh();
    }

    private void refresh() {
        showUsage();
        list.removeAll();
        List<Competitor> all = competitors.all();
        if (all.isEmpty()) {
            Paragraph empty = new Paragraph("Add a competitor and paste its Facebook, Instagram and website links.");
            empty.addClassName("pulse-muted");
            list.add(empty);
        }
        all.forEach(competitor -> list.add(card(competitor)));
    }

    private void showUsage() {
        if (!apify.configured()) {
            usage.setText("Nothing is being checked: set APIFY_TOKEN and restart the app.");
            return;
        }
        try {
            ApifyClient.Usage used = apify.usage();
            usage.setText(String.format(Locale.ENGLISH, "Apify this month: $%.2f of $%.2f", used.used(), used.limit()));
        } catch (ApifyException e) {
            usage.setText("Apify usage is not available: " + e.getMessage());
        }
    }

    private Div card(Competitor competitor) {
        Span name = new Span(competitor.name());
        name.addClassName("pulse-name");
        Button edit = new Button("Edit", click -> edit(competitor));
        Button remove = new Button("Remove", click -> Ui.confirmRemoval("Remove " + competitor.name() + "?",
                "Its links are no longer checked. Posts already in the feed stay.", () -> {
                    competitors.remove(competitor);
                    refresh();
                }));
        edit.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        remove.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL, ButtonVariant.LUMO_ERROR);
        Div buttons = new Div(edit, remove);
        buttons.addClassName("pulse-right");
        Div head = new Div(name, buttons);
        head.addClassName("pulse-card-head");
        Div card = new Div(head);
        card.addClassName("pulse-card");
        competitor.sources().forEach(source -> card.add(row(source)));
        return card;
    }

    private Div row(Source source) {
        Span badge = new Span(source.platform().label());
        badge.addClassNames("pulse-badge", "pulse-" + source.platform().name().toLowerCase());
        Anchor link = new Anchor(source.url(), source.url(), AnchorTarget.BLANK);
        link.getElement().setAttribute("rel", "noopener noreferrer");
        Span status = new Span(source.lastChecked() == null ? "not checked yet"
                : source.error() == null ? "checked " + ui.time(source.lastChecked())
                : ui.time(source.lastChecked()) + ": " + source.error());
        status.addClassName(source.error() == null ? "pulse-muted" : "pulse-error");
        Div row = new Div(badge, link, status);
        row.addClassName("pulse-source");
        return row;
    }

    private void edit(Competitor competitor) {
        TextField name = new TextField("Name");
        TextArea links = new TextArea("Links, one per line");
        links.setHelperText("Facebook pages, Instagram profiles, and website pages that list news or projects. "
                + "On a website, every new link on the page becomes a feed item.");
        links.setPlaceholder("https://www.facebook.com/…\nhttps://www.instagram.com/…\nhttps://…/news");
        links.setMinRows(4);
        if (competitor != null) {
            name.setValue(competitor.name());
            links.setValue(competitor.sources().stream().map(Source::url).collect(Collectors.joining("\n")));
        }
        Div form = new Div(name, links);
        form.addClassName("pulse-form");
        Dialog dialog = new Dialog(competitor == null ? "Add competitor" : "Edit competitor");
        dialog.add(form);
        Ui.saveButtons(dialog, () -> {
            competitors.save(competitor, name.getValue(), links.getValue().lines().toList());
            refresh();
        });
        dialog.open();
        name.focus();
    }

    private void checkNow() {
        check.setText("Checking…");
        UI page = UI.getCurrent();
        monitor.checkNow().whenComplete((summary, failure) -> page.access(() -> {
            check.setText("Check now");
            check.setEnabled(true);
            refresh();
            if (failure != null) {
                Ui.error("The check failed, see the log");
            } else if (summary.isEmpty()) {
                Notification.show("A check is already running");
            } else {
                Notification.show("New posts: " + summary.get().newPosts()
                        + (summary.get().failedLinks() == 0 ? "" : ", failed links: " + summary.get().failedLinks()));
            }
        }));
    }
}
