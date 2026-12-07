package com.umc.nuvibe.domain.user.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

public class UserRequest {

    @Getter
    @Setter
    @NoArgsConstructor
    public static class NicknameUpdateReq {
        @NotBlank
        private String nickname;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class ReissuePasswordReq {
        @NotBlank
        private String password;
        @NotBlank
        private String confirmPassword;
    }

    // null 인 항목은 기존 값을 유지한다
    @Getter
    @Setter
    @NoArgsConstructor
    public static class UserSettingReq {
        private Boolean isServiceAlert;
        private Boolean isSecurityAlert;
        private Boolean isRecommendAlert;
        private Boolean isRecapAlert;
        private Boolean isTribeCreateAlert;
        private Boolean isTribeChatAlert;
        private Boolean isReactionAlert;
    }
}
