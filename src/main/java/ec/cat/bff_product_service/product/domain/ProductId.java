package ec.cat.bff_product_service.product.domain;

import java.util.UUID;

public record ProductId(UUID value) {
    public ProductId{
        if(value == null){
            throw new InvalidProductException("El campo 'id' es obligatorio y debe ser un UUID");
        }
    }
}
