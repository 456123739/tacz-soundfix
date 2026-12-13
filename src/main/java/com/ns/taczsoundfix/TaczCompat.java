package com.ns.taczsoundfix;

import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.LoadingModList;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * TACZ 版本探测。
 *
 * <p>Mixin 的应用时机远早于模组构造，这时 {@link ModList} 可能还没准备好，
 * 因此优先查询 FML 的 {@link LoadingModList}（它来自 mods 目录扫描结果）。
 *
 * <p>本模组注入的是 TACZ 1.2.0 起的音效/动画内部方法；低于 1.2 的版本方法签名不同，
 * 此时所有 Mixin 都不应用，模组退化为「什么也不做」，而不是让游戏崩在启动阶段。
 */
public final class TaczCompat {

    private static final String TACZ = "tacz";

    private static final Pattern VERSION = Pattern.compile("(\\d+)\\.(\\d+)");

    private TaczCompat() {
    }

    /** TACZ 是否已安装。 */
    public static boolean present() {
        LoadingModList loading = LoadingModList.get();
        if (loading != null && loading.getModFileById(TACZ) != null) {
            return true;
        }
        ModList loaded = ModList.get();
        return loaded != null && loaded.isLoaded(TACZ);
    }

    /** TACZ 版本号字符串（取不到时返回空串）。 */
    public static String version() {
        LoadingModList loading = LoadingModList.get();
        if (loading != null) {
            var info = loading.getModFileById(TACZ);
            if (info != null) {
                return info.versionString();
            }
        }
        ModList loaded = ModList.get();
        if (loaded != null) {
            var container = loaded.getModContainerById(TACZ);
            if (container.isPresent()) {
                return container.get().getModInfo().getVersion().toString();
            }
        }
        return "";
    }

    /** TACZ 是否 >= 1.2（本模组注入的方法从 1.2.0 起存在）。 */
    public static boolean supported() {
        if (!present()) {
            return false;
        }
        Matcher matcher = VERSION.matcher(version());
        if (!matcher.find()) {
            // 版本号解析不出来时按「支持」处理：宁可让它跑，也不要静默失效。
            return true;
        }
        int major = Integer.parseInt(matcher.group(1));
        int minor = Integer.parseInt(matcher.group(2));
        return major > 1 || (major == 1 && minor >= 2);
    }
}
