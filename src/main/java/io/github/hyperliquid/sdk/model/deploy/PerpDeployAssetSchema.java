package io.github.hyperliquid.sdk.model.deploy;

/**
 * Optional schema attached to a perp-asset deployment.
 *
 * @param fullName       human-readable asset name
 * @param collateralToken collateral token index, or null
 * @param oracleUpdater  oracle updater address, or null
 */
public record PerpDeployAssetSchema(String fullName, Integer collateralToken, String oracleUpdater) {
}
