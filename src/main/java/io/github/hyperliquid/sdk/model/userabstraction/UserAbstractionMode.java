package io.github.hyperliquid.sdk.model.userabstraction;

/**
 * User abstraction mode values for {@link io.github.hyperliquid.sdk.apis.Exchange#userSetAbstraction(String, UserAbstractionMode)}
 * and related API payloads. Each constant maps to the string sent in the {@code abstraction} field.
 */
public enum UserAbstractionMode {


    /** Abstraction disabled. */
    DISABLED("disabled", "i"),
    /** Unified account abstraction. */
    UNIFIED_ACCOUNT("unifiedAccount", "u"),
    /** Portfolio margin abstraction. */
    PORTFOLIO_MARGIN("portfolioMargin", "p");

    /**
     * Full value used in direct {@code userSetAbstraction} actions and info responses.
     */
    private final String value;

    /**
     * Short wire value required when the abstraction is embedded in agent actions or
     * multiSig payloads (mirrors the official Python SDK's
     * {@code USER_SET_ABSTRACTION_WIRE_VALUES}).
     */
    private final String wireValue;

    UserAbstractionMode(String value, String wireValue) {
        this.value = value;
        this.wireValue = wireValue;
    }

    /**
     * @return Full value used in signed actions and info responses (e.g. {@code "unifiedAccount"})
     */
    public String getValue() {
        return value;
    }

    /**
     * @return Short wire value used in agent actions and multiSig payloads (e.g. {@code "u"})
     */
    public String getWireValue() {
        return wireValue;
    }

    /**
     * Resolve the enum from a full action value.
     *
     * @param value Full value (e.g. {@code "unifiedAccount"})
     * @return Matching mode, or {@code null} when the value is unknown
     */
    public static UserAbstractionMode fromValue(String value) {
        for (UserAbstractionMode mode : values()) {
            if (mode.value.equals(value)) {
                return mode;
            }
        }
        return null;
    }
}
