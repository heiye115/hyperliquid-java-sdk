package io.github.hyperliquid.sdk.model.info;

import java.util.List;

/**
 * Vault details including followers and configuration
 * ({@code vaultDetails} endpoint).
 */
public class VaultDetailsResponse {

    /**
     * Vault name.
     */
    private String name;

    /**
     * Vault address.
     */
    private String vaultAddress;

    /**
     * Vault leader address.
     */
    private String leader;

    /**
     * Vault description.
     */
    private String description;

    /**
     * Portfolio details (structure varies).
     */
    private Object portfolio;

    /**
     * Annual percentage rate.
     */
    private Double apr;

    /**
     * Leader's fraction of the vault.
     */
    private Double leaderFraction;

    /**
     * Leader commission rate.
     */
    private Double leaderCommission;

    /**
     * Vault followers.
     */
    private List<VaultFollower> followers;

    /**
     * Follower state of the queried user.
     */
    private VaultFollower followerState;

    /**
     * Maximum distributable amount.
     */
    private Double maxDistributable;

    /**
     * Maximum withdrawable amount.
     */
    private Double maxWithdrawable;

    /**
     * Whether the vault is closed.
     */
    private Boolean isClosed;

    /**
     * Whether deposits are allowed.
     */
    private Boolean allowDeposits;

    /**
     * Whether the vault always closes on withdraw.
     */
    private Boolean alwaysCloseOnWithdraw;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getVaultAddress() {
        return vaultAddress;
    }

    public void setVaultAddress(String vaultAddress) {
        this.vaultAddress = vaultAddress;
    }

    public String getLeader() {
        return leader;
    }

    public void setLeader(String leader) {
        this.leader = leader;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Object getPortfolio() {
        return portfolio;
    }

    public void setPortfolio(Object portfolio) {
        this.portfolio = portfolio;
    }

    public Double getApr() {
        return apr;
    }

    public void setApr(Double apr) {
        this.apr = apr;
    }

    public Double getLeaderFraction() {
        return leaderFraction;
    }

    public void setLeaderFraction(Double leaderFraction) {
        this.leaderFraction = leaderFraction;
    }

    public Double getLeaderCommission() {
        return leaderCommission;
    }

    public void setLeaderCommission(Double leaderCommission) {
        this.leaderCommission = leaderCommission;
    }

    public List<VaultFollower> getFollowers() {
        return followers;
    }

    public void setFollowers(List<VaultFollower> followers) {
        this.followers = followers;
    }

    public VaultFollower getFollowerState() {
        return followerState;
    }

    public void setFollowerState(VaultFollower followerState) {
        this.followerState = followerState;
    }

    public Double getMaxDistributable() {
        return maxDistributable;
    }

    public void setMaxDistributable(Double maxDistributable) {
        this.maxDistributable = maxDistributable;
    }

    public Double getMaxWithdrawable() {
        return maxWithdrawable;
    }

    public void setMaxWithdrawable(Double maxWithdrawable) {
        this.maxWithdrawable = maxWithdrawable;
    }

    public Boolean getIsClosed() {
        return isClosed;
    }

    public void setIsClosed(Boolean isClosed) {
        this.isClosed = isClosed;
    }

    public Boolean getAllowDeposits() {
        return allowDeposits;
    }

    public void setAllowDeposits(Boolean allowDeposits) {
        this.allowDeposits = allowDeposits;
    }

    public Boolean getAlwaysCloseOnWithdraw() {
        return alwaysCloseOnWithdraw;
    }

    public void setAlwaysCloseOnWithdraw(Boolean alwaysCloseOnWithdraw) {
        this.alwaysCloseOnWithdraw = alwaysCloseOnWithdraw;
    }

    @Override
    public String toString() {
        return "VaultDetailsResponse{name='" + name + "', vaultAddress='" + vaultAddress + "', leader='" + leader
                + "', description='" + description + "', portfolio=" + portfolio + ", apr=" + apr
                + ", leaderFraction=" + leaderFraction + ", leaderCommission=" + leaderCommission
                + ", followers=" + followers + ", followerState=" + followerState
                + ", maxDistributable=" + maxDistributable + ", maxWithdrawable=" + maxWithdrawable
                + ", isClosed=" + isClosed + ", allowDeposits=" + allowDeposits
                + ", alwaysCloseOnWithdraw=" + alwaysCloseOnWithdraw + '}';
    }

    /**
     * One vault follower entry.
     */
    public static class VaultFollower {

        /**
         * Follower address.
         */
        private String user;

        /**
         * Follower's vault equity (string).
         */
        private String vaultEquity;

        /**
         * Profit and loss (string).
         */
        private String pnl;

        /**
         * All-time profit and loss (string).
         */
        private String allTimePnl;

        /**
         * Days following the vault.
         */
        private Integer daysFollowing;

        /**
         * Unix timestamp (milliseconds) of vault entry.
         */
        private Long vaultEntryTime;

        /**
         * Unix timestamp (milliseconds) until which funds are locked.
         */
        private Long lockupUntil;

        public String getUser() {
            return user;
        }

        public void setUser(String user) {
            this.user = user;
        }

        public String getVaultEquity() {
            return vaultEquity;
        }

        public void setVaultEquity(String vaultEquity) {
            this.vaultEquity = vaultEquity;
        }

        public String getPnl() {
            return pnl;
        }

        public void setPnl(String pnl) {
            this.pnl = pnl;
        }

        public String getAllTimePnl() {
            return allTimePnl;
        }

        public void setAllTimePnl(String allTimePnl) {
            this.allTimePnl = allTimePnl;
        }

        public Integer getDaysFollowing() {
            return daysFollowing;
        }

        public void setDaysFollowing(Integer daysFollowing) {
            this.daysFollowing = daysFollowing;
        }

        public Long getVaultEntryTime() {
            return vaultEntryTime;
        }

        public void setVaultEntryTime(Long vaultEntryTime) {
            this.vaultEntryTime = vaultEntryTime;
        }

        public Long getLockupUntil() {
            return lockupUntil;
        }

        public void setLockupUntil(Long lockupUntil) {
            this.lockupUntil = lockupUntil;
        }

        @Override
        public String toString() {
            return "VaultFollower{user='" + user + "', vaultEquity='" + vaultEquity + "', pnl='" + pnl
                    + "', allTimePnl='" + allTimePnl + "', daysFollowing=" + daysFollowing
                    + ", vaultEntryTime=" + vaultEntryTime + ", lockupUntil=" + lockupUntil + '}';
        }
    }
}
