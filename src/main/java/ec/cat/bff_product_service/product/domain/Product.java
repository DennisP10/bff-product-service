package ec.cat.bff_product_service.product.domain;

import java.util.Objects;

public record Product(
        ProductId id,
        Name name,
        Description description,
        Price price,
        Stock stock
) {
    public Product{
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(price, "price");
        Objects.requireNonNull(stock, "stock");

    }
}
