package io.quarkusdroneshop.qdca10.infrastructure;

import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkusdroneshop.qdca10.TestUtil;
import io.quarkusdroneshop.domain.valueobjects.OrderIn;
import io.quarkusdroneshop.domain.valueobjects.OrderUp;
import io.smallrye.reactive.messaging.memory.TestOutgoing;
import io.smallrye.reactive.messaging.memory.TestIncoming;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.inject.Inject;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@QuarkusTest
@QuarkusTestResource(KafkaTestResource.class)
public class KafkaServiceOrderUpTest {

    private static final Logger LOGGER = LoggerFactory.getLogger(KafkaServiceOrderUpTest.class);

    @Inject
    KafkaService kafkaService;

    @Inject
    @Connector("smallrye-testing")
    TestingConnector ordersInConnector;

    TestIncoming<OrderIn> ordersIn;

    @Inject
    @Connector("smallrye-testing")
    TestingConnector ordersOutConnector;

    TestOutgoing<OrderUp> ordersOut;

    @BeforeEach
    public void setUp(){

        ordersIn = ordersInConnector.source("orders-in");
        ordersOut = ordersOutConnector.sink("orders-up");
    }

    @Test
    public void testSingle() {

        OrderIn orderIn = TestUtil.getOrderTicket();
        ordersIn.deliver(orderIn);

        try {
            Thread.sleep(7000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        List<? extends Message<OrderUp>> ordersUp = ordersOut.sent();
        assertNotNull(ordersUp);
        assertEquals(1, ordersUp.size());
        OrderUp orderUp = ordersUp.get(0).getPayload();
        assertNotNull(orderUp);
        assertEquals(orderUp.orderId, orderIn.getOrderId());
        assertEquals(orderUp.lineItemId, orderIn.getLineItemId());
        assertEquals(orderUp.item, orderIn.getItem());
        assertEquals(orderUp.name, orderIn.getName());
    }
}
