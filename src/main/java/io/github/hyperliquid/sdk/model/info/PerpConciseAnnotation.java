package io.github.hyperliquid.sdk.model.info;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * One {@code [coin, annotation]} tuple ({@code perpConciseAnnotations} endpoint).
 */
@JsonFormat(shape = JsonFormat.Shape.ARRAY)
public class PerpConciseAnnotation {

    @JsonProperty(index = 0)
    private String coin;

    @JsonProperty(index = 1)
    private Annotation annotation;

    public String getCoin() {
        return coin;
    }

    public void setCoin(String coin) {
        this.coin = coin;
    }

    public Annotation getAnnotation() {
        return annotation;
    }

    public void setAnnotation(Annotation annotation) {
        this.annotation = annotation;
    }

    @Override
    public String toString() {
        return "PerpConciseAnnotation{coin='" + coin + "', annotation=" + annotation + '}';
    }

    /**
     * Concise annotation payload.
     */
    public static class Annotation {
        private String category;
        private String displayName;
        private List<String> keywords;

        public String getCategory() {
            return category;
        }

        public void setCategory(String category) {
            this.category = category;
        }

        public String getDisplayName() {
            return displayName;
        }

        public void setDisplayName(String displayName) {
            this.displayName = displayName;
        }

        public List<String> getKeywords() {
            return keywords;
        }

        public void setKeywords(List<String> keywords) {
            this.keywords = keywords;
        }

        @Override
        public String toString() {
            return "Annotation{category='" + category + "', displayName='" + displayName
                    + "', keywords=" + keywords + '}';
        }
    }
}
