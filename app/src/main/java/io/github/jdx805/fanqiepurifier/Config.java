package io.github.jdx805.fanqiepurifier;

/**
 * 模块功能开关：已移除模块设置界面，所有功能固定默认开启。
 * 如需停用整个模块，可在 LSPosed 管理器中关闭本模块或移出作用域。
 */
final class Config {
    static final boolean enabled = true;
    static final String defaultTab = "shelf"; // auto / store / shelf / mine
    static final boolean ads = true;
    static final boolean commentBar = true;
    static final boolean bottomTabs = true;
    static final boolean feeds = true;
    static final boolean banner = true;
    static final boolean topTabs = true;
    static final boolean readerAdBar = true;
    static final boolean topPromo = true;
    static final boolean welfare = true;
    static final boolean adCloseHint = true;

    private Config() {
    }
}
