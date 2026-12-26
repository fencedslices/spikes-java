package example.shop.payment.internal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The endpoint that another slice could call over HTTP instead of listening to an event. */
@RestController
class PaymentController {

    @GetMapping("/payments/{orderId}")
    String status(@PathVariable("orderId") String orderId) {
        return "PAID";
    }
}
