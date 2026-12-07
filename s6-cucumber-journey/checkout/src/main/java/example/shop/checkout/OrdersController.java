package example.shop.checkout;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/orders")
class OrdersController {

    record PlaceOrder(long totalCents) {
    }

    private final Checkout checkout;

    OrdersController(Checkout checkout) {
        this.checkout = checkout;
    }

    @PostMapping
    ResponseEntity<Long> place(@RequestBody PlaceOrder request) {
        var id = checkout.placeOrder(request.totalCents());
        return ResponseEntity.created(URI.create("/orders/" + id)).body(id);
    }

    @GetMapping("/{orderId}/total")
    ResponseEntity<Long> total(@PathVariable long orderId) {
        return ResponseEntity.of(checkout.totalCents(orderId));
    }
}
