package io.github.jdx805.fanqiepurifier;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;

/**
 * 模块设置（在模块 App 的 SharedPreferences "settings" 中保存），
 * 宿主进程（番茄）通过导出的 ConfigProvider 读取快照。
 */
final class Config {
    static final String AUTHORITY = "io.github.jdx805.fanqiepurifier.settings";
    static final String PREFS = "settings";

    static final String K_ENABLED = "enabled";
    static final String K_DEFAULT_TAB = "default_tab"; // auto / store / shelf / mine
    static final String K_ADS = "ads";
    static final String K_COMMENT_BAR = "comment_bar";
    static final String K_BOTTOM_TABS = "bottom_tabs";
    static final String K_FEEDS = "feeds";
    static final String K_BANNER = "banner";
    static final String K_TOP_TABS = "top_tabs";
    static final String K_READER_AD_BAR = "reader_ad_bar";
    static final String K_TOP_PROMO = "top_promo";
    static final String K_WELFARE = "welfare";
    static final String K_AD_CLOSE_HINT = "ad_close_hint";

    static volatile boolean enabled = true;
    static volatile String defaultTab = "shelf";
    static volatile boolean ads = true;
    static volatile boolean commentBar = true;
    static volatile boolean bottomTabs = true;
    static volatile boolean feeds = true;
    static volatile boolean banner = true;
    static volatile boolean topTabs = true;
    static volatile boolean readerAdBar = true;
    static volatile boolean topPromo = true;
    static volatile boolean welfare = true;
    static volatile boolean adCloseHint = true;

    private Config() {
    }

    static void apply(Bundle b) {
        if (b == null) return;
        enabled = b.getBoolean(K_ENABLED, true);
        String tab = b.getString(K_DEFAULT_TAB, "shelf");
        defaultTab = tab == null ? "shelf" : tab;
        ads = b.getBoolean(K_ADS, true);
        commentBar = b.getBoolean(K_COMMENT_BAR, true);
        bottomTabs = b.getBoolean(K_BOTTOM_TABS, true);
        feeds = b.getBoolean(K_FEEDS, true);
        banner = b.getBoolean(K_BANNER, true);
        topTabs = b.getBoolean(K_TOP_TABS, true);
        readerAdBar = b.getBoolean(K_READER_AD_BAR, true);
        topPromo = b.getBoolean(K_TOP_PROMO, true);
        welfare = b.getBoolean(K_WELFARE, true);
        adCloseHint = b.getBoolean(K_AD_CLOSE_HINT, true);
    }

    static Bundle toBundle(android.content.SharedPreferences p) {
        Bundle b = new Bundle();
        b.putBoolean(K_ENABLED, p.getBoolean(K_ENABLED, true));
        b.putString(K_DEFAULT_TAB, p.getString(K_DEFAULT_TAB, "shelf"));
        b.putBoolean(K_ADS, p.getBoolean(K_ADS, true));
        b.putBoolean(K_COMMENT_BAR, p.getBoolean(K_COMMENT_BAR, true));
        b.putBoolean(K_BOTTOM_TABS, p.getBoolean(K_BOTTOM_TABS, true));
        b.putBoolean(K_FEEDS, p.getBoolean(K_FEEDS, true));
        b.putBoolean(K_BANNER, p.getBoolean(K_BANNER, true));
        b.putBoolean(K_TOP_TABS, p.getBoolean(K_TOP_TABS, true));
        b.putBoolean(K_READER_AD_BAR, p.getBoolean(K_READER_AD_BAR, true));
        b.putBoolean(K_TOP_PROMO, p.getBoolean(K_TOP_PROMO, true));
        b.putBoolean(K_WELFARE, p.getBoolean(K_WELFARE, true));
        b.putBoolean(K_AD_CLOSE_HINT, p.getBoolean(K_AD_CLOSE_HINT, true));
        return b;
    }

    /** 宿主进程读取设置；失败时保留默认值（全部开启，默认直达书架）。 */
    static void loadFromProvider(Context ctx) {
        if (ctx == null) return;
        try {
            ContentResolver cr = ctx.getContentResolver();
            Bundle b = cr.call(Uri.parse("content://" + AUTHORITY), "settings", null, null);
            if (b != null) apply(b);
        } catch (Throwable ignored) {
        }
    }
}
