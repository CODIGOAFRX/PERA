package com.peraerp.identity.auth;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class FactorKeysTest {
    @Test void totpVectorAndBinding() {
        var keys = new FactorKeys(Base64.getEncoder().encodeToString(new byte[32]));
        var id = UUID.randomUUID();
        var ciphertext = keys.encrypt(id,"GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        var now = Instant.ofEpochSecond(59);
        assertThat(keys.match(id,ciphertext,"287082",now)).isEqualTo(1);
        assertThat(keys.match(id,ciphertext,"287082",now.plusSeconds(90))).isNegative();
        assertThat(keys.match(id,ciphertext,"bad",now)).isNegative();
        assertThatThrownBy(() -> keys.match(UUID.randomUUID(),ciphertext,"287082",now))
                .isInstanceOf(IllegalStateException.class);
    }
}
