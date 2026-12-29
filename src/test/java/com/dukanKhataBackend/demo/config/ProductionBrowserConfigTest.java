package com.dukanKhataBackend.demo.config;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class ProductionBrowserConfigTest {
    private AnnotationConfigApplicationContext context(MockEnvironment env) {
        var yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application-prod.yml"));
        env.getPropertySources().addLast(new PropertiesPropertySource("prod", yaml.getObject()));
        env.setActiveProfiles("prod");
        var context = new AnnotationConfigApplicationContext();
        context.setEnvironment(env);
        context.getBeanFactory().setConversionService(new org.springframework.core.convert.support.DefaultConversionService());
        context.register(ProductionBrowserConfig.class);
        return context;
    }

    @Test
    void resolvesProductionDefaultsAndOrigins() {
        try (var ctx = context(new MockEnvironment().withProperty("CORS_ALLOWED_ORIGINS",
                "https://shop.example.org,https://app.example.org"))) {
            ctx.refresh();
            assertEquals(new ProductionBrowserPolicy(true, 900,
                    List.of("https://shop.example.org", "https://app.example.org")),
                    ctx.getBean(ProductionBrowserPolicy.class));
        }
    }

    @Test
    void startupFailsWithMissingOriginsOrInsecureOverride() {
        try (var missing = context(new MockEnvironment());
             var insecure = context(new MockEnvironment()
                     .withProperty("CORS_ALLOWED_ORIGINS", "https://shop.example.org")
                     .withProperty("COOKIE_SECURE", "false"))) {
            assertThrows(BeanCreationException.class, missing::refresh);
            assertThrows(BeanCreationException.class, insecure::refresh);
        }
    }
}
