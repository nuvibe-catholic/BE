package com.umc.nuvibe.domain.user.entity;

import com.umc.nuvibe.domain.user.vo.VerificationType;
import com.umc.nuvibe.global.apiPayLoad.common.BaseEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EmailVerificationToken extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String verificationCode; // 6자리 인증 코드

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private LocalDateTime expiryTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VerificationType verificationType;

    private boolean isVerified = false;

    public EmailVerificationToken(String email, VerificationType verificationType, String verificationCode, LocalDateTime expiryTime) {
        this.email = email;
        this.verificationType = verificationType;
        this.verificationCode = verificationCode;
        this.expiryTime = expiryTime;
    }

    // 인증 성공 처리, 이후 단계(가입, 비밀번호 변경)를 마칠 수 있도록 유효 시간을 다시 잡는다
    public void verified(LocalDateTime newExpiryTime) {
        this.isVerified = true;
        this.expiryTime = newExpiryTime;
    }

    public boolean isExpired(LocalDateTime now) {
        return expiryTime.isBefore(now);
    }
}
