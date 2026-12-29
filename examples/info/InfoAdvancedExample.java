package io.github.hyperliquid.sdk.examples.info;

import io.github.hyperliquid.sdk.HyperliquidClient;
import io.github.hyperliquid.sdk.apis.Info;
import io.github.hyperliquid.sdk.model.info.SpotMetaAndAssetCtxsResponse;

public class InfoAdvancedExample {
    public static void main(String[] args) {
        String user = System.getenv("USER_ADDRESS");
        if (user == null) {
            throw new IllegalStateException("Set USER_ADDRESS");
        }

        HyperliquidClient client = HyperliquidClient.builder().testNetUrl().build();
        Info info = client.getInfo();

        SpotMetaAndAssetCtxsResponse spotMetaAndAssetCtxs = info.querySpotMetaAndAssetCtxs();
        System.out.println(spotMetaAndAssetCtxs.getSpotMeta().getUniverse().size());
        System.out.println(info.queryFundingHistory("ETH", System.currentTimeMillis() - 3_600_000L, (Long) null));
        System.out.println(info.queryUserNonFundingLedgerUpdates(user, System.currentTimeMillis() - 3_600_000L, (Long) null));
        System.out.println(info.queryHistoricalOrders(user));
        System.out.println(info.queryUserTwapSliceFills(user));
        System.out.println(info.querySpotDeployState(user));
    }
}
