package com.reconciliation.engine.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CuitValidatorTest {

    @Test
    void acceptsValidArgentineCuitsWithOrWithoutDashes() {
        assertThat(CuitValidator.isValid("30500010912")).isTrue();
        assertThat(CuitValidator.isValid("30-50001091-2")).isTrue();
        assertThat(CuitValidator.isValid(" 30-70948321-4 ")).isTrue();
        assertThat(CuitValidator.isValid("20201234566")).isTrue();
        assertThat(CuitValidator.isValid("27314567892")).isTrue();
        assertThat(CuitValidator.isValid("33693450239")).isTrue();
        assertThat(CuitValidator.normalize("30-50001091-2")).isEqualTo("30500010912");
    }

    @Test
    void rejectsInvalidCheckDigitOrLengthOrNull() {
        assertThat(CuitValidator.isValid("30500010913")).isFalse();
        assertThat(CuitValidator.isValid("3050001091")).isFalse();
        assertThat(CuitValidator.isValid("305000109120")).isFalse();
        assertThat(CuitValidator.isValid("3050001091A")).isFalse();
        assertThat(CuitValidator.isValid(null)).isFalse();
    }
}
