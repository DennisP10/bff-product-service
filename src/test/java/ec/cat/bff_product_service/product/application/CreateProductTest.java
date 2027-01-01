package ec.cat.bff_product_service.product.application;

import ec.cat.bff_product_service.product.domain.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CreateProductTest {

    private final FakeBusinessService principal = new FakeBusinessService();
    private final FakeBusinessService replica = new FakeBusinessService();
    private final CreateProduct createProduct = new CreateProduct(principal, replica);

    private final Product mouse = new Product(
            new ProductId(UUID.randomUUID()),
            new Name("Mouse"),
            new Description("Mouse inalámbrico"),
            new Price(new BigDecimal("10")),
            new Stock(5)
    );

    @Test
    void createsProductInBothServices() throws CatalogUnavailableException {
        createProduct.execute(mouse);

        assertThat(principal.saved).containsValue(mouse);
        assertThat(replica.saved).containsValue(mouse);
    }

    @Test
    void undoesCreationInPrincipalWhenReplicaIsDown() {
        replica.down = true;

        assertThatThrownBy(() -> createProduct.execute(mouse))
                .isInstanceOf(CatalogUnavailableException.class);

        assertThat(principal.saved).isEmpty();
    }

    @Test
    void doesNotCallReplicaWhenPrincipalIsDown() {
        principal.down = true;

        assertThatThrownBy(() -> createProduct.execute(mouse))
                .isInstanceOf(CatalogUnavailableException.class);

        assertThat(replica.saved).isEmpty();

    }
}