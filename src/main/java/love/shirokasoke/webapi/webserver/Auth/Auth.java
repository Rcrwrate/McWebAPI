package love.shirokasoke.webapi.webserver.Auth;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import love.shirokasoke.webapi.MyMod;
import love.shirokasoke.webapi.config.SecurityConfig;

/**
 * 认证管理器
 * <p>
 * 调用时按优先级从高到低（priority 数值从小到大）依次调用各 provider：
 * - 任一 provider 返回 PASS → 认证通过
 * - 任一 provider 返回 DENY → 认证失败
 * - provider 返回 SKIP → 跳过，继续下一个
 * - 所有 provider 都 SKIP → 认证失败
 */
public class Auth {

    /** 读多写少 */
    private static final List<AuthProvider> providers = new CopyOnWriteArrayList<>();

    /**
     * 注册所有认证插件
     */
    public static void init() {
        providers.clear();

        if (SecurityConfig.bannedPrefixes.length > 0) {
            registerProvider(new BannedPreProvider().setup(SecurityConfig.bannedPrefixes));
        }

        int priority;
        if (SecurityConfig.authToken != null && !SecurityConfig.authToken.isEmpty()) {

            priority = priorityOf("MD5TokenProvider");
            if (priority >= 0 && SecurityConfig.authUrlPrefixes.length > 0) {
                registerProvider(new MD5TokenProvider(priority).setup(SecurityConfig.authUrlPrefixes));
            }

            priority = priorityOf("TokenProvider");
            if (priority >= 0 && SecurityConfig.authUrlPrefixes.length > 0) {
                registerProvider(new TokenProvider(priority).setup(SecurityConfig.authUrlPrefixes));
            }
        }

        priority = priorityOf("FinalProvider");
        if (priority >= 0) {
            registerProvider(new FinalProvider(priority));
        }

        if (providers.isEmpty()) {
            MyMod.LOG.warn("No AuthProvider registered, check SecurityConfig.authChain");
        }
    }

    /**
     * 在 authChain 中查找指定 provider 的位置，未配置时返回 -1
     */
    private static int priorityOf(String name) {
        String[] chain = SecurityConfig.authChain;
        if (chain == null) {
            return -1;
        }
        for (int i = 0; i < chain.length; i++) {
            if (chain[i] != null && chain[i].trim()
                .equalsIgnoreCase(name)) {
                return i;
            }
        }
        return -1;
    }

    public static void registerProvider(AuthProvider provider) {
        providers.add(provider);
        providers.sort((a, b) -> Integer.compare(a.getPriority(), b.getPriority()));
        MyMod.LOG.info("Registered AuthProvider: {} (priority={})", provider.getName(), provider.getPriority());
    }

    public static void removeProvider(AuthProvider provider) {
        providers.remove(provider);
        MyMod.LOG.info("Removed AuthProvider: {}", provider.getName());
    }

    /**
     * 获取所有已注册的认证提供者（只读）
     */
    public static List<AuthProvider> getProviders() {
        return Collections.unmodifiableList(providers);
    }

    public static boolean auth(String uri, String method, List<String> Authorization) {
        for (AuthProvider provider : providers) {
            AuthResult result = provider.authenticate(uri, method, Authorization);

            switch (result.getStatus()) {
                case PASS -> {
                    return true;
                }
                case DENY -> {
                    MyMod.LOG.warn(
                        "Auth denied by provider [{}]: {} - {} {}",
                        provider.getName(),
                        method,
                        uri,
                        result.getMessage());
                    return false;
                }
                case SKIP -> {
                    // 跳过，继续下一个 provider
                }
            }
        }

        // 所有 provider 都 SKIP，默认不通过
        return false;
    }
}
