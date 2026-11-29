package com.umc.nuvibe.domain.user.service;

import com.umc.nuvibe.domain.notification.service.FcmTokenService;
import com.umc.nuvibe.domain.user.dto.request.AuthRequest;
import com.umc.nuvibe.domain.user.dto.response.TokenRes;
import com.umc.nuvibe.domain.user.entity.User;
import com.umc.nuvibe.domain.user.repository.UserRepository;
import com.umc.nuvibe.domain.user.vo.AuthProvider;
import com.umc.nuvibe.domain.user.vo.VerificationType;
import com.umc.nuvibe.global.service.EmailVerificationService;
import com.umc.nuvibe.global.apiPayLoad.error.AuthErrorCode;
import com.umc.nuvibe.global.apiPayLoad.error.UserErrorCode;
import com.umc.nuvibe.global.apiPayLoad.exception.BusinessException;
import com.umc.nuvibe.global.security.jwt.JwtTokenProvider;
import io.jsonwebtoken.Claims;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.regex.Pattern;

@Service
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final FcmTokenService fcmTokenService;
    private final EmailVerificationService verificationService;

    public AuthServiceImpl(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtTokenProvider jwtTokenProvider,
                           FcmTokenService fcmTokenService, EmailVerificationService verificationService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.fcmTokenService = fcmTokenService;
        this.verificationService = verificationService;
    }

    @Override
    @Transactional
    public void signUp(AuthRequest.SignUpReq request) {
        validateSignUpRequest(request);

        if (userRepository.existsByEmail(request.getEmail())) {
            throw new BusinessException(AuthErrorCode.EMAIL_ALREADY_EXIST);
        }

        // 이메일이 인증되었는지 확인
        verificationService.checkEmailVerified(request.getEmail());

        String encodedPassword=passwordEncoder.encode(request.getPassword());

        User user=User.createLocalUser(
                request.getName(),
                request.getNickname(),
                request.getEmail(),
                encodedPassword
        );

        userRepository.save(user);

        // 가입이 끝난 인증 토큰은 바로 정리
        verificationService.deleteVerificationToken(request.getEmail(), VerificationType.JOIN);
    }

    @Override
    @Transactional
    public TokenRes login(AuthRequest.LoginReq request) {
        User user=userRepository.findByEmail(request.getEmail())
                .orElseThrow(()-> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BusinessException(AuthErrorCode.PASSWORD_UNMATCH_ERROR);
            // passwordEncoder가 password를 해싱하여 비교해줌
        }

        String accessToken=jwtTokenProvider.createAccessToken(user,AuthProvider.LOCAL);
        String refreshToken=jwtTokenProvider.createRefreshToken(user, AuthProvider.LOCAL);

        user.updateRefreshToken(refreshToken);
        userRepository.save(user);

        return new TokenRes(accessToken,refreshToken);
    }

    @Override
    @Transactional
    public void logout(Long userId) {
        User user=userRepository.findById(userId)
                .orElseThrow(()-> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        user.updateRefreshToken(null);
        userRepository.save(user);

        // 로그아웃한 기기로 푸시가 가지 않도록 토큰 비활성화
        fcmTokenService.deactivateAllTokens(userId);
    }

    @Override
    @Transactional
    public void withdraw(Long userId) {
        User user=userRepository.findById(userId)
                .orElseThrow(()-> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        userRepository.delete(user);
    }

    @Override
    public void sendJoinVerificationCode(String email) {
        if (userRepository.existsByEmail(email)) {
            throw new BusinessException(AuthErrorCode.EMAIL_ALREADY_EXIST);
        }

        verificationService.sendVerificationCode(email, VerificationType.JOIN);
    }

    @Override
    @Transactional
    public void verifyJoinCode(String email, String code) {
        if (userRepository.existsByEmail(email)) {
            throw new BusinessException(AuthErrorCode.EMAIL_ALREADY_EXIST);
        }

        verificationService.verifyCode(email, code, VerificationType.JOIN);
    }

    @Override
    public void sendPasswordResetCode(String email) {
        if (!userRepository.existsByEmail(email)) {
            throw new BusinessException(UserErrorCode.USER_NOT_FOUND);
        }

        verificationService.sendVerificationCode(email, VerificationType.PASSWORD_RESET);
    }

    @Override
    @Transactional
    public void verifyPasswordResetCode(AuthRequest.VerifyCodeReq request) {
        if (!userRepository.existsByEmail(request.getEmail())) {
            throw new BusinessException(UserErrorCode.USER_NOT_FOUND);
        }

        verificationService.verifyCode(request.getEmail(), request.getCode(), VerificationType.PASSWORD_RESET);
    }

    @Override
    @Transactional
    public void resetPasswordWithCode(AuthRequest.PasswordResetReq request) {
        validatePassword(request.getNewPassword(), request.getConfirmPassword());

        // 코드가 인증되었는지 확인
        verificationService.checkCodeIsVerified(request.getEmail(), VerificationType.PASSWORD_RESET);

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        user.updatePassword(passwordEncoder.encode(request.getNewPassword()));

        // 기존 로그인 세션 무효화
        user.updateRefreshToken(null);

        // 사용된 인증 코드 삭제
        verificationService.deleteVerificationToken(request.getEmail(), VerificationType.PASSWORD_RESET);
    }

    @Override
    public void checkCurrentPassword(Long userId, AuthRequest.CheckPasswordReq request) {
        User user=userRepository.findById(userId)
                .orElseThrow(()-> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BusinessException(AuthErrorCode.PASSWORD_UNMATCH_ERROR);
        }
    }

    @Override
    @Transactional
    public TokenRes reissueToken(String authorizationHeader) {
        String refreshToken = jwtTokenProvider.extractBearerToken(authorizationHeader);

        jwtTokenProvider.validateToken(refreshToken);

        Long userId = jwtTokenProvider.getUserIdFromToken(refreshToken);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));

        // DB에 저장된 최신 리프레시 토큰과 같을 때만 재발급 (로그아웃, 재발급된 이전 토큰 차단)
        if (user.getRefreshToken() == null || !user.getRefreshToken().equals(refreshToken)) {
            throw new BusinessException(AuthErrorCode.JWT_INVALID_TOKEN);
        }

        Claims claims = jwtTokenProvider.parseClaims(refreshToken);
        AuthProvider authProvider = AuthProvider.valueOf(claims.get("AuthProvider", String.class));

        String newAccessToken = jwtTokenProvider.createAccessToken(user, authProvider);
        String newRefreshToken = jwtTokenProvider.createRefreshToken(user, authProvider);

        user.updateRefreshToken(newRefreshToken);

        return new TokenRes(newAccessToken, newRefreshToken);
    }


    private void validateSignUpRequest(AuthRequest.SignUpReq request) {

        if (!PASSWORD_PATTERN.matcher(request.getPassword()).matches()) {
            throw new BusinessException(AuthErrorCode.INVALID_PASSWORD_FORMAT);
        }

        if(!request.getPassword().equals(request.getConfirmPassword())) {
            throw new BusinessException(AuthErrorCode.CONFIRM_PASSWORD_MISMATCH);
        }

        if (!EMAIL_PATTERN.matcher(request.getEmail()).matches()) {
            throw new BusinessException(AuthErrorCode.INVAILD_EMAIL_FORMAT);
        }
    }

    private void validatePassword(String password, String confirmPassword) {
        if (!PASSWORD_PATTERN.matcher(password).matches()) {
            throw new BusinessException(AuthErrorCode.INVALID_PASSWORD_FORMAT);
        }

        if (!password.equals(confirmPassword)) {
            throw new BusinessException(AuthErrorCode.CONFIRM_PASSWORD_MISMATCH);
        }
    }

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private static final Pattern PASSWORD_PATTERN =
            Pattern.compile("^(?=.*[a-zA-Z])(?=.*\\d)(?=.*\\W).{8,20}$");


}
