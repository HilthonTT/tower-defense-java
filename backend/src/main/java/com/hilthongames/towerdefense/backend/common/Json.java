package com.hilthongames.towerdefense.backend.common;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import java.io.IOException;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.Optional;

public final class Json {
    private static final SimpleModule TIME = new SimpleModule()
            .addSerializer(Instant.class, new JsonSerializer<>() {
                @Override
                public void serialize(Instant value, JsonGenerator out, SerializerProvider p) throws IOException {
                    out.writeString(value.toString());
                }
            })
            .addDeserializer(Instant.class, new JsonDeserializer<>() {
                @Override
                public Instant deserialize(JsonParser in, DeserializationContext c) throws IOException {
                    // Anything but an ISO-8601 string is the caller's mistake, so it must end up as a 400.
                    String text = in.getValueAsString();
                    if (text == null) {
                        return (Instant) c.handleUnexpectedToken(Instant.class, in);
                    }
                    try {
                        return Instant.parse(text);
                    } catch (DateTimeException e) {
                        return (Instant) c.handleWeirdStringValue(Instant.class, text,
                                "expected a time such as 2026-01-31T12:00:00Z");
                    }
                }
            });

    /**
     * Request bodies: unknown fields and wrong types are rejected, so a typo never
     * passes silently.
     */
    private static final ObjectMapper STRICT = JsonMapper.builder()
            .addModule(TIME)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            // Otherwise 0 means the first value, such as the role OWNER.
            .enable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
            .build();

    /**
     * Stored events: unknown fields are ignored, so an older version can read a
     * newer event.
     */
    private static final ObjectMapper LENIENT = JsonMapper.builder()
            .addModule(TIME)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private Json() {
    }

    public static String write(Object value) {
        try {
            return LENIENT.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize " + value.getClass(), e);
        }
    }

    public static <T> Result<T> readRequest(byte[] body, Class<T> type) {
        T value;
        try {
            value = STRICT.readValue(body, type);
        } catch (JsonProcessingException e) {
            return Result.fail(ApiError
                    .invalid("The request body is not valid JSON for this endpoint: " + e.getOriginalMessage()));
        } catch (IOException e) {
            return Result.fail(ApiError.invalid("The request body is not valid JSON."));
        }
        return Result.of(Optional.ofNullable(value), () -> ApiError.invalid("A request body is required."));
    }

    public static <T> T readEvent(String json, Class<T> type) {
        try {
            return LENIENT.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot read event " + type.getSimpleName(), e);
        }
    }
}
