package com.irotoha.app;

import android.net.Uri;
import android.os.SystemClock;

/** irotoha:// の住所の読みとり。決まった名前と、メールのログインの4つの印だけを受け、ほかは捨てる */
final class IrotohaLink {

    interface Listener {
        void arrived();
    }

    private static final String[] MAIL = { "apiKey", "oobCode", "mode", "lang" };
    private static String pending = "";
    private static long pendingAt = 0;
    private static Listener listener;

    private IrotohaLink() {}

    /** irotoha://today・irotoha://iro のときだけ、その名前 */
    static String route(Uri uri) {
        String host = uri.getHost();
        if (!"today".equals(host) && !"iro".equals(host)) return null;
        String path = uri.getPath();
        boolean plain = (path == null || path.isEmpty() || path.equals("/")) && uri.getQuery() == null && uri.getFragment() == null;
        return plain ? host : null;
    }

    /** irotoha://open?… を、アプリの中でひらく住所に（ひらく先はいつも irotoha.com） */
    static String mail(Uri uri) {
        if (!"open".equals(uri.getHost())) return null;
        Uri.Builder out = Uri.parse("https://irotoha.com/?source=android").buildUpon();
        boolean code = false;
        for (String key : MAIL) {
            String value = uri.getQueryParameter(key);
            if (value == null || !value.matches("[A-Za-z0-9_-]{1,400}")) continue;
            out.appendQueryParameter(key, value);
            if (key.equals("oobCode")) code = true;
        }
        return code ? out.build().toString() : null;
    }

    static synchronized void listen(Listener to) {
        listener = to;
    }

    static void set(String name) {
        Listener to;
        synchronized (IrotohaLink.class) {
            pending = name;
            pendingAt = SystemClock.elapsedRealtime();
            to = listener;
        }
        if (to != null) to.arrived();
    }

    /** 覚えている行き先を1回だけ渡す（5分より前のものは捨てる）。無ければ "" */
    static synchronized String take() {
        String name = pending;
        pending = "";
        return SystemClock.elapsedRealtime() - pendingAt <= 300_000 ? name : "";
    }
}
