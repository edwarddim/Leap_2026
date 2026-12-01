package shop.refactored;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Thread-safe without a global lock; no static state, so every test gets a fresh one. */
public class InMemoryOrderRepository implements OrderRepository {

    private final Map<Integer, Order> orders = new ConcurrentHashMap<>();
    private final AtomicInteger nextId = new AtomicInteger(1);

    public Order save(String email, BigDecimal total) {
        Order order = new Order(nextId.getAndIncrement(), email, total);
        orders.put(order.id(), order);
        return order;
    }

    public List<Order> findAll() {
        return orders.values().stream().sorted((a, b) -> Integer.compare(a.id(), b.id())).toList();
    }
}
