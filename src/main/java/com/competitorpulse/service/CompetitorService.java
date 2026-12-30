package com.competitorpulse.service;

import com.competitorpulse.apify.Links;
import com.competitorpulse.model.Competitor;
import com.competitorpulse.model.Source;
import com.competitorpulse.store.Store;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class CompetitorService {

    private final Store store;

    public CompetitorService(Store store) {
        this.store = store;
    }

    public List<Competitor> all() {
        return store.locked(() -> store.competitors().stream()
                .sorted(Comparator.comparing(Competitor::name, String.CASE_INSENSITIVE_ORDER)).toList());
    }

    /**
     * Creates ({@code existing} is null) or changes a competitor. Links that stay keep what was already read from
     * them. Throws {@link IllegalArgumentException} with a message for people.
     */
    public void save(Competitor existing, String name, List<String> pastedLinks) {
        if (name.isBlank()) {
            throw new IllegalArgumentException("Enter a name");
        }
        Map<String, String> links = new LinkedHashMap<>();
        for (String pasted : pastedLinks) {
            if (!pasted.isBlank()) {
                String link = Links.clean(pasted);
                links.putIfAbsent(Links.key(link), link);
            }
        }
        if (links.isEmpty()) {
            throw new IllegalArgumentException("Enter at least one link");
        }
        store.locked(() -> {
            Competitor competitor = existing == null ? new Competitor() : existing;
            List<Source> before = competitor.sources();
            competitor.setName(name.strip());
            competitor.setSources(links.entrySet().stream().map(link -> before.stream()
                    .filter(source -> Links.key(source.url()).equals(link.getKey())).findFirst()
                    .orElseGet(() -> new Source(Links.platform(link.getValue()), link.getValue()))).toList());
            if (existing == null) {
                store.competitors().add(competitor);
                store.save(store.competitors());
            } else {
                store.save(competitor);
            }
        });
    }

    /** Stops watching the competitor; its posts stay in the feed. */
    public void remove(Competitor competitor) {
        store.locked(() -> {
            store.competitors().remove(competitor);
            store.save(store.competitors());
        });
    }
}
