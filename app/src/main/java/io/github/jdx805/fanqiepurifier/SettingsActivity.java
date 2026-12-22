package io.github.jdx805.fanqiepurifier;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** 模块设置页：总开关、默认打开的底部导航、各项净化开关。修改后强行停止番茄并重开生效。 */
public final class SettingsActivity extends Activity {
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(Config.PREFS, MODE_PRIVATE);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFFF5F6F8);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(28), dp(20), dp(40));
        scroll.addView(root, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("番茄小说净化");
        title.setTextSize(26f);
        title.setTextColor(0xFF1A1A1A);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView note = new TextView(this);
        note.setText("修改开关后请强行停止番茄免费小说并重新打开生效。");
        note.setTextSize(13f);
        note.setTextColor(0xFF7A7A7A);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteLp.topMargin = dp(8);
        noteLp.bottomMargin = dp(20);
        root.addView(note, noteLp);

        addSection(root, "总开关");
        addSwitch(root, Config.K_ENABLED, "启用模块", "关闭后本模块所有功能停用，需重启番茄生效", true);

        addSection(root, "默认打开的底部导航");
        addHint(root, "每次冷启动番茄时自动切到所选底部 tab");
        addDefaultTabChooser(root);

        addSection(root, "功能开关");
        addSwitch(root, Config.K_ADS, "广告源头拦截", "拦截阅读流插页、阅读器全屏广告与激励视频", true);
        addSwitch(root, Config.K_COMMENT_BAR, "章节末互动栏", "移除「开启评论 / 送礼物 / 打赏」互动栏", true);
        addSwitch(root, Config.K_BOTTOM_TABS, "底部「短剧」「赚钱」tab", "在底栏加入时直接拦截这两个 tab", true);
        addSwitch(root, Config.K_FEEDS, "推荐流（书架与「我的」）", "移除推荐标题、瀑布流与推荐背景，保留书城主列表", true);
        addSwitch(root, Config.K_BANNER, "「无广告畅读」卡片", "移除书架顶部无广告畅读专区卡片", true);
        addSwitch(root, Config.K_TOP_TABS, "顶部「圈子」「收藏」tab", "移除书城顶部圈子、收藏 tab", true);
        addSwitch(root, Config.K_READER_AD_BAR, "阅读页「看视频」广告条", "移除阅读页底部各类看视频换权益广告条", true);
        addSwitch(root, Config.K_TOP_PROMO, "阅读页右上角活动胶囊", "移除「去赚更多 / 邀请好友免广告」等胶囊", true);
        addSwitch(root, Config.K_WELFARE, "「福利」悬浮球", "移除书架右侧福利悬浮球", true);
        addSwitch(root, Config.K_AD_CLOSE_HINT, "章节末全屏广告提示", "清空「点击关闭广告并退出小说」提示文案", true);

        setContentView(scroll);
    }

    private void addSection(LinearLayout root, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(14f);
        tv.setTextColor(0xFF888888);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(22);
        lp.bottomMargin = dp(8);
        lp.leftMargin = dp(4);
        root.addView(tv, lp);
    }

    private void addHint(LinearLayout root, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12f);
        tv.setTextColor(0xFF999999);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(4);
        lp.bottomMargin = dp(8);
        root.addView(tv, lp);
    }

    private void addSwitch(LinearLayout root, final String key, String title, String desc, boolean def) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(12), dp(14));
        row.setBackground(cardBackground());
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = dp(8);
        root.addView(row, rowLp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textsLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(texts, textsLp);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(16f);
        t.setTextColor(0xFF1A1A1A);
        texts.addView(t);

        if (desc != null && desc.length() > 0) {
            TextView d = new TextView(this);
            d.setText(desc);
            d.setTextSize(12f);
            d.setTextColor(0xFF8A8A8A);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = dp(2);
            texts.addView(d, dlp);
        }

        Switch sw = new Switch(this);
        sw.setChecked(prefs.getBoolean(key, def));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.edit().putBoolean(key, isChecked).apply();
            }
        });
        row.addView(sw);
    }

    private void addDefaultTabChooser(LinearLayout root) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(8), dp(16), dp(8));
        card.setBackground(cardBackground());
        root.addView(card, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final String[] values = {"auto", "store", "shelf", "mine"};
        final String[] labels = {"自动（按番茄默认）", "书城", "书架", "我的"};
        String current = prefs.getString(Config.K_DEFAULT_TAB, "shelf");

        RadioGroup group = new RadioGroup(this);
        group.setOrientation(RadioGroup.VERTICAL);
        for (int i = 0; i < values.length; i++) {
            final String value = values[i];
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setText(labels[i]);
            rb.setTextSize(16f);
            rb.setTextColor(0xFF1A1A1A);
            rb.setPadding(dp(4), dp(10), dp(4), dp(10));
            rb.setTag(value);
            rb.setChecked(value.equals(current));
            group.addView(rb);
            rb.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    prefs.edit().putString(Config.K_DEFAULT_TAB, value).apply();
                }
            });
        }
        card.addView(group, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private GradientDrawable cardBackground() {
        GradientDrawable d = new GradientDrawable();
        d.setColor(Color.WHITE);
        d.setCornerRadius(dp(14));
        return d;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
