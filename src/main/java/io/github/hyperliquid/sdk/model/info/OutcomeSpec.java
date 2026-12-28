package io.github.hyperliquid.sdk.model.info;

import java.util.List;

/**
 * Specification of an outcome market.
 */
public class OutcomeSpec {

    private Integer outcome;
    private String name;
    private String description;
    private List<OutcomeSideSpec> sideSpecs;
    private String quoteToken;
    private String venue;

    public Integer getOutcome() {
        return outcome;
    }

    public void setOutcome(Integer outcome) {
        this.outcome = outcome;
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

    public List<OutcomeSideSpec> getSideSpecs() {
        return sideSpecs;
    }

    public void setSideSpecs(List<OutcomeSideSpec> sideSpecs) {
        this.sideSpecs = sideSpecs;
    }

    public String getQuoteToken() {
        return quoteToken;
    }

    public void setQuoteToken(String quoteToken) {
        this.quoteToken = quoteToken;
    }

    public String getVenue() {
        return venue;
    }

    public void setVenue(String venue) {
        this.venue = venue;
    }

    @Override
    public String toString() {
        return "OutcomeSpec{outcome=" + outcome + ", name='" + name + "', description='" + description
                + "', sideSpecs=" + sideSpecs + ", quoteToken='" + quoteToken + "', venue='" + venue + "'}";
    }
}
