package com.careerradar.domain.model.vo;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DomainEnumsTest {

    @Test
    void shouldExposeExpectedMarketLanguagesAndFlags() {
        assertThat(JobMarket.NATIONAL_BR.isNational()).isTrue();
        assertThat(JobMarket.NATIONAL_BR.isInternational()).isFalse();
        assertThat(JobMarket.NATIONAL_BR.defaultLanguage()).isEqualTo("pt-BR");

        assertThat(JobMarket.INTERNATIONAL.isInternational()).isTrue();
        assertThat(JobMarket.INTERNATIONAL.isNational()).isFalse();
        assertThat(JobMarket.INTERNATIONAL.defaultLanguage()).isEqualTo("en");
    }

    @Test
    void shouldContainAllRequiredContractTypesAndWorkModels() {
        assertThat(ContractType.values()).containsExactlyInAnyOrder(
                ContractType.CLT,
                ContractType.PJ,
                ContractType.CONTRACTOR_B2B,
                ContractType.EOR,
                ContractType.VISA_SPONSORSHIP,
                ContractType.UNKNOWN
        );

        assertThat(WorkModel.values()).containsExactlyInAnyOrder(
                WorkModel.REMOTE,
                WorkModel.HYBRID,
                WorkModel.ONSITE
        );
    }

    @Test
    void shouldEvaluateEnglishRequirementSatisfactionProperly() {
        assertThat(EnglishRequirement.NONE_PT_BR.isSatisfiedBy(EnglishRequirement.NONE_PT_BR)).isTrue();
        assertThat(EnglishRequirement.UNSPECIFIED.isSatisfiedBy(EnglishRequirement.NONE_PT_BR)).isTrue();
        assertThat(EnglishRequirement.B2.isSatisfiedBy(EnglishRequirement.B2)).isTrue();
        assertThat(EnglishRequirement.B2.isSatisfiedBy(EnglishRequirement.C1_FLUENT)).isTrue();
        assertThat(EnglishRequirement.B2.isSatisfiedBy(EnglishRequirement.B1)).isFalse();
        assertThat(EnglishRequirement.C1_FLUENT.isSatisfiedBy(EnglishRequirement.B2)).isFalse();
        assertThat(EnglishRequirement.TECHNICAL_READING.isSatisfiedBy(null)).isFalse();
    }
}
