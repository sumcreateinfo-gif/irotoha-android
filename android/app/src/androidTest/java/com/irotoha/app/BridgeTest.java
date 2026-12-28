package com.irotoha.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import android.webkit.WebView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

/** 本番のサイトをひらいた画面の中から、外枠の橋を Web と同じ呼び方で呼ぶ（仮の端末の中だけ。何も送らない） */
@RunWith(AndroidJUnit4.class)
public class BridgeTest {

    private static final String PNG = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";
    private ActivityScenario<MainActivity> scene;

    private String js(String code) throws Exception {
        String[] out = new String[1];
        CountDownLatch done = new CountDownLatch(1);
        scene.onActivity((activity) -> {
            WebView view = activity.getBridge().getWebView();
            view.evaluateJavascript(code, (value) -> {
                out[0] = value;
                done.countDown();
            });
        });
        assertTrue("画面が答えない", done.await(20, TimeUnit.SECONDS));
        return out[0];
    }

    private void until(String code) throws Exception {
        for (int i = 0; i < 60; i++) {
            if ("true".equals(js(code))) return;
            Thread.sleep(1000);
        }
        throw new AssertionError("待っても、こうならない：" + code + "　いま：" + js("location.href"));
    }

    private JSONObject call(String plugin, String method, JSONObject args) throws Exception {
        js("window.__r=null;Capacitor.nativePromise('" + plugin + "','" + method + "'," + args + ").then(function(r){__r={ok:r||{}}},function(e){__r={ng:String(e&&e.message||e)}});1");
        until("!!window.__r");
        JSONObject r = new JSONObject(js("window.__r"));
        assertFalse(method + " が失敗：" + r, r.has("ng"));
        return r.getJSONObject("ok");
    }

    @Test
    public void bridge() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        scene = ActivityScenario.launch(MainActivity.class);
        until("location.hostname==='irotoha.com'&&document.readyState==='complete'&&!!(window.Capacitor&&Capacitor.nativePromise)");
        for (String name : new String[] { "Irotoha", "LocalNotifications", "Haptics", "Share", "NativePurchases", "SocialLogin" }) {
            assertEquals(name + " が入っている", "true", js("Capacitor.PluginHeaders.some(function(h){return h.name==='" + name + "'})"));
        }

        // Google のログイン：部品が用意できるところまで（番号は作り物。アカウントを選ぶ画面は、本物の番号と鍵の登録のあとに実機で見る）
        call("SocialLogin", "initialize", new JSONObject().put("google", new JSONObject().put("webClientId", "1-test.apps.googleusercontent.com").put("mode", "online")));

        // 行き先は1回だけ渡る（Web が先に受けとっていることもあるので、入れ直して確かめる）
        IrotohaLink.set("iro");
        assertEquals("iro", call("Irotoha", "route", new JSONObject()).getString("name"));
        assertEquals("", call("Irotoha", "route", new JSONObject()).getString("name"));

        // ウィジェットの文：今日の分だけが出る。変な行は捨てる
        String today = LocalDate.now().toString();
        JSONArray days = new JSONArray()
            .put(new JSONObject().put("d", today).put("name", "カンデリオ").put("color", "若草色").put("hex", "#C3D825").put("word", "ひらく").put("line", "深呼吸をひとつ。今日のはじまりです。"))
            .put(new JSONObject().put("d", "x").put("hex", "red"));
        assertTrue(call("Irotoha", "widget", new JSONObject().put("days", days)).getBoolean("ok"));
        assertEquals("若草色", TodayStore.today(context).getString("color"));

        // 写真
        assertTrue(call("Irotoha", "savePhoto", new JSONObject().put("data", PNG)).getBoolean("ok"));
        try (Cursor c = context.getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null, MediaStore.Images.Media.DISPLAY_NAME + " LIKE 'irotoha_%'", null, null)) {
            assertTrue("写真に入っている", c != null && c.getCount() > 0);
        }
        assertTrue(call("Irotoha", "shareFile", new JSONObject().put("data", PNG)).getString("uri").startsWith("file:///"));

        // お知らせの予約（ちょうどの時刻の設定画面を出さない形）
        assertEquals("granted", call("LocalNotifications", "checkPermissions", new JSONObject()).getString("display"));
        String at = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString().replace("Z", ".000Z");
        JSONObject note = new JSONObject().put("id", 71002).put("title", "色と葉占い").put("body", "試し").put("isExactNotification", false)
            .put("schedule", new JSONObject().put("at", at).put("allowWhileIdle", true));
        call("LocalNotifications", "schedule", new JSONObject().put("notifications", new JSONArray().put(note)));
        assertEquals(1, call("LocalNotifications", "getPending", new JSONObject()).getJSONArray("notifications").length());
        call("LocalNotifications", "cancel", new JSONObject().put("notifications", new JSONArray().put(new JSONObject().put("id", 71002))));
        assertEquals(0, call("LocalNotifications", "getPending", new JSONObject()).getJSONArray("notifications").length());
    }

    @Test
    public void links() {
        assertEquals("today", IrotohaLink.route(Uri.parse("irotoha://today")));
        assertNull(IrotohaLink.route(Uri.parse("irotoha://today?x=1")));
        assertNull(IrotohaLink.route(Uri.parse("irotoha://settings")));
        String web = IrotohaLink.mail(Uri.parse("irotoha://open?apiKey=a&oobCode=b_-1&mode=signIn&lang=ja&continueUrl=https://example.com"));
        assertNotNull(web);
        assertTrue(web.startsWith("https://irotoha.com/?source=android&") && web.contains("oobCode=b_-1") && !web.contains("example"));
        assertNull(IrotohaLink.mail(Uri.parse("irotoha://open?mode=signIn")));
        assertNull(IrotohaLink.mail(Uri.parse("irotoha://evil?oobCode=b")));
        assertTrue(IrotohaPlugin.staysInApp("/") && IrotohaPlugin.staysInApp("/privacy/") && IrotohaPlugin.staysInApp("/api/auth/line/start"));
        assertFalse(IrotohaPlugin.staysInApp("/spirits/") || IrotohaPlugin.staysInApp("/apix"));
    }
}
