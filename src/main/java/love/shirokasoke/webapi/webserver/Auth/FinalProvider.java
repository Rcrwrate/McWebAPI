package love.shirokasoke.webapi.webserver.Auth;

import java.util.List;

public class FinalProvider implements AuthProvider {

    private final int priority;

    public FinalProvider() {
        this(100);
    }

    public FinalProvider(int priority) {
        this.priority = priority;
    }

    @Override
    public int getPriority() {
        return priority;
    }

    @Override
    public String getName() {
        return "dafault";
    }

    @Override
    public AuthResult authenticate(String uri, String method, List<String> authorization) {
        return AuthResult.pass();
    }

}
