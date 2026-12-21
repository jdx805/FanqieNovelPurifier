package io.github.jdx805.fanqiepurifier;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

public final class FanqieNoChapterActions extends XposedModule {
    private static final String TAG = "FanqieNoChapter";
    private static final String HOST = "com.dragon.read";

    private static final String[] CHAPTER_ACTIONS = {"开启评论", "送礼物"};
    private static final String BANNER_KEYWORD = "无广告畅读";
    // 阅读页底部「看视频免30分钟广告 >」
    private static final String READER_AD_KEYWORD = "看视频免30分钟广告";
    // 书架右侧悬浮「福利」球（整颗 GONE）
    private static final String WELFARE_KEYWORD = "福利";
    // 顶部 SlidingTabLayout 中要隐藏的 tab（精确文字匹配，且必须在 SlidingTabLayout 内）
    private static final String[] HIDE_TOP_TABS = {"圈子", "收藏"};
    private static final String TOP_TAB_REASON = "top tab";
    private static final String BOTTOM_TAB = "com.dragon.read.widget.BottomTabBarLayout";
    private static final String FEED_TITLE = "com.dragon.read.component.biz.impl.bookshelf.feed.BSFeedTitleHeaderView";
    private static final String FEED_LAYOUT = "com.dragon.read.component.biz.impl.bookmall.holder.staggeredinfinite.container.StaggeredFeedLayout";
    private static final String RECO_BG = "com.dragon.read.component.biz.impl.bookshelf.recommend.BsRecommendBgView";
    private static final String MAIN_ACTIVITY = "com.dragon.read.pages.main.MainFragmentActivity";
    // 章节末评论/打赏互动栏：开启评论、送礼物、打赏、惊喜都在此容器内
    private static final String COMMENT_BAR = "com.dragon.read.social.comment.reader.a";
    // 书架右侧「福利」悬浮球：UG SDK 的 Compose 挂件层（全屏 overlay），无 TextView 文字可钩
    private static final String PENDANT_HOST_PREFIX = "com.bytedance.ug.sdk.kmp.novel.pendant.";
    // 阅读页右上角活动胶囊（「去赚更多」「邀请好友免广告30天」等）
    private static final String READER_TOP_PROMO_ID_SUFFIX = ":id/h1a";

