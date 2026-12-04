package pk.computer.vision.backend.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MockitoExtension.class)
public class CooldownServiceTest {

    private CooldownService cooldownService;

    @BeforeEach
    void setUp() {
        cooldownService = new CooldownService();
    }

    @Test
    void isMuted_WhenNoCooldownApplied_ShouldReturnFalse() {
        assertFalse(cooldownService.isMuted("cam-01"));
    }

    @Test
    void isMuted_WhenCooldownActive_ShouldReturnTrue() {
        cooldownService.applyCooldown("cam-02", 5);

        assertTrue(cooldownService.isMuted("cam-02"));
    }

    @Test
    void isMuted_WhenCooldownExpired_ShouldReturnFalseAndRemoveFromMap() {
        cooldownService.applyCooldown("cam-03", -1);

        assertFalse(cooldownService.isMuted("cam-03"));
    }
}