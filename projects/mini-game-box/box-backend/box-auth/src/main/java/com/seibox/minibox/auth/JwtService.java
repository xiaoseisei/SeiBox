package com.seibox.minibox.auth;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    public String issueToken(Long userId, String username) {
        return Base64.getEncoder()
            .encodeToString((userId + ":" + username).getBytes(StandardCharsets.UTF_8));
    }
}
