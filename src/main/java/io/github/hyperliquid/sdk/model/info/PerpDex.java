package io.github.hyperliquid.sdk.model.info;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Perp DEX descriptor ({@code perpDexs} endpoint).
 * <p>
 * Unknown/extension fields are preserved so the model stays compatible with
 * future response structures.
 * </p>
 */
public class PerpDex {

    /**
     * Dex name.
     */
    private String name;

    /**
     * Other unknown/extension fields.
     */
    private Map<String, Object> extensions = new LinkedHashMap<>();

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    /**
     * @return Extension fields
     */
    @JsonAnyGetter
    public Map<String, Object> getExtensions() {
        return extensions;
    }

    /**
     * Capture an unknown field into the extensions map.
     *
     * @param key   Field name
     * @param value Field value
     */
    @JsonAnySetter
    public void setExtension(String key, Object value) {
        if (this.extensions == null) {
            this.extensions = new LinkedHashMap<>();
        }
        this.extensions.put(key, value);
    }

    @Override
    public String toString() {
        return "PerpDex{name='" + name + "', extensions=" + extensions + '}';
    }
}
