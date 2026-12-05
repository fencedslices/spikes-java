package example.shop.payment;

import example.shop.payment.internal.CardCheck;
import org.springframework.stereotype.Service;

@Service
public class Payment {

    private final CardCheck cardCheck = new CardCheck();

    public boolean pay(String cardNumber, long amount) {
        return amount > 0 && cardCheck.looksValid(cardNumber);
    }
}
