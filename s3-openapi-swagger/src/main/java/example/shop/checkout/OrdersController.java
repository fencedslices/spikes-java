package example.shop.checkout;

import example.shop.checkout.api.OrdersApi;
import example.shop.checkout.api.model.Order;
import example.shop.checkout.api.model.OrderStatus;
import example.shop.checkout.api.model.PlaceOrderRequest;
import java.net.URI;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Hand-written; the compiler makes it implement every operation of the generated interface. */
@RestController
class OrdersController implements OrdersApi {

    private final Map<UUID, Order> orders = new ConcurrentHashMap<>();

    @Override
    public ResponseEntity<Order> placeOrder(PlaceOrderRequest request) {
        var order = new Order(UUID.randomUUID(), OrderStatus.PLACED);
        orders.put(order.orderId(), order);
        return ResponseEntity.created(URI.create("/orders/" + order.orderId())).body(order);
    }

    @Override
    public ResponseEntity<Order> getOrder(UUID orderId) {
        return ResponseEntity.ofNullable(orders.get(orderId));
    }
}
