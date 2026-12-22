# 番茄小说净化（Fanqie Novel Purifier）

一个用于 **番茄免费小说** 的 LSPosed 模块：在源头拦截整页/插页广告与弹窗，并直接把推荐、短剧、章节末互动栏、福利悬浮球等控件从界面移除，打开应用直达书架。

## 基本信息

| 项     | 值                                                     |
| ----- | ----------------------------------------------------- |
| 模块 ID | `io.github.jdx805.fanqiepurifier`                     |
| 名称    | 番茄小说净化                                                |
| 版本    | v1.0.6（versionCode 7）                                 |
| 作用域   | `com.dragon.read`（番茄免费小说）                             |
| 框架    | LSPosed / libxposed API 102（min/targetApiVersion=102） |
| 源码仓库  | https://github.com/jdx805/FanqieNovelPurifier         |
| LSP 仓库 | https://github.com/Xposed-Modules-Repo/io.github.jdx805.fanqiepurifier |
| 测试版本  | 番茄免费小说 7.3.7.33 / versionCode 73733，LSPosed 2.2.3     |

## 功能

1. **广告位按位过滤**：`checkAdAvailable(String,String)` 按广告位区分——被动广告位直接拦截，放行用户主动点击触发的奖励广告位（如看视频免广告、听书领金币等）。
2. **源头拦截阅读流广告**：`needReadFlowAdLine`、`canReaderVideoAdShow`、`ReaderAdManager.canLoadAd/needInterceptFetchAd`、`checkCanShowTopViewInMainPage/InReader`、`enableRequestAudioInfoFlowAd/PatchAd`、`disableAdGift`、`disableBannerDismissAnimation`、`enableSeriesFeedTopViewAd`、`tryAddBrandSplashOriginAdForReader` 等闸门，以及阅读流插页拦截（`depend.interceptors.b/c`、`ReadFlowAdDynamicInsertFacade`、`ReadFlowVerticalMiniAdHelper`），整页广告不再被插入分页流，翻页不会出现空白页。
3. **短剧广告**：`SeriesPauseAdImpl.enablePauseAd/canShowPauseAd`、`SeriesBannerAdConfig.enableBanner/enableSdkSettings`。
4. **开屏广告**：`OpeningScreenADActivity.showBrandAdView/showImcSplashView/showNaturalAdView`、`BrandTopViewDisplayStrategy`、`SplashHelper`、`NsUtilsDependImpl.canShowScreenAd`。
5. **直播弹窗**：`SipDialogFragment` 弹窗拦截、`NsAdImpl.enterAdLiveRoom`、`LiveAdImpl.enterLiveRoom`、`BdpLiveAdServiceImpl` 直播入口。
6. **弹窗与引导**：自动更新弹窗（`UpdateManager.f/h`）、通知权限引导伪装已授权、桌面卡片请求拦截（`UgAppWidgetAction`、`requestPinAppWidget`）。
7. **隐藏书城搜索栏**（`CommonSearchBar`），书城频道与其他区域不改动。
8. **自动阅读 / 听书不中断**：`PrivilegeManager` 的自动翻页、听书消耗、免广告等 11 个权限判定恒 true，自动阅读与听书不再弹「看广告继续 / 领权益」。
9. **源头移除章节末互动页**：章节末「开启评论」「送礼物」「看视频领金币」互动页（`CommentPageData`）从分页数据列表中直接删除，分页器不再生成这一页，不会留下空白页；同时清空互动栏内部全部控件兜底。
10. **拦截底部 tab**：底部「短剧」「赚钱」tab 在加入底栏时即拦截，不进入列表，剩余 tab 正常排版显示为「书城/书架/我的」。
11. **移除推荐流**：书架与「我的」页的推荐流（「为你推荐」标题、推荐小说瀑布流、推荐背景；连同缓存内容子控件的下拉刷新容器整块摘除，书城主列表保留不受影响）。
12. **移除控件**：书架顶部「无广告畅读专区」卡片、「圈子」「收藏」tab、右侧「福利」悬浮球；阅读页底部各类「看视频」换权益广告条、右上角活动胶囊；清空章节末全屏广告页的「点击关闭广告并退出小说」提示文案。
13. **默认底部导航**：在启动分发阶段替换初始 tab 枚举，启动直接打开「书架」。

> 说明：本模块不使用 `setVisibility(GONE)` 留占位——所有屏蔽项均为「源头拦截」或「从父容器直接移除控件」，因此不会出现「广告停留半秒后消失」或「隐藏后留下空白页」的情况。
>
> 本版本已去掉模块设置页与独立功能开关，所有功能固定开启（仅可在 LSPosed 管理器中整体启用/停用模块）。

## 安装

1. 手机需已安装 LSPosed 框架（API 102+）。
2. 安装本模块 APK。
3. 在 LSPosed 管理器中启用模块，作用域勾选「番茄免费小说」。
4. 强制停止并重启番茄免费小说。

## 兼容版本

- 仅在番茄免费小说 7.3.7.33 上验证；应用更新后控件类名/文案可能变化，需按日志补规则。
- 若同时启用其他去广告模块（如 FanqieHook 的本地会员 / 广告拦截），部分功能会重叠，但不冲突。

## 免责声明

- 本模块仅供个人学习、研究与技术交流使用，请勿用于商业或非法用途。
- 本模块可能导致应用异常、闪退或功能受限，使用风险由使用者自行承担。
- 本模块不收集、上传任何用户数据，不修改账号信息；因使用本模块产生的账号、财产损失，作者不承担责任。
- 本模块为独立编写的 Java 实现，广告位分类名单与广告闸门思路改编自 [FanqieHook](https://github.com/afwfv/FanqieHook)（MIT License，Copyright (c) 2026 afwfv），功能设计与部分拦截思路参考 [fanqie-customizer](https://github.com/mianxyz/fanqie-customizer)（Pulp，GPL-3.0，仅思路参考，未复制其代码）。完整声明与许可证文本见根目录 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
- 下载、安装即视为已阅读并同意本声明。
