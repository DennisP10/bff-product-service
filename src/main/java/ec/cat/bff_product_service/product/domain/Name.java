package ec.cat.bff_product_service.product.domain;

public record Name(String value) {
    public Name{
        if(value == null || value.isBlank()){
            throw new InvalidProductException("El campo 'nombre' es obligatorio");
        }

        value = value.strip();

        if(value.length() > 100){
            throw new InvalidProductException("El campo 'nombre' debe tener entre 1 y 100 caracteres");
        }
    }
}
