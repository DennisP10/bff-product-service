package ec.cat.bff_product_service.product.domain;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
class ProductIdTest {
    @Test
    void rejectsMissingId(){
        assertThatThrownBy(()-> new ProductId(null))
                .isInstanceOf(InvalidProductException.class)
                .hasMessage("El campo 'id' es obligatorio y debe ser un UUID");
    }

    @Test
    void treatsSameUuidAsEqual(){
        UUID uuid = UUID.randomUUID();

        ProductId prodId = new ProductId(uuid);
        ProductId prodId2 = new ProductId(uuid);

        assertThat(prodId).isEqualTo(prodId2);
    }
}