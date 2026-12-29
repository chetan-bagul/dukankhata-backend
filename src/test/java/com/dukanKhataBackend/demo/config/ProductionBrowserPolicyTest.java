package com.dukanKhataBackend.demo.config;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.session.web.http.CookieSerializer;
import static org.junit.jupiter.api.Assertions.*;

class ProductionBrowserPolicyTest {
    @Test
    void acceptsExactOrigins() {
        new ProductionBrowserPolicy(true, 900, List.of("https://shop.example.org", "https://shop.example.org:8443"));
    }

    @Test
    void rejectsUnsafeSettings() {
        List<String> good = List.of("https://shop.example.org");
        assertThrows(IllegalStateException.class, () -> new ProductionBrowserPolicy(false, 900, good));
        assertThrows(IllegalStateException.class, () -> new ProductionBrowserPolicy(true, 1800, good));
        assertThrows(IllegalStateException.class, () -> new ProductionBrowserPolicy(true, 900, List.of()));
        for (String bad : List.of("", "*", "http://localhost:5174", "https://*.example.org",
                "https://example.org/", "https://example.org?x", "https://example.org#x",
                "https://user@example.org", "https://example.org:65536", "https://example.org:0")) {
            assertThrows(IllegalStateException.class,
                    () -> new ProductionBrowserPolicy(true, 900, List.of(good.getFirst(), bad)), bad);
        }
    }

    @Test
    void secureSessionCookieIncludesBrowserFlags() {
        var serializer = new SessionConfig().cookieSerializer(true);
        var response = new MockHttpServletResponse();
        serializer.writeCookieValue(new CookieSerializer.CookieValue(
                new MockHttpServletRequest(), response, "test-session"));
        String header = response.getHeader("Set-Cookie");
        assertNotNull(header);
        for (String flag : List.of("DUKAN_SESSION=", "Secure", "HttpOnly", "SameSite=Lax", "Path=/")) {
            assertTrue(header.contains(flag), flag);
        }
    }
}
