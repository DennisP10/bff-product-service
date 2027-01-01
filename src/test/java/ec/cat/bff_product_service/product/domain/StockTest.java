package ec.cat.bff_product_service.product.domain;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StockTest {

    @Test

    void rejectsNegativeStock(){
        assertThatThrownBy(()-> new Stock(-1))
                .isInstanceOf(InvalidProductException.class)
                .hasMessage("El campo 'stock' debe ser mayor o igual a 0");
    }

    @Test
    void acceptsZeroStock(){
        Stock stock = new Stock(0);
        assertThat(stock.value()).isEqualTo(0);
    }
}