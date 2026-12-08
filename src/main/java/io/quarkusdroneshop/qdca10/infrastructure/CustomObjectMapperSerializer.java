package io.quarkusdroneshop.qdca10.infrastructure;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import io.quarkus.kafka.client.serialization.ObjectMapperSerializer;

public class CustomObjectMapperSerializer<T> extends ObjectMapperSerializer<T> {

    public CustomObjectMapperSerializer() {
        super(createObjectMapper());
    }

    private static ObjectMapper createObjectMapper() {
        ObjectMapper mapper = new JsonMapper(); // ⬅️ ISO-8601 にする
        return mapper;
    }
}
