package com.olgun.cepmikrofon;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.companion.AssociationInfo;
import android.companion.CompanionDeviceManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

/** Android 17 exposes a public connection request for companion-associated bonded devices. */
final class BluetoothConnect {
    private BluetoothConnect() {}
    static boolean supported(Context context) {
        return Build.VERSION.SDK_INT >= 37 &&
                context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP);
    }

    static boolean associated(Context context, String address) {
        if (Build.VERSION.SDK_INT < 33 || !supported(context) || !RouteIdentity.known(address)) return false;
        CompanionDeviceManager manager = context.getSystemService(CompanionDeviceManager.class);
        if (manager == null) return false;
        try {
            for (AssociationInfo info : manager.getMyAssociations()) {
                if (info.getDeviceMacAddress() != null &&
                        RouteIdentity.sameAddress(address,info.getDeviceMacAddress().toString())) return true;
            }
        } catch (RuntimeException ignored) {}
        return false;
    }

    @SuppressLint("MissingPermission")
    static boolean request(Context context, BluetoothDevice device) {
        if (!supported(context) || device == null) return false;
        try {
            if (device.getBondState() != BluetoothDevice.BOND_BONDED || !associated(context,device.getAddress()))
                return false;
            // connect() is public starting on API 37. The guard avoids calling any hidden
            // method on earlier systems while allowing compilation against the stable SDK 35.
            Object result = BluetoothDevice.class.getMethod("connect").invoke(device);
            return result instanceof Integer && ((Integer) result) == 0;
        } catch (ReflectiveOperationException | RuntimeException failed) {
            return false;
        }
    }
}
