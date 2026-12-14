package io.github.daqinshihuang.sesame.hook;

import androidx.annotation.NonNull;

import io.github.daqinshihuang.sesame.util.XHelpers;
import io.github.daqinshihuang.sesame.util.compat.XC_LoadPackage;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/** libxposed API 102 入口，由 META-INF/xposed/java_init.list 声明。 */
public class LibXposedEntry extends XposedModule {

    private static final String TAG = LibXposedEntry.class.getSimpleName();
    private LibXposedHookBackend backend;

    @Override
    public void onModuleLoaded(@NonNull XposedModuleInterface.ModuleLoadedParam param) {
        reportFrameworkInfoSafely();
        backend = new LibXposedHookBackend(this);
        XHelpers.setBackend(backend);
        log(4, TAG, "event=module_loaded api=" + getApiVersion()
                + " framework=" + getFrameworkName() + " version=" + getFrameworkVersion());
        ApplicationHook.onModernModuleLoaded();
    }

    @Override
    public void onPackageReady(@NonNull XposedModuleInterface.PackageReadyParam param) {
        reportFrameworkInfoSafely();
        // 某些框架可能跳过 onModuleLoaded，这里兜底注入后端。
        if (backend == null) {
            backend = new LibXposedHookBackend(this);
        }
        XHelpers.setBackend(backend);
        XC_LoadPackage.LoadPackageParam lpparam = new XC_LoadPackage.LoadPackageParam();
        lpparam.packageName = param.getPackageName();
        // 支付宝子进程也会回调；使用真实进程名，避免每个子进程重复初始化。
        lpparam.processName = ApplicationHook.getCurrentProcessName(param.getPackageName());
        lpparam.classLoader = param.getClassLoader();
        new ApplicationHook().handleLoadPackage(lpparam);
    }

    /** 环境识别只用于首页展示，任何框架实现差异都不能中断真正的模块加载。 */
    private void reportFrameworkInfoSafely() {
        try {
            reportFrameworkInfo();
        } catch (Throwable t) {
            try {
                log(6, TAG, "event=framework_info_failed", t);
            } catch (Throwable ignored) {
            }
        }
    }

    private void reportFrameworkInfo() {
        String name = null;
        boolean rootKnown = false;
        boolean root = false;
        try {
            name = getFrameworkName();
        } catch (Throwable ignored) {
        }
        try {
            long properties = getFrameworkProperties();
            rootKnown = true;
            root = (properties & XposedInterface.PROP_CAP_SYSTEM) != 0;
        } catch (Throwable ignored) {
        }
        // LSPosed 属于 root 注入；部分实现不下发系统能力位时也不能误显示成免 root。
        if (name != null && name.toLowerCase(java.util.Locale.ROOT).contains("lsposed")) {
            rootKnown = true;
            root = true;
        }
        String moduleApkPath = null;
        try {
            android.content.pm.ApplicationInfo moduleInfo = getModuleApplicationInfo();
            if (moduleInfo != null) {
                moduleApkPath = moduleInfo.sourceDir;
            }
        } catch (Throwable ignored) {
        }
        ApplicationHook.setRuntimeFrameworkInfo(name, rootKnown, root, moduleApkPath);
        log(4, TAG, "event=framework_info name=" + name
                + " rootKnown=" + rootKnown + " root=" + root
                + " moduleApkPath=" + moduleApkPath);
    }
}
