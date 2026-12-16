package io.quarkusdroneshop.qdca10.infrastructure;

import io.apicurio.registry.serde.avro.AvroKafkaDeserializer;
import io.quarkusdroneshop.domain.Item;
import io.quarkusdroneshop.qdca10.domain.valueobjects.ComponentStockUpdate;
import io.quarkusdroneshop.domain.valueobjects.OrderIn;
import org.apache.avro.Schema;
import org.apache.avro.SchemaBuilder;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.apache.kafka.common.header.Headers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 入力トピックのデシリアライザ・シリアライザの純粋ユニットテスト (レジストリ・Kafka は使わない)。
 */
public class DeserializersTest {

    private static final Schema STOCK = SchemaBuilder.record("ComponentStock").fields()
            .requiredString("item").requiredLong("quantity").endRecord();
    private static final Schema LINE = SchemaBuilder.record("LineItem").fields()
            .requiredString("itemId").requiredString("item").requiredString("name")
            .requiredString("assemblyLine").endRecord();
    private static final Schema EVENT = SchemaBuilder.record("OrderEvent").fields()
            .requiredString("eventType").requiredString("orderId")
            .name("lineItem").type().unionOf().nullType().and().type(LINE).endUnion().noDefault()
            .endRecord();

    private static final byte[] BYTES = new byte[]{1};
    private final Item item = Item.QDC_A101;

    @SuppressWarnings("unchecked")
    private static AvroKafkaDeserializer<GenericRecord> inject(Object target) throws Exception {
        AvroKafkaDeserializer<GenericRecord> avro = mock(AvroKafkaDeserializer.class);
        Field f = target.getClass().getDeclaredField("avroDeserializer");
        f.setAccessible(true);
        f.set(target, avro); // Apicurio のデシリアライザをモックに差し替える
        return avro;
    }

    private static void returns(AvroKafkaDeserializer<GenericRecord> avro, GenericRecord r) {
        when(avro.deserialize(anyString(), any(Headers.class), any(byte[].class))).thenReturn(r);
    }

    // ── ComponentStockQuantityDeserializer ─────────────────────────────────────

    private GenericRecord stock(String name, Long quantity) {
        GenericRecord r = new GenericData.Record(STOCK);
        r.put("item", name);
        r.put("quantity", quantity);
        return r;
    }

    @Test
    void stockTombstoneAndNullRecordAreIgnored() throws Exception {
        ComponentStockQuantityDeserializer d = new ComponentStockQuantityDeserializer();
        AvroKafkaDeserializer<GenericRecord> avro = inject(d);
        assertNull(d.deserialize("t", null));
        returns(avro, null);
        assertNull(d.deserialize("t", BYTES));
    }

    @Test
    void stockValidRecordIsConverted() throws Exception {
        ComponentStockQuantityDeserializer d = new ComponentStockQuantityDeserializer();
        returns(inject(d), stock(item.name(), 42L));
        ComponentStockUpdate u = d.deserialize("t", BYTES);
        assertEquals(item, u.getItem());
        assertEquals(42L, u.getQuantity());
    }

    @Test
    void stockUnknownOrBrokenRecordIsSkipped() throws Exception {
        ComponentStockQuantityDeserializer d = new ComponentStockQuantityDeserializer();
        AvroKafkaDeserializer<GenericRecord> avro = inject(d);
        returns(avro, stock("NO_SUCH_ITEM", 1L));
        assertNull(d.deserialize("t", BYTES));
        returns(avro, stock(item.name(), null)); // quantity が null で、変換に失敗する
        assertNull(d.deserialize("t", BYTES));
    }

    @Test
    void stockConfigureAndCloseAreDelegated() throws Exception {
        ComponentStockQuantityDeserializer d = new ComponentStockQuantityDeserializer();
        AvroKafkaDeserializer<GenericRecord> avro = inject(d);
        Map<String, Object> cfg = Map.of("k", "v");
        d.configure(cfg, false);
        d.close();
        verify(avro).configure(cfg, false);
        verify(avro).close();
    }

    // ── OrderEventOrderInDeserializer ──────────────────────────────────────────

    private GenericRecord order(String eventType, String assemblyLine, boolean withLine) {
        GenericRecord line = new GenericData.Record(LINE);
        line.put("itemId", "l1");
        line.put("item", item.name());
        line.put("name", "taro");
        line.put("assemblyLine", assemblyLine);
        GenericRecord r = new GenericData.Record(EVENT);
        r.put("eventType", eventType);
        r.put("orderId", "o1");
        r.put("lineItem", withLine ? line : null);
        return r;
    }

    @Test
    void orderNullInputsAreIgnored() throws Exception {
        OrderEventOrderInDeserializer d = new OrderEventOrderInDeserializer();
        AvroKafkaDeserializer<GenericRecord> avro = inject(d);
        assertNull(d.deserialize("t", null));
        returns(avro, null);
        assertNull(d.deserialize("t", BYTES));
    }

    @Test
    void orderForThisAssemblyLineIsConverted() throws Exception {
        OrderEventOrderInDeserializer d = new OrderEventOrderInDeserializer();
        returns(inject(d), order("ORDER_PLACED", "QDCA10", true));
        OrderIn in = d.deserialize("t", BYTES);
        assertEquals("o1", in.getOrderId());
        assertEquals("l1", in.getLineItemId());
        assertEquals(item, in.getItem());
        assertEquals("taro", in.getName());
    }

    @Test
    void orderForOtherEventsOrLinesIsIgnored() throws Exception {
        OrderEventOrderInDeserializer d = new OrderEventOrderInDeserializer();
        AvroKafkaDeserializer<GenericRecord> avro = inject(d);
        returns(avro, order("ORDER_UPDATED", "QDCA10", true));   // 対象外のイベント
        assertNull(d.deserialize("t", BYTES));
        returns(avro, order("ORDER_PLACED", "QDCA10", false));   // 明細なし
        assertNull(d.deserialize("t", BYTES));
        returns(avro, order("ORDER_PLACED", "QDCA10PRO", true));    // 別の組立ライン
        assertNull(d.deserialize("t", BYTES));
    }

    @Test
    void orderWithUnknownItemIsSkipped() throws Exception {
        OrderEventOrderInDeserializer d = new OrderEventOrderInDeserializer();
        GenericRecord r = order("ORDER_PLACED", "QDCA10", true);
        ((GenericRecord) r.get("lineItem")).put("item", "NO_SUCH_ITEM");
        returns(inject(d), r);
        assertNull(d.deserialize("t", BYTES));
    }

    @Test
    void orderConfigureAndCloseAreDelegated() throws Exception {
        OrderEventOrderInDeserializer d = new OrderEventOrderInDeserializer();
        AvroKafkaDeserializer<GenericRecord> avro = inject(d);
        Map<String, Object> cfg = Map.of("k", "v");
        d.configure(cfg, true);
        d.close();
        verify(avro).configure(cfg, true);
        verify(avro).close();
    }

    // ── JSON のシリアライザ・デシリアライザ ───────────────────────────────────

    @Test
    void jsonSerializerWritesBeans() {
        byte[] json = new CustomObjectMapperSerializer<ComponentStockUpdate>()
                .serialize("t", new ComponentStockUpdate(item, 7L));
        String s = new String(json, java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(s.contains("\"quantity\":7"), s);
    }

    @Test
    void orderTicketDeserializerCanBeCreated() {
        assertNotNull(new OrderTicketDeserializer());
    }
}
