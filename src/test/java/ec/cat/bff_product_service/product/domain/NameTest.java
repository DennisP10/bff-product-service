package ec.cat.bff_product_service.product.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NameTest {
    @Test
    void rejectsMissingName(){
        assertThatThrownBy(()-> new Name(null))
                .isInstanceOf(InvalidProductException.class)
                .hasMessage("El campo 'nombre' es obligatorio");
    }

    @Test
    void rejectsBlankName(){
        assertThatThrownBy(()-> new Name(" "))
                .isInstanceOf(InvalidProductException.class)
                .hasMessage("El campo 'nombre' es obligatorio");
    }

    @Test
    void rejectsNameLongerThan100Characters(){
        assertThatThrownBy(() -> new Name("a".repeat(101)))
                .isInstanceOf(InvalidProductException.class)
                .hasMessage("El campo 'nombre' debe tener entre 1 y 100 caracteres");
    }

    @Test
    void acceptsNameWith100Characters(){
        Name name = new Name("a".repeat(100));

        assertThat(name.value().length()).isEqualTo(100);
    }

    @Test
    void removesSurroundingSpaces(){
        Name name = new Name(" Mouse ");

        assertThat(name.value()).isEqualTo("Mouse");
    }
}