package com.umc.nuvibe.global.scheduler;

import com.umc.nuvibe.domain.user.repository.EmailVerificationTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

@Slf4j
@Component
@RequiredArgsConstructor
public class EmailTokenCleanupScheduler {

    private final EmailVerificationTokenRepository tokenRepository;
    private final Clock clock;

    // 5분마다 만료 시간이 지난 이메일 인증 토큰 정리
    @Scheduled(cron = "0 */5 * * * *", zone = "Asia/Seoul")
    @Transactional
    public void cleanupExpiredTokens() {
        int deletedCount = tokenRepository.deleteAllExpiredBefore(LocalDateTime.now(clock));

        if (deletedCount > 0) {
            log.info("만료된 이메일 인증 토큰 {}건 삭제 완료", deletedCount);
        }
    }
}
