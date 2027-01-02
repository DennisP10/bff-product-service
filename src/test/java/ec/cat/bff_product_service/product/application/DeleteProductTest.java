package ec.cat.bff_product_service.product.application;

import ec.cat.bff_product_service.product.domain.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeleteProductTest {

    FakeBusinessService principal = new FakeBusinessService();
    FakeBusinessService replica = new FakeBusinessService();

    CreateProduct createProduct = new CreateProduct(principal, replica);
    DeleteProduct deleteProduct = new DeleteProduct(principal, replica);

    private final Product mouse = new Product(
            new ProductId(UUID.randomUUID()),
            new Name("Mouse"),
            new Description("Mouse inalámbrico"),
            new Price(new BigDecimal("10")),
            new Stock(5)
    );

    @Test
    public void deletesInBothServicesWhenRespond() throws CatalogUnavailableException, ProductNotFoundException{
        createProduct.execute(mouse);
        deleteProduct.execute(mouse.id());

        assertThat(principal.saved).doesNotContainValue(mouse);
        assertThat(replica.saved).doesNotContainValue(mouse);
    }

    @Test
    public void undoesDeletionWhenReplicaIsDown() throws CatalogUnavailableException{
        createProduct.execute(mouse);

        replica.down = true;

        assertThatThrownBy(() -> deleteProduct.execute(mouse.id()))
                .isInstanceOf(CatalogUnavailableException.class);

        assertThat(principal.saved).containsValue(mouse);
    }

    @Test
    public void doesNotCallReplicaWhenPrincipalIsDown() throws CatalogUnavailableException{
        createProduct.execute(mouse);

        principal.down = true;

        assertThatThrownBy(() -> deleteProduct.execute(mouse.id()))
                .isInstanceOf(CatalogUnavailableException.class);

        assertThat(replica.saved).containsValue(mouse);
    }
}