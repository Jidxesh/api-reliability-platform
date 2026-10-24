package dev.jidnesh.arp.monitoring;

import dev.jidnesh.arp.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StatusMatcherTest {

    @Test
    void exactCode() {
        var m = StatusMatcher.parse("200");
        assertThat(m.matches(200)).isTrue();
        assertThat(m.matches(201)).isFalse();
    }

    @Test
    void classAndRangeAndListNormalised() {
        var m = StatusMatcher.parse(" 2XX , 301-302,404 ");
        assertThat(m.spec()).isEqualTo("2xx,301-302,404");
        assertThat(m.matches(204)).isTrue();
        assertThat(m.matches(302)).isTrue();
        assertThat(m.matches(303)).isFalse();
        assertThat(m.matches(404)).isTrue();
        assertThat(m.matches(500)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " , ", "abc", "99", "600", "6xx", "2x", "300-200", "200-", "20O"})
    void rejectsInvalidSpecs(String spec) {
        assertThatThrownBy(() -> StatusMatcher.parse(spec)).isInstanceOf(BadRequestException.class);
    }
}
