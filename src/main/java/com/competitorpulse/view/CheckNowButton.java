package com.competitorpulse.view;

import com.competitorpulse.apify.ApifyClient;
import com.competitorpulse.service.MonitorService;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.notification.Notification;

/** Checks all links now, says what was found and then lets the page show it. */
class CheckNowButton extends Button {

    private static final String LABEL = "Check now";

    CheckNowButton(MonitorService monitor, ApifyClient apify, Runnable refresh) {
        super(LABEL);
        setDisableOnClick(true);
        setEnabled(apify.configured());
        if (!apify.configured()) {
            setTooltipText("Set APIFY_TOKEN and restart the app");
        }
        addClickListener(click -> {
            setText("Checking…");
            UI page = UI.getCurrent();
            monitor.checkNow().whenComplete((summary, failure) -> page.access(() -> {
                setText(LABEL);
                setEnabled(true);
                refresh.run();
                if (failure != null) {
                    Ui.error("The check failed, see the log");
                } else if (summary.isEmpty()) {
                    Notification.show("A check is already running");
                } else {
                    int failed = summary.get().failedLinks();
                    Notification.show("New posts: " + summary.get().newPosts()
                            + (failed == 0 ? "" : ", failed links: " + failed + " (see Settings)"));
                }
            }));
        });
    }
}
