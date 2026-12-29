package com.dukanKhataBackend.demo.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class LaunchPolicyTest {
    private MockEnvironment prod(){
        var e=new MockEnvironment();
        e.setActiveProfiles("prod");
        return e.withProperty("spring.datasource.url","jdbc:postgresql://db.test:5432/demo?sslmode=verify-full&sslrootcert=/etc/hosts")
                .withProperty("spring.data.redis.host","cache.test")
                .withProperty("spring.data.redis.password","dummy")
                .withProperty("spring.data.redis.ssl.enabled","true")
                .withProperty("app.session.cookie-secure","true")
                .withProperty("app.session.timeout-seconds","900")
                .withProperty("app.cors.allowed-origins","https://app.example.org");
    }
    @Test void plainLaunchBlocked(){assertThrows(IllegalStateException.class,()->LaunchPolicy.validate(new MockEnvironment()));}
    @Test void weakDatabaseTlsBlocked(){
        var e=prod().withProperty("spring.datasource.url","jdbc:postgresql://db.test/demo?sslmode=require");
        assertThrows(IllegalStateException.class,()->LaunchPolicy.validate(e));
    }
    @Test void localQaRefusesRemoteDatabase(){
        var e=prod(); e.setActiveProfiles("localqa");
        assertThrows(IllegalStateException.class,()->LaunchPolicy.validate(e));
    }
    @Test void missingCa(){
        assertThrows(IllegalStateException.class,()->LaunchPolicy.validate(prod(),p->false));
    }
    @Test void remoteRedisRequiresTls(){
        var e=prod().withProperty("spring.data.redis.ssl.enabled","false");
        assertThrows(IllegalStateException.class,()->LaunchPolicy.validate(e,p->true));
        e.setProperty("app.allow-loopback-redis","true");
        assertThrows(IllegalStateException.class,()->LaunchPolicy.validate(e,p->true));
        e.setProperty("spring.data.redis.host","127.0.0.1");
        LaunchPolicy.validate(e,p->true);
    }
    @Test void prodTransportAndMigration(){
        var e=prod();
        LaunchPolicy.validate(e,p->true);
        e.setProperty("spring.flyway.enabled","true");
        assertThrows(IllegalStateException.class,()->LaunchPolicy.validate(e,p->true));
        e.setProperty("app.migration-approval","STAGING");
        LaunchPolicy.validate(e,p->true);
    }
}
