package org.lilpekker.lmapregen.util;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchematicNamesTest {

    @Test
    void acceptsAndNormalizesValidNames() {
        assertEquals(Optional.of("spawn"), SchematicNames.normalize("  SPawn "));
        assertEquals(Optional.of("arena_1-test"), SchematicNames.normalize("Arena_1-TEST"));
        assertEquals(Optional.of("a"), SchematicNames.normalize("a"));
        String maxLength = "a".repeat(SchematicNames.MAX_LENGTH);
        assertEquals(Optional.of(maxLength), SchematicNames.normalize(maxLength));
    }

    @Test
    void rejectsInvalidAndDangerousNames() {
        for (String invalid : new String[]{"", "   ", null, "../secret", "..\\secret", "a/b", "a\\b",
                "a.b", "a b", "isim!", "ğüşiöç", "a".repeat(SchematicNames.MAX_LENGTH + 1), "a\u0000b"}) {
            assertTrue(SchematicNames.normalize(invalid).isEmpty(), "Reddedilmeliydi: " + invalid);
        }
    }

    @Test
    void validatesNormalizedNamesOnly() {
        assertTrue(SchematicNames.isValid("gecerli_isim-1"));
        assertFalse(SchematicNames.isValid("Gecersiz"));
        assertFalse(SchematicNames.isValid("../x"));
        assertFalse(SchematicNames.isValid(null));
    }
}
