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

    /** Scenario del download simulato: null = normale, "stale" = perse ferme a settembre. */
    public static volatile String SCENARIO = null;

    /** Come il chip con il comando 26 ("PK"): solo la rubrica (stato 2 per voce, poi 1). */
    static void simulateDownload() {
        String[][] book = {{"Mario Rossi", "3331234567"}, {"Anna Ferrari", "+393394455667"}, {"Officina", "0301234567"}, {"", "3480001122"}};
        for (String[] e : book) {
            sendOnce(2, 29, new int[]{2}, null);
            sendOnce(2, 22, null, e);
        }
        sendOnce(2, 29, new int[]{1}, null);
    }

    /** Come il chip con i comandi 35/36/37 ("PH"/"PI"/"PJ"): una lista del registro (stato 4 per voce, poi 3). */
    static void simulateCallList(int command) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy/MM/dd HH:mm:ss", java.util.Locale.ROOT);
        long now = System.currentTimeMillis();
        java.util.List<Object[]> log = new java.util.ArrayList<>();
        int type = command - 34; // 1 effettuate, 2 ricevute, 3 perse
        boolean stale = "stale".equals(SCENARIO);
        if (type == 1) {
            log.add(new Object[]{"", "0301234567", f.format(new java.util.Date(now - 3_600_000L))});
            if (stale) for (int i = 0; i < 15; i++) log.add(new Object[]{"Anna Ferrari", "+393394455667", f.format(new java.util.Date(now - i * 14_400_000L))});
        } else if (type == 2) {
            log.add(new Object[]{"Anna Ferrari", "+393394455667", f.format(new java.util.Date(now - 3_600_000L))});
            if (stale) for (int i = 0; i < 15; i++) log.add(new Object[]{"Anna Ferrari", "+393394455667", f.format(new java.util.Date(now - 7_200_000L - i * 14_400_000L))});
        } else {
            // Nello scenario "stale" le perse sono ferme a settembre (il caso dell'ATOTO).
            log.add(new Object[]{"Mario Rossi", "3331234567", stale ? "2026/09/10 18:30:00" : f.format(new java.util.Date(now))});
            if (!stale) log.add(new Object[]{"", "3480001122", f.format(new java.util.Date(now - 600_000L))});
        }
        for (Object[] e : log) {
            sendOnce(2, 29, new int[]{4}, null);
            sendOnce(2, 35, new int[]{type}, new String[]{(String) e[0], (String) e[1], (String) e[2]});
        }
        sendOnce(2, 29, new int[]{3}, null);
    }

    static synchronized void sendOnce(int module, int code, int[] ints, String[] strings) {
        INTS.put(key(module, code), ints);
        STRINGS.put(key(module, code), strings);
        push(module, code);
        try { Thread.sleep(30); } catch (InterruptedException ignored) { }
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
                    if (id == 2 && c == 23 && strings != null && strings.length > 0) {
                        INTS.put(key(2, 32), new int[]{"1".equals(strings[0]) ? 1 : 0});
                        push(2, 32);
                    } else if (id == 2 && c == 26) {
                        new Thread(ToolkitService::simulateDownload).start();
                    } else if (id == 2 && c >= 35 && c <= 37) {
                        new Thread(() -> simulateCallList(c)).start();
                    }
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
