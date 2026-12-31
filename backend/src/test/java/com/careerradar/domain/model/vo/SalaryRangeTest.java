package com.careerradar.domain.model.vo;

import com.careerradar.domain.exception.InvalidDomainValueException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SalaryRangeTest {

    @Test
    void shouldCreateValidSalaryRangeAndNormalizeScaleToTwoDecimals() {
        SalaryRange range = SalaryRange.of(
                new BigDecimal("12000"),
                new BigDecimal("16500.5"),
                Currency.BRL
        );

        assertThat(range.min()).isEqualByComparingTo("12000.00");
        assertThat(range.min().scale()).isEqualTo(2);
        assertThat(range.max()).isEqualByComparingTo("16500.50");
        assertThat(range.max().scale()).isEqualTo(2);
        assertThat(range.currency()).isEqualTo(Currency.BRL);
    }

    @Test
    void shouldAllowEqualMinAndMaxSalary() {
        SalaryRange fixed = SalaryRange.of(
                new BigDecimal("5000.00"),
                new BigDecimal("5000.00"),
                Currency.USD
        );

        assertThat(fixed.min()).isEqualByComparingTo("5000.00");
        assertThat(fixed.max()).isEqualByComparingTo("5000.00");
    }

    @Test
    void shouldAllowSingleSidedMinimumOrMaximumSalary() {
        SalaryRange minOnly = SalaryRange.ofMinimum(new BigDecimal("4500"), Currency.EUR);
        SalaryRange maxOnly = SalaryRange.ofMaximum(new BigDecimal("8000"), Currency.USD);

        assertThat(minOnly.min()).isEqualByComparingTo("4500.00");
        assertThat(minOnly.max()).isNull();
        assertThat(maxOnly.min()).isNull();
        assertThat(maxOnly.max()).isEqualByComparingTo("8000.00");
    }

    @Test
    void shouldRejectWhenMinIsGreaterThanMax() {
        assertThatThrownBy(() -> SalaryRange.of(
                new BigDecimal("20000.00"),
                new BigDecimal("15000.00"),
                Currency.BRL
        ))
                .isInstanceOf(InvalidDomainValueException.class)
                .hasMessageContaining("cannot be greater than maximum");
    }

    @Test
    void shouldRejectNegativeSalaryBounds() {
        assertThatThrownBy(() -> SalaryRange.of(new BigDecimal("-1.00"), new BigDecimal("5000.00"), Currency.USD))
                .isInstanceOf(InvalidDomainValueException.class);
        assertThatThrownBy(() -> SalaryRange.ofMaximum(new BigDecimal("-100.00"), Currency.BRL))
                .isInstanceOf(InvalidDomainValueException.class);
    }

    @Test
    void shouldRejectWhenBothBoundsAreNullOrCurrencyIsNull() {
        assertThatThrownBy(() -> new SalaryRange(null, null, Currency.BRL))
                .isInstanceOf(InvalidDomainValueException.class);
        assertThatThrownBy(() -> new SalaryRange(new BigDecimal("5000"), new BigDecimal("7000"), null))
                .isInstanceOf(InvalidDomainValueException.class);
    }

    @Test
    void shouldEvaluateMeetsMinimumCorrectly() {
        SalaryRange range = SalaryRange.of(new BigDecimal("4000"), new BigDecimal("6000"), Currency.USD);

        assertThat(range.meetsMinimum(new BigDecimal("5500"))).isTrue();
        assertThat(range.meetsMinimum(new BigDecimal("6000"))).isTrue();
        assertThat(range.meetsMinimum(new BigDecimal("6001"))).isFalse();
        assertThat(range.meetsMinimum(null)).isTrue();
    }

    @Test
    void shouldResolveSupportedCurrenciesAndRejectUnsupported() {
        assertThat(Currency.fromCode("brl")).isEqualTo(Currency.BRL);
        assertThat(Currency.fromCode(" USD ")).isEqualTo(Currency.USD);
        assertThat(Currency.fromCode("EUR").toJavaCurrency().getCurrencyCode()).isEqualTo("EUR");

        assertThatThrownBy(() -> Currency.fromCode("GBP"))
                .isInstanceOf(InvalidDomainValueException.class);
        assertThatThrownBy(() -> Currency.fromCode("  "))
                .isInstanceOf(InvalidDomainValueException.class);
    }
}
