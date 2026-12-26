package com.mmwtl.bars;

import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;

public final class OneOsRegistry {
    private OneOsRegistry() {}

    /** Only fill a vacant slot. Launcher3 or the stock dock may have taken it since boot. */
    public static boolean missing(IBinder manager, int type, IBinder ours) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken("com.geely.lib.oneosapi.IServiceManager");
            data.writeInt(type);
            if (!manager.transact(2, data, reply, 0)) return false;
            reply.readException();
            IBinder current = reply.readStrongBinder();
            boolean missing = current == null || !current.isBinderAlive();
            LauncherTrace.event("wake service=" + type + " owner="
                    + (missing ? "missing" : current == ours ? "Atlas" : "other"));
            return missing;
        } catch (RemoteException | RuntimeException e) {
            LauncherTrace.event("wake lookup failed " + type + " " + e.getClass().getSimpleName());
            return false;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }
}
