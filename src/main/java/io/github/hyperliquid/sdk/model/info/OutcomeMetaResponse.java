package io.github.hyperliquid.sdk.model.info;

import java.util.List;

/**
 * Outcome metadata ({@code outcomeMeta} endpoint).
 */
public class OutcomeMetaResponse {

    private List<OutcomeDeployer> deployers;
    private String feeScale;
    private List<OutcomeSpec> outcomes;
    private List<QuestionSpec> questions;

    public List<OutcomeDeployer> getDeployers() {
        return deployers;
    }

    public void setDeployers(List<OutcomeDeployer> deployers) {
        this.deployers = deployers;
    }

    public String getFeeScale() {
        return feeScale;
    }

    public void setFeeScale(String feeScale) {
        this.feeScale = feeScale;
    }

    public List<OutcomeSpec> getOutcomes() {
        return outcomes;
    }

    public void setOutcomes(List<OutcomeSpec> outcomes) {
        this.outcomes = outcomes;
    }

    public List<QuestionSpec> getQuestions() {
        return questions;
    }

    public void setQuestions(List<QuestionSpec> questions) {
        this.questions = questions;
    }

    @Override
    public String toString() {
        return "OutcomeMetaResponse{deployers=" + deployers + ", feeScale='" + feeScale + "', outcomes=" + outcomes
                + ", questions=" + questions + '}';
    }
}
