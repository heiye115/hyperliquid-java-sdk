package io.github.hyperliquid.sdk.model.info;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * One {@code [coin, category]} tuple ({@code perpCategories} endpoint).
 */
@JsonFormat(shape = JsonFormat.Shape.ARRAY)
public class PerpCategory {

    @JsonProperty(index = 0)
    private String coin;

    @JsonProperty(index = 1)
    private String category;

    public String getCoin() {
        return coin;
    }

    public void setCoin(String coin) {
        this.coin = coin;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    @Override
    public String toString() {
        return "PerpCategory{coin='" + coin + "', category='" + category + "'}";
    }
}
