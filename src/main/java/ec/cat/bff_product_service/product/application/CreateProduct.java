package ec.cat.bff_product_service.product.application;

import ec.cat.bff_product_service.product.domain.BusinessProductService;
import ec.cat.bff_product_service.product.domain.BusinessServiceUnavailableException;
import ec.cat.bff_product_service.product.domain.CatalogUnavailableException;
import ec.cat.bff_product_service.product.domain.Product;
import ec.cat.bff_product_service.product.domain.ProductId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CreateProduct {

    private static final Logger log = LoggerFactory.getLogger(CreateProduct.class);

    private final BusinessProductService principal;
    private final BusinessProductService replica;

    public CreateProduct(BusinessProductService principal, BusinessProductService replica) {
        this.principal = principal;
        this.replica = replica;
    }

    public void execute(Product product) throws CatalogUnavailableException {
        createInPrincipal(product);
        createInReplica(product);
    }

    private void createInPrincipal(Product product) throws CatalogUnavailableException {
        try {
            principal.create(product);
        } catch (BusinessServiceUnavailableException e) {
            throw new CatalogUnavailableException("No se pudo crear el producto", e);
        }
    }

    private void createInReplica(Product product) throws CatalogUnavailableException {
        try {
            replica.create(product);
        } catch (BusinessServiceUnavailableException e) {
            undo(product.id());
            throw new CatalogUnavailableException("No se pudo replicar el producto; la operación se revirtió", e);
        }
    }

    private void undo(ProductId id) {
        try{
            principal.delete(id);
        }catch(BusinessServiceUnavailableException e){
            log.error("INCONSISTENCIA producto id={} operacion=CREAR", id.value(), e);
        }
    }
}