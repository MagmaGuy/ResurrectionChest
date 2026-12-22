package com.magmaguy.resurrectionchest.configs;

import org.bukkit.Particle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ParticleSettingTest {
    @Test
    void plainParticlesAreAccepted() {
        assertEquals(Particle.PORTAL, DefaultConfig.resolveParticle("PORTAL"));
        assertEquals(Particle.HEART, DefaultConfig.resolveParticle("HEART"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"DUST", "BLOCK", "ITEM", "NOT_A_PARTICLE", ""})
    void particlesThatNeedDataOrDoNotExistAreRejected(String name) {
        assertNull(DefaultConfig.resolveParticle(name));
    }
}
