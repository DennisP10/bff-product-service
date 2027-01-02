package ec.cat.bff_product_service.product.application;

import ec.cat.bff_product_service.product.domain.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DeleteProduct {
    private static final Logger log = LoggerFactory.getLogger(DeleteProduct.class);

    private final BusinessProductService principal;
    private final BusinessProductService replica;

    public DeleteProduct(BusinessProductService principal, BusinessProductService replica){
        this.principal = principal;
        this.replica = replica;
    }

    public void execute(ProductId id)throws CatalogUnavailableException, ProductNotFoundException{
        Product previousProduct =  findProduct(id);

        deleteInPrincipal(id);
        deleteInReplica(id, previousProduct);
    }

    private Product findProduct(ProductId id) throws CatalogUnavailableException, ProductNotFoundException {
        try {
            return principal.find(id)
                    .orElseThrow(() -> new ProductNotFoundException("No existe un producto con ese id"));
        } catch (BusinessServiceUnavailableException e) {
            throw new CatalogUnavailableException("No se pudo eliminar el producto", e);
        }
    }

    private void deleteInPrincipal(ProductId id) throws CatalogUnavailableException{
        try{
            principal.delete(id);
        }catch(BusinessServiceUnavailableException e){
            throw new CatalogUnavailableException("No se pudo eliminar el producto", e);
        }
    }

    private void deleteInReplica(ProductId id, Product previous) throws  CatalogUnavailableException{
        try{
            replica.delete(id);
        }catch (BusinessServiceUnavailableException e){
            undo(previous);
            throw new CatalogUnavailableException("No se pudo replicar el producto; la operación se revirtió", e);
        }
    }

    private void undo(Product product){
        try{
            principal.create(product);
        }catch (BusinessServiceUnavailableException e){
            log.error("INCONSISTENCIA producto id={} operacion=ELIMINAR", product.id().value(), e);
        }
    }

}
