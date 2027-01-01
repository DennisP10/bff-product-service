package ec.cat.bff_product_service.product.domain;

public class CatalogUnavailableException extends Exception {
    public CatalogUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}