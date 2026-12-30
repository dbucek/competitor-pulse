package com.competitorpulse.view;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Small things the pages share. */
@Component
class Ui {

    private final DateTimeFormatter format;

    Ui(@Value("${pulse.monitor.zone}") ZoneId zone) {
        format = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH).withZone(zone);
    }

    String time(Instant instant) {
        return format.format(instant);
    }

    static void error(String message) {
        Notification.show(message, 6000, Notification.Position.BOTTOM_CENTER)
                .addThemeVariants(NotificationVariant.LUMO_ERROR);
    }

    /** Adds Cancel and Save to the dialog. It stays open when {@code save} refuses the input. */
    static void saveButtons(Dialog dialog, Runnable save) {
        Button button = new Button("Save", click -> {
            try {
                save.run();
                dialog.close();
            } catch (IllegalArgumentException e) {
                error(e.getMessage());
            }
        });
        button.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        dialog.getFooter().add(new Button("Cancel", click -> dialog.close()), button);
    }

    static void confirmRemoval(String title, String text, Runnable remove) {
        ConfirmDialog dialog = new ConfirmDialog(title, text, "Remove", confirm -> {
            try {
                remove.run();
            } catch (IllegalArgumentException e) {
                error(e.getMessage());
            }
        });
        dialog.setCancelable(true);
        dialog.setConfirmButtonTheme("error primary");
        dialog.open();
    }
}
