package ec.cat.bff_product_service.product.application;
import ec.cat.bff_product_service.product.domain.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class UpdateProduct {
    private static final Logger log = LoggerFactory.getLogger(UpdateProduct.class);

    private final BusinessProductService principal;
    private final BusinessProductService replica;

    public UpdateProduct(BusinessProductService principal, BusinessProductService replica){
        this.principal = principal;
        this.replica = replica;
    }

    public void execute(Product product) throws CatalogUnavailableException, ProductNotFoundException {
        Product previous = findPrevious(product.id());
        updateInPrincipal(product);
        updateInReplica(product, previous);
    }

    private Product findPrevious(ProductId id) throws CatalogUnavailableException, ProductNotFoundException {
        try {
            return principal.find(id)
                    .orElseThrow(() -> new ProductNotFoundException("No existe un producto con ese id"));
        } catch (BusinessServiceUnavailableException e) {
            throw new CatalogUnavailableException("No se pudo actualizar el producto", e);
        }
    }

    private void updateInPrincipal(Product product) throws CatalogUnavailableException{
        try{
            principal.update(product);
        }catch(BusinessServiceUnavailableException e){
            throw new CatalogUnavailableException("No se pudo actualizar el producto", e);
        }
    }

    private void updateInReplica(Product product, Product previous) throws CatalogUnavailableException{
        try{
            replica.update(product);
        }catch (BusinessServiceUnavailableException e){
            undo(previous);
            throw new CatalogUnavailableException("No se pudo replicar el producto; la operación se revirtió", e);
        }
    }

    private void undo(Product product){
        try {
            principal.update(product);
        }catch(BusinessServiceUnavailableException e){
            log.error("INCONSISTENCIA producto id={} operacion=ACTUALIZAR", product.id().value(), e);
        }
    }

}
