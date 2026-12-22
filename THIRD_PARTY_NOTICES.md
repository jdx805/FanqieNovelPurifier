# Third-Party Notices

本模块（番茄小说净化 / io.github.jdx805.fanqiepurifier）在实现过程中参考并使用了以下第三方项目的成果：

## FanqieHook（MIT License）

- 项目：https://github.com/afwfv/FanqieHook
- 版权：Copyright (c) 2026 afwfv
- 使用范围：广告位分类名单（被动广告位拦截 / 用户主动奖励广告位放行的分类，改编自 `app/src/main/java/dev/operit/fanqiehook/hooks/AdHooks.kt`），以及广告闸门（`NsAdImpl`、`ReaderAdManager`、`SeriesPauseAdImpl`、`SeriesBannerAdConfig`、`SplashHelper` 等）与本地权限免广告的拦截思路。

```
MIT License

Copyright (c) 2026 afwfv

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## fanqie-customizer / Pulp（GPL-3.0，思路参考）

- 项目：https://github.com/mianxyz/fanqie-customizer
- 许可证：GNU General Public License v3.0
- 使用范围：仅参考其公开功能设计与实现思路（广告位按位过滤、开屏/短剧/直播/更新等弹窗的拦截点、默认底部导航在启动分发阶段替换初始 tab 枚举、以及 7.3.7.33 适配时核对的目标类与方法名）。
- 说明：本模块为独立编写的 Java 实现（单文件反射式 hook），**未复制 Pulp 的源代码**；Pulp 的广告位分类名单本身改编自 FanqieHook（MIT），本模块的对应名单直接源自 FanqieHook，而非 Pulp。

## libxposed API（Apache License 2.0）

- 项目：https://github.com/libxposed/api
- 使用范围：`app/libs/libxposed-api-102.jar`（官方 Maven Central 制品 `io.github.libxposed:api:102.0.0`，仅编译期使用，未修改）。
