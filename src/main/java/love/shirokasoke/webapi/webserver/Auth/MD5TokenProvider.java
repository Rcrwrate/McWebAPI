package love.shirokasoke.webapi.webserver.Auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.List;

import love.shirokasoke.webapi.config.SecurityConfig;

/**
 * 基于 MD5 Token 的认证
 */
public class MD5TokenProvider extends TokenProvider {

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private static final long SECONDS_PER_HOUR = 3600L;

    public MD5TokenProvider() {
        super();
    }

    public MD5TokenProvider(int priority) {
        super(priority);
    }

    /**
     * token 缓存
     */
    private record CachedToken(long hour, String token) {}

    private static volatile CachedToken cache;

    /**
     * 计算当前小时对应的 MD5 token
     */
    public static String currentToken() {
        String authToken = SecurityConfig.authToken;
        if (authToken == null || authToken.isEmpty()) {
            return "";
        }
        long hour = Instant.now()
            .getEpochSecond() / SECONDS_PER_HOUR;

        CachedToken cached = cache;
        if (cached != null && cached.hour() == hour) {
            return cached.token();
        }

        String token = md5Hex(authToken + hour);
        cache = new CachedToken(hour, token);
        return token;
    }

    /**
     * 计算字符串的 MD5
     */
    private static String md5Hex(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        final byte[] digest;
        try {
            digest = MessageDigest.getInstance("MD5")
                .digest(input.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 algorithm is not available", e);
        }
        char[] out = new char[digest.length * 2];
        for (int i = 0; i < digest.length; i++) {
            out[i * 2] = HEX[(digest[i] >> 4) & 0x0F];
            out[i * 2 + 1] = HEX[digest[i] & 0x0F];
        }
        return new String(out);
    }

    @Override
    public AuthResult authenticate(String uri, String method, List<String> authorization) {
        if (SecurityConfig.authToken == null || SecurityConfig.authToken.isEmpty() || urlCache.isEmpty()) {
            return AuthResult.skip();
        }
        if (!needAuth(uri, method)) {
            return AuthResult.skip();
        }
        if (authorization == null || authorization.size() != 1) {
            return AuthResult.deny("missing or invalid Authorization header");
        }
        final String expected = currentToken();
        for (String auth : authorization) {
            if (auth != null) {
                String token = auth.startsWith("Bearer ") ? auth.substring(7) : auth;
                if (expected.equals(token)) {
                    return AuthResult.pass();
                }
            }
        }
        return AuthResult.deny("invalid token");
    }
}
