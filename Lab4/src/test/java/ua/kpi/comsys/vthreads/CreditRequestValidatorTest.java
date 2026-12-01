package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class CreditRequestValidatorTest {

    private static final BigDecimal AMOUNT = new BigDecimal("50000.00");

    @ParameterizedTest
    @ValueSource(strings = {"0000000000", "1234567890", "9999999999"})
    void acceptsTenDigitTaxId(String taxId) {
        assertDoesNotThrow(() -> CreditRequestValidator.validate(new CreditRequest(taxId, AMOUNT, 12)));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "123456789", "12345678901", "12345abcde", "12345 6789", "+380123456",
            "١٢٣٤٥٦٧٨٩٠"})
    void rejectsInvalidTaxId(String taxId) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> CreditRequestValidator.validate(new CreditRequest(taxId, AMOUNT, 12)));
        assertTrue(e.getMessage().contains("taxId"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1000.00", "1000", "1000.01", "500000.50", "999999.99", "1000000.00"})
    void acceptsAmountWithinRange(String amount) {
        assertDoesNotThrow(() -> CreditRequestValidator.validate(
                new CreditRequest("1234567890", new BigDecimal(amount), 12)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"999.99", "0", "-5000.00", "1000000.01", "2000000"})
    void rejectsAmountOutOfRange(String amount) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> CreditRequestValidator.validate(new CreditRequest("1234567890", new BigDecimal(amount), 12)));
        assertTrue(e.getMessage().contains("requestedAmount"));
    }

    @Test
    void rejectsNullAmount() {
        assertThrows(IllegalArgumentException.class,
                () -> CreditRequestValidator.validate(new CreditRequest("1234567890", null, 12)));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 60, 120})
    void acceptsTermWithinRange(int term) {
        assertDoesNotThrow(() -> CreditRequestValidator.validate(new CreditRequest("1234567890", AMOUNT, term)));
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, -1, 0, 121, 360})
    void rejectsTermOutOfRange(int term) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> CreditRequestValidator.validate(new CreditRequest("1234567890", AMOUNT, term)));
        assertTrue(e.getMessage().contains("termMonths"));
    }

    @Test
    void rejectsNullRequest() {
        assertThrows(IllegalArgumentException.class, () -> CreditRequestValidator.validate(null));
    }
}
