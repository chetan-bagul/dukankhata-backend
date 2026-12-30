
package com.dukanKhataBackend.demo.common.session;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Slf4j
@Component
@Profile("session-test")
@RequiredArgsConstructor
public class SessionTestRunner implements CommandLineRunner {

    private final SessionRepository<? extends Session>
            sessionRepository;

    @Override
    public void run(String... args) {

        testSession(sessionRepository);
    }

    private <S extends Session> void testSession(
            SessionRepository<S> repository
    ) {

        // Create a new session
        S session = repository.createSession();

        String sessionId = session.getId();

        try {

            session.setAttribute("testUserId", 101L);

            session.setAttribute(
                    "testMessage",
                    "Redis session working"
            );

            session.setMaxInactiveInterval(
                    Duration.ofMinutes(2)
            );

            // Save session in Redis
            repository.save(session);

            log.info("Session created successfully");

            // Retrieve session from Redis
            S savedSession =
                    repository.findById(sessionId);

            if (savedSession == null) {
                throw new IllegalStateException(
                        "Session retrieval failed"
                );
            }

            Long testUserId = savedSession.getAttribute("testUserId");
            String testMessage = savedSession.getAttribute("testMessage");

            log.info("Session user ID: {}", testUserId);
            log.info("Session message: {}", testMessage);

            log.info(
                    "Session timeout: {} seconds",
                    savedSession.getMaxInactiveInterval()
                            .getSeconds()
            );

        } finally {

            // Delete temporary session
            repository.deleteById(sessionId);
        }

        if (repository.findById(sessionId) != null) {
            throw new IllegalStateException(
                    "Session deletion failed"
            );
        }

        log.info("Session deleted successfully");

        log.info("Redis session test completed successfully");
    }
}
