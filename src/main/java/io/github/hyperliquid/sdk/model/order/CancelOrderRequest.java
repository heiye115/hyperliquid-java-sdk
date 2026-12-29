package io.github.hyperliquid.sdk.model.order;

/**
 * Identifies an open order to cancel by coin symbol and exchange order id (OID).
 * <p>
 * Used with {@link io.github.hyperliquid.sdk.apis.Exchange#cancelOrders(java.util.List)}.
 * </p>
 */
public class CancelOrderRequest {

    /**
     * Asset symbol or numeric asset id string as accepted by {@link io.github.hyperliquid.sdk.apis.Info#nameToAsset(String)}.
     */
    private String coin;

    /**
     * Server-assigned order id to cancel.
     */
    private Long oid;

    /** Default constructor for deserialization. */
    public CancelOrderRequest() {
    }

    /**
     * @param coin Symbol or asset id string
     * @param oid  PlaceOrderResponse id (OID)
     */
    public CancelOrderRequest(String coin, Long oid) {
        this.coin = coin;
        this.oid = oid;
    }

    /**
     * @param coin Symbol or asset id string
     * @param oid  PlaceOrderResponse id (OID)
     * @return New cancel request
     */
    public static CancelOrderRequest of(String coin, Long oid) {
        return new CancelOrderRequest(coin, oid);
    }

    public String getCoin() {
        return coin;
    }

    public void setCoin(String coin) {
        this.coin = coin;
    }

    public Long getOid() {
        return oid;
    }

    public void setOid(Long oid) {
        this.oid = oid;
    }


}
