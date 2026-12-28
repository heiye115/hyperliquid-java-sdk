package io.github.hyperliquid.sdk.model.info;

import java.util.List;

/**
 * Specification of an outcome question.
 */
public class QuestionSpec {

    private Integer question;
    private String name;
    private String description;
    private Integer fallbackOutcome;
    private List<Integer> namedOutcomes;
    private List<Integer> settledNamedOutcomes;

    public Integer getQuestion() {
        return question;
    }

    public void setQuestion(Integer question) {
        this.question = question;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getFallbackOutcome() {
        return fallbackOutcome;
    }

    public void setFallbackOutcome(Integer fallbackOutcome) {
        this.fallbackOutcome = fallbackOutcome;
    }

    public List<Integer> getNamedOutcomes() {
        return namedOutcomes;
    }

    public void setNamedOutcomes(List<Integer> namedOutcomes) {
        this.namedOutcomes = namedOutcomes;
    }

    public List<Integer> getSettledNamedOutcomes() {
        return settledNamedOutcomes;
    }

    public void setSettledNamedOutcomes(List<Integer> settledNamedOutcomes) {
        this.settledNamedOutcomes = settledNamedOutcomes;
    }

    @Override
    public String toString() {
        return "QuestionSpec{question=" + question + ", name='" + name + "', description='" + description
                + "', fallbackOutcome=" + fallbackOutcome + ", namedOutcomes=" + namedOutcomes
                + ", settledNamedOutcomes=" + settledNamedOutcomes + '}';
    }
}
