package io.github.hyperliquid.sdk.model.info;

/**
 * Role and account type information of a user ({@code userRole} endpoint).
 */
public class UserRoleResponse {

    /**
     * Role name.
     */
    private String role;

    /**
     * Role-specific data.
     */
    private UserRoleData data;

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public UserRoleData getData() {
        return data;
    }

    public void setData(UserRoleData data) {
        this.data = data;
    }

    @Override
    public String toString() {
        return "SERROLERESPONSE{role='" + role + "', data=" + data + '}';
    }

    /**
     * Role data (e.g. sub-account relationship).
     */
    public static class UserRoleData {

        /**
         * User address.
         */
        private String user;

        /**
         * Master account address (for sub-accounts).
         */
        private String master;

        public String getUser() {
            return user;
        }

        public void setUser(String user) {
            this.user = user;
        }

        public String getMaster() {
            return master;
        }

        public void setMaster(String master) {
            this.master = master;
        }

        @Override
        public String toString() {
            return "UserRoleData{user='" + user + "', master='" + master + "'}";
        }
    }
}
