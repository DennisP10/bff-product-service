package ec.cat.bff_product_service.product.domain;

public interface BusinessProductService {

    void create(Product product) throws BusinessServiceUnavailableException;

    void delete(ProductId id) throws BusinessServiceUnavailableException;
}