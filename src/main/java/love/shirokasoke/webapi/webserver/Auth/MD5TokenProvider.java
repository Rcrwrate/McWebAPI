package love.shirokasoke.webapi.webserver.Auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

import love.shirokasoke.webapi.config.SecurityConfig;

/**
 * 基于 MD5 Token 的认证
 */
public class MD5TokenProvider extends TokenProvider {

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    final private String md5 = md5Hex(SecurityConfig.authToken);

    public MD5TokenProvider() {
        super();
    }

    public MD5TokenProvider(int priority) {
        super(priority);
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
        for (String auth : authorization) {
            if (auth != null) {
                String token = auth.startsWith("Bearer ") ? auth.substring(7) : auth;
                if (md5.equals(token)) {
                    return AuthResult.pass();
                }
            }
        }
        return AuthResult.deny("invalid token");
    }
}
