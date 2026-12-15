package com.norinti.spring.app.catalogo.auth.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Tarea diaria: evita que la tabla refresh_tokens crezca sin límite. Es segura aunque corra en varios dynos. */
@Component
public class RefreshTokenCleanup {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenCleanup.class);

    private final RefreshTokenService refreshTokens;

    public RefreshTokenCleanup(RefreshTokenService refreshTokens) {
        this.refreshTokens = refreshTokens;
    }

    @Scheduled(cron = "0 30 3 * * *")
    public void purge() {
        int n = refreshTokens.purgeExpired();
        log.info("Limpieza de refresh tokens vencidos: {} eliminados", n);
    }
}
