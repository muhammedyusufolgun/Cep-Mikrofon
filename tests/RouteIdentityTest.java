package com.olgun.cepmikrofon;

public final class RouteIdentityTest {
    private static void check(boolean v) {
        if (!v) throw new AssertionError("Unexpected identity match");
    }
    public static void main(String[] args) {
        String address = "12:34:56:78:90:AB", other = "12:34:56:78:90:CD";
        check(RouteIdentity.matches(8,address,"PC",8,address.toLowerCase(),"Renamed PC"));
        check(!RouteIdentity.matches(8,address,"PC",8,other,"PC"));
        // A physical device may switch between A2DP and BLE audio ports.
        check(RouteIdentity.matches(8,address,"PC",26,address,"PC"));
        check(RouteIdentity.matches(0,"","PC",8,address,"PC"));
        check(RouteIdentity.matches(8,"","PC",8,"","PC"));
        check(!RouteIdentity.matches(8,"","PC",8,"","Other PC"));
        check(!RouteIdentity.matches(8,"","",8,"","PC"));
        check(!RouteIdentity.known("02:00:00:00:00:00"));
        check(!RouteIdentity.known("generic"));
        check(RouteIdentity.verified(8,12,address,8,24,address));
        check(!RouteIdentity.verified(8,12,address,8,12,other));
        check(!RouteIdentity.verified(8,12,"",8,24,""));
        check(RouteIdentity.verified(8,12,"",8,12,""));
        check(RouteIdentity.verified(8,12,address,26,12,address));
        check(!RouteIdentity.verified(8,12,"",26,12,""));
        check(RouteIdentity.sameAddress(address,address.toLowerCase()));
        check(!RouteIdentity.nameFallback("PC",address,"PC",other));
        check(RouteIdentity.nameFallback("PC",address,"pc",""));
        System.out.println("Bluetooth identity: physical address, profile migration, strict playback and name fallback verified");
    }
}
