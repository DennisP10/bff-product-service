package ec.cat.bff_product_service.product.domain;

public record Description(String value) {
    public Description{
        if(value == null){
            value = "";
        }

        if(value.length() > 500){
            throw new InvalidProductException("El campo 'descripcion' admite como máximo 500 caracteres");
        }
    }
}
