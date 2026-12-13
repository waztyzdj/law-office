package com.lawoffice.util;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IdentityCardUtilsTest {
    @ParameterizedTest
    @CsvSource({
            "11010519491231002X, true",
            "11010519491231002x, true",
            "110105491231002, true",
            "110105200002290021, true",
            "110105194912310021, false",
            "110105200102290029, false",
            "110105209912310029, false",
            "990105194912310023, false",
            "110105990230002, false",
            "ID-001, false"
    })
    void validatesCurrentAndLegacyNumbers(String number, boolean expected) {
        assertEquals(expected, IdentityCardUtils.isValid(number));
    }
}
