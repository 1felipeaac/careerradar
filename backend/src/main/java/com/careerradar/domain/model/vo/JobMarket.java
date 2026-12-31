package com.careerradar.domain.model.vo;

public enum JobMarket {
    NATIONAL_BR("pt-BR"),
    INTERNATIONAL("en");

    private final String defaultLanguage;

    JobMarket(String defaultLanguage) {
        this.defaultLanguage = defaultLanguage;
    }

    public boolean isNational() {
        return this == NATIONAL_BR;
    }

    public boolean isInternational() {
        return this == INTERNATIONAL;
    }

    public String defaultLanguage() {
        return defaultLanguage;
    }
}
