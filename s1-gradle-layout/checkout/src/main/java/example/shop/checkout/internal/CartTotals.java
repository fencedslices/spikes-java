package example.shop.checkout.internal;

public class CartTotals {

    public long sum(long... prices) {
        long total = 0;
        for (long price : prices) {
            total += price;
        }
        return total;
    }
}
