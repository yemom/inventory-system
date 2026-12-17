package com.inventory.backend.chapa;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChapaPhoneNumberTest {

    @Test
    void acceptsDocumentedEthiopianLocalMobileFormats() {
        assertEquals("0934046279", ChapaPaymentService.normalizePhone("09 340 462 79"));
        assertEquals("0734046279", ChapaPaymentService.normalizePhone("07-340-462-79"));
    }

    @Test
    void normalizesInternationalEthiopianMobileFormatsToChapaLocalFormat() {
        assertEquals("0934046279", ChapaPaymentService.normalizePhone("+251 934 046 279"));
        assertEquals("0734046279", ChapaPaymentService.normalizePhone("251 734 046 279"));
    }

    @Test
    void leavesAbsentPhoneOptionalAndRejectsInvalidPhoneWithoutChangingIt() {
        assertNull(ChapaPaymentService.normalizePhone("  "));
        assertThrows(ChapaPaymentException.class,
                () -> ChapaPaymentService.normalizePhone("+251 911 234 56"));
        assertThrows(ChapaPaymentException.class,
                () -> ChapaPaymentService.normalizePhone("bank account 0912345678"));
    }
}
