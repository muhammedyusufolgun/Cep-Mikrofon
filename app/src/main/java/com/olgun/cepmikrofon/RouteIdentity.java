package com.olgun.cepmikrofon;

/** Persist physical identity, verify the current audio port before every speech frame. */
final class RouteIdentity {
    private RouteIdentity() {}

    static boolean sameAddress(String a, String b) {
        return known(a) && known(b) && a.equalsIgnoreCase(b);
    }
    static boolean nameFallback(String expectedName, String expectedAddress, String actualName, String actualAddress) {
        return !(known(expectedAddress) && known(actualAddress)) &&
                expectedName != null && !expectedName.isEmpty() && expectedName.equalsIgnoreCase(actualName);
    }

    static boolean matches(int expectedType, String expectedAddress, String expectedName,
                           int actualType, String actualAddress, String actualName) {
        if (sameAddress(expectedAddress,actualAddress)) return true;
        if (expectedType != 0 && expectedType != actualType) return false;
        return nameFallback(expectedName,expectedAddress,actualName,actualAddress);
    }

    static boolean verified(int expectedType, int expectedId, String expectedAddress,
                            int actualType, int actualId, String actualAddress) {
        if (known(expectedAddress) && known(actualAddress))
            return sameAddress(expectedAddress,actualAddress);
        return expectedType == actualType && expectedId == actualId;
    }

    static boolean known(String address) {
        return address != null && address.matches("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")
                && !"00:00:00:00:00:00".equals(address) && !"02:00:00:00:00:00".equals(address);
    }
}
