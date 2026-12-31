package ec.cat.bff_product_service.product.domain;

public record Stock(int value) {

    public Stock{
        if(value < 0 ){
            throw new InvalidProductException("El campo 'stock' debe ser mayor o igual a 0");
        }
    }
}
