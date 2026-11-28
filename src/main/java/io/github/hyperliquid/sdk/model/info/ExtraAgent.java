package io.github.hyperliquid.sdk.model.info;

/**
 * One extra agent entry ({@code extraAgents} endpoint).
 */
public class ExtraAgent {

    /**
     * Agent address.
     */
    private String address;

    /**
     * Agent name.
     */
    private String name;

    /**
     * Unix timestamp (milliseconds) until which the agent is valid.
     */
    private Long validUntil;

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Long getValidUntil() {
        return validUntil;
    }

    public void setValidUntil(Long validUntil) {
        this.validUntil = validUntil;
    }

    @Override
    public String toString() {
        return "ExtraAgent{address='" + address + "', name='" + name + "', validUntil=" + validUntil + '}';
    }
}
