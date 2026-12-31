package ec.cat.bff_product_service.product.domain;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PriceTest {
    @Test
    void rejectsZeroPrice() {
        assertThatThrownBy(() -> new Price(new BigDecimal("0")))
                .isInstanceOf(InvalidProductException.class)
                .hasMessage("El campo 'precio' debe ser mayor que 0");
    }

    @Test
    void rejectsMissingPrice(){
        assertThatThrownBy(() -> new Price(null))
                .isInstanceOf(InvalidProductException.class)
                .hasMessage("El campo 'precio' es obligatorio");
    }

    @Test
    void rejectsNegativePrice(){
        assertThatThrownBy(() -> new Price(new BigDecimal("-3")))
                .isInstanceOf(InvalidProductException.class)
                .hasMessage("El campo 'precio' debe ser mayor que 0");
    }

    @Test
    void rejectsMoreThanTwoDecimals(){
        assertThatThrownBy(()-> new Price(new BigDecimal("59.999")))
                .isInstanceOf(InvalidProductException.class)
                .hasMessage("El campo 'precio' admite como máximo 2 decimales");
    }

    @Test
    void treatsEquivalentAmountsAsEqual(){
        Price price1 = new Price(new BigDecimal("59.9"));
        Price price2 = new Price(new BigDecimal("59.90"));

        assertThat(price1).isEqualTo(price2);
    }
}