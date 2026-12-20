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

    private volatile boolean shelfJumped = false;

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (!HOST.equals(param.getPackageName())) return;
        log("module loaded api=" + getApiVersion());
        ClassLoader loader = param.getClassLoader();
        hookTextViewSetText();
        hookViewGroupAddView();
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
                        if (isTopTabText(text)) {
                            final View v = (View) chain.getThisObject();
                            v.post(new Runnable() {
                                @Override public void run() { hideTopTab(v); }
                            });
                        } else if (text.contains(BANNER_KEYWORD)) {
                            final View v = (View) chain.getThisObject();
                            v.post(new Runnable() {
                                @Override public void run() { hideBannerCard(v); }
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
                    if (COMMENT_BAR.equals(cls)) {
                        target = view;
                        reason = "comment bar";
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

    private static boolean isFeedTarget(String cls) {
        return cls != null && (cls.contains("BSFeedTitleHeaderView")
                || cls.contains("BsRecommendBgView")
                || cls.contains("StaggeredFeedLayout"));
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
                        sweep(((Activity) chain.getThisObject()).getWindow().getDecorView());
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
        if (COMMENT_BAR.equals(cls)) {
            hideView(view, "comment bar");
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
