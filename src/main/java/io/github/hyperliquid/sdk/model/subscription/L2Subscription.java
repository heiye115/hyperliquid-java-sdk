package io.github.hyperliquid.sdk.model.subscription;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * L2 order book subscription with incremental diffs.
 * <p>
 * The first message is a {@code WsBook} snapshot under {@code data.s}. Subsequent
 * messages are either an uncompressed {@code WsL2Diff} under {@code data.u} or a
 * base64-encoded raw-DEFLATE diff under {@code data.c}.
 * </p>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class L2Subscription extends Subscription {

    @JsonProperty("type")
    private final String type = "l2";

    @JsonProperty("c")
    private String coin;

    @JsonProperty("s")
    private Integer nSigFigs;

    @JsonProperty("m")
    private Integer mantissa;

    public L2Subscription(String coin) {
        this.coin = coin;
    }

    public L2Subscription(String coin, Integer nSigFigs, Integer mantissa) {
        this.coin = coin;
        this.nSigFigs = nSigFigs;
        this.mantissa = mantissa;
    }

    public static L2Subscription of(String coin) {
        return new L2Subscription(coin);
    }

    public static L2Subscription of(String coin, Integer nSigFigs, Integer mantissa) {
        return new L2Subscription(coin, nSigFigs, mantissa);
    }

    public String getCoin() {
        return coin;
    }

    public void setCoin(String coin) {
        this.coin = coin;
    }

    public Integer getNSigFigs() {
        return nSigFigs;
    }

    public void setNSigFigs(Integer nSigFigs) {
        this.nSigFigs = nSigFigs;
    }

    public Integer getMantissa() {
        return mantissa;
    }

    public void setMantissa(Integer mantissa) {
        this.mantissa = mantissa;
    }

    @Override
    public String getType() {
        return type;
    }

    @Override
    public String toIdentifier() {
        return type + ":" + (coin == null ? "" : coin.toLowerCase());
    }
}
