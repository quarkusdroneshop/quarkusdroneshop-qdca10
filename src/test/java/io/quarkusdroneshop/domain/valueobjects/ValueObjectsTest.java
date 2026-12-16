package io.quarkusdroneshop.domain.valueobjects;

import io.quarkusdroneshop.qdca10.domain.EightySixEvent;
import io.quarkusdroneshop.domain.Item;
import io.quarkusdroneshop.qdca10.domain.valueobjects.ComponentStockUpdate;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 値オブジェクトの純粋ユニットテスト (Quarkus コンテナ不要)。
 */
public class ValueObjectsTest {

    private static final Item ITEM = Item.values()[0];
    private static final Item OTHER = Item.values()[1];

    @Test
    void componentStockObjectsKeepTheirValues() {
        ComponentStockUpdate up = new ComponentStockUpdate(ITEM, 5L);
        assertEquals(ITEM, up.getItem());
        assertEquals(5L, up.getQuantity());
        assertTrue(up.toString().contains("quantity=5"));

        ComponentStockDecrement down = new ComponentStockDecrement(ITEM, 3L);
        assertEquals(ITEM, down.getItem());
        assertEquals(3L, down.getQuantity());
        assertTrue(down.toString().contains("item=" + ITEM));
    }

    @Test
    void eightySixMessageKeepsItsValues() {
        EightySixMessage m = new EightySixMessage("o1", "l1", ITEM);
        assertEquals("o1", m.getOrderId());
        assertEquals("l1", m.getLineItemId());
        assertEquals(ITEM, m.getItem());
        assertTrue(m.toString().contains("orderId='o1'"));
    }

    @Test
    void orderInEqualityAndAccessors() {
        OrderIn a = new OrderIn("o1", "l1", ITEM, "taro");
        assertEquals("o1", a.getOrderId());
        assertEquals("l1", a.getLineItemId());
        assertEquals(ITEM, a.getItem());
        assertEquals("taro", a.getName());
        assertNotNull(a.getTimestamp());
        assertTrue(a.toString().contains("name='taro'"));

        assertEquals(a, a);
        assertNotEquals(a, null);
        assertNotEquals(a, "x");
        assertNotEquals(a, new OrderIn("o2", "l1", ITEM, "taro"));
        assertNotEquals(a, new OrderIn("o1", "l2", ITEM, "taro"));
        assertNotEquals(a, new OrderIn("o1", "l1", OTHER, "taro"));
        assertNotEquals(a, new OrderIn("o1", "l1", ITEM, "jiro"));
        assertEquals(a.hashCode(), a.hashCode());
        // 同じ値でも、作った時刻 (timestamp) が違えば別のもの
        OrderIn b = new OrderIn("o1", "l1", ITEM, "taro");
        assertEquals(a.getTimestamp().equals(b.getTimestamp()), a.equals(b));
    }

    @Test
    void orderUpEqualityAndAccessors() {
        OrderUp a = new OrderUp("o1", "l1", ITEM, "taro", java.time.Instant.EPOCH, "qdca10");
        assertTrue(a.toString().contains("madeBy='qdca10'"));

        assertEquals(a, a);
        assertNotEquals(a, null);
        assertNotEquals(a, "x");
        assertNotEquals(a, new OrderUp("o2", "l1", ITEM, "taro", java.time.Instant.EPOCH, "qdca10"));
        assertNotEquals(a, new OrderUp("o1", "l2", ITEM, "taro", java.time.Instant.EPOCH, "qdca10"));
        assertNotEquals(a, new OrderUp("o1", "l1", OTHER, "taro", java.time.Instant.EPOCH, "qdca10"));
        assertNotEquals(a, new OrderUp("o1", "l1", ITEM, "jiro", java.time.Instant.EPOCH, "qdca10"));
        assertNotEquals(a, new OrderUp("o1", "l1", ITEM, "taro", java.time.Instant.EPOCH, "other"));
        assertEquals(a.hashCode(), a.hashCode());
    }

    @Test
    void resultHoldsEitherAnOrderUpOrAnEightySixEvent() {
        OrderUp up = new OrderUp("o1", "l1", ITEM, "taro", java.time.Instant.EPOCH, "qdca10");
        Qdca10Result ok = new Qdca10Result(up);
        assertFalse(ok.isEightySixed());
        assertSame(up, ok.getOrderUp());
        assertNull(ok.getEightySixEvent());

        EightySixEvent ev = new EightySixEvent(ITEM);
        Qdca10Result ng = new Qdca10Result(ev);
        assertTrue(ng.isEightySixed());
        assertSame(ev, ng.getEightySixEvent());

        ng.setEightySixed(false);
        ng.setOrderUp(up);
        ng.setEightySixEvent(null);
        assertFalse(ng.isEightySixed());
        assertSame(up, ng.getOrderUp());
        assertNull(ng.getEightySixEvent());
    }
}
