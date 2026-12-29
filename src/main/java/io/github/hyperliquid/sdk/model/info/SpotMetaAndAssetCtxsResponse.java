package io.github.hyperliquid.sdk.model.info;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Typed result for {@code spotMetaAndAssetCtxs} info requests: a tuple {@code [SpotMetaResponse, List<SpotAssetCtx>]}
 * deserialized from a JSON array.
 */
@JsonFormat(shape = JsonFormat.Shape.ARRAY)
public class SpotMetaAndAssetCtxsResponse {
    @JsonProperty(index = 0)
    private SpotMetaResponse spotMeta;

    @JsonProperty(index = 1)
    private List<SpotAssetCtx> assetCtxs;

    public SpotMetaAndAssetCtxsResponse() {
    }

    public SpotMetaAndAssetCtxsResponse(SpotMetaResponse spotMeta, List<SpotAssetCtx> assetCtxs) {
        this.spotMeta = spotMeta;
        this.assetCtxs = assetCtxs;
    }

    public SpotMetaResponse getSpotMeta() {
        return spotMeta;
    }

    public void setSpotMeta(SpotMetaResponse spotMeta) {
        this.spotMeta = spotMeta;
    }

    public List<SpotAssetCtx> getAssetCtxs() {
        return assetCtxs;
    }

    public void setAssetCtxs(List<SpotAssetCtx> assetCtxs) {
        this.assetCtxs = assetCtxs;
    }
}
