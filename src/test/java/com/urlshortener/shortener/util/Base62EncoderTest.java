package com.urlshortener.shortener.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class Base62EncoderTest {

    @ParameterizedTest
    @CsvSource({
        "1,  1",
        "62, 10",
        "63, 11",
        "3844, 100"
    })
    void encode_knownValues(long input, String expected) {
        assertThat(Base62Encoder.encode(input)).isEqualTo(expected.trim());
    }

    @Test
    void encode_largeValue_producesShortString() {
        String code = Base62Encoder.encode(123456789L);
        assertThat(code).isNotBlank().hasSizeLessThanOrEqualTo(10);
    }

    @Test
    void encode_zero_throwsException() {
        assertThatThrownBy(() -> Base62Encoder.encode(0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positive");
    }

    @Test
    void encode_negative_throwsException() {
        assertThatThrownBy(() -> Base62Encoder.encode(-5))
                .isInstanceOf(IllegalArgumentException.class);
    }
}