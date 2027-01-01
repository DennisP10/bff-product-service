package ec.cat.bff_product_service.product.domain;

import java.math.BigDecimal;

public record Price(BigDecimal value) {

    public Price {
        if(value == null){
            throw new InvalidProductException("El campo 'precio' es obligatorio");
        }

        if(value.signum() <= 0){
            throw new InvalidProductException("El campo 'precio' debe ser mayor que 0");
        }

        if(value.scale() > 2){
            throw new InvalidProductException("El campo 'precio' admite como máximo 2 decimales");
        }

        value = value.setScale(2);
    }

}
