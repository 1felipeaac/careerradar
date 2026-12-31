package com.careerradar.domain.model.vo;

public enum EnglishRequirement {
    NONE_PT_BR(0),
    UNSPECIFIED(0),
    TECHNICAL_READING(1),
    B1(2),
    B2(3),
    C1_FLUENT(4);

    private final int proficiencyRank;

    EnglishRequirement(int proficiencyRank) {
        this.proficiencyRank = proficiencyRank;
    }

    public int proficiencyRank() {
        return proficiencyRank;
    }

    public boolean isSatisfiedBy(EnglishRequirement candidateLevel) {
        if (this == NONE_PT_BR || this == UNSPECIFIED) {
            return true;
        }
        return candidateLevel != null && candidateLevel.proficiencyRank >= this.proficiencyRank;
    }
}
