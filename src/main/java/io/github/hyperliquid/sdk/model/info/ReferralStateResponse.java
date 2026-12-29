package io.github.hyperliquid.sdk.model.info;

/**
 * Referral state of a user ({@code referral} endpoint).
 */
public class ReferralStateResponse {

    /**
     * Who referred this user.
     */
    private ReferredBy referredBy;

    /**
     * Cumulative referral volume (string).
     */
    private String cumVlm;

    /**
     * Unclaimed referral rewards (string).
     */
    private String unclaimedRewards;

    /**
     * Claimed referral rewards (string).
     */
    private String claimedRewards;

    /**
     * Builder rewards (string).
     */
    private String builderRewards;

    /**
     * Referrer state details (structure varies by state).
     */
    private Object referrerState;

    public ReferredBy getReferredBy() {
        return referredBy;
    }

    public void setReferredBy(ReferredBy referredBy) {
        this.referredBy = referredBy;
    }

    public String getCumVlm() {
        return cumVlm;
    }

    public void setCumVlm(String cumVlm) {
        this.cumVlm = cumVlm;
    }

    public String getUnclaimedRewards() {
        return unclaimedRewards;
    }

    public void setUnclaimedRewards(String unclaimedRewards) {
        this.unclaimedRewards = unclaimedRewards;
    }

    public String getClaimedRewards() {
        return claimedRewards;
    }

    public void setClaimedRewards(String claimedRewards) {
        this.claimedRewards = claimedRewards;
    }

    public String getBuilderRewards() {
        return builderRewards;
    }

    public void setBuilderRewards(String builderRewards) {
        this.builderRewards = builderRewards;
    }

    public Object getReferrerState() {
        return referrerState;
    }

    public void setReferrerState(Object referrerState) {
        this.referrerState = referrerState;
    }

    @Override
    public String toString() {
        return "ReferralStateResponse{referredBy=" + referredBy + ", cumVlm='" + cumVlm
                + "', unclaimedRewards='" + unclaimedRewards + "', claimedRewards='" + claimedRewards
                + "', builderRewards='" + builderRewards + "', referrerState=" + referrerState + '}';
    }

    /**
     * Referrer information.
     */
    public static class ReferredBy {

        /**
         * Referrer address.
         */
        private String referrer;

        /**
         * Referral code.
         */
        private String code;

        public String getReferrer() {
            return referrer;
        }

        public void setReferrer(String referrer) {
            this.referrer = referrer;
        }

        public String getCode() {
            return code;
        }

        public void setCode(String code) {
            this.code = code;
        }

        @Override
        public String toString() {
            return "ReferredBy{referrer='" + referrer + "', code='" + code + "'}";
        }
    }
}
