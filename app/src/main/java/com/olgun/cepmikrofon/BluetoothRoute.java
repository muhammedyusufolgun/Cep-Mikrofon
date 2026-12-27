package com.olgun.cepmikrofon;

import android.media.AudioDeviceInfo;
import android.os.Build;

final class BluetoothRoute {
    private BluetoothRoute() {}
    static boolean supported(AudioDeviceInfo d) {
        if (d == null) return false;
        int type = d.getType();
        return type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= 31 &&
                    (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER));
    }
    static String name(AudioDeviceInfo d) { return d.getProductName().toString(); }
    static String address(AudioDeviceInfo d) {
        return Build.VERSION.SDK_INT >= 28 ? d.getAddress() : "";
    }
    static boolean verified(AudioDeviceInfo expected, AudioDeviceInfo actual) {
        return supported(expected) && supported(actual) &&
                RouteIdentity.verified(expected.getType(), expected.getId(), address(expected),
                        actual.getType(), actual.getId(), address(actual));
    }
    static boolean matches(AudioDeviceInfo expected, AudioDeviceInfo actual) {
        return supported(expected) && supported(actual) &&
                (RouteIdentity.matches(expected.getType(), address(expected), name(expected),
                        actual.getType(), address(actual), name(actual)));
    }
}
