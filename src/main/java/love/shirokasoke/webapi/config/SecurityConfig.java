package love.shirokasoke.webapi.config;

import com.gtnewhorizon.gtnhlib.config.Config;

import love.shirokasoke.webapi.MyMod;

@Config(modid = MyMod.MODID, category = "server.security", filename = "WebAPI", configSubDirectory = "shirokasoke")
public class SecurityConfig {

    @Config.Comment("Simple token used to auth HTTP requests")
    public static String authToken = "";

    @Config.Comment({ "Auth chain, executed in order; index = priority",
        "'MD5TokenProvider': validate MD5(authToken + current UTC hour), rotates hourly",
        "'TokenProvider': validate plain authToken",
        "'FinalProvider': fallback, always PASS; remove it and requests are denied by default",
        "Unlisted or unconfigured providers are not registered" })
    public static String[] authChain = new String[] { "MD5TokenProvider", "TokenProvider", "FinalProvider" };

    @Config.Comment({ "List of URL prefixes which need auth",
        "Format: '<path>|GET|POST|PATCH|DELETE', e.g. '/setblock|GET|POST', '/chunk/force|GET|POST', '/gt5/batch|GET|PATCH|POST', '/ae/cpu|GET|POST|DELETE'" })
    public static String[] authUrlPrefixes = new String[] { "/setblock|GET|POST", "/chunk/force|GET|POST" };

    @Config.Comment({ "List of URL prefixes to ban",
        "Format: '<path>|GET|POST', e.g. '/setblock|GET|POST', '/chunk/force|GET|POST'" })
    public static String[] bannedPrefixes = new String[] {};

    @Config.Comment("List of route paths to disable completely (e.g. '/test', '/profiler')")
    public static String[] disabledRoutes = new String[] {};
}
