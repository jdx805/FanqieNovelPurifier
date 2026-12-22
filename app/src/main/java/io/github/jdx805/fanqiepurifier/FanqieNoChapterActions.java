package io.github.jdx805.fanqiepurifier;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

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

    private static final android.os.Handler MAIN_HANDLER =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private static final long REMOVE_DELAY_MS = 32;

    private volatile boolean shelfJumped = false;
    private static volatile String currentActivity = "";

    private static final String TAB_TYPE_CLASS = "com.dragon.read.rpc.model.BottomTabBarItemType";
    private static volatile boolean startupResolved = false;
    private static final WeakHashMap<Activity, Boolean> STARTUP_PENDING = new WeakHashMap<>();
    private static volatile int jumpAttempts = 0;

    /**
     * 被动广告位拦截名单之外，用户主动点击的奖励视频/金币位保持放行。
     * 广告位分类名单改编自 FanqieHook（Copyright (c) 2026 afwfv，MIT License，
     * app/src/main/java/dev/operit/fanqiehook/hooks/AdHooks.kt）；
     * 分类思路同时参考 fanqie-customizer（Pulp，GPL-3.0，FanqieAdPositionRules.kt）。
     */
    private static final Set<String> PRESERVED_AD_POSITIONS = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "reader_gold_coin_popup",
            "video_tts_ad",
            "video_voice_ad",
            "video_reward_gift_ad",
            "video_reader_end_urge_update",
            "gold_coin_reward_box_other",
            "gold_coin_reward_box_welfare",
            "gold_coin_reward_dialog_ad_audio_page",
            "gold_coin_reward_dialog_ad_general",
            "gold_coin_reward_dialog_ad_open_treasure",
            "video_gold_coin_reward_dialog_audio_page",
            "video_gold_coin_reward_dialog_general",
            "video_gold_coin_reward_dialog_open_treasure",
            "listen_coin",
            "video_coin_ad",
            "video_chapter_front",
            "video_chapter_middle",
            "video_book_download",
            "video_comic_book_download",
            "video_reader_ad_free_dialog",
            "video_reader_auto_page_turn",
            "video_reader_offline_reading",
            "video_reading_latest_chapter",
            "video_short_story"
    )));

    /** 阅读直播广告弹窗：Dialog -> 对应 SifDialogFragment */
    private static final Map<Object, WeakReference<Object>> LIVE_DIALOGS =
            Collections.synchronizedMap(new WeakHashMap<Object, WeakReference<Object>>());
    private static final Set<Class<?>> LIVE_DIALOG_CLASSES =
            Collections.newSetFromMap(new ConcurrentHashMap<Class<?>, Boolean>());

    /** 自动阅读 / 听书额度判定恒为已授权（PrivilegeManager 布尔方法名，7.3.7.33 未混淆） */
    private static final Set<String> PRIVILEGE_ALWAYS_TRUE = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "hasAutoPagePrivilege",
            "hasTtsConsumptionPrivilege",
            "hasTtsPrivilege",
            "hasTtsNaturePrivilege",
            "hasTtsNewUserPrivilege",
            "hasNoAdPrivilege",
            "hasNoAdFollAllScene",
            "hasNoAdForShortSeries",
            "hasNoAdReadConsumptionPrivilege",
            "isForeverNoAd"
    )));

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (!HOST.equals(param.getPackageName())) return;
        log("module loaded api=" + getApiVersion());
        log("settings: builtin defaults (module settings UI removed) defaultTab=" + Config.defaultTab);
        ClassLoader loader = param.getClassLoader();
        if (Config.ads) {
            hookAdGates(loader);
            hookReaderAdInsertion(loader);
            hookSeriesAds(loader);
            hookSplashAds(loader);
            hookLiveAds(loader);
        }
        hookUpdatePopup(loader);
        hookPushGuide(loader);
        hookWidgetPrompt(loader);
        hookPrivileges(loader);
        hookCommonSearchBar(loader);
        if (Config.bottomTabs) hookBottomTabFilter(loader);
        if (Config.commentBar) hookCommentPage(loader);
        hookTextViewSetText();
        hookViewGroupAddView();
        hookVisibility();
        hookActivityResume();
        hookMainResume(loader);
        hookStartupTab(loader);
        log("hooks installed");
    }

    private static Context currentApplication() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) return (Context) app;
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * 广告源头拦截：在广告请求/决策阶段直接返回“不展示”，让整页广告、阅读流插页、激励视频等
     * 根本不被创建或插入分页流，从根上避免“隐藏后留下空白页”的残留。
     */
    private void hookAdGates(ClassLoader loader) {
        // 阅读流广告行（插进翻页流里、占一整页的广告）→ 不再插入
        hookBool(loader, "com.dragon.read.component.biz.impl.NsAdImpl", "needReadFlowAdLine", false);
        // 阅读页“看视频换权益”激励视频广告 → 关闭
        hookBool(loader, "com.dragon.read.component.biz.impl.NsAdImpl", "canReaderVideoAdShow", false);
        // 阅读器广告加载/请求总闸
        hookBool(loader, "com.dragon.read.reader.ad.ReaderAdManager", "canLoadAd", false);
        hookBool(loader, "com.dragon.read.reader.ad.ReaderAdManager", "needInterceptFetchAd", true);
        // 广告位可用性统一检查：按广告位区分，被动广告位拦截，用户主动点击的奖励视频位放行
        hookAdPositionFilter(loader);
        // 顶部/阅读页贴片广告、音频插播广告、章末小礼物等门控（7.3.7.33 方法名均未混淆）
        hookBool(loader, "com.dragon.read.component.biz.impl.NsAdImpl", "checkCanShowTopViewInMainPage", false);
        hookBool(loader, "com.dragon.read.component.biz.impl.NsAdImpl", "checkCanShowTopViewInReader", false);
        hookBool(loader, "com.dragon.read.component.biz.impl.NsAdImpl", "enableRequestAudioInfoFlowAd", false);
        hookBool(loader, "com.dragon.read.component.biz.impl.NsAdImpl", "enableRequestAudioPatchAd", false);
        hookBool(loader, "com.dragon.read.component.biz.impl.NsAdImpl", "disableAdGift", true);
        hookBool(loader, "com.dragon.read.component.biz.impl.NsAdImpl", "disableBannerDismissAnimation", true);
        hookBool(loader, "com.dragon.read.component.biz.impl.NsAdImpl", "enableSeriesFeedTopViewAd", false);
        // 全屏广告总开关
        hookBool(loader, "com.dragon.read.component.NsUtilsDependImpl", "canShowScreenAd", false);
    }

    private void hookBool(ClassLoader loader, String className, String methodName, final boolean value) {
        try {
            Class<?> cls = Class.forName(className, false, loader);
            int count = 0;
            for (Method m : cls.getDeclaredMethods()) {
                if (!m.getName().equals(methodName)) continue;
                Class<?> rt = m.getReturnType();
                if (rt != boolean.class && rt != Boolean.class) continue;
                if (Modifier.isAbstract(m.getModifiers())) continue;
                try {
                    m.setAccessible(true);
                    hook(m).intercept(new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) {
                            return Boolean.valueOf(value);
                        }
                    });
                    count++;
                } catch (Throwable t) {
                    log("gate hook failed: " + className + "#" + methodName + " " + t);
                }
            }
            if (count > 0) {
                log("gate " + className + "#" + methodName + " -> " + value);
            } else {
                log("gate not found: " + className + "#" + methodName);
            }
        } catch (Throwable t) {
            log("gate class not found: " + className + " (" + t + ")");
        }
    }

    /**
     * 阅读流整页广告的「插入分页流」链路。
     * 仅关掉广告可用性开关还不够：分页器的拦截器仍可能把 ReaderAdPageData 当成一页插进翻页流，
     * 广告内容被拦掉后这一页就成了空白页。这里在插入阶段直接拦截，让广告页根本不进入分页流。
     */
    private void hookReaderAdInsertion(ClassLoader loader) {
        // 品牌整页广告拦截器（interceptNextPage / interceptPreviousPage）
        hookReturnConst(loader, "com.dragon.read.reader.depend.interceptors.b", "b", 1, Boolean.FALSE);
        hookReturnConst(loader, "com.dragon.read.reader.depend.interceptors.b", "c", 1, Boolean.FALSE);
        // 小卡动态广告页拦截器
        hookReturnConst(loader, "com.dragon.read.reader.depend.interceptors.c", "b", 1, Boolean.FALSE);
        hookReturnConst(loader, "com.dragon.read.reader.depend.interceptors.c", "c", 1, Boolean.FALSE);
        // 异步动态插页广告
        hookReturnConst(loader, "com.dragon.read.ad.dynamicrequest.facade.ReadFlowAdDynamicInsertFacade",
                "d", 2, null);
        // 阅读流迷你广告行（返回 ReadFlowOneStopMiniAdLine 引用，非 void）
        hookReturnNullRef(loader, "com.dragon.read.reader.ad.readflow.ReadFlowVerticalMiniAdHelper",
                "a", 2);
        // 阅读页品牌全屏广告插入
        hookReturnConst(loader, "com.dragon.read.component.biz.impl.NsAdImpl",
                "tryAddBrandSplashOriginAdForReader", 3, null);
    }

    /**
     * 章节末「开启评论 / 送礼物 / 看视频领金币」互动页源头拦截：
     * ih6.l#a(wk7.d) 是全书唯一 new ih6.n(CommentPageData) 并加入分页列表的位置。
     * 在它执行完后把 ih6.n 从 wk7.b$a.c 分页列表中直接删除，分页器不再生成这一页，
     * 避免“清空控件后仍保留整页空壳”的空白页。
     */
    private void hookCommentPage(ClassLoader loader) {
        try {
            final Class<?> handlerCls = Class.forName("ih6.l", false, loader);
            final Class<?> ctxCls = Class.forName("wk7.d", false, loader);
            final Method handler = handlerCls.getDeclaredMethod("a", ctxCls);
            final Field ctxField = ctxCls.getDeclaredField("a");
            ctxField.setAccessible(true);
            final Field listField = ctxField.getType().getDeclaredField("c");
            listField.setAccessible(true);
            final Class<?> commentPageCls = Class.forName("ih6.n", false, loader);
            handler.setAccessible(true);
            hook(handler).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object result = chain.proceed();
                    try {
                        Object ctx = chain.getArg(0);
                        if (ctx == null) return result;
                        Object holder = ctxField.get(ctx);
                        if (holder == null) return result;
                        Object raw = listField.get(holder);
                        if (!(raw instanceof List)) return result;
                        List<?> pages = (List<?>) raw;
                        int removed = 0;
                        for (Object p : pages.toArray()) {
                            if (p != null && commentPageCls.isInstance(p) && pages.remove(p)) {
                                removed++;
                            }
                        }
                        if (removed > 0) {
                            log("removed [comment page] ih6.n count=" + removed + " pages=" + pages.size());
                        }
                    } catch (Throwable t) {
                        log("comment page cleanup failed: " + t);
                    }
                    return result;
                }
            });
            log("comment page hook installed: ih6.l#a");
        } catch (Throwable t) {
            log("comment page hook failed: " + t);
        }
    }

    /**
     * 广告位按位置过滤：用户主动点击的奖励视频/金币位放行，
     * 其它被动广告位（阅读插页、贴片、开屏等）在 checkAdAvailable 阶段直接拒绝。
     * 拦截思路参考 FanqieHook（MIT）与 fanqie-customizer（Pulp，GPL-3.0），
     * 本模块为独立 Java 实现，未复制二者代码。
     */
    private void hookAdPositionFilter(ClassLoader loader) {
        String[] targets = {"com.dragon.read.component.biz.impl.NsAdImpl", "lf3.a"};
        for (final String cn : targets) {
            try {
                Class<?> cls = Class.forName(cn, false, loader);
                Method found = null;
                for (Method m : cls.getDeclaredMethods()) {
                    if (!"checkAdAvailable".equals(m.getName()) || m.getParameterCount() != 2) continue;
                    if (m.getParameterTypes()[0] != String.class || m.getParameterTypes()[1] != String.class) continue;
                    if (m.getReturnType() != boolean.class) continue;
                    found = m;
                    break;
                }
                if (found == null) {
                    log("position filter method not found: " + cn);
                    continue;
                }
                found.setAccessible(true);
                hook(found).intercept(new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object posArg = chain.getArg(0);
                        String pos = posArg == null ? "" : String.valueOf(posArg);
                        if (pos.length() > 0 && PRESERVED_AD_POSITIONS.contains(pos)) {
                            return chain.proceed();
                        }
                        return Boolean.FALSE;
                    }
                });
                log("position filter installed: " + cn);
            } catch (Throwable t) {
                log("position filter failed: " + cn + " " + t);
            }
        }
    }

    /** 短剧暂停广告 / 短剧横幅广告 */
    private void hookSeriesAds(ClassLoader loader) {
        hookBool(loader, "com.dragon.read.ad.onestop.seriespause.impl.SeriesPauseAdImpl", "enablePauseAd", false);
        hookBool(loader, "com.dragon.read.ad.onestop.seriespause.impl.SeriesPauseAdImpl", "canShowPauseAd", false);
        hookBool(loader, "com.dragon.read.ad.onestop.seriesbanner.config.SeriesBannerAdConfig", "enableBanner", false);
        hookBool(loader, "com.dragon.read.ad.onestop.seriesbanner.config.SeriesBannerAdConfig", "enableSdkSettings", false);
    }

    /** 开屏广告：开屏广告页视图、品牌顶部贴片、开屏广告获取链路 */
    private void hookSplashAds(ClassLoader loader) {
        hookReturnConst(loader, "com.dragon.read.ad.openingscreenad.OpeningScreenADActivity",
                "showBrandAdView", 1, null);
        hookReturnConst(loader, "com.dragon.read.ad.openingscreenad.OpeningScreenADActivity",
                "showImcSplashView", 1, null);
        hookReturnConst(loader, "com.dragon.read.ad.openingscreenad.OpeningScreenADActivity",
                "showNaturalAdView", 1, null);
        hookBool(loader, "com.dragon.read.ad.splash.BrandTopViewDisplayStrategy", "c", false);
        hookSplashHelper(loader);
    }

    /**
     * SplashHelper.a(Boolean) 返回广告获取的 Single；直接返回 Single.error(CancellationException)，
     * 让宿主按「无广告」分支继续启动，同时保留归因逻辑（参考 FanqieHook 的 SplashHelper 处理）。
     */
    private void hookSplashHelper(ClassLoader loader) {
        try {
            final Class<?> cls = Class.forName("com.dragon.read.pages.splash.SplashHelper", false, loader);
            final Object err;
            try {
                Class<?> single = Class.forName("io.reactivex.Single", false, loader);
                err = single.getMethod("error", Throwable.class)
                        .invoke(null, new java.util.concurrent.CancellationException("no splash ad"));
            } catch (Throwable t) {
                log("splash helper: Single unavailable " + t);
                return;
            }
            int count = 0;
            for (Method m : cls.getDeclaredMethods()) {
                if (!"a".equals(m.getName()) || m.getParameterCount() != 1) continue;
                if (m.getParameterTypes()[0] != Boolean.class) continue;
                try {
                    m.setAccessible(true);
                    hook(m).intercept(new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) {
                            return err;
                        }
                    });
                    count++;
                } catch (Throwable t) {
                    log("splash helper hook failed: " + t);
                }
            }
            log("splash helper gate installed: " + count);
        } catch (Throwable t) {
            log("splash helper class missing: " + t);
        }
    }

    /** 阅读页直播广告：进入直播间入口 + SifDialogFragment 预览弹窗 */
    private void hookLiveAds(ClassLoader loader) {
        hookReturnConst(loader, "com.dragon.read.component.biz.impl.NsAdImpl", "enterAdLiveRoom", 4, null);
        hookReturnConst(loader, "com.dragon.read.ad.tomato.common.impl.LiveAdImpl", "enterLiveRoom", 2, null);
        hookReturnConst(loader, "com.dragon.read.ad.exciting.video.BdpLiveAdServiceImpl", "realOpenLive", 4, null);
        hookReturnConst(loader, "com.dragon.read.ad.exciting.video.BdpLiveAdServiceImpl", "openLive", 3, null);
        hookReturnConst(loader, "com.dragon.read.ad.exciting.video.BdpLiveAdServiceImpl", "openLiveBdp", 3, null);
        hookSifDialog(loader);
    }

    private void hookSifDialog(ClassLoader loader) {
        try {
            Class<?> cls = Class.forName("com.bytedance.ad.live.component.sif.sif.SifDialogFragment", false, loader);
            Method m = cls.getDeclaredMethod("onCreateDialog", Bundle.class);
            m.setAccessible(true);
            hook(m).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object result = chain.proceed();
                    if (result instanceof android.app.Dialog) {
                        android.app.Dialog d = (android.app.Dialog) result;
                        LIVE_DIALOGS.put(d, new WeakReference<Object>(chain.getThisObject()));
                        hookLiveDialogShow(d.getClass());
                    }
                    return result;
                }
            });
            log("live dialog hook installed: SifDialogFragment");
        } catch (Throwable t) {
            log("live dialog hook skipped: " + t);
        }
    }

    /** 给弹窗实际类挂一次 show() 拦截：只拦已知的直播广告弹窗，其它弹窗照常显示 */
    private void hookLiveDialogShow(Class<?> dialogCls) {
        if (LIVE_DIALOG_CLASSES.contains(dialogCls)) return;
        try {
            Method show;
            try {
                show = dialogCls.getDeclaredMethod("show");
            } catch (NoSuchMethodException e) {
                show = dialogCls.getMethod("show");
            }
            show.setAccessible(true);
            hook(show).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object self = chain.getThisObject();
                    if (self != null) {
                        WeakReference<Object> ref = LIVE_DIALOGS.remove(self);
                        if (ref != null) {
                            final Object frag = ref.get();
                            if (frag != null) {
                                MAIN_HANDLER.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        try {
                                            frag.getClass().getMethod("dismissAllowingStateLoss").invoke(frag);
                                        } catch (Throwable ignored) {
                                        }
                                    }
                                });
                            }
                            log("blocked [live ad dialog] " + dialogCls.getName());
                            return null;
                        }
                    }
                    return chain.proceed();
                }
            });
            LIVE_DIALOG_CLASSES.add(dialogCls);
            log("live dialog show gate installed: " + dialogCls.getName());
        } catch (Throwable t) {
            log("live dialog show hook failed: " + dialogCls.getName() + " " + t);
        }
    }

    /** 自动更新弹窗：资格判定恒 false + 弹窗构造返回 null */
    private void hookUpdatePopup(ClassLoader loader) {
        hookBool(loader, "com.dragon.read.component.biz.impl.update.UpdateManager", "f", false);
        hookReturnNullRef(loader, "com.dragon.read.component.biz.impl.update.UpdateManager", "h", 0);
    }

    /** 消息通知引导：伪装系统通知权限已授予，仅影响番茄应用内判断 */
    private void hookPushGuide(ClassLoader loader) {
        try {
            Class<?> cls = Class.forName("com.dragon.read.push.novelpush.y", false, loader);
            int count = 0;
            for (Method m : cls.getDeclaredMethods()) {
                if (!"isPermissionGranted".equals(m.getName()) || m.getParameterCount() != 1) continue;
                if (m.getReturnType() != Object.class) continue;
                try {
                    m.setAccessible(true);
                    hook(m).intercept(new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) {
                            return Boolean.TRUE;
                        }
                    });
                    count++;
                } catch (Throwable t) {
                    log("push guide hook failed: " + t);
                }
            }
            log("push guide gate installed: " + count);
        } catch (Throwable t) {
            log("push guide hook skipped: " + t);
        }
    }

    /** 桌面卡片引导：屏蔽番茄自家添加到桌面的路由动作与系统请求 */
    private void hookWidgetPrompt(ClassLoader loader) {
        hookReturnConst(loader, "com.dragon.read.router.action.UgAppWidgetAction", "c", 2, null);
        try {
            Class<?> mgr = Class.forName("android.appwidget.AppWidgetManager", false, loader);
            Method pin = mgr.getDeclaredMethod("requestPinAppWidget",
                    android.content.ComponentName.class, Bundle.class, android.app.PendingIntent.class);
            pin.setAccessible(true);
            hook(pin).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) {
                    return Boolean.TRUE;
                }
            });
            log("widget pin request gate installed");
        } catch (Throwable t) {
            log("widget pin request hook skipped: " + t);
        }
    }

    /**
     * 自动阅读 / 听书不中断：PrivilegeManager 的额度判定方法（0 参布尔）恒为已授权，
     * 只影响「这一次要不要弹看广告继续」，不改账号 VIP、推荐与风控相关方法。
     */
    private void hookPrivileges(ClassLoader loader) {
        try {
            Class<?> cls = Class.forName("com.dragon.read.component.biz.impl.privilege.PrivilegeManager", false, loader);
            int count = 0;
            for (Method m : cls.getDeclaredMethods()) {
                String name = m.getName();
                Class<?> rt = m.getReturnType();
                boolean hit = false;
                if (rt == boolean.class && m.getParameterCount() == 0 && PRIVILEGE_ALWAYS_TRUE.contains(name)) {
                    hit = true;
                } else if (rt == boolean.class && m.getParameterCount() == 1
                        && m.getParameterTypes()[0] == String.class
                        && ("isNoAd".equals(name) || "isBookAdFree".equals(name))) {
                    hit = true;
                }
                if (!hit) continue;
                try {
                    m.setAccessible(true);
                    hook(m).intercept(new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) {
                            return Boolean.TRUE;
                        }
                    });
                    count++;
                } catch (Throwable t) {
                    log("privilege hook failed: " + name + " " + t);
                }
            }
            log("privilege free gates installed: " + count);
        } catch (Throwable t) {
            log("privilege hook skipped: " + t);
        }
    }

    /** 隐藏书城搜索栏（CommonSearchBar） */
    private void hookCommonSearchBar(ClassLoader loader) {
        try {
            Class<?> cls = Class.forName("com.dragon.read.widget.search.CommonSearchBar", false, loader);
            int count = 0;
            for (Method m : cls.getDeclaredMethods()) {
                if (!"initView".equals(m.getName()) || m.getParameterCount() != 0) continue;
                try {
                    m.setAccessible(true);
                    hook(m).intercept(new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object result = chain.proceed();
                            Object self = chain.getThisObject();
                            if (self instanceof View) removeLater((View) self, "search bar");
                            return result;
                        }
                    });
                    count++;
                } catch (Throwable t) {
                    log("search bar initView hook failed: " + t);
                }
            }
            log("search bar hook installed: " + count);
        } catch (Throwable t) {
            log("search bar hook skipped: " + t);
        }
    }

    private static boolean isSearchBarView(View v) {
        return v != null && v.getClass().getName().endsWith(".search.CommonSearchBar");
    }

    /** 把方法返回值替换为 null（仅限非 void、非基本类型返回值的方法） */
    private void hookReturnNullRef(ClassLoader loader, String className, String methodName, int paramCount) {
        try {
            Class<?> cls = Class.forName(className, false, loader);
            int count = 0;
            for (Method m : cls.getDeclaredMethods()) {
                if (!m.getName().equals(methodName) || m.getParameterCount() != paramCount) continue;
                Class<?> rt = m.getReturnType();
                if (rt == void.class || rt.isPrimitive()) continue;
                try {
                    m.setAccessible(true);
                    hook(m).intercept(new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) {
                            return null;
                        }
                    });
                    count++;
                } catch (Throwable t) {
                    log("null gate hook failed: " + className + "#" + methodName + " " + t);
                }
            }
            log(count > 0 ? "null gate " + className + "#" + methodName
                    : "null gate not found: " + className + "#" + methodName);
        } catch (Throwable t) {
            log("null gate class not found: " + className + " (" + t + ")");
        }
    }

    private void hookReturnConst(ClassLoader loader, String className, String methodName,
                                 int paramCount, final Object result) {
        try {
            Class<?> cls = Class.forName(className, false, loader);
            final int[] hits = new int[1];
            int count = 0;
            for (Method m : cls.getDeclaredMethods()) {
                if (!m.getName().equals(methodName) || m.getParameterTypes().length != paramCount) continue;
                if (Modifier.isAbstract(m.getModifiers())) continue;
                Class<?> rt = m.getReturnType();
                if (result == null ? rt != void.class
                        : !(rt == boolean.class || rt == Boolean.class || rt.isInstance(result))) continue;
                try {
                    m.setAccessible(true);
                    hook(m).intercept(new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) {
                            if (hits[0] < 20) {
                                log("insert blocked " + className + "#" + methodName + " hit=" + (++hits[0]));
                            }
                            return result;
                        }
                    });
                    count++;
                } catch (Throwable t) {
                    log("insert gate hook failed: " + className + "#" + methodName + " " + t);
                }
            }
            log(count > 0 ? "insert gate " + className + "#" + methodName + " -> " + result
                    : "insert gate not found: " + className + "#" + methodName);
        } catch (Throwable t) {
            log("insert gate class not found: " + className + " (" + t + ")");
        }
    }

    /**
     * 底部 tab 栏（BottomTabBarLayout）内部自己维护一个 tab 列表并用约束布局排位，
     * 不能直接 removeView 子控件（会导致其余 tab 排位错乱）。这里在 P1(ig7.g) 加入 tab 时拦截，
     * 命中「短剧」「赚钱」就不加入列表与布局，剩余的 tab 由应用自己按 3 个正常排版。
     */
    private void hookBottomTabFilter(ClassLoader loader) {
        try {
            Class<?> cls = Class.forName("com.dragon.read.widget.BottomTabBarLayout", false, loader);
            Method target = null;
            for (Method m : cls.getDeclaredMethods()) {
                if (m.getName().equals("P1") && m.getParameterCount() == 1) {
                    target = m;
                    break;
                }
            }
            if (target == null) {
                log("bottom tab hook: P1 not found");
                return;
            }
            target.setAccessible(true);
            hook(target).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    Object arg = chain.getArg(0);
                    if (arg != null) {
                        try {
                            Object v = arg.getClass().getMethod("getView").invoke(arg);
                            if (v instanceof View) {
                                // 底部「赚钱」tab 的视图内部文案为「福利」（td6.l4），需一并拦截
                                for (String label : new String[]{"短剧", "赚钱", "福利"}) {
                                    if (containsText((View) v, label)) {
                                        log("intercepted bottom tab [" + label + "]");
                                        return null;
                                    }
                                }
                            }
                        } catch (Throwable t) {
                            log("tab P1 inspect failed: " + t);
                        }
                    }
                    return chain.proceed();
                }
            });
            log("bottom tab filter installed");
        } catch (Throwable t) {
            log("bottom tab hook failed: " + t);
        }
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
                        if (Config.adCloseHint && isAdCloseHint(text)) {
                            // 章节末全屏广告页的返回提示「< 点击关闭广告并退出小说」：清空文案
                            Object[] args = chain.getArgs().toArray();
                            args[0] = "";
                            return chain.proceed(args);
                        } else if (Config.topTabs && isTopTabText(text)) {
                            final View v = (View) chain.getThisObject();
                            v.post(new Runnable() {
                                @Override public void run() { hideTopTab(v); }
                            });
                        } else if (Config.banner && text.contains(BANNER_KEYWORD)) {
                            final View v = (View) chain.getThisObject();
                            v.post(new Runnable() {
                                @Override public void run() { hideBannerCard(v); }
                            });
                        } else if (Config.readerAdBar && isReaderAdText(text)) {
                            hideReaderAdEntry((View) chain.getThisObject(), true);
                        } else if (Config.welfare && isWelfareText(text)) {
                            final View v = (View) chain.getThisObject();
                            v.post(new Runnable() {
                                @Override public void run() { hideWelfareBall(v, true); }
                            });
                        } else if (Config.commentBar && matchesChapterAction(text)) {
                            hideCommentBar((View) chain.getThisObject());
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
                // 先让应用完成 addView（多数页面在 add 之后会立刻同步引用/查找该控件，跳过 add 会 NPE），
                // 再在下一帧把目标控件从父容器彻底摘除，实现“直接去掉控件”且不破坏布局初始化。
                Object result = chain.proceed();
                if (arg instanceof View) {
                    View view = (View) arg;
                    String cls = view.getClass().getName();
                    if (Config.topPromo && isReaderTopPromo(view)) {
                        removeLater(view, "reader top promo");
                    } else if (Config.welfare && isPendantHost(cls)) {
                        removeLater(view, "welfare pendant");
                    } else if (Config.commentBar && COMMENT_BAR.equals(cls)) {
                        clearCommentBarLater(view);
                    } else if (Config.commentBar && hasCommentBarAncestor(view)) {
                        removeLater(view, "comment bar child");
                    } else if (Config.ads && isReaderAdContainer(cls)) {
                        removeLater(view, "reader ad overlay");
                    } else if (Config.feeds && isFeedTarget(cls)) {
                        removeLater(view, cls);
                    } else if (Config.topTabs && view instanceof TextView && isTopTabText(textOf(view))) {
                        hideTopTab(view);
                    } else if (Config.banner && view instanceof TextView && textOf(view).contains(BANNER_KEYWORD)) {
                        hideBannerCard(view);
                    } else if (Config.commentBar && view instanceof TextView && matchesChapterAction(textOf(view))) {
                        removeLater(view, textOf(view));
                    } else if (isSearchBarView(view)) {
                        removeLater(view, "search bar");
                    } else if (containsNewTarget(view)) {
                        view.post(new Runnable() {
                            @Override public void run() { sweepNewTargets(view); }
                        });
                    }
                }
                return result;
            }
        };
        try {
            hook(ViewGroup.class.getMethod("addView", View.class)).intercept(h);
            hook(ViewGroup.class.getMethod("addView", View.class, int.class)).intercept(h);
            hook(ViewGroup.class.getMethod("addView", View.class, ViewGroup.LayoutParams.class)).intercept(h);
            hook(ViewGroup.class.getMethod("addView", View.class, int.class, ViewGroup.LayoutParams.class)).intercept(h);
            // 有些容器（如阅读页分页容器）走 addViewInLayout 直接挂载，不经过 addView
            for (Method m : ViewGroup.class.getDeclaredMethods()) {
                if (!"addViewInLayout".equals(m.getName())) continue;
                if (m.getParameterCount() < 3 || m.getParameterTypes()[0] != View.class) continue;
                try {
                    m.setAccessible(true);
                    hook(m).intercept(h);
                } catch (Throwable t) {
                    log("addViewInLayout hook failed: " + t);
                }
            }
        } catch (Throwable t) {
            log("addView hook failed: " + t);
        }
    }

    private void hideCommentBar(View view) {
        if (!Config.commentBar) return;
        try {
            View cur = view;
            for (int i = 0; i < 14; i++) {
                Object parent = cur.getParent();
                if (!(parent instanceof View)) break;
                View pv = (View) parent;
                if (COMMENT_BAR.equals(pv.getClass().getName())) {
                    clearCommentBar(pv);
                    return;
                }
                cur = pv;
            }
        } catch (Throwable ignored) {
        }
        hideView(view, textOf(view));
    }

    private void removeLater(final View view, final String reason) {
        try {
            // 用主线程 Handler 延迟到当前布局/挂载流程结束后再移除：
            // view.post 在未 attach 的控件上会在 dispatchAttachedToWindow 时同步执行，可能恰好在布局中摘除控件。
            MAIN_HANDLER.postDelayed(new Runnable() {
                @Override public void run() { hideView(view, reason); }
            }, REMOVE_DELAY_MS);
        } catch (Throwable t) {
            hideView(view, reason);
        }
    }

    private void clearCommentBarLater(final View bar) {
        try {
            MAIN_HANDLER.postDelayed(new Runnable() {
                @Override public void run() { clearCommentBar(bar); }
            }, REMOVE_DELAY_MS);
        } catch (Throwable t) {
            clearCommentBar(bar);
        }
    }

    /**
     * 章节末互动栏（开启评论/送礼物）：应用会把外层 comment.reader.a 反复重新挂回页面，
     * 直接摘外层会触发毫秒级重新挂载循环；因此保留空壳，把里面所有子控件（按钮/图标）直接移除。
     */
    private void clearCommentBar(final View bar) {
        if (!Config.commentBar) return;
        try {
            if (!(bar instanceof ViewGroup)) return;
            ViewGroup g = (ViewGroup) bar;
            if (g.getChildCount() == 0) return;
            g.removeAllViews();
            log("cleared [comment bar] children=0");
        } catch (Throwable t) {
            log("clearCommentBar failed: " + t);
        }
    }

    private static boolean hasCommentBarAncestor(View view) {
        try {
            View cur = view;
            for (int i = 0; i < 5; i++) {
                Object p = cur.getParent();
                if (!(p instanceof View)) return false;
                View pv = (View) p;
                if (COMMENT_BAR.equals(pv.getClass().getName())) return true;
                cur = pv;
            }
        } catch (Throwable ignored) {
        }
        return false;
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
     * StaggeredFeedLayout 在书架（推荐瀑布流）、「我的」（底部推荐流）、书城（主内容列表）都用。
     * 书架和「我的」的推荐流要移除；书城的主列表不能动。书城页的祖先链里有 BookMallCoordinatorLayout /
     * InterceptSelectViewPager，据此排除。
     * 另外「我的」推荐流里是 Compose 卡片，必须在布局帧之间（Handler 延迟）再摘，不能在挂载/布局中摘。
     */
    private static boolean isRemovableFeed(View view) {
        try {
            View cur = view;
            for (int i = 0; i < 30; i++) {
                Object p = cur.getParent();
                if (!(p instanceof View)) break;
                cur = (View) p;
                String cn = cur.getClass().getName();
                if (cn.contains("BookMallCoordinatorLayout") || cn.contains("InterceptSelectViewPager")) {
                    return false; // 书城主列表
                }
            }
        } catch (Throwable ignored) {
        }
        return true;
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
                        if (Config.topPromo && isReaderTopPromo(v)) {
                            hideView(v, "reader top promo");
                        } else if (Config.welfare && isPendantHost(v.getClass().getName())) {
                            hideView(v, "welfare pendant");
                        } else if (Config.commentBar && COMMENT_BAR.equals(v.getClass().getName())) {
                            clearCommentBar(v);
                        } else if (Config.readerAdBar && isReaderAdBar(v) && containsNewTarget(v)) {
                            hideView(v, "reader ad entry");
                        } else if (Config.ads && isReaderAdContainer(v.getClass().getName())) {
                            hideView(v, "reader ad overlay");
                        } else if (isSearchBarView(v)) {
                            hideView(v, "search bar");
                        } else if (v instanceof TextView) {
                            String t = textOf(v);
                            if (Config.readerAdBar && isReaderAdText(t)) hideReaderAdEntry(v, true);
                            else if (Config.welfare && isWelfareText(t)) hideWelfareBall(v, true);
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
        if (Config.topPromo && isReaderTopPromo(view)) {
            hideView(view, "reader top promo");
            return;
        } else if (Config.welfare && isPendantHost(cls)) {
            hideView(view, "welfare pendant");
            return;
        } else if (Config.commentBar && COMMENT_BAR.equals(cls)) {
            clearCommentBar(view);
            return;
        } else if (Config.ads && isReaderAdContainer(cls)) {
            hideView(view, "reader ad overlay");
            return;
        } else if (Config.feeds && isFeedTarget(cls)) {
            hideView(view, cls);
            return;
        } else if (isSearchBarView(view)) {
            hideView(view, "search bar");
            return;
        } else if (view instanceof TextView && Config.topTabs && isTopTabText(textOf(view))) {
            hideTopTab(view);
        } else if (view instanceof TextView && Config.banner && textOf(view).contains(BANNER_KEYWORD)) {
            hideBannerCard(view);
        } else if (view instanceof TextView && Config.readerAdBar && isReaderAdText(textOf(view))) {
            hideReaderAdEntry(view, true);
        } else if (view instanceof TextView && Config.adCloseHint && isAdCloseHint(textOf(view))) {
            ((TextView) view).setText("");
        } else if (view instanceof TextView && Config.welfare && isWelfareText(textOf(view))) {
            hideWelfareBall(view, true);
        } else if (view instanceof TextView && Config.commentBar && matchesChapterAction(textOf(view))) {
            hideCommentBar(view);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                try {
                    View child = group.getChildAt(i);
                    if (child != null) sweep(child);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static final String[] HIDE_BOTTOM_TABS = {"短剧", "赚钱"};

    private static String collectTexts(View view) {
        StringBuilder sb = new StringBuilder();
        collectTexts(view, sb, 0);
        return sb.toString();
    }

    private static void collectTexts(View view, StringBuilder sb, int depth) {
        if (depth > 6 || sb.length() > 200) return;
        if (view instanceof TextView) {
            String t = textOf(view);
            if (t != null && t.length() > 0) sb.append(t).append('|');
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectTexts(g.getChildAt(i), sb, depth + 1);
            }
        }
    }

    private static boolean isBottomTabLabel(String text) {
        if (text == null) return false;
        String t = text.trim();
        for (String label : HIDE_BOTTOM_TABS) {
            if (label.equals(t)) return true;
        }
        return false;
    }

    /**
     * 个别底部 tab（「赚钱」）的文字在 P1 加入时尚未设置，P1 拦不到；
     * 在文字设置时把它从 BottomTabBarLayout 的 tabButtonList 和子视图里一起摘掉，
     * 保证应用自己的列表长度与子视图数一致，剩余 tab 才能正常排版。
     */
    private void dropBottomTab(View textView, String label) {
        try {
            View cur = textView;
            View tabRoot = null;
            View bar = null;
            for (int i = 0; i < 8; i++) {
                Object parent = cur.getParent();
                if (!(parent instanceof View)) break;
                View pv = (View) parent;
                if ("com.dragon.read.widget.BottomTabBarLayout".equals(pv.getClass().getName())) {
                    bar = pv;
                    tabRoot = cur;
                    break;
                }
                cur = pv;
            }
            if (bar == null || tabRoot == null) return;
            try {
                Method gl = bar.getClass().getMethod("getTabButtonList");
                Object listObj = gl.invoke(bar);
                if (listObj instanceof java.util.List) {
                    java.util.List list = (java.util.List) listObj;
                    for (int i = list.size() - 1; i >= 0; i--) {
                        Object g = list.get(i);
                        Object gv = g.getClass().getMethod("getView").invoke(g);
                        if (gv == tabRoot) list.remove(i);
                    }
                }
            } catch (Throwable t) {
                log("dropBottomTab list failed: " + t);
            }
            hideView(tabRoot, "bottom tab [" + label + "]");
            bar.requestLayout();
        } catch (Throwable t) {
            log("dropBottomTab failed: " + t);
        }
    }

    /**
     * 默认打开的底部导航：参考 fanqie-customizer（Pulp，GPL-3.0）的思路，
     * 在 MainFragmentActivity 启动时直接替换初始 tab 分发参数（BottomTabBarItemType 枚举），
     * 而不是靠找文字点按钮。本模块按 7.3.7.33 重新定位并独立实现。
     * 7.3.7.33 对应 L1()（返回目标 tab 枚举）与 m2(BottomTabBarItemType,boolean,boolean,String,boolean)。
     */
    private void hookStartupTab(ClassLoader loader) {
        try {
            String mode = Config.defaultTab;
            String enumName;
            if ("shelf".equals(mode)) enumName = "BookShelf";
            else if ("store".equals(mode)) enumName = "BookStore";
            else if ("mine".equals(mode)) enumName = "MyProfile";
            else {
                log("startup tab: auto (no override)");
                return;
            }
            Class<?> actCls = Class.forName(MAIN_ACTIVITY, false, loader);
            Class<?> tabCls = Class.forName(TAB_TYPE_CLASS, false, loader);
            final Object desiredTab;
            try {
                desiredTab = Enum.valueOf(tabCls.asSubclass(Enum.class), enumName);
            } catch (Throwable t) {
                log("startup tab: enum " + enumName + " not found: " + t);
                return;
            }

            Method onCreate = null;
            try {
                onCreate = actCls.getDeclaredMethod("onCreate", Bundle.class);
            } catch (Throwable t) {
                log("startup tab: onCreate not found");
            }
            if (onCreate != null) {
                onCreate.setAccessible(true);
                hook(onCreate).intercept(new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object th = chain.getThisObject();
                        if (th instanceof Activity) {
                            final Activity act = (Activity) th;
                            synchronized (STARTUP_PENDING) {
                                STARTUP_PENDING.put(act, Boolean.TRUE);
                            }
                            MAIN_HANDLER.postDelayed(new Runnable() {
                                @Override public void run() {
                                    synchronized (STARTUP_PENDING) { STARTUP_PENDING.remove(act); }
                                }
                            }, 5000);
                        }
                        return chain.proceed();
                    }
                });
            }

            Method l1 = null;
            Method dispatch = null;
            for (Method m : actCls.getDeclaredMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 0 && tabCls.isAssignableFrom(m.getReturnType())) {
                    l1 = m;
                } else if (m.getReturnType() == void.class && pt.length == 5 && pt[0] == tabCls
                        && pt[1] == boolean.class && pt[2] == boolean.class
                        && pt[3] == String.class && pt[4] == boolean.class) {
                    dispatch = m;
                }
            }
            if (l1 == null && dispatch == null) {
                log("startup tab: target methods not found");
                return;
            }
            final Field tabField = findFieldOfType(actCls, tabCls);

            if (l1 != null) {
                l1.setAccessible(true);
                hook(l1).intercept(new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object orig = chain.proceed();
                        Object th = chain.getThisObject();
                        if (th instanceof Activity && shouldForceStartup((Activity) th)) {
                            boolean normal = isNormalLaunch((Activity) th);
                            if (normal) {
                                startupResolved = true;
                                log("startup L1 override orig=" + orig + " -> " + desiredTab);
                                return desiredTab;
                            }
                            log("startup L1 skip (explicit intent) orig=" + orig);
                        }
                        return orig;
                    }
                });
                log("startup L1 hook installed: " + l1.getName());
            }

            if (dispatch != null) {
                dispatch.setAccessible(true);
                hook(dispatch).intercept(new XposedInterface.Hooker() {
                    @Override
                    public Object intercept(XposedInterface.Chain chain) throws Throwable {
                        Object th = chain.getThisObject();
                        if (th instanceof Activity && shouldForceStartup((Activity) th)) {
                            Activity act = (Activity) th;
                            boolean normal = isNormalLaunch(act);
                            if (normal) {
                                Object[] args = chain.getArgs().toArray();
                                Object orig = args[0];
                                args[0] = desiredTab;
                                if (tabField != null) {
                                    try { tabField.set(act, desiredTab); } catch (Throwable ignored) {}
                                }
                                startupResolved = true;
                                clearPending(act);
                                log("startup dispatch override orig=" + orig + " -> " + desiredTab + " src=" + args[3]);
                                return chain.proceed(args);
                            }
                            log("startup dispatch skip (explicit intent) orig=" + args0(chain));
                        }
                        return chain.proceed();
                    }
                });
                log("startup dispatch hook installed: " + dispatch.getName());
            }
        } catch (Throwable t) {
            log("startup tab hook failed: " + t);
        }
    }

    private static String args0(XposedInterface.Chain chain) {
        try {
            return String.valueOf(chain.getArg(0));
        } catch (Throwable ignored) {
            return "?";
        }
    }

    private static Field findFieldOfType(Class<?> cls, Class<?> type) {
        try {
            for (Field f : cls.getDeclaredFields()) {
                if (f.getType() == type && !Modifier.isStatic(f.getModifiers())) {
                    f.setAccessible(true);
                    return f;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean shouldForceStartup(Activity act) {
        synchronized (STARTUP_PENDING) {
            return STARTUP_PENDING.containsKey(act);
        }
    }

    private static void clearPending(Activity act) {
        synchronized (STARTUP_PENDING) {
            STARTUP_PENDING.remove(act);
        }
    }

    /** 仅普通启动（桌面图标/启动页）才替换默认 tab；带 tabName/key_default_tab 或站外 scheme 的跳转不干预。 */
    private static boolean isNormalLaunch(Activity act) {
        try {
            Intent in = act.getIntent();
            if (in == null) return true;
            if (in.hasExtra("key_default_tab")) return false;
            String tabName = in.getStringExtra("tabName");
            if (tabName != null && tabName.length() > 0) return false;
            String data = in.getDataString();
            if (data != null && !data.startsWith("dragon1967://") && !data.startsWith("sslocal://")) {
                return false;
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    private void jumpToShelf(final Activity activity) {
        if (startupResolved) return;
        if (!"shelf".equals(Config.defaultTab)) return;
        if (jumpAttempts > 12) return;
        jumpAttempts++;
        try {
            View root = activity.getWindow().getDecorView();
            View shelf = findText(root, "书架");
            View target = shelf;
            while (target != null && !target.isClickable()) {
                Object parent = target.getParent();
                target = parent instanceof View ? (View) parent : null;
            }
            if (target != null && target.performClick()) {
                startupResolved = true;
                log("jumped to shelf (fallback click attempt=" + jumpAttempts + ")");
                return;
            }
        } catch (Throwable ignored) {
        }
        MAIN_HANDLER.postDelayed(new Runnable() {
            @Override public void run() {
                try { jumpToShelf(activity); } catch (Throwable ignored) {}
            }
        }, 350);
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
        if (!Config.banner) return;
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
        if (!Config.topTabs) return;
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
            // 不在 SlidingTabLayout 中（例如「我的」页的收藏/圈子入口）不动
            if (inSlidingTab && tab != null) {
                hideView(tab, TOP_TAB_REASON + " [" + textOf(view) + "]");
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
            if (Config.readerAdBar && isReaderAdText(t)) return true;
            if (Config.welfare && isWelfareText(t)) return true;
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
            if (Config.readerAdBar && isReaderAdText(t)) {
                hideReaderAdEntry(view, true);
                return;
            }
            if (Config.welfare && isWelfareText(t)) {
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
        if (!Config.readerAdBar) return;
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
        if (!Config.welfare) return;
        try {
            // 隐藏页面（如已被拦截的「福利」tab 页）里也有同名「福利」文字，其祖先为 GONE/INVISIBLE，
            // 不是悬浮球，直接忽略，不做任何重试（否则每次 setText 都会触发一轮无效扫描）。
            View anc = view;
            for (int i = 0; i < 14; i++) {
                if (anc.getVisibility() != View.VISIBLE) return;
                Object p = anc.getParent();
                if (!(p instanceof View)) break;
                anc = (View) p;
            }
            int sw = view.getResources().getDisplayMetrics().widthPixels;
            int sh = view.getResources().getDisplayMetrics().heightPixels;
            View cur = view;
            View best = null;
            for (int i = 0; i < 14; i++) {
                Object parent = cur.getParent();
                if (!(parent instanceof View)) break;
                View pv = (View) parent;
                int w = pv.getWidth();
                int h = pv.getHeight();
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
                }
                return;
            }
            int[] loc = new int[2];
            best.getLocationOnScreen(loc);
            int right = loc[0] + best.getWidth();
            if (right >= sw * 0.70f) {
                hideView(best, "welfare floating button");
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

    /**
     * 直接移除控件：从父容器 removeView 彻底摘除，而不是 setVisibility(GONE) 留占位。
     * 摘除瞬间若父容器正在 layout（抛异常），post 到下一帧重试。
     */
    private void hideView(final View view, String reason) {
        try {
            String vcn = view.getClass().getName();
            if (vcn.contains("StaggeredFeedLayout") && !isRemovableFeed(view)) {
                return; // 书城主列表，不是推荐流，不能移除
            }
            Object parent = view.getParent();
            // SuperSwipeRefreshLayout 会缓存内容子控件（getTargetView）并在 onMeasure/onLayout 里继续布局它；
            // 只摘掉内层 feed 会让它对已脱窗的旧引用重新 measure/layout（Compose 直接崩），
            // 因此推荐流直接挂在该刷新布局下时，把整个刷新容器一起摘掉。
            if (parent instanceof View && "com.dragon.read.widget.refresh.SuperSwipeRefreshLayout"
                    .equals(parent.getClass().getName())) {
                View host = (View) parent;
                Object hostParent = host.getParent();
                if (hostParent instanceof ViewGroup) {
                    ((ViewGroup) hostParent).removeView(host);
                    log("removed [" + reason + "] " + vcn + " with SuperSwipeRefreshLayout from "
                            + hostParent.getClass().getName() + ":" + idName((View) hostParent));
                    return;
                }
            }
            if (parent instanceof ViewGroup) {
                ((ViewGroup) parent).removeView(view);
                log("removed [" + reason + "] " + vcn + " from "
                        + parent.getClass().getName() + ":" + idName((View) parent)
                        + " size=" + view.getWidth() + "x" + view.getHeight());
            } else {
                log("skipped detached [" + reason + "] " + view.getClass().getName());
            }
        } catch (Throwable t) {
            log("remove failed, retry [" + reason + "] " + view.getClass().getName() + ": " + t);
            try {
                view.post(new Runnable() {
                    @Override public void run() {
                        try {
                            Object parent = view.getParent();
                            if (parent instanceof ViewGroup) ((ViewGroup) parent).removeView(view);
                        } catch (Throwable ignored) {
                        }
                    }
                });
            } catch (Throwable ignored) {
            }
        }
    }

    private void log(String msg) {
        try {
            log(android.util.Log.INFO, TAG, msg);
        } catch (Throwable ignored) {
        }
    }
}
