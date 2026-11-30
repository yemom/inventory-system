package com.inventory.backend.chapa;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChapaStatusMapperTest {

    @Test
    void successMapsToCompleted() {
        assertEquals(ChapaTransaction.Status.COMPLETED, ChapaStatusMapper.toInternal("success"));
        assertEquals(ChapaTransaction.Status.COMPLETED, ChapaStatusMapper.toInternal("SUCCESS"));
        assertEquals(ChapaTransaction.Status.COMPLETED, ChapaStatusMapper.toInternal(" success "));
        assertEquals(ChapaTransaction.Status.COMPLETED, ChapaStatusMapper.toInternal("successful"));
    }

    @Test
    void pendingMapsToPending() {
        assertEquals(ChapaTransaction.Status.PENDING, ChapaStatusMapper.toInternal("pending"));
        assertEquals(ChapaTransaction.Status.PENDING, ChapaStatusMapper.toInternal("PENDING"));
    }

    @Test
    void failedMapsToFailed() {
        assertEquals(ChapaTransaction.Status.FAILED, ChapaStatusMapper.toInternal("failed"));
    }

    @Test
    void cancelledVariantsMapToCancelled() {
        assertEquals(ChapaTransaction.Status.CANCELLED, ChapaStatusMapper.toInternal("cancelled"));
        assertEquals(ChapaTransaction.Status.CANCELLED, ChapaStatusMapper.toInternal("canceled"));
    }

    @Test
    void expiredMapsToExpired() {
        assertEquals(ChapaTransaction.Status.EXPIRED, ChapaStatusMapper.toInternal("expired"));
    }

    @Test
    void unknownAndGarbageMapToUnknown() {
        assertEquals(ChapaTransaction.Status.UNKNOWN, ChapaStatusMapper.toInternal("unknown"));
        assertEquals(ChapaTransaction.Status.UNKNOWN, ChapaStatusMapper.toInternal("SUCCESS_BUT_NOT_REALLY"));
        assertEquals(ChapaTransaction.Status.UNKNOWN, ChapaStatusMapper.toInternal(""));
        assertEquals(ChapaTransaction.Status.UNKNOWN, ChapaStatusMapper.toInternal(null));
        assertEquals(ChapaTransaction.Status.UNKNOWN, ChapaStatusMapper.toInternal("weird-new-status"));
    }

    @Test
    void completedIsTerminalAndNotReversed() {
        assertFalse(ChapaStatusMapper.isLegalTransition(ChapaTransaction.Status.COMPLETED, ChapaTransaction.Status.FAILED));
        assertFalse(ChapaStatusMapper.isLegalTransition(ChapaTransaction.Status.COMPLETED, ChapaTransaction.Status.PENDING));
        assertTrue(ChapaStatusMapper.isLegalTransition(ChapaTransaction.Status.COMPLETED, ChapaTransaction.Status.COMPLETED));
    }

    @Test
    void pendingCanGoToAnyControlledOutcome() {
        assertTrue(ChapaStatusMapper.isLegalTransition(ChapaTransaction.Status.PENDING, ChapaTransaction.Status.COMPLETED));
        assertTrue(ChapaStatusMapper.isLegalTransition(ChapaTransaction.Status.PENDING, ChapaTransaction.Status.FAILED));
        assertTrue(ChapaStatusMapper.isLegalTransition(ChapaTransaction.Status.PENDING, ChapaTransaction.Status.CANCELLED));
        assertTrue(ChapaStatusMapper.isLegalTransition(ChapaTransaction.Status.PENDING, ChapaTransaction.Status.EXPIRED));
        assertTrue(ChapaStatusMapper.isLegalTransition(ChapaTransaction.Status.PENDING, ChapaTransaction.Status.UNKNOWN));
    }

    @Test
    void terminalFailureStatesCannotComplete() {
        assertFalse(ChapaStatusMapper.isLegalTransition(ChapaTransaction.Status.FAILED, ChapaTransaction.Status.COMPLETED));
        assertFalse(ChapaStatusMapper.isLegalTransition(ChapaTransaction.Status.CANCELLED, ChapaTransaction.Status.COMPLETED));
        assertFalse(ChapaStatusMapper.isLegalTransition(ChapaTransaction.Status.EXPIRED, ChapaTransaction.Status.COMPLETED));
    }
}
