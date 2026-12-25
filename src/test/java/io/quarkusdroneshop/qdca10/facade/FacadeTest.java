package io.quarkusdroneshop.qdca10.facade;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@TestProfile(FacadeTest.Profile.class)
public class FacadeTest {

    public static class Profile implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            Map<String, String> config = new HashMap<>(
                    TestingConnector.switchIncomingChannelsToTesting("facade-work-order", "facade-factory-reply"));
            config.put("droneshop.facade.enabled", "true");
            return config;
        }
    }

    static final String MINE = "QDC_A101";
    static final String OTHERS = "QDC_A105_Pro01";

    @Inject
    Facade facade;

    @Inject
    @Connector("smallrye-testing")
    TestingConnector connector;

    @BeforeEach
    void clean() {
        sent("facade-factory-job").clear();
        sent("facade-work-reply").clear();
        sent("facade-quarantine").clear();
    }

    @Test
    void workOrderIsConvertedToTheFactoryFormat() throws IOException {
        facade.workOrder(order(MINE, "RED", 4));

        GenericRecord job = (GenericRecord) payloads("facade-factory-job").get(0);
        assertEquals("WO-1", job.get("job").toString());
        assertEquals("R", job.get("slot_color").toString());
        assertEquals(12000L, job.get("mpo_ms"));
        assertEquals(1, job.get("prio"));
        assertEquals(MINE, job.get("model").toString());
        assertTrue(payloads("facade-work-reply").isEmpty());
    }

    @Test
    void otherModelsAreLeftToTheOtherFacade() throws IOException {
        facade.workOrder(order(OTHERS, "RED", 0));
        facade.factoryReply(factoryReply(OTHERS));

        assertTrue(payloads("facade-factory-job").isEmpty());
        assertTrue(payloads("facade-work-reply").isEmpty());
    }

    @Test
    void factoryReplyIsReturnedInTheCommonFormat() throws IOException {
        facade.factoryReply(factoryReply(MINE));

        GenericRecord reply = (GenericRecord) payloads("facade-work-reply").get(0);
        assertEquals("WO-1", reply.get("workOrderId").toString());
        assertEquals("ACCEPTED", reply.get("result").toString());
    }

    @Test
    void unconvertibleOrderIsQuarantinedAndRejected() throws IOException {
        facade.workOrder(order(MINE, "GREEN", 0));
        facade.workOrder(order(MINE, "RED", 9999));

        assertTrue(payloads("facade-factory-job").isEmpty());
        assertEquals(2, payloads("facade-quarantine").size());
        GenericRecord reply = (GenericRecord) payloads("facade-work-reply").get(0);
        assertEquals("REJECTED", reply.get("result").toString());
        assertEquals("RANGE", reply.get("reason").toString());
    }

    @Test
    void orderWithoutAnIdIsNotAnswered() throws IOException {
        GenericData.Record record = order(MINE, "RED", 0);
        record.put("workOrderId", "");

        assertThrows(IllegalArgumentException.class, () -> facade.workOrder(record));
    }

    private List<Object> payloads(String channel) {
        return sent(channel).sent().stream().map(Message::getPayload).map(Object.class::cast).toList();
    }

    private io.smallrye.reactive.messaging.memory.TestOutgoing<Object> sent(String channel) {
        return connector.sink(channel);
    }

    private static GenericData.Record order(String model, String color, int extraSeconds) throws IOException {
        GenericData.Record record = record("request-work-order");
        record.put("eventId", "e1");
        record.put("workOrderId", "WO-1");
        record.put("orderId", "order-1");
        record.put("lineItemId", "line-1");
        record.put("color", color);
        record.put("attempt", 1);
        record.put("planVersion", 1L);
        record.put("deliveryOption", "EXPRESS");
        record.put("extraSeconds", extraSeconds);
        record.put("simulated", false);
        record.put("model", model);
        return record;
    }

    private static GenericData.Record factoryReply(String model) throws IOException {
        GenericData.Record record = record("response-factory-job");
        record.put("eventId", "e2");
        record.put("job", "WO-1");
        record.put("model", model);
        record.put("result", "ACCEPTED");
        return record;
    }

    private static GenericData.Record record(String name) throws IOException {
        try (InputStream in = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream("avro/" + name + ".avsc")) {
            return new GenericData.Record(new Schema.Parser().parse(in));
        }
    }
}
