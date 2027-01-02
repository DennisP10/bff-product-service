package ec.cat.bff_product_service.product.application;

import ec.cat.bff_product_service.product.domain.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class UpdateProductTest {

    private final FakeBusinessService principal = new FakeBusinessService();
    private final FakeBusinessService replica = new FakeBusinessService();
    private final UpdateProduct updateProduct = new UpdateProduct(principal, replica);
    private final CreateProduct createProduct = new CreateProduct(principal, replica);

    private final Product mouse = new Product(
            new ProductId(UUID.randomUUID()),
            new Name("Mouse"),
            new Description("Mouse inalámbrico"),
            new Price(new BigDecimal("10")),
            new Stock(5)
    );

    private final Product mouseUpdated = new Product(
            new ProductId(mouse.id().value()),
            new Name("Mouse"),
            new Description("Mouse alámbrico"),
            new Price(new BigDecimal("9")),
            new Stock(7)
    );

    @Test
    public void updatesProductWhenBothServicesAnswer() throws CatalogUnavailableException, ProductNotFoundException{
        createProduct.execute(mouse);
        updateProduct.execute(mouseUpdated);

        assertThat(principal.saved).containsValue(mouseUpdated);
        assertThat(replica.saved).containsValue(mouseUpdated);
    }

    @Test
    public void undoUpdateWhenReplicaIsDown() throws CatalogUnavailableException{
        createProduct.execute(mouse);

        replica.down = true;

        assertThatThrownBy(() -> updateProduct.execute(mouseUpdated))
                .isInstanceOf(CatalogUnavailableException.class);

        assertThat(principal.saved).containsValue(mouse);

    }

    @Test
    public void doesNotCallReplicaWhenPrincipalIsDown() throws CatalogUnavailableException{
        createProduct.execute(mouse);

        principal.down = true;


        assertThatThrownBy(() -> updateProduct.execute(mouseUpdated))
                .isInstanceOf(CatalogUnavailableException.class);

        assertThat(replica.saved).containsValue(mouse);
    }
}