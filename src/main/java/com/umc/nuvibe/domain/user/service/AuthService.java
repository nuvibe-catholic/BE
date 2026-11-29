package com.umc.nuvibe.domain.user.service;

import com.umc.nuvibe.domain.user.dto.request.AuthRequest;
import com.umc.nuvibe.domain.user.dto.response.TokenRes;

public interface AuthService {
    void signUp(AuthRequest.SignUpReq request);
    TokenRes login(AuthRequest.LoginReq request);
    void logout(Long userId);
    void withdraw(Long userId);

    // 회원가입 인증
    void sendJoinVerificationCode(String email);
    void verifyJoinCode(String email, String code);

    // 비밀번호 초기화
    void sendPasswordResetCode(String email);
    void verifyPasswordResetCode(AuthRequest.VerifyCodeReq request);
    void resetPasswordWithCode(AuthRequest.PasswordResetReq request);

    void checkCurrentPassword(Long userId, AuthRequest.CheckPasswordReq request);
    TokenRes reissueToken(String authorizationHeader);
}
