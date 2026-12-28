package com.irotoha.app;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import androidx.browser.customtabs.CustomTabsIntent;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import org.json.JSONException;

/**
 * 色と葉占いのアプリだけの機能（iPhone の外枠の IrotohaPlugin.swift と同じ名前・同じ返事）
 * ・widget    ウィジェットに出す文を、端末の中に書く
 * ・route     ウィジェット・アイコン長押しからの行き先を1回だけ渡す
 * ・savePhoto 画像を写真（Pictures/色と葉占い）に入れる
 * ・shareFile 共有に渡す画像を、アプリの一時の置き場に書く（Android の画面だけ。送るのは Share の部品）
 * ・アプリの画面でないページ（読みものなど）は、アプリの中のブラウザの画面でひらく
 */
@CapacitorPlugin(name = "Irotoha", permissions = { @Permission(alias = "photo", strings = { Manifest.permission.WRITE_EXTERNAL_STORAGE }) })
public class IrotohaPlugin extends Plugin {

    private static final int MAX = 40_000_000;
    private static final String[] KEEP = { "/terms", "/privacy", "/tokusho", "/odds", "/paid", "/api", "/__" };

    @Override
    public void load() {
        IrotohaLink.listen(() -> notifyListeners("route", new JSObject()));
    }

    @Override
    protected void handleOnDestroy() {
        IrotohaLink.listen(null);
    }

    @PluginMethod
    public void route(PluginCall call) {
        call.resolve(new JSObject().put("name", IrotohaLink.take()));
    }

    @PluginMethod
    public void widget(PluginCall call) {
        try {
            TodayStore.save(getContext(), call.getArray("days", new JSArray()));
        } catch (JSONException e) {
            call.reject("days");
            return;
        }
        TodayWidget.refresh(getContext());
        call.resolve(new JSObject().put("ok", true));
    }

    @PluginMethod
    public void savePhoto(PluginCall call) {
        // Android 10 からは、自分の画像を足すだけなら許可は要らない
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && getPermissionState("photo") != PermissionState.GRANTED) {
            requestPermissionForAlias("photo", call, "photoAnswered");
            return;
        }
        writePhoto(call);
    }

    @PermissionCallback
    private void photoAnswered(PluginCall call) {
        if (getPermissionState("photo") == PermissionState.GRANTED) writePhoto(call);
        else call.resolve(new JSObject().put("ok", false).put("why", "denied"));
    }

    private void writePhoto(PluginCall call) {
        byte[] data = image(call);
        if (data == null) {
            call.reject("data");
            return;
        }
        boolean png = isPng(data);
        String name = "irotoha_" + System.currentTimeMillis() + (png ? ".png" : ".jpg");
        ContentValues row = new ContentValues();
        row.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        row.put(MediaStore.Images.Media.MIME_TYPE, png ? "image/png" : "image/jpeg");
        boolean scoped = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
        if (scoped) {
            row.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/色と葉占い");
            row.put(MediaStore.Images.Media.IS_PENDING, 1);
        }
        ContentResolver resolver = getContext().getContentResolver();
        Uri uri = null;
        try {
            uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, row);
            if (uri == null) throw new IOException("insert");
            try (OutputStream out = resolver.openOutputStream(uri)) {
                if (out == null) throw new IOException("open");
                out.write(data);
            }
            if (scoped) {
                row.clear();
                row.put(MediaStore.Images.Media.IS_PENDING, 0);
                resolver.update(uri, row, null, null);
            }
            call.resolve(new JSObject().put("ok", true).put("why", ""));
        } catch (IOException | RuntimeException e) {
            if (uri != null) resolver.delete(uri, null, null);
            call.resolve(new JSObject().put("ok", false).put("why", "failed"));
        }
    }

    @PluginMethod
    public void shareFile(PluginCall call) {
        byte[] data = image(call);
        if (data == null) {
            call.reject("data");
            return;
        }
        File dir = new File(getContext().getCacheDir(), "share");
        File file = new File(dir, "irotoha" + (isPng(data) ? ".png" : ".jpg"));   // いつも同じ名前に書く（ためない）
        if (!dir.isDirectory() && !dir.mkdirs()) {
            call.reject("dir");
            return;
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(data);
        } catch (IOException e) {
            call.reject("write");
            return;
        }
        call.resolve(new JSObject().put("uri", Uri.fromFile(file).toString()));
    }

    /** 画像（PNG・JPEG を base64 にした字）。画像でなければ null */
    private static byte[] image(PluginCall call) {
        String text = call.getString("data");
        if (text == null || text.length() > MAX) return null;
        byte[] data;
        try {
            data = Base64.decode(text, Base64.DEFAULT);
        } catch (IllegalArgumentException e) {
            return null;
        }
        BitmapFactory.Options look = new BitmapFactory.Options();
        look.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, look);
        return "image/png".equals(look.outMimeType) || "image/jpeg".equals(look.outMimeType) ? data : null;
    }

    private static boolean isPng(byte[] data) {
        return data.length > 1 && data[0] == (byte) 0x89 && data[1] == 'P';
    }

    /** 規約・確率の表・買った本・ログインの道は中のまま。色と葉占いのほかのページは、中のブラウザの画面でひらく。ほかの会社の住所は Capacitor にまかせる */
    @Override
    public Boolean shouldOverrideLoad(Uri url) {
        String host = url.getHost();
        if (!"https".equals(url.getScheme()) || !("irotoha.com".equals(host) || "www.irotoha.com".equals(host))) return null;
        if (staysInApp(url.getPath())) return null;
        try {
            new CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(getActivity(), url);
        } catch (ActivityNotFoundException e) {
            return null;
        }
        return true;
    }

    static boolean staysInApp(String path) {
        if (path == null || path.isEmpty() || path.equals("/") || path.equals("/index.html")) return true;
        for (String keep : KEEP) if (path.equals(keep) || path.startsWith(keep + "/")) return true;
        return false;
    }
}
