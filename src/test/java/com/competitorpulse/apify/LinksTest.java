package com.competitorpulse.apify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.competitorpulse.model.Platform;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class LinksTest {

    @ParameterizedTest
    @CsvSource({
            "https://m.facebook.com/Some.Page/?ref=x, https://www.facebook.com/Some.Page",
            "https://www.facebook.com/profile.php?id=123&sk=about, https://www.facebook.com/profile.php?id=123",
            "instagram.com/builder_cz/?igsh=abc, https://www.instagram.com/builder_cz",
            "example.com/news?lang=en#top, https://example.com/news?lang=en",
    })
    void cleansPastedLinks(String pasted, String expected) {
        assertThat(Links.clean(pasted)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "news", "not a link", "https://www.facebook.com/", "https://www.facebook.com/groups/1",
            "https://www.instagram.com/p/DLNsnpUTdVS/"})
    void refusesWhatCannotBeWatched(String pasted) {
        assertThatThrownBy(() -> Links.clean(pasted)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void recognisesThePlatformByHost() {
        assertThat(Links.platform("https://cs-cz.facebook.com/x")).isEqualTo(Platform.FACEBOOK);
        assertThat(Links.platform("https://www.instagram.com/x")).isEqualTo(Platform.INSTAGRAM);
        assertThat(Links.platform("https://notfacebook.com/x")).isEqualTo(Platform.WEBSITE);
    }

    @Test
    void sameKeyForTheSamePage() {
        assertThat(Links.key("https://www.facebook.com/Cern/")).isEqualTo(Links.key("http://facebook.com/cern"));
        assertThat(Links.key("https://a.cz/A")).isNotEqualTo(Links.key("https://a.cz/a"));
    }
}
