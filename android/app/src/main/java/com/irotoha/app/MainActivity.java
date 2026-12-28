package com.irotoha.app;

import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.WebBackForwardList;
import android.webkit.WebView;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import com.getcapacitor.BridgeActivity;
import com.getcapacitor.WebViewListener;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 色と葉占いの画面。Capacitor の画面に、次の4つを足す
 * ・電波が無いとき：同梱の画面（www/index.html）に、端末の中の「今日の色」を渡す
 * ・irotoha://open：メールのログインのリンクを、アプリの中で終える
 * ・irotoha://today・irotoha://iro：ウィジェットとアイコン長押しからの行き先
 * ・戻る操作：戻る先が無ければ、アプリを後ろに下げる
 */
public class MainActivity extends BridgeActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        registerPlugin(IrotohaPlugin.class);
        bridgeBuilder.addWebViewListener(
            new WebViewListener() {
                @Override
                public void onPageLoaded(WebView view) {
                    if (isCard(view.getUrl())) showCard(view);
                }
            }
        );
        // はじめてひらいたときの行き先だけを受ける（最近使ったアプリから戻ったとき・作り直しのときは、前の行き先を使わない）
        Intent intent = getIntent();
        boolean fresh = savedInstanceState == null && (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0;
        Uri link = fresh ? takeLink(intent) : null;
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        if (getBridge() == null) return;
        if (link != null) handleLink(link);
        if (!online()) openCard();
        getOnBackPressedDispatcher().addCallback(
            this,
            new OnBackPressedCallback(true) {
                @Override
                public void handleOnBackPressed() {
                    WebView view = getBridge().getWebView();
                    if (canGoBack(view)) view.goBack();
                    else moveTaskToBack(true);
                }
            }
        );
    }

    @Override
    protected void onNewIntent(Intent intent) {
        Uri link = takeLink(intent);
        super.onNewIntent(intent);
        if (link != null && getBridge() != null) handleLink(link);
    }

    /** irotoha:// の住所を取り出す。残しておくと、あとで画面を作り直したときに同じ行き先がもう一度ひらくので外す */
    private static Uri takeLink(Intent intent) {
        Uri uri = intent == null ? null : intent.getData();
        if (uri == null || !"irotoha".equalsIgnoreCase(uri.getScheme())) return null;
        intent.setData(null);
        return uri;
    }

    private void handleLink(Uri link) {
        String name = IrotohaLink.route(link);
        if (name != null) {
            IrotohaLink.set(name);
            return;
        }
        String web = IrotohaLink.mail(link);
        if (web != null) getBridge().getWebView().loadUrl(web);
    }

    private static boolean isCard(String url) {
        return url != null && url.startsWith("https://localhost/");
    }

    private static boolean canGoBack(WebView view) {
        if (isCard(view.getUrl()) || !view.canGoBack()) return false;
        WebBackForwardList list = view.copyBackForwardList();
        int before = list.getCurrentIndex() - 1;
        return before >= 0 && !isCard(list.getItemAtIndex(before).getUrl());
    }

    private boolean online() {
        ConnectivityManager manager = getSystemService(ConnectivityManager.class);
        if (manager == null) return true;
        Network network = manager.getActiveNetwork();
        NetworkCapabilities can = network == null ? null : manager.getNetworkCapabilities(network);
        return can != null && can.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    /** 電波が無いとわかっているときは、読みこみを待たせずに同梱の画面を出す */
    private void openCard() {
        String card = getBridge().getErrorUrl();
        if (card != null) getBridge().getWebView().loadUrl(card);
    }

    private void showCard(WebView view) {
        JSONObject data = new JSONObject();
        try {
            data.put("home", getBridge().getServerUrl());
            data.put("today", TodayStore.today(this));
        } catch (JSONException e) {
            return;
        }
        view.evaluateJavascript("window.irotohaCard && irotohaCard(" + data + ")", null);
    }
}
