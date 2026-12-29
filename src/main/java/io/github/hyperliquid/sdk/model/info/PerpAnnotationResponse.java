package io.github.hyperliquid.sdk.model.info;

import java.util.List;

/**
 * Annotation of a perp market ({@code perpAnnotation} endpoint).
 */
public class PerpAnnotationResponse {

    private String category;
    private String description;
    private String displayName;
    private List<String> keywords;

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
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
        return "PerpAnnotationResponse{category='" + category + "', description='" + description
                + "', displayName='" + displayName + "', keywords=" + keywords + '}';
    }
}
