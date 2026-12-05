package example.shop.shipping.internal;

public class ParcelLabel {

    public String print(String address) {
        return "TO: " + address;
    }
}