    private volatile boolean shelfJumped = false;
    private static volatile String currentActivity = "";

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (!HOST.equals(param.getPackageName())) return;
        log("module loaded api=" + getApiVersion());
        ClassLoader loader = param.getClassLoader();
        hookTextViewSetText();
        hookViewGroupAddView();
        hookVisibility();
        hookActivityResume();
        hookMainResume(loader);
        log("hooks installed");
    }

    private void hookTextViewSetText() {
        try {
            final java.lang.reflect.Method m = TextView.class.getMethod("setText", CharSequence.class);
            hook(m).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object arg = chain.getArg(0);
                    if (arg instanceof CharSequence) {
                        String text = arg.toString();
                        if (isAdCloseHint(text)) {
                            // 章节末全屏广告页的返回提示「< 点击关闭广告并退出小说」：清空文案
                            Object[] args = chain.getArgs().toArray();
                            args[0] = "";
                            return chain.proceed(args);
                        } else if (isTopTabText(text)) {
                            final View v = (View) chain.getThisObject();
                            v.post(new Runnable() {
                                @Override public void run() { hideTopTab(v); }
                            });
                        } else if (text.contains(BANNER_KEYWORD)) {
                            final View v = (View) chain.getThisObject();
                            v.post(new Runnable() {
                                @Override public void run() { hideBannerCard(v); }
                            });
                        } else if (isReaderAdText(text)) {
                            hideReaderAdEntry((View) chain.getThisObject(), true);
                        } else if (isWelfareText(text)) {
                            final View v = (View) chain.getThisObject();
                            v.post(new Runnable() {
                                @Override public void run() { hideWelfareBall(v, true); }
                            });
                        } else if (matchesChapterAction(text)) {
                            hideView((View) chain.getThisObject(), text);
                            Object[] args = chain.getArgs().toArray();
                            args[0] = "";
                            return chain.proceed(args);
                        }
                    }
                    return chain.proceed();
                }
            });
        } catch (Throwable t) {
            log("setText hook failed: " + t);
        }
    }

    private void hookViewGroupAddView() {
        XposedInterface.Hooker h = new XposedInterface.Hooker() {
            @Override
            public Object intercept(XposedInterface.Chain chain) throws Throwable {
                Object arg = chain.getArg(0);
                View target = null;
                String reason = null;
                if (arg instanceof View) {
                    View view = (View) arg;
                    String cls = view.getClass().getName();
                    if (isReaderTopPromo(view)) {
                        target = view;
                        reason = "reader top promo";
                    } else if (isPendantHost(cls)) {
                        target = view;
                        reason = "welfare pendant";
                    } else if (COMMENT_BAR.equals(cls)) {
                        target = view;
                        reason = "comment bar";
                    } else if (isReaderAdContainer(cls)) {
                        target = view;
                        reason = "reader ad overlay";
                    } else if (isFeedTarget(cls)) {
                        target = view;
                        reason = cls;
                    } else if (view instanceof TextView && isTopTabText(textOf(view))) {
                        target = view;
                        reason = TOP_TAB_REASON;
                    } else if (view instanceof TextView && textOf(view).contains(BANNER_KEYWORD)) {
                        target = view;
                        reason = BANNER_KEYWORD;
                    } else if (view instanceof TextView && matchesChapterAction(textOf(view))) {
                        target = view;
                        reason = textOf(view);
                    }
                }
                Object result = chain.proceed();
                if (target != null) {
                    if (TOP_TAB_REASON.equals(reason)) hideTopTab(target);
                    else if (BANNER_KEYWORD.equals(reason)) hideBannerCard(target);
                    else hideView(target, reason);
                } else if (arg instanceof View && containsNewTarget((View) arg)) {
                    final View added = (View) arg;
                    added.post(new Runnable() {
                        @Override public void run() { sweepNewTargets(added); }
                    });
                }
                return result;
            }
        };
        try {
            hook(ViewGroup.class.getMethod("addView", View.class)).intercept(h);
            hook(ViewGroup.class.getMethod("addView", View.class, int.class)).intercept(h);
            hook(ViewGroup.class.getMethod("addView", View.class, ViewGroup.LayoutParams.class)).intercept(h);
            hook(ViewGroup.class.getMethod("addView", View.class, int.class, ViewGroup.LayoutParams.class)).intercept(h);
        } catch (Throwable t) {
            log("addView hook failed: " + t);
        }
    }

    private static boolean isReaderAdContainer(String cls) {
        return cls != null && cls.startsWith("com.dragon.read.reader.ad.");
    }

    private static boolean isPendantHost(String cls) {
        return cls != null && cls.startsWith(PENDANT_HOST_PREFIX);
    }

    private static boolean isFeedTarget(String cls) {
        return cls != null && (cls.contains("BSFeedTitleHeaderView")
                || cls.contains("BsRecommendBgView")
                || cls.contains("StaggeredFeedLayout"));
    }

    /**
     * 翻页时应用会把已隐藏的广告位重新 setVisibility(VISIBLE)，这里在设回可见后立即再隐藏。
     */
    private void hookVisibility() {
        try {
            final java.lang.reflect.Method m = View.class.getMethod("setVisibility", int.class);
            hook(m).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    int vis = View.GONE;
                    try {
                        Object a = chain.getArg(0);
                        if (a instanceof Integer) vis = (Integer) a;
                    } catch (Throwable ignored) {
                    }
                    Object result = chain.proceed();
                    if (vis == View.VISIBLE) {
                        final View v = (View) chain.getThisObject();
                        if (isReaderTopPromo(v)) {
                            hideView(v, "reader top promo");
                        } else if (isPendantHost(v.getClass().getName())) {
                            hideView(v, "welfare pendant");
                        } else if (isReaderAdBar(v) && containsNewTarget(v)) {
                            hideView(v, "reader ad entry");
                        } else if (isReaderAdContainer(v.getClass().getName())) {
                            hideView(v, "reader ad overlay");
                        } else if (v instanceof TextView) {
                            String t = textOf(v);
                            if (isReaderAdText(t)) hideReaderAdEntry(v, true);
                            else if (isWelfareText(t)) hideWelfareBall(v, true);
                        } else if (v instanceof ViewGroup && containsNewTarget(v)) {
                            v.post(new Runnable() {
                                @Override public void run() { sweepNewTargets(v); }
                            });
                        }
                    }
                    return result;
                }
            });
        } catch (Throwable t) {
            log("setVisibility hook failed: " + t);
        }
    }

    private void hookActivityResume() {
        try {
            final java.lang.reflect.Method m = Activity.class.getDeclaredMethod("onResume");
            m.setAccessible(true);
            hook(m).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object result = chain.proceed();
                    try {
                        Activity act = (Activity) chain.getThisObject();
                        currentActivity = act.getClass().getName();
                        sweep(act.getWindow().getDecorView());
                    } catch (Throwable ignored) {
                    }
                    return result;
                }
            });
        } catch (Throwable t) {
            log("onResume hook failed: " + t);
        }
    }

    private void hookMainResume(ClassLoader loader) {
        try {
            Class<?> cls = Class.forName(MAIN_ACTIVITY, false, loader);
            final java.lang.reflect.Method m = cls.getDeclaredMethod("onResume");
            hook(m).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object result = chain.proceed();
                    try {
                        final Activity activity = (Activity) chain.getThisObject();
                        activity.getWindow().getDecorView().post(new Runnable() {
                            @Override
                            public void run() {
                                sweep(activity.getWindow().getDecorView());
                                jumpToShelf(activity);
                            }
                        });
                    } catch (Throwable ignored) {
                    }
                    return result;
                }
            });
        } catch (Throwable t) {
            log("main onResume hook skipped: " + t);
        }
    }

    private void sweep(View view) {
        String cls = view.getClass().getName();
        if (isReaderTopPromo(view)) {
            hideView(view, "reader top promo");
            return;
        } else if (isPendantHost(cls)) {
            hideView(view, "welfare pendant");
            return;
        } else if (COMMENT_BAR.equals(cls)) {
            hideView(view, "comment bar");
            return;
        } else if (isReaderAdContainer(cls)) {
            hideView(view, "reader ad overlay");
            return;
        } else if (BOTTOM_TAB.equals(cls)) {
            hideShortSeriesTab((ViewGroup) view);
        } else if (isFeedTarget(cls)) {
            hideView(view, cls);
            return;
        } else if (view instanceof TextView && isTopTabText(textOf(view))) {
            hideTopTab(view);
        } else if (view instanceof TextView && textOf(view).contains(BANNER_KEYWORD)) {
            hideBannerCard(view);
        } else if (view instanceof TextView && isReaderAdText(textOf(view))) {
            hideReaderAdEntry(view, true);
        } else if (view instanceof TextView && isAdCloseHint(textOf(view))) {
            ((TextView) view).setText("");
        } else if (view instanceof TextView && isWelfareText(textOf(view))) {
            hideWelfareBall(view, true);
        } else if (view instanceof TextView && matchesChapterAction(textOf(view))) {
            hideView(view, textOf(view));
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                try {
                    sweep(group.getChildAt(i));
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static final String[] HIDE_BOTTOM_TABS = {"短剧", "赚钱"};

    private void hideShortSeriesTab(ViewGroup bar) {
        for (int i = 0; i < bar.getChildCount(); i++) {
            View child = bar.getChildAt(i);
            for (String label : HIDE_BOTTOM_TABS) {
                if (containsText(child, label)) {
                    hideView(child, "bottom tab [" + label + "]");
                    break;
                }
            }
        }
    }

    private void jumpToShelf(Activity activity) {
        if (shelfJumped) return;
        View root = activity.getWindow().getDecorView();
        View shelf = findText(root, "书架");
        if (shelf == null) return;
        View target = shelf;
        while (target != null && !target.isClickable()) {
            Object parent = target.getParent();
            target = parent instanceof View ? (View) parent : null;
        }
        if (target != null) {
            target.performClick();
            shelfJumped = true;
            log("jumped to shelf");
        }
    }

    private static View findText(View view, String text) {
        if (view instanceof TextView && text.equals(textOf(view))) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean containsText(View view, String text) {
        if (view instanceof TextView && textOf(view).contains(text)) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsText(group.getChildAt(i), text)) return true;
            }
        }
        return false;
    }

    private static boolean matchesChapterAction(String text) {
        if (text == null || text.length() == 0) return false;
        for (String target : CHAPTER_ACTIONS) {
            if (text.contains(target)) return true;
        }
        return false;
    }

    private static String textOf(View view) {
        try {
            return view instanceof TextView ? String.valueOf(((TextView) view).getText()) : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    /**
     * 从命中的文字控件向上找到横幅卡片容器并整体 GONE。
     * 横幅容器特征：宽度接近屏宽、高度 40~400 的中层 ViewGroup（如 #dtc）。
     * 只在该卡片内部隐藏，不波及下方阅读时长/筛选栏。
     */
    private void hideBannerCard(View view) {
        View cur = view;
        View card = null;
        for (int i = 0; i < 8 && cur != null; i++) {
            Object parent = cur.getParent();
            if (!(parent instanceof View)) break;
            View pv = (View) parent;
            int w = pv.getWidth();
            int h = pv.getHeight();
            if (pv instanceof ViewGroup && w >= 800 && h >= 40 && h <= 400) {
                card = pv; // 命中横幅卡片即停，不再上溯，避免误伤外层大容器
                break;
            }
            cur = pv;
        }
        if (card != null) hideView(card, "ad-free banner card");
        else hideView(view, "ad-free banner text");
    }

    private static boolean isTopTabText(String text) {
        if (text == null) return false;
        for (String t : HIDE_TOP_TABS) {
            if (t.equals(text)) return true;
        }
        return false;
    }

    /**
     * 隐藏顶部 tab（圈子/收藏）：先确认文字控件位于 SlidingTabLayout 内（避免误伤别处同名文字），
     * 再从文字控件上溯到最近的、可点击且尺寸合理的 tab 容器（th7.d）整体 GONE。
     */
    private void hideTopTab(View view) {
        try {
            View cur = view;
            boolean inSlidingTab = false;
            View tab = null;
            for (int i = 0; i < 10 && cur != null; i++) {
                Object parent = cur.getParent();
                if (!(parent instanceof View)) break;
                View pv = (View) parent;
                if (pv.getClass().getName().contains("SlidingTabLayout")) {
                    inSlidingTab = true;
                    // 命中的 tab 容器应位于 SlidingTabLayout 下方：取回溯过程中最近的 view
                    if (tab == null) tab = cur;
                    break;
                }
                // 记录最靠近文字、可点击的容器（th7.d 为可点击 tab 根）
                if (tab == null && pv instanceof ViewGroup && pv.isClickable()) {
                    tab = pv;
                }
                cur = pv;
            }
            if (inSlidingTab && tab != null) {
                hideView(tab, TOP_TAB_REASON + " [" + textOf(view) + "]");
            } else {
                log("top tab skipped: not in SlidingTabLayout (" + textOf(view) + ")");
            }
        } catch (Throwable t) {
            log("hideTopTab failed: " + t);
        }
    }

    private static boolean isReaderAdText(String text) {
        if (text == null) return false;
        String t = text.trim();
        if (t.length() == 0) return false;
        // 旧版入口文案「看视频免30分钟广告」：不限当前页面，直接识别
        if (t.contains(READER_AD_KEYWORD) || (t.contains("看视频免") && t.contains("广告"))) return true;
        if (!isReaderActive()) return false;
        // 阅读页各类「看视频换权益」入口：不同账号/版本会显示免广告、领金币、得金币等不同文案
        if (t.contains("看视频") && (t.contains("广告") || t.contains("免") || t.contains("金币")
                || t.contains("领") || t.contains("赚") || t.contains("得") || t.contains("福利"))) {
            return true;
        }
        if (t.contains("免") && t.contains("广告") && t.contains("分钟")) return true;
        if (t.contains("领金币") || t.contains("得金币")) return true;
        return false;
    }

    private static boolean isReaderActive() {
        String name = currentActivity;
        return name != null && name.contains("ReaderActivity");
    }

    /** 章节末全屏广告页左上角的返回提示：「< 点击关闭广告并退出小说」 */
    private static boolean isAdCloseHint(String text) {
        return text != null && text.contains("关闭广告") && text.contains("退出小说");
    }

    /** 阅读页右上角活动胶囊（「去赚更多」「邀请好友免广告30天」等）：LinearLayout id h1a，内部为 Compose 绘制 */
    private static boolean isReaderTopPromo(View v) {
        if (!(v instanceof ViewGroup)) return false;
        if (!"android.widget.LinearLayout".equals(v.getClass().getName())) return false;
        return idName(v).endsWith(READER_TOP_PROMO_ID_SUFFIX);
    }

    /** 阅读页底部广告条外壳：com.dragon.read.widget.w0（id f9g） */
    private static boolean isReaderAdBar(View v) {
        if (!(v instanceof ViewGroup)) return false;
        String cn = v.getClass().getName();
        return "com.dragon.read.widget.w0".equals(cn) || idName(v).endsWith(":id/f9g");
    }

    private static boolean isWelfareText(String text) {
        return text != null && WELFARE_KEYWORD.equals(text.trim());
    }

    private static boolean containsNewTarget(View view) {
        if (view instanceof TextView) {
            String t = textOf(view);
            if (isReaderAdText(t) || isWelfareText(t)) return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsNewTarget(g.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private void sweepNewTargets(View view) {
        if (view instanceof TextView) {
            String t = textOf(view);
            if (isReaderAdText(t)) {
                hideReaderAdEntry(view, true);
                return;
            }
            if (isWelfareText(t)) {
                hideWelfareBall(view, true);
                return;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                try { sweepNewTargets(g.getChildAt(i)); } catch (Throwable ignored) {}
            }
        }
    }

    /**
     * 阅读页底部「看视频换权益」入口条（看视频免广告 / 看视频领金币 …）：
     * 从文字控件上溯，取最高的横向铺满条状容器（如 com.dragon.read.widget.w0 整条）整体 GONE；
     * 若找不到通栏容器，则退回最近的胶囊按钮。高度超过屏高 25% 即止，避免误伤正文。
     */
    private void hideReaderAdEntry(final View view, boolean allowRetry) {
        try {
            int sw = view.getResources().getDisplayMetrics().widthPixels;
            int sh = view.getResources().getDisplayMetrics().heightPixels;
            boolean measured = view.getHeight() > 0;
            View cur = view;
            View shell = null;   // 底部广告条外壳 com.dragon.read.widget.w0（id f9g）
            View bar = null;     // 其他横向铺满的条状容器
            View clickable = null;
            for (int i = 0; i < 12; i++) {
                Object parent = cur.getParent();
                if (!(parent instanceof View)) break;
                View pv = (View) parent;
                String cn = pv.getClass().getName();
                if (shell == null && ("com.dragon.read.widget.w0".equals(cn)
                        || idName(pv).endsWith(":id/f9g"))) {
                    shell = pv;
                }
                int w = pv.getWidth();
                int h = pv.getHeight();
                if (w <= 0 || h <= 0) {
                    measured = false;
                } else {
                    if (h > sh * 0.25f) break; // 不侵入正文/整页
                    if (w >= sw * 0.80f) bar = pv;
                    else if (clickable == null && pv.isClickable() && h <= sh * 0.15f) clickable = pv;
                }
                if (clickable == null && pv.isClickable() && w <= 0) clickable = pv;
                cur = pv;
            }
            View target = shell != null ? shell : (bar != null ? bar : clickable);
            if (target != null) {
                // 未测量时也按类名/可点击祖先立即隐藏，避免广告条闪现半秒
                hideView(target, "reader ad entry");
                return;
            }
            if (!measured && allowRetry) {
                hideView(view, "reader ad entry (text)");
                view.postDelayed(new Runnable() {
                    @Override public void run() { hideReaderAdEntry(view, false); }
                }, 120);
                return;
            }
            hideView(view, "reader ad entry");
        } catch (Throwable t) {
            log("hideReaderAdEntry failed: " + t);
        }
    }

    /**
     * 书架右侧悬浮「福利」球：从文字控件上溯到悬浮球根容器（小尺寸），并确认贴靠右侧后整体 GONE；
     * 同名的普通页面文字不贴右缘，不会被误伤。
     */
    private void hideWelfareBall(final View view, boolean allowRetry) {
        try {
            int sw = view.getResources().getDisplayMetrics().widthPixels;
            int sh = view.getResources().getDisplayMetrics().heightPixels;
            log("welfare match cls=" + view.getClass().getName() + " id=" + idName(view)
                    + " " + view.getWidth() + "x" + view.getHeight());
            View cur = view;
            View best = null;
            for (int i = 0; i < 14; i++) {
                Object parent = cur.getParent();
                if (!(parent instanceof View)) {
                    log("welfare ancestor[" + i + "] end");
                    break;
                }
                View pv = (View) parent;
                int w = pv.getWidth();
                int h = pv.getHeight();
                log("welfare ancestor[" + i + "] " + pv.getClass().getName() + " id=" + idName(pv)
                        + " " + w + "x" + h + " click=" + pv.isClickable() + " vis=" + pv.getVisibility());
                if (w <= 0 || h <= 0) break;
                if (w <= sw * 0.40f && h <= sh * 0.45f) {
                    best = pv;
                    cur = pv;
                } else {
                    break;
                }
            }
            if (best == null) {
                if (allowRetry && view.getWidth() <= 0) {
                    view.postDelayed(new Runnable() {
                        @Override public void run() { hideWelfareBall(view, false); }
                    }, 250);
                    return;
                }
                log("welfare skipped: small container not found");
                return;
            }
            int[] loc = new int[2];
            best.getLocationOnScreen(loc);
            int right = loc[0] + best.getWidth();
            if (right >= sw * 0.70f) {
                hideView(best, "welfare floating button");
            } else {
                log("welfare skipped: not right-aligned right=" + right + " sw=" + sw);
            }
        } catch (Throwable t) {
            log("hideWelfareBall failed: " + t);
        }
    }

    private static String idName(View v) {
        try {
            int id = v.getId();
            if (id != View.NO_ID) return v.getResources().getResourceName(id);
        } catch (Throwable ignored) {
        }
        return "";
    }

    private void hideView(View view, String reason) {
        try {
            view.setVisibility(View.GONE);
            view.setEnabled(false);
            log("hidden [" + reason + "] " + view.getClass().getName());
        } catch (Throwable ignored) {
        }
    }

    private void log(String msg) {
        try {
            log(android.util.Log.INFO, TAG, msg);
        } catch (Throwable ignored) {
        }
    }
}
