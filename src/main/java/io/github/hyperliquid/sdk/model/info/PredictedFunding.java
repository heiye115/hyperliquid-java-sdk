package io.github.hyperliquid.sdk.model.info;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * One {@code [coin, venueRates]} tuple ({@code predictedFundings} endpoint).
 */
@JsonFormat(shape = JsonFormat.Shape.ARRAY)
public class PredictedFunding {

    @JsonProperty(index = 0)
    private String coin;

    @JsonProperty(index = 1)
    private List<VenueRate> venues;

    public String getCoin() {
        return coin;
    }

    public void setCoin(String coin) {
        this.coin = coin;
    }

    public List<VenueRate> getVenues() {
        return venues;
    }

    public void setVenues(List<VenueRate> venues) {
        this.venues = venues;
    }

    @Override
    public String toString() {
        return "PredictedFunding{coin='" + coin + "', venues=" + venues + '}';
    }

    /**
     * One {@code [venue, rate]} tuple.
     */
    @JsonFormat(shape = JsonFormat.Shape.ARRAY)
    public static class VenueRate {
        @JsonProperty(index = 0)
        private String venue;
        @JsonProperty(index = 1)
        private Rate rate;

        public String getVenue() {
            return venue;
        }

        public void setVenue(String venue) {
            this.venue = venue;
        }

        public Rate getRate() {
            return rate;
        }

        public void setRate(Rate rate) {
            this.rate = rate;
        }

        @Override
        public String toString() {
            return "VenueRate{venue='" + venue + "', rate=" + rate + '}';
        }
    }

    /**
     * Predicted funding rate of one venue.
     */
    public static class Rate {
        private String fundingRate;
        private Long nextFundingTime;
        private Integer fundingIntervalHours;

        public String getFundingRate() {
            return fundingRate;
        }

        public void setFundingRate(String fundingRate) {
            this.fundingRate = fundingRate;
        }

        public Long getNextFundingTime() {
            return nextFundingTime;
        }

        public void setNextFundingTime(Long nextFundingTime) {
            this.nextFundingTime = nextFundingTime;
        }

        public Integer getFundingIntervalHours() {
            return fundingIntervalHours;
        }

        public void setFundingIntervalHours(Integer fundingIntervalHours) {
            this.fundingIntervalHours = fundingIntervalHours;
        }

        @Override
        public String toString() {
            return "Rate{fundingRate='" + fundingRate + "', nextFundingTime=" + nextFundingTime
                    + ", fundingIntervalHours=" + fundingIntervalHours + '}';
        }
    }
}
