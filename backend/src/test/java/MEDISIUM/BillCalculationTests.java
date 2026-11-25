package MEDISIUM;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class BillCalculationTests {
    @Test
    void totalUsesExactDecimalAdditionAndTwoPaiseScale() {
        Bill bill = new Bill();
        bill.setConsultationFee(new BigDecimal("0.10"));
        bill.setMedicineCharges(new BigDecimal("0.20"));
        bill.setOtherCharges(new BigDecimal("0.30"));

        bill.recalculateTotal();

        assertEquals(new BigDecimal("0.60"), bill.getTotalAmount());
    }

    @Test
    void totalRoundsToCurrencyPrecision() {
        Bill bill = new Bill();
        bill.setConsultationFee(new BigDecimal("12.345"));
        bill.recalculateTotal();
        assertEquals(new BigDecimal("12.35"), bill.getTotalAmount());
    }
}
