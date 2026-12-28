package io.github.hyperliquid.sdk.model.info;

import java.util.List;

/**
 * One outcome deployer entry in {@code outcomeMeta}.
 */
public class OutcomeDeployer {

    private String deployer;
    private String venue;
    private List<Object> subDeployers;

    public String getDeployer() {
        return deployer;
    }

    public void setDeployer(String deployer) {
        this.deployer = deployer;
    }

    public String getVenue() {
        return venue;
    }

    public void setVenue(String venue) {
        this.venue = venue;
    }

    public List<Object> getSubDeployers() {
        return subDeployers;
    }

    public void setSubDeployers(List<Object> subDeployers) {
        this.subDeployers = subDeployers;
    }

    @Override
    public String toString() {
        return "OutcomeDeployer{deployer='" + deployer + "', venue='" + venue
                + "', subDeployers=" + subDeployers + '}';
    }
}
