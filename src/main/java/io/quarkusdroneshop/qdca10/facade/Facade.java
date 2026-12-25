package io.quarkusdroneshop.qdca10.facade;

import io.quarkusdroneshop.qdca10.facade.exceptions.RejectedException;
import io.smallrye.common.annotation.Blocking;
import io.smallrye.reactive.messaging.MutinyEmitter;
import io.smallrye.reactive.messaging.kafka.api.OutgoingKafkaRecordMetadata;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Message;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 工場の手前のファサード。担当機種の製造指示を設備の形式にして工場へ渡し、工場の応答を共通形式で返す。
 * 状態は持たない。同じ指示が 2 回届いたら 2 回渡し、工場が 1 回にする。
 */
@ApplicationScoped
public class Facade {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final Schema JOB = schema("request-factory-job");
    private static final Schema REPLY = schema("response-work-order");

    @Inject
    JobConverter converter;

    @Inject
    ObjectMapper mapper;

    @Inject
    @Channel("facade-factory-job")
    MutinyEmitter<Object> jobs;

    @Inject
    @Channel("facade-work-reply")
    MutinyEmitter<Object> replies;

    @Inject
    @Channel("facade-quarantine")
    MutinyEmitter<String> quarantine;

    /** この機種を担当するか。qdca10 は Pro 以外 (知らない機種を含む)、qdca10pro は Pro。 */
    static boolean handles(String model) {
        return !model.contains("_Pro");
    }

    @Incoming("facade-work-order")
    @Blocking
    public void workOrder(GenericRecord record) {
        Map<String, Object> order = toMap(record);
        String model = text(order, "model");
        if (!handles(model)) {
            return;
        }
        // 指示を特定できないと応答も返せないので、例外にして DLQ に退避する
        String workOrderId = required(order, "workOrderId");
        try {
            if (!model.startsWith("QDC_A10")) {
                throw new RejectedException("RANGE", "知らない機種です: " + model);
            }
            Map<String, Object> job = converter.toFactory(order);
            job.put("eventId", sha256("job|" + workOrderId + "|" + order.get("attempt")));
            job.put("orderId", required(order, "orderId"));
            job.put("lineItemId", required(order, "lineItemId"));
            job.put("model", model);
            send(jobs, "request-factory-job", workOrderId, record(JOB, job));
        } catch (RejectedException rejection) {
            reject(order, workOrderId, rejection);
        }
    }

    @Incoming("facade-factory-reply")
    @Blocking
    public void factoryReply(GenericRecord record) {
        Map<String, Object> reply = toMap(record);
        if (!handles(text(reply, "model"))) {
            return;
        }
        reply.put("workOrderId", required(reply, "job"));
        send(replies, "response-work-order", text(reply, "workOrderId"), record(REPLY, reply));
    }

    private void reject(Map<String, Object> order, String workOrderId, RejectedException rejection) {
        Map<String, Object> bad = new LinkedHashMap<>();
        bad.put("reason", rejection.reason());
        bad.put("detail", rejection.getMessage());
        bad.put("ruleVersion", converter.version());
        bad.put("workOrder", order);
        send(quarantine, "request-work-order-quarantine", workOrderId, mapper.writeValueAsString(bad));
        Map<String, Object> reply = new LinkedHashMap<>();
        reply.put("eventId", sha256("response-wo|" + workOrderId + "|REJECTED"));
        reply.put("workOrderId", workOrderId);
        reply.put("result", "REJECTED");
        reply.put("reason", rejection.reason());
        send(replies, "response-work-order", workOrderId, record(REPLY, reply));
    }

    /** 送れたことを確かめてから受信を確定する。 */
    private static <T> void send(MutinyEmitter<T> emitter, String topic, String key, T payload) {
        OutgoingKafkaRecordMetadata<String> metadata = OutgoingKafkaRecordMetadata.<String>builder()
                .withTopic(topic)
                .withKey(key)
                .build();
        emitter.sendMessage(Message.of(payload).addMetadata(metadata)).await().atMost(TIMEOUT);
    }

    private static Object record(Schema schema, Map<String, Object> values) {
        GenericData.Record record = new GenericData.Record(schema);
        for (Schema.Field field : schema.getFields()) {
            record.put(field.name(), values.get(field.name()));
        }
        return record;
    }

    private static Map<String, Object> toMap(GenericRecord record) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (Schema.Field field : record.getSchema().getFields()) {
            Object value = record.get(field.name());
            map.put(field.name(), value instanceof CharSequence text ? text.toString() : value);
        }
        return map;
    }

    private static String text(Map<String, Object> map, String field) {
        Object value = map.get(field);
        return value == null ? "" : value.toString();
    }

    private static String required(Map<String, Object> map, String field) {
        String value = text(map, field);
        if (value.isBlank()) {
            throw new IllegalArgumentException("必須の項目がありません: " + field);
        }
        return value;
    }

    private static Schema schema(String name) {
        try (InputStream in = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream("avro/" + name + ".avsc")) {
            if (in == null) {
                throw new IllegalStateException("スキーマがありません: " + name);
            }
            return new Schema.Parser().parse(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
