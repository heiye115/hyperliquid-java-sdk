package io.github.hyperliquid.sdk.model.info;

import tools.jackson.databind.JsonNode;

import java.util.List;

/**
 * One outcome template ({@code outcomeTemplates} endpoint).
 * <p>
 * {@code role} is polymorphic: a string ({@code "question"}) or an object
 * ({@code {"standaloneOutcome": {...}}} / {@code {"questionOutcome": {...}}}),
 * so it is exposed as a {@link JsonNode}.
 * </p>
 */
public class OutcomeTemplate {

    private String id;
    private JsonNode role;
    private String name;
    private String description;
    private List<List<String>> keywords;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public JsonNode getRole() {
        return role;
    }

    public void setRole(JsonNode role) {
        this.role = role;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public List<List<String>> getKeywords() {
        return keywords;
    }

    public void setKeywords(List<List<String>> keywords) {
        this.keywords = keywords;
    }

    @Override
    public String toString() {
        return "OutcomeTemplate{id='" + id + "', role=" + role + ", name='" + name
                + "', description='" + description + "', keywords=" + keywords + '}';
    }
}
