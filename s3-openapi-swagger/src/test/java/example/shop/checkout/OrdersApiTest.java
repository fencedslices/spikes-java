package example.shop.checkout;

import example.shop.checkout.api.model.PlaceOrderRequest;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** Both operations through the hand-written controller, with MockMvcTester. */
@SpringBootTest
@AutoConfigureMockMvc
class OrdersApiTest {

    @Autowired
    MockMvcTester mvc;

    @Test
    void placesAnOrderAndReadsItBack() {
        var placed = mvc.post().uri("/orders")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"items": [{"productId": "apple", "quantity": 2}]}""")
                .exchange();
        assertThat(placed).hasStatus(HttpStatus.CREATED)
                .bodyJson().extractingPath("$.status").isEqualTo("PLACED");
        String location = placed.getResponse().getHeader("Location");
        assertThat(location).startsWith("/orders/");

        assertThat(mvc.get().uri(location).exchange())
                .hasStatusOk()
                .bodyJson().extractingPath("$.orderId").isEqualTo(location.substring("/orders/".length()));
    }

    @Test
    void unknownOrderIs404() {
        assertThat(mvc.get().uri("/orders/{id}", "00000000-0000-0000-0000-000000000000"))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void quantityBelowMinimumIs400() {
        assertThat(mvc.post().uri("/orders").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"items": [{"productId": "apple", "quantity": 0}]}"""))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void emptyItemListIs400() {
        assertThat(mvc.post().uri("/orders").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"items": []}"""))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void missingItemsIs400() {
        // The generated record turns a missing list into an empty one, so @Size(min = 1) catches it, not @NotNull.
        assertThat(new PlaceOrderRequest(null).items()).isEmpty();
        assertThat(mvc.post().uri("/orders").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void orderIdThatIsNotAUuidIs400() {
        assertThat(mvc.get().uri("/orders/not-a-uuid")).hasStatus(HttpStatus.BAD_REQUEST);
    }
}
