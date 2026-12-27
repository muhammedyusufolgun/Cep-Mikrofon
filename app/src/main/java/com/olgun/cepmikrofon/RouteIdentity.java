package com.olgun.cepmikrofon;

/** Android audio port IDs are transient; an available hardware address is preferred. */
final class RouteIdentity {
    private RouteIdentity() {}

    static boolean matches(int expectedType, String expectedAddress, String expectedName,
                           int actualType, String actualAddress, String actualName) {
        if (expectedType != 0 && expectedType != actualType) return false;
        if (known(expectedAddress) && known(actualAddress))
            return expectedAddress.equalsIgnoreCase(actualAddress);
        return expectedName != null && !expectedName.isEmpty() && expectedName.equals(actualName);
    }

    // Names are suitable for reconnect discovery, not for verifying actual playback.
    static boolean verified(int expectedType, int expectedId, String expectedAddress,
                            int actualType, int actualId, String actualAddress) {
        if (expectedType != actualType) return false;
        if (known(expectedAddress) && known(actualAddress))
            return expectedAddress.equalsIgnoreCase(actualAddress);
        return expectedId == actualId;
    }

    static boolean known(String address) {
        return address != null && !address.trim().isEmpty()
                && !"00:00:00:00:00:00".equals(address) && !"02:00:00:00:00:00".equals(address);
    }
}
