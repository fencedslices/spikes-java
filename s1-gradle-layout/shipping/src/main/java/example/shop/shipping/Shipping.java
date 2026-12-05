package example.shop.shipping;

import example.shop.shipping.internal.ParcelLabel;
import org.springframework.stereotype.Service;

@Service
public class Shipping {

    private final ParcelLabel label = new ParcelLabel();

    public String ship(String address) {
        return label.print(address);
    }
}
