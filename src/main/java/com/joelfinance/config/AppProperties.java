package com.joelfinance.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {
    private Jwt jwt = new Jwt();
    private Admin admin = new Admin();
    private Cors cors = new Cors();
    private Cookie cookie = new Cookie();
    private Storage storage = new Storage();

    @Getter
    @Setter
    public static class Jwt {
        private String secret;
        private long expirationMs = 900_000L;
        private int refreshDays = 365;
    }

    @Getter
    @Setter
    public static class Cookie {
        private boolean secure;
        private String sameSite = "Lax";
    }

    @Getter
    @Setter
    public static class Storage {
        private String dir = "data/uploads";
        private long maxBytes = 20L * 1024 * 1024;
    }

    @Getter
    @Setter
    public static class Admin {
        private String email;
        private String initialPassword;
    }

    @Getter
    @Setter
    public static class Cors {
        private String allowedOrigins = "http://localhost:*";
    }
}
