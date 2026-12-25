package io.quarkusdroneshop.qdca10.facade;

import io.quarkusdroneshop.qdca10.facade.exceptions.RejectedException;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/** 共通形式の製造指示を、設備の形式にする。 */
@ApplicationScoped
public class JobConverter {

    @ConfigProperty(name = "factory.rules.version", defaultValue = "v1")
    String version;

    private JsonNode rules;

    @PostConstruct
    void load() {
        String path = "rules/work-order-" + version + ".yaml";
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("ルールがありません: " + path);
            }
            rules = YAMLMapper.builder().build().readTree(in);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        if (!rules.path("approved").asBoolean(false)) {
            throw new IllegalStateException("未承認のルールです: " + path);
        }
    }

    public String version() {
        return version;
    }

    public Map<String, Object> toFactory(Map<String, Object> order) {
        Map<String, Object> job = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> field : rules.get("job").properties()) {
            JsonNode rule = field.getValue();
            String from = rule.get("from").asString();
            Object value = order.get(from);
            if (value == null || value.toString().isBlank()) {
                throw new RejectedException("FORMAT", "必須の項目がありません: " + from);
            }
            if (rule.has("values")) {
                JsonNode mapped = rule.get("values").get(value.toString());
                if (mapped == null) {
                    throw new RejectedException("RANGE", "対応しない値です: " + from + "=" + value);
                }
                value = mapped.isNumber() ? (Object) mapped.asInt() : mapped.asString();
            } else if (rule.has("min")) {
                value = scale(rule, from, value);
            }
            job.put(field.getKey(), value);
        }
        return job;
    }

    private static Object scale(JsonNode rule, String from, Object value) {
        if (!(value instanceof Number number)) {
            throw new RejectedException("FORMAT", "数値ではありません: " + from);
        }
        long converted = number.longValue() * rule.path("factor").asLong(1) + rule.path("base").asLong(0);
        if (converted < rule.get("min").asLong() || converted > rule.get("max").asLong()) {
            throw new RejectedException("RANGE", "範囲外です: " + from + "=" + value);
        }
        return converted;
    }
}
