package ec.cat.bff_product_service.product.domain;

public class InvalidProductException extends RuntimeException{

    public InvalidProductException(String message){
        super(message);
    }
}
