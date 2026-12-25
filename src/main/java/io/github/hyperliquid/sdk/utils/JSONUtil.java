package io.github.hyperliquid.sdk.utils;

import tools.jackson.core.JsonParser;
import tools.jackson.core.TreeNode;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.*;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.type.MapType;
import tools.jackson.databind.type.TypeFactory;

import java.io.IOException;
import java.util.List;

/**
 * Shared JSON utility methods backed by a single JsonMapper instance.
 */
public class JSONUtil {

    private static volatile JsonMapper mapper = createSharedMapper();


    /**
     * Build and configure shared JsonMapper.
     */
    private static JsonMapper createSharedMapper() {
        // builderWithJackson2Defaults() keeps Jackson 2.x defaults (e.g.
        // FAIL_ON_NULL_FOR_PRIMITIVES and FAIL_ON_TRAILING_TOKENS off), then the
        // flags below preserve this project's explicit 2.x settings.
        return JsonMapper.builderWithJackson2Defaults()
                // Ignore unknown JSON fields during deserialization.
                // This prevents failures when external APIs (e.g. exchanges) add new fields.
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

                // When an unknown enum value is encountered, deserialize it as null
                // instead of throwing an exception.
                // This is critical for forward compatibility with evolving API enums.
                .configure(EnumFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL, true)

                // Deserialize floating-point numbers as BigDecimal instead of Double.
                // This avoids precision loss for prices, sizes, and financial calculations.
                .configure(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS, true)

                // 3.x serializes date/time values as ISO-8601 strings by default
                // (the 2.x WRITE_DATES_AS_TIMESTAMPS switch no longer exists).
                .build();
    }


    /**
     * Register custom modules (e.g., SimpleModule with custom serializers).
     * This method is thread-safe and should be registered uniformly at application startup.
     *
     * @param module Jackson module
     */
    public static synchronized void registerModule(JacksonModule module) {
        if (module != null) {
            mapper = mapper.rebuild().addModule(module).build();
        }
    }

    /**
     * Type factory of the shared mapper, for constructing generic types such as
     * {@code Map<String, String>} (Jackson 3 removed {@code TypeFactory.defaultInstance()}).
     *
     * @return Shared TypeFactory
     */
    public static TypeFactory typeFactory() {
        return mapper.getTypeFactory();
    }

    /**
     * Parses a JSON string into a JsonNode tree.
     *
     * @param resp JSON string
     * @return Parsed JsonNode
     */
    public static JsonNode readTree(String resp) {
        return mapper.readTree(resp);
    }

    /**
     * Serializes an object to a JSON string.
     *
     * @param payload Object to serialize
     * @return JSON string
     */
    public static String writeValueAsString(Object payload) {
        return mapper.writeValueAsString(payload);
    }


    /**
     * Converts a TreeNode into a typed object.
     *
     * @param var1 Source tree node
     * @param var2 Target type
     * @param <T>  Target generic type
     * @return Converted object
     */
    public static <T> T treeToValue(TreeNode var1, Class<T> var2) {
        return mapper.treeToValue(var1, var2);
    }

    /**
     * Converts an object into a typed object.
     *
     * @param fromValue   Source value
     * @param toValueType Target type
     * @param <T>         Target generic type
     * @return Converted object
     */
    public static <T> T treeToValue(Object fromValue, Class<T> toValueType) {
        return mapper.convertValue(fromValue, toValueType);
    }

    /**
     * Converts a JsonNode using a Jackson MapType definition.
     *
     * @param node    Source node
     * @param mapType Target map type
     * @param <T>     Target generic type
     * @return Converted object
     */
    public static <T> T convertValue(JsonNode node, MapType mapType) {
        return mapper.convertValue(node, mapType);
    }

    /**
     * Converts an object using a TypeReference.
     *
     * @param fromValue      Source value
     * @param toValueTypeRef Target type reference
     * @param <T>            Target generic type
     * @return Converted object
     * @throws IllegalArgumentException If conversion fails
     */
    public static <T> T convertValue(Object fromValue, TypeReference<T> toValueTypeRef) throws IllegalArgumentException {
        return mapper.convertValue(fromValue, toValueTypeRef);
    }

    /**
     * Converts an object using a JavaType.
     *
     * @param fromValue   Source value
     * @param toValueType Target JavaType
     * @param <T>         Target generic type
     * @return Converted object
     * @throws IllegalArgumentException If conversion fails
     */
    public static <T> T convertValue(Object fromValue, JavaType toValueType) throws IllegalArgumentException {
        return mapper.convertValue(fromValue, toValueType);
    }

    /**
     * Converts an object using a target class.
     *
     * @param fromValue   Source value
     * @param toValueType Target class
     * @param <T>         Target generic type
     * @return Converted object
     * @throws IllegalArgumentException If conversion fails
     */
    public static <T> T convertValue(Object fromValue, Class<T> toValueType) throws IllegalArgumentException {
        return mapper.convertValue(fromValue, toValueType);
    }


    /**
     * Serializes an object to JSON bytes.
     *
     * @param action Object to serialize
     * @return JSON bytes
     */
    public static byte[] writeValueAsBytes(Object action) {
        return mapper.writeValueAsBytes(action);
    }

    /**
     * Deserializes JSON content from a parser.
     *
     * @param var1 Parser source
     * @param var2 Target type
     * @param <T>  Target generic type
     * @return Deserialized object
     * @throws IOException If deserialization fails
     */
    public static <T> T readValue(JsonParser var1, Class<T> var2) throws IOException {
        return mapper.readValue(var1, var2);
    }

    /**
     * Deserializes a JSON string into a typed object.
     *
     * @param content   JSON string
     * @param valueType Target type
     * @param <T>       Target generic type
     * @return Deserialized object
     */
    public static <T> T readValue(String content, Class<T> valueType) {
        return mapper.readValue(content, valueType);
    }

    /**
     * Converts a JsonNode array into a typed list.
     *
     * @param jsonNode  Source JsonNode
     * @param valueType Element type
     * @param <T>       Element generic type
     * @return Converted list
     */
    public static <T> List<T> toList(JsonNode jsonNode, Class<T> valueType) {
        if (jsonNode == null || jsonNode.isNull() || jsonNode.isMissingNode()) {
            return new java.util.ArrayList<>();
        }
        return mapper.convertValue(jsonNode, mapper.getTypeFactory().constructCollectionType(List.class, valueType));
    }

}
