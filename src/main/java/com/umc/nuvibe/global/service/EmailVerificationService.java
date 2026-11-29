package com.umc.nuvibe.global.service;

import com.umc.nuvibe.domain.user.entity.EmailVerificationToken;
import com.umc.nuvibe.domain.user.repository.EmailVerificationTokenRepository;
import com.umc.nuvibe.domain.user.vo.VerificationType;
import com.umc.nuvibe.global.apiPayLoad.error.MailErrorCode;
import com.umc.nuvibe.global.apiPayLoad.exception.BusinessException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    // 코드 입력 제한 시간
    private static final long CODE_VALID_MINUTES = 5;
    // 인증을 마친 뒤 가입, 비밀번호 변경을 끝내야 하는 시간
    private static final long VERIFIED_VALID_MINUTES = 30;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final EmailVerificationTokenRepository tokenRepository;
    private final JavaMailSender javaMailSender;
    private final Clock clock;

    // 인증 코드 발송
    @Transactional
    public void sendVerificationCode(String email, VerificationType verificationType) {
        // 같은 이메일과 타입으로 발급받았던 기존 토큰 삭제
        tokenRepository.deleteByEmailAndVerificationType(email, verificationType);

        String code = generateVerificationCode();
        tokenRepository.save(new EmailVerificationToken(
                email, verificationType, code, now().plusMinutes(CODE_VALID_MINUTES)));

        try {
            MimeMessage message = createVerificationCodeEmailMessage(
                    email, code, getEmailSubject(verificationType), getEmailPurpose(verificationType));
            javaMailSender.send(message);
        } catch (MessagingException | MailException e) {
            log.warn("인증 메일 발송 실패: type={}, reason={}", verificationType, e.getMessage());
            throw new BusinessException(MailErrorCode.EMAIL_SEND_FAILED);
        }
    }

    // 인증 코드 검증
    @Transactional
    public void verifyCode(String email, String code, VerificationType verificationType) {
        EmailVerificationToken verificationToken = tokenRepository.findByEmailAndVerificationType(email, verificationType)
                .orElseThrow(() -> new BusinessException(MailErrorCode.INVALID_VERIFICATION_CODE));

        if (verificationToken.isExpired(now())) {
            tokenRepository.delete(verificationToken);
            throw new BusinessException(MailErrorCode.VERIFICATION_CODE_EXPIRED);
        }

        if (!verificationToken.getVerificationCode().equals(code)) {
            throw new BusinessException(MailErrorCode.INVALID_VERIFICATION_CODE);
        }

        verificationToken.verified(now().plusMinutes(VERIFIED_VALID_MINUTES));
    }

    // 인증 완료 여부 확인
    @Transactional(readOnly = true)
    public void checkCodeIsVerified(String email, VerificationType verificationType) {
        EmailVerificationToken token = tokenRepository
                .findByEmailAndVerificationType(email, verificationType)
                .orElseThrow(() -> new BusinessException(MailErrorCode.CODE_NOT_VERIFIED));

        if (token.isExpired(now())) {
            throw new BusinessException(MailErrorCode.VERIFICATION_CODE_EXPIRED);
        }

        if (!token.isVerified()) {
            throw new BusinessException(MailErrorCode.CODE_NOT_VERIFIED);
        }
    }

    // 회원가입 이메일 인증 완료 여부 확인
    @Transactional(readOnly = true)
    public void checkEmailVerified(String email) {
        checkCodeIsVerified(email, VerificationType.JOIN);
    }

    // 사용이 끝난 토큰 삭제
    @Transactional
    public void deleteVerificationToken(String email, VerificationType verificationType) {
        tokenRepository.deleteByEmailAndVerificationType(email, verificationType);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    // 6자리 숫자 코드 (100000~999999)
    private String generateVerificationCode() {
        return String.valueOf(100000 + RANDOM.nextInt(900000));
    }

    private String getEmailSubject(VerificationType type) {
        return switch (type) {
            case JOIN -> "[Nuvibe] 회원가입 이메일 인증";
            case EMAIL_CHANGE -> "[Nuvibe] 이메일 변경 인증";
            case PASSWORD_RESET -> "[Nuvibe] 비밀번호 재설정 인증";
        };
    }

    private String getEmailPurpose(VerificationType type) {
        return switch (type) {
            case JOIN -> "회원가입";
            case EMAIL_CHANGE -> "이메일 변경";
            case PASSWORD_RESET -> "비밀번호 재설정";
        };
    }

    // HTML 이메일 메시지 생성 (6자리 코드)
    private MimeMessage createVerificationCodeEmailMessage(String email, String code, String subject, String purpose) throws MessagingException {
        MimeMessage message = javaMailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

        helper.setTo(email);
        helper.setSubject(subject);

        String htmlContent = """
            <html>
            <body style="font-family: Arial, sans-serif; line-height: 1.6; color: #333;">
                <div style="max-width: 600px; margin: 0 auto; padding: 20px; border: 1px solid #ddd; border-radius: 10px;">
                    <h2 style="color: #4CAF50;">Nuvibe %s 인증</h2>
                    <p>안녕하세요,</p>
                    <p>아래 6자리 인증 코드를 입력하여 인증을 완료해주세요.</p>
                    <div style="text-align: center; margin: 30px 0;">
                        <div style="display: inline-block; padding: 20px 40px; background-color: #f5f5f5; border: 2px dashed #4CAF50; border-radius: 8px;">
                            <span style="font-size: 32px; font-weight: bold; letter-spacing: 8px; color: #4CAF50;">%s</span>
                        </div>
                    </div>
                    <p style="color: #999; font-size: 14px; text-align: center;">
                        이 인증 코드는 <strong>%d분간</strong> 유효합니다.
                    </p>
                    <hr style="border: none; border-top: 1px solid #eee; margin: 20px 0;">
                    <p style="color: #999; font-size: 12px;">
                        본인이 요청하지 않은 경우, 이 이메일을 무시하셔도 됩니다.
                    </p>
                </div>
            </body>
            </html>
            """.formatted(purpose, code, CODE_VALID_MINUTES);

        helper.setText(htmlContent, true);
        return message;
    }
}
