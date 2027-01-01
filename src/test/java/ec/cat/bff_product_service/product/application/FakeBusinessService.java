package ec.cat.bff_product_service.product.application;

import ec.cat.bff_product_service.product.domain.BusinessProductService;
import ec.cat.bff_product_service.product.domain.BusinessServiceUnavailableException;
import ec.cat.bff_product_service.product.domain.Product;
import ec.cat.bff_product_service.product.domain.ProductId;

import java.util.HashMap;
import java.util.Map;

class FakeBusinessService implements BusinessProductService {

    Map<ProductId, Product> saved = new HashMap<>();
    boolean down = false;

    @Override
    public void create(Product product) throws BusinessServiceUnavailableException {
        failIfDown();
        saved.put(product.id(), product);
    }

    @Override
    public void delete(ProductId id) throws BusinessServiceUnavailableException {
        failIfDown();
        saved.remove(id);
    }

    private void failIfDown() throws BusinessServiceUnavailableException {
        if (down) {
            throw new BusinessServiceUnavailableException("Servicio apagado", null);
        }
    }
}