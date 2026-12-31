package ec.cat.bff_product_service.product.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DescriptionTest {

    @Test
    void treatsMissingDescriptionAsEmpty(){
        assertThat(new Description(null).value()).isEqualTo("");
    }

    @Test
    void rejectsDescriptionLongerThan500Characters(){
        assertThatThrownBy(()-> new Description("a".repeat(501)))
                .isInstanceOf(InvalidProductException.class)
                .hasMessage("El campo 'descripcion' admite como máximo 500 caracteres");
    }

    @Test
    void acceptsDescriptionWith500Characters(){
        assertThat(new Description("a".repeat(500)).value().length()).isEqualTo(500);
    }
}