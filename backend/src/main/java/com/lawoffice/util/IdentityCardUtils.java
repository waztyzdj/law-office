package com.lawoffice.util;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Locale;

public final class IdentityCardUtils {
    private static final int[] ID_CARD_WEIGHTS = {7,9,10,5,8,4,2,1,6,3,7,9,10,5,8,4,2};
    private static final char[] ID_CARD_CHECKS = {'1','0','X','9','8','7','6','5','4','3','2'};

    private IdentityCardUtils() {}

    /** 对非空身份证号校验日期与校验位，兼容15位旧证号码。 */
    public static boolean isValid(String value) {
        if (value == null) return false;
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        String identityNumber = normalized;
        if (normalized.matches("\\d{15}")) {
            String base = normalized.substring(0, 6) + "19" + normalized.substring(6);
            identityNumber = base + identityCheckCharacter(base);
        }
        if (!identityNumber.matches("\\d{17}[\\dX]")) return false;
        if (!identityNumber.matches("(?:1[1-5]|2[1-3]|3[1-7]|4[1-6]|5[0-4]|6[1-5]|71|8[12]|91).*")) return false;
        try {
            LocalDate birthDate = LocalDate.of(Integer.parseInt(identityNumber.substring(6, 10)),
                    Integer.parseInt(identityNumber.substring(10, 12)),
                    Integer.parseInt(identityNumber.substring(12, 14)));
            if (birthDate.getYear() < 100 || birthDate.isAfter(LocalDate.now())) return false;
        } catch (DateTimeException | NumberFormatException ex) {
            return false;
        }
        return identityNumber.charAt(17) == identityCheckCharacter(identityNumber.substring(0, 17));
    }

    /** 计算居民身份证的模11校验位。 */
    private static char identityCheckCharacter(String first17) {
        int weightedSum = 0;
        for (int index = 0; index < ID_CARD_WEIGHTS.length; index++) {
            weightedSum += Character.digit(first17.charAt(index), 10) * ID_CARD_WEIGHTS[index];
        }
        return ID_CARD_CHECKS[weightedSum % ID_CARD_CHECKS.length];
    }
}
