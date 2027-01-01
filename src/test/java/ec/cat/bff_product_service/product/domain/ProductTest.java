package ec.cat.bff_product_service.product.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductTest {
    @Test
    void rejectsProductWithoutPrice(){
        ProductId id = new ProductId(UUID.randomUUID());
        Name name   = new Name("Prueba");
        Description description = new Description("Es un test.");
        Stock stock = new Stock(6);

        assertThatThrownBy(() -> new Product(id, name, description,null, stock))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("price");
    }
}