package app;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Imita IRemoteToolkit/IRemoteModule di com.syu.ms: registra i callback e invia i valori impostati. */
public class ToolkitService extends Service {
    static final String TAG = "FakeFyt";
    public static final Map<String, int[]> INTS = new HashMap<>();
    public static final Map<String, String[]> STRINGS = new HashMap<>();
    public static final Map<String, List<IBinder>> CALLBACKS = new HashMap<>();

    static {
        INTS.put("2:9", new int[]{2});      // telefono collegato, inattivo
        STRINGS.put("2:7", new String[]{"Pixel"});
        INTS.put("0:4", new int[]{0});      // fari spenti
        INTS.put("4:2", new int[]{20});     // volume
    }

    static String key(int module, int code) { return module + ":" + code; }

    /** Invia un aggiornamento ai callback registrati per (modulo, codice). */
    public static synchronized void push(int module, int code) {
        List<IBinder> list = CALLBACKS.get(key(module, code));
        if (list == null) return;
        for (IBinder cb : list) send(cb, module, code);
    }

    static void send(IBinder cb, int module, int code) {
        Parcel data = Parcel.obtain();
        try {
            data.writeInterfaceToken("com.syu.ipc.IModuleCallback");
            data.writeInt(code);
            data.writeIntArray(INTS.get(key(module, code)));
            data.writeFloatArray(null);
            data.writeStringArray(STRINGS.get(key(module, code)));
            cb.transact(1, data, null, IBinder.FLAG_ONEWAY);
        } catch (RemoteException e) {
            Log.w(TAG, "callback", e);
        } finally {
            data.recycle();
        }
    }

    static class Module extends Binder {
        final int id;
        Module(int id) { this.id = id; }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) return super.onTransact(code, data, reply, flags);
            data.enforceInterface("com.syu.ipc.IRemoteModule");
            switch (code) {
                case 1: { // cmd
                    int c = data.readInt();
                    int[] ints = data.createIntArray();
                    data.createFloatArray();
                    String[] strings = data.createStringArray();
                    Log.i(TAG, "cmd m" + id + " " + c + " " + java.util.Arrays.toString(ints) + " " + java.util.Arrays.toString(strings));
                    break;
                }
                case 3: { // register
                    IBinder cb = data.readStrongBinder();
                    int c = data.readInt();
                    int update = data.readInt();
                    synchronized (ToolkitService.class) {
                        List<IBinder> list = CALLBACKS.get(key(id, c));
                        if (list == null) CALLBACKS.put(key(id, c), list = new ArrayList<>());
                        list.add(cb);
                    }
                    if (update == 1 && (INTS.containsKey(key(id, c)) || STRINGS.containsKey(key(id, c)))) send(cb, id, c);
                    break;
                }
                default:
                    break;
            }
            if (reply != null) reply.writeNoException();
            return true;
        }
    }

    private final Map<Integer, Module> modules = new HashMap<>();

    private final Binder toolkit = new Binder() {
        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code != 1) return super.onTransact(code, data, reply, flags);
            data.enforceInterface("com.syu.ipc.IRemoteToolkit");
            int id = data.readInt();
            Module m;
            synchronized (modules) {
                m = modules.get(id);
                if (m == null) modules.put(id, m = new Module(id));
            }
            reply.writeNoException();
            reply.writeStrongBinder(m);
            return true;
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return toolkit;
    }
}
