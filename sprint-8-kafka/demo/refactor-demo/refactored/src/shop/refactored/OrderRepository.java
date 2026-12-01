package shop.refactored;

import java.math.BigDecimal;
import java.util.List;

public interface OrderRepository {
    Order save(String email, BigDecimal total);
    List<Order> findAll();
}
