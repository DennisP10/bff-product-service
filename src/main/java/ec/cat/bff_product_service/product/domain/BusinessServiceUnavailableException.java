package ec.cat.bff_product_service.product.domain;

public class BusinessServiceUnavailableException extends Exception {
    public BusinessServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}