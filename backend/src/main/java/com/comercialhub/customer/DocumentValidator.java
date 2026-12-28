package com.comercialhub.customer;

public final class DocumentValidator {

    private DocumentValidator() {
    }

    public static boolean isValid(String digits) {
        if (digits == null) {
            return false;
        }
        return switch (digits.length()) {
            case 11 -> isValidCpf(digits);
            case 14 -> isValidCnpj(digits);
            default -> false;
        };
    }

    private static boolean isValidCpf(String cpf) {
        if (allSame(cpf)) {
            return false;
        }
        int first = checkDigit(cpf, 9, new int[]{10, 9, 8, 7, 6, 5, 4, 3, 2});
        int second = checkDigit(cpf, 10, new int[]{11, 10, 9, 8, 7, 6, 5, 4, 3, 2});
        return cpf.charAt(9) - '0' == first && cpf.charAt(10) - '0' == second;
    }

    private static boolean isValidCnpj(String cnpj) {
        if (allSame(cnpj)) {
            return false;
        }
        int first = checkDigit(cnpj, 12, new int[]{5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2});
        int second = checkDigit(cnpj, 13, new int[]{6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2});
        return cnpj.charAt(12) - '0' == first && cnpj.charAt(13) - '0' == second;
    }

    private static int checkDigit(String value, int length, int[] weights) {
        int sum = 0;
        for (int index = 0; index < length; index++) {
            sum += (value.charAt(index) - '0') * weights[index];
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }

    private static boolean allSame(String value) {
        return value.chars().allMatch(character -> character == value.charAt(0));
    }
}
