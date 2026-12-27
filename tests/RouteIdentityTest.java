package com.olgun.cepmikrofon;

public final class RouteIdentityTest {
    private static void check(boolean v) {
        if (!v) throw new AssertionError("Unexpected identity match");
    }
    public static void main(String[] args) {
        String address = "12:34:56:78:90:AB";
        check(RouteIdentity.matches(8,address,"PC",8,address.toLowerCase(),"Renamed PC"));
        check(!RouteIdentity.matches(8,address,"PC",8,"12:34:56:78:90:CD","PC"));
        check(!RouteIdentity.matches(8,address,"PC",26,address,"PC"));
        check(RouteIdentity.matches(0,"","PC",8,address,"PC"));
        check(RouteIdentity.matches(8,"","PC",8,"","PC"));
        check(!RouteIdentity.matches(8,"","PC",8,"","Other PC"));
        check(!RouteIdentity.matches(8,"","",8,"","PC"));
        check(!RouteIdentity.known("02:00:00:00:00:00"));
        check(RouteIdentity.verified(8,12,address,8,24,address));
        check(!RouteIdentity.verified(8,12,address,8,12,"12:34:56:78:90:CD"));
        check(!RouteIdentity.verified(8,12,"",8,24,""));
        check(RouteIdentity.verified(8,12,"",8,12,""));
        check(!RouteIdentity.verified(8,12,address,26,12,address));
        System.out.println("Bluetooth identity: stable address, changed name, incompatible route and legacy name cases passed");
    }
}
