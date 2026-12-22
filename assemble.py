import sys, zipfile, shutil, pathlib

unsigned, dex, out = map(pathlib.Path, sys.argv[1:4])
final = out / "assembled.apk"
shutil.copyfile(unsigned, final)

module_prop = """id=io.github.jdx805.fanqiepurifier
name=番茄小说净化
version=1.0.5
versionCode=6
author=jdx805
description=移除番茄免费小说的推荐、短剧、广告、福利与互动入口，支持默认底部导航与功能开关
minApiVersion=102
targetApiVersion=102
staticScope=true
autoHotReload=false
"""

with zipfile.ZipFile(final, "a", zipfile.ZIP_DEFLATED) as z:
    z.write(dex, "classes.dex")
    z.writestr("META-INF/xposed/java_init.list", "io.github.jdx805.fanqiepurifier.FanqieNoChapterActions\n")
    z.writestr("META-INF/xposed/scope.list", "com.dragon.read\n")
    z.writestr("META-INF/xposed/module.prop", module_prop.encode("utf-8"))

print(final)
