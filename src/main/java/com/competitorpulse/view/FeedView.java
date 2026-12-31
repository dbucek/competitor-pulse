package com.competitorpulse.view;

import com.competitorpulse.apify.ApifyClient;
import com.competitorpulse.model.Competitor;
import com.competitorpulse.model.Platform;
import com.competitorpulse.model.Post;
import com.competitorpulse.security.CurrentUser;
import com.competitorpulse.service.CompetitorService;
import com.competitorpulse.service.FeedService;
import com.competitorpulse.service.MonitorService;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import jakarta.annotation.security.PermitAll;
import java.util.List;

@Route("")
@PageTitle("Feed | Competitor Pulse")
@PermitAll
public class FeedView extends Div {

    private static final int PAGE = 30;

    private final FeedService feed;
    private final CurrentUser currentUser;
    private final Ui ui;
    private final Checkbox unreadOnly = new Checkbox("Unread only", true);
    private final Select<Competitor> competitor = new Select<>();
    private final Select<Platform> platform = new Select<>();
    private final Div list = new Div();
    private final Button more = new Button("Show more");
    private List<Post> posts = List.of();
    private int shown;

    public FeedView(FeedService feed, CompetitorService competitors, MonitorService monitor, ApifyClient apify,
                    CurrentUser currentUser, Ui ui) {
        this.feed = feed;
        this.currentUser = currentUser;
        this.ui = ui;
        addClassName("pulse-page");
        competitor.setItems(competitors.all());
        competitor.setItemLabelGenerator(c -> c == null ? "All competitors" : c.name());
        competitor.setEmptySelectionAllowed(true);
        competitor.setEmptySelectionCaption("All competitors");
        competitor.setAriaLabel("Competitor");
        platform.setItems(Platform.values());
        platform.setItemLabelGenerator(p -> p == null ? "All platforms" : p.label());
        platform.setEmptySelectionAllowed(true);
        platform.setEmptySelectionCaption("All platforms");
        platform.setAriaLabel("Platform");
        unreadOnly.addValueChangeListener(change -> refresh());
        competitor.addValueChangeListener(change -> refresh());
        platform.addValueChangeListener(change -> refresh());
        more.addClickListener(click -> showMore());
        CheckNowButton check = new CheckNowButton(monitor, apify, this::refresh);
        check.addClassName("pulse-right");
        Div filters = new Div(competitor, platform, unreadOnly, check);
        filters.addClassName("pulse-filters");
        add(filters, list, more);
        refresh();
    }

    private void refresh() {
        posts = feed.posts(unreadOnly.getValue(), competitor.getValue(), platform.getValue());
        shown = 0;
        list.removeAll();
        if (posts.isEmpty()) {
            Paragraph empty = new Paragraph(unreadOnly.getValue() ? "Nothing unread." : "No posts yet.");
            empty.addClassName("pulse-muted");
            list.add(empty);
        }
        showMore();
    }

    private void showMore() {
        int end = Math.min(posts.size(), shown + PAGE);
        posts.subList(shown, end).forEach(post -> list.add(card(post)));
        shown = end;
        more.setVisible(shown < posts.size());
    }

    private Div card(Post post) {
        Span name = new Span(post.competitor().name());
        name.addClassName("pulse-name");
        Span badge = new Span(post.platform().label());
        badge.addClassNames("pulse-badge", "pulse-" + post.platform().name().toLowerCase());
        Span time = new Span((post.platform() == Platform.WEBSITE ? "found " : "") + ui.time(post.time()));
        time.addClassName("pulse-muted");
        Div head = new Div(name, badge, time);
        head.addClassName("pulse-card-head");

        Div card = new Div(head);
        card.addClassName("pulse-card");
        if (!post.text().isBlank()) {
            Div text = new Div(post.text());
            text.addClassName("pulse-text");
            card.add(text);
        }
        if (post.imageType() != null) {
            Image image = new Image("post-images/" + post.id(), "");
            image.getElement().setAttribute("loading", "lazy");
            card.add(image);
        }

        Anchor open = new Anchor(post.url(), post.platform() == Platform.WEBSITE ? "Open page" : "Open post",
                AnchorTarget.BLANK);
        open.getElement().setAttribute("rel", "noopener noreferrer");
        Checkbox read = new Checkbox("Read", post.isRead());
        Span reader = new Span();
        reader.addClassName("pulse-muted");
        showReader(post, card, reader);
        // The card stays until the feed is opened again, so a wrong tick can be taken back.
        read.addValueChangeListener(change -> {
            feed.setRead(post, change.getValue(), currentUser.get().name());
            showReader(post, card, reader);
        });
        Div foot = new Div(read, reader, open);
        foot.addClassName("pulse-card-foot");
        card.add(foot);
        return card;
    }

    private void showReader(Post post, Div card, Span reader) {
        card.setClassName("pulse-read", post.isRead());
        reader.setText(post.isRead() ? post.readBy() + ", " + ui.time(post.readAt()) : "");
    }
}
