package io.github.daqinshihuang.sesame.util;

import io.github.daqinshihuang.sesame.util.compat.HookBackend;
import io.github.daqinshihuang.sesame.util.compat.XC_MethodHook;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 框架无关的反射与 Hook 兼容工具。
 *
 * <p>业务代码统一使用本类；真实 Hook 由现代或传统框架入口通过
 * {@link #setBackend(HookBackend)} 注入的后端完成。
 */
public class XHelpers {

    /** 由现代或传统框架入口注入；业务代码不直接依赖任何一套 Xposed API。 */
    private static volatile HookBackend sBackend;

    /**
     * callMethod / callStaticMethod 的 Method 查找缓存。
     * <p>key 用弱引用持有目标 Class，宿主类被 GC 后不会被缓存阻止 ClassLoader 回收；
     * 命中时省去每次 getDeclaredMethods + 参数匹配的反射开销。
     */
    private static final Map<MethodCacheKey, Method> CALL_METHOD_CACHE = new ConcurrentHashMap<>();

    /** 缓存硬上限：达到即整体清空，兜底僵尸 key 与异常膨胀（也顺带释放 argTypes 的强引用）。 */
    private static final int MAX_METHOD_CACHE_SIZE = 1024;

    public static void setBackend(HookBackend backend) {
        sBackend = backend;
    }

    private static void ensureInit() {
        if (sBackend == null) {
            throw new IllegalStateException("XHelpers 未初始化，请先由框架入口调用 XHelpers.setBackend(...)");
        }
    }

    // ----------------------------------------------------------------
    // 类 / 方法 / 字段查找
    // ----------------------------------------------------------------

    public static Class<?> findClass(String name, ClassLoader cl) {
        try {
            return cl.loadClass(name);
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("Class not found: " + name, e);
        }
    }

    public static Class<?> findClassIfExists(String name, ClassLoader cl) {
        try {
            return cl.loadClass(name);
        } catch (Throwable t) {
            // 探测型调用：找不到类属正常情况（用于兼容不同版本/机型），静默返回 null，不打日志
            return null;
        }
    }

    public static Method findMethodExact(Class<?> clazz, String name, Class<?>... paramTypes) {
        try {
            return clazz.getDeclaredMethod(name, paramTypes);
        } catch (NoSuchMethodException e) {
            throw new RuntimeException("Method not found: " + clazz.getName() + "#" + name, e);
        }
    }

    public static Constructor<?> findConstructorExact(Class<?> clazz, Class<?>... paramTypes) {
        try {
            return clazz.getDeclaredConstructor(paramTypes);
        } catch (NoSuchMethodException e) {
            throw new RuntimeException("Constructor not found: " + clazz.getName(), e);
        }
    }

    public static Field findField(Class<?> clazz, String fieldName) {
        Class<?> c = clazz;
        while (c != null) {
            try {
                return c.getDeclaredField(fieldName);
            } catch (NoSuchFieldException ignored) {
                c = c.getSuperclass();
            }
        }
        throw new RuntimeException("Field not found: " + clazz.getName() + "#" + fieldName);
    }

    // ----------------------------------------------------------------
    // 调用 / 字段读写
    // ----------------------------------------------------------------

    public static Object callMethod(Object obj, String name, Object... args) {
        Method m = findMethodBestMatch(obj.getClass(), name, args, false);
        try {
            m.setAccessible(true);
            return m.invoke(obj, args);
        } catch (IllegalArgumentException e) {
            // 对象与 Method 声明类不匹配，通常是宿主热修复/插件化换了 ClassLoader，
            // 旧 Method 已失效，清空缓存让下次重新查找。
            CALL_METHOD_CACHE.clear();
            throw new RuntimeException("callMethod failed: " + name, e);
        } catch (Exception e) {
            throw new RuntimeException("callMethod failed: " + name, e);
        }
    }

    public static Object callStaticMethod(Class<?> clazz, String name, Object... args) {
        Method m = findMethodBestMatch(clazz, name, args, true);
        try {
            m.setAccessible(true);
            return m.invoke(null, args);
        } catch (IllegalArgumentException e) {
            CALL_METHOD_CACHE.clear();
            throw new RuntimeException("callStaticMethod failed: " + name, e);
        } catch (Exception e) {
            throw new RuntimeException("callStaticMethod failed: " + name, e);
        }
    }

    public static Object getObjectField(Object obj, String fieldName) {
        try {
            Field f = findField(obj.getClass(), fieldName);
            f.setAccessible(true);
            return f.get(obj);
        } catch (Exception e) {
            throw new RuntimeException("getObjectField failed: " + fieldName, e);
        }
    }

    public static void setObjectField(Object obj, String fieldName, Object value) {
        try {
            Field f = findField(obj.getClass(), fieldName);
            f.setAccessible(true);
            f.set(obj, value);
        } catch (Exception e) {
            throw new RuntimeException("setObjectField failed: " + fieldName, e);
        }
    }

    public static Object getStaticObjectField(Class<?> clazz, String fieldName) {
        try {
            Field f = findField(clazz, fieldName);
            f.setAccessible(true);
            return f.get(null);
        } catch (Exception e) {
            throw new RuntimeException("getStaticObjectField failed: " + fieldName, e);
        }
    }

    public static void setStaticObjectField(Class<?> clazz, String fieldName, Object value) {
        try {
            Field f = findField(clazz, fieldName);
            f.setAccessible(true);
            f.set(null, value);
        } catch (Exception e) {
            throw new RuntimeException("setStaticObjectField failed: " + fieldName, e);
        }
    }

    public static Object newInstance(Class<?> clazz, Object... args) {
        Class<?>[] argTypes = getArgTypes(args);
        Constructor<?> c = findConstructorBestMatch(clazz, argTypes);
        try {
            c.setAccessible(true);
            return c.newInstance(args);
        } catch (Exception e) {
            throw new RuntimeException("newInstance failed: " + clazz.getName(), e);
        }
    }

    // ----------------------------------------------------------------
    // Hook 桥接
    // ----------------------------------------------------------------

    public static XC_MethodHook.Unhook findAndHookMethod(Class<?> clazz, String name, Object... argsAndCallback) {
        int last = argsAndCallback.length - 1;
        XC_MethodHook callback = (XC_MethodHook) argsAndCallback[last];
        Class<?>[] paramTypes = new Class<?>[last];
        for (int i = 0; i < last; i++) {
            paramTypes[i] = (Class<?>) argsAndCallback[i];
        }
        Method m = findMethodUpwards(clazz, name, paramTypes);
        return hookMember(m, callback);
    }

    /**
     * 沿继承链向上查找方法（等价旧 Xposed 的 findAndHookMethod 语义）。
     * <p>{@link #findMethodExact} 只看本类声明的方法，Hook 子类继承来的方法会找不到；
     * 这里先在本类找，找不到再逐级上溯父类，最后再看接口。
     */
    public static Method findMethodUpwards(Class<?> clazz, String name, Class<?>... paramTypes) {
        Class<?> current = clazz;
        while (current != null) {
            try {
                return current.getDeclaredMethod(name, paramTypes);
            } catch (NoSuchMethodException ignored) {
                current = current.getSuperclass();
            }
        }
        for (Class<?> iface : clazz.getInterfaces()) {
            try {
                return iface.getDeclaredMethod(name, paramTypes);
            } catch (NoSuchMethodException ignored) {
                // 继续尝试其它接口。
            }
        }
        throw new RuntimeException("Method not found: " + clazz.getName() + "#" + name);
    }

    public static XC_MethodHook.Unhook findAndHookMethod(String className, ClassLoader cl, String name, Object... argsAndCallback) {
        Class<?> clazz = findClass(className, cl);
        return findAndHookMethod(clazz, name, argsAndCallback);
    }

    public static XC_MethodHook.Unhook findAndHookConstructor(Class<?> clazz, Object... argsAndCallback) {
        int last = argsAndCallback.length - 1;
        XC_MethodHook callback = (XC_MethodHook) argsAndCallback[last];
        Class<?>[] paramTypes = new Class<?>[last];
        for (int i = 0; i < last; i++) {
            paramTypes[i] = (Class<?>) argsAndCallback[i];
        }
        Constructor<?> c = findConstructorExact(clazz, paramTypes);
        return hookMember(c, callback);
    }

    public static XC_MethodHook.Unhook hookMember(java.lang.reflect.Member member, XC_MethodHook callback) {
        ensureInit();
        return sBackend.hook(member, callback);
    }

    // ----------------------------------------------------------------
    // 内部辅助
    // ----------------------------------------------------------------

    private static Class<?>[] getArgTypes(Object... args) {
        if (args == null) {
            return new Class<?>[0];
        }
        Class<?>[] types = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            types[i] = (args[i] != null) ? args[i].getClass() : null;
        }
        return types;
    }

    private static Method findMethodBestMatch(Class<?> clazz, String name, Object[] args, boolean staticOnly) {
        Class<?>[] argTypes = getArgTypes(args);
        MethodCacheKey key = new MethodCacheKey(clazz, name, argTypes, staticOnly);
        Method cached = CALL_METHOD_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        Method m = searchMethods(clazz, name, argTypes, staticOnly, true);
        if (m == null) {
            m = searchMethods(clazz, name, argTypes, staticOnly, false);
        }
        if (m == null) {
            throw new RuntimeException("No method " + name + " matching args in " + clazz.getName());
        }
        m.setAccessible(true);
        if (CALL_METHOD_CACHE.size() >= MAX_METHOD_CACHE_SIZE) {
            CALL_METHOD_CACHE.clear();
        }
        CALL_METHOD_CACHE.put(key, m);
        return m;
    }

    private static Method searchMethods(Class<?> clazz, String name, Class<?>[] argTypes, boolean staticOnly, boolean declaredOnly) {
        if (declaredOnly) {
            // 旧 Xposed 的 callMethod 会沿继承链查找（含 protected / 包私有方法），
            // 这里同样上溯父类，否则宿主把方法放在父类时调用会找不到。
            Class<?> current = clazz;
            while (current != null) {
                Method m = matchMethod(current.getDeclaredMethods(), name, argTypes, staticOnly);
                if (m != null) {
                    return m;
                }
                current = current.getSuperclass();
            }
            return null;
        }
        return matchMethod(clazz.getMethods(), name, argTypes, staticOnly);
    }

    private static Method matchMethod(Method[] methods, String name, Class<?>[] argTypes, boolean staticOnly) {
        for (Method m : methods) {
            if (!m.getName().equals(name)) {
                continue;
            }
            if (staticOnly && !Modifier.isStatic(m.getModifiers())) {
                continue;
            }
            Class<?>[] pts = m.getParameterTypes();
            if (pts.length != argTypes.length) {
                continue;
            }
            boolean ok = true;
            for (int i = 0; i < pts.length; i++) {
                if (argTypes[i] != null && !isAssignable(pts[i], argTypes[i])) {
                    ok = false;
                    break;
                }
            }
            if (ok) {
                return m;
            }
        }
        return null;
    }

    private static Constructor<?> findConstructorBestMatch(Class<?> clazz, Class<?>[] argTypes) {
        for (Constructor<?> c : clazz.getDeclaredConstructors()) {
            Class<?>[] pts = c.getParameterTypes();
            if (pts.length != argTypes.length) {
                continue;
            }
            boolean ok = true;
            for (int i = 0; i < pts.length; i++) {
                if (argTypes[i] != null && !isAssignable(pts[i], argTypes[i])) {
                    ok = false;
                    break;
                }
            }
            if (ok) {
                return c;
            }
        }
        throw new RuntimeException("No constructor matching args in " + clazz.getName());
    }

    private static boolean isAssignable(Class<?> paramType, Class<?> argType) {
        if (paramType.isPrimitive()) {
            Class<?> boxed = PRIMITIVE_BOX.get(paramType);
            return boxed != null && boxed.equals(argType);
        }
        return paramType.isAssignableFrom(argType);
    }

    private static final Map<Class<?>, Class<?>> PRIMITIVE_BOX = new HashMap<>();

    static {
        PRIMITIVE_BOX.put(int.class, Integer.class);
        PRIMITIVE_BOX.put(long.class, Long.class);
        PRIMITIVE_BOX.put(boolean.class, Boolean.class);
        PRIMITIVE_BOX.put(double.class, Double.class);
        PRIMITIVE_BOX.put(float.class, Float.class);
        PRIMITIVE_BOX.put(short.class, Short.class);
        PRIMITIVE_BOX.put(byte.class, Byte.class);
        PRIMITIVE_BOX.put(char.class, Character.class);
    }

    /** 手动清空 Method 缓存：宿主重启 / ClassLoader 变化关键节点可调用。 */
    public static void clearCallMethodCache() {
        CALL_METHOD_CACHE.clear();
    }

    /** Method 缓存 key：弱引用持有目标 Class，按 identity 区分不同 ClassLoader 的同名类。 */
    private static final class MethodCacheKey {
        private final WeakReference<Class<?>> clazz;
        private final String name;
        private final Class<?>[] argTypes;
        private final boolean staticOnly;
        private final int hash;

        MethodCacheKey(Class<?> clazz, String name, Class<?>[] argTypes, boolean staticOnly) {
            this.clazz = new WeakReference<>(clazz);
            this.name = name;
            this.argTypes = argTypes;
            this.staticOnly = staticOnly;
            this.hash = 31 * (31 * (31 * System.identityHashCode(clazz) + name.hashCode())
                    + (staticOnly ? 1 : 0)) + Arrays.hashCode(argTypes);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof MethodCacheKey)) {
                return false;
            }
            MethodCacheKey that = (MethodCacheKey) o;
            Class<?> a = this.clazz.get();
            Class<?> b = that.clazz.get();
            // 任一 Class 已被 GC 视为不相等；僵尸 key 不会命中，由上限兜底清理
            return a != null && a == b
                    && staticOnly == that.staticOnly
                    && name.equals(that.name)
                    && Arrays.equals(argTypes, that.argTypes);
        }
    }
}
