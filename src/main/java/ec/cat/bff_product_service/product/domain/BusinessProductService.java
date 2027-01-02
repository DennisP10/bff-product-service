package ec.cat.bff_product_service.product.domain;

import java.util.Optional;

public interface BusinessProductService {

    void create(Product product) throws BusinessServiceUnavailableException;
    void delete(ProductId id) throws BusinessServiceUnavailableException;

    void update(Product product) throws BusinessServiceUnavailableException;

    Optional<Product> find(ProductId id) throws BusinessServiceUnavailableException;
}