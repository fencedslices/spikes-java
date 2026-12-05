package example.shop.payment.internal;

public class CardCheck {

    public boolean looksValid(String cardNumber) {
        return cardNumber != null && cardNumber.length() >= 12;
    }
}
