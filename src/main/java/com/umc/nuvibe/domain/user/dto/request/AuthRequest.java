package com.umc.nuvibe.domain.user.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

public class AuthRequest {

    @Getter
    @Setter
    @NoArgsConstructor
    public static class SignUpReq {
        @NotBlank
        private String name;
        @NotBlank
        private String nickname;
        @NotBlank
        private String email;
        @NotBlank
        private String password;
        @NotBlank
        private String confirmPassword;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class LoginReq {
        @NotBlank
        private String email;
        @NotBlank
        private String password;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class CheckPasswordReq {
        @NotBlank
        private String password;
    }

    // 회원가입, 비밀번호 초기화 인증 코드 발송
    @Getter
    @Setter
    @NoArgsConstructor
    public static class EmailVerificationReq {
        @NotBlank
        @Email
        private String email;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class VerifyCodeReq {
        @NotBlank
        @Email
        private String email;
        @NotBlank
        private String code;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class PasswordResetReq {
        @NotBlank
        @Email
        private String email;
        @NotBlank
        private String code;
        @NotBlank
        private String newPassword;
        @NotBlank
        private String confirmPassword;
    }


}
