package example.shop.checkout;

import example.shop.checkout.internal.CartTotals;
import org.springframework.stereotype.Service;

@Service
public class Checkout {

    private final CartTotals totals = new CartTotals();

    public long total(long... prices) {
        return totals.sum(prices);
    }
}
