package com.umc.nuvibe.domain.user.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import com.umc.nuvibe.domain.user.dto.request.UserRequest;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

// 유저 알림 설정 (users.setting JSON 컬럼)
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserSetting implements Serializable {

    // 서비스 알림
    private Boolean isServiceAlert;

    // 계정 보안 알림
    private Boolean isSecurityAlert;

    // 추천 알림
    private Boolean isRecommendAlert;

    // 리캡 알림
    private Boolean isRecapAlert;

    // 트라이브 챗 생성 알림
    private Boolean isTribeCreateAlert;

    // 트라이브 챗 채팅 알림
    private Boolean isTribeChatAlert;

    // 이미지 반응 알림
    private Boolean isReactionAlert;

    // 회원가입 시 기본값 (전체 허용)
    public static UserSetting createDefault() {
        return UserSetting.builder()
                .isServiceAlert(true)
                .isSecurityAlert(true)
                .isRecommendAlert(true)
                .isRecapAlert(true)
                .isTribeCreateAlert(true)
                .isTribeChatAlert(true)
                .isReactionAlert(true)
                .build();
    }

    // 요청에 들어온 항목만 바꾼 새 설정 (null 은 기존 값 유지)
    public UserSetting update(UserRequest.UserSettingReq req) {
        return UserSetting.builder()
                .isServiceAlert(req.getIsServiceAlert() != null ? req.getIsServiceAlert() : this.isServiceAlert)
                .isSecurityAlert(req.getIsSecurityAlert() != null ? req.getIsSecurityAlert() : this.isSecurityAlert)
                .isRecommendAlert(req.getIsRecommendAlert() != null ? req.getIsRecommendAlert() : this.isRecommendAlert)
                .isRecapAlert(req.getIsRecapAlert() != null ? req.getIsRecapAlert() : this.isRecapAlert)
                .isTribeCreateAlert(req.getIsTribeCreateAlert() != null ? req.getIsTribeCreateAlert() : this.isTribeCreateAlert)
                .isTribeChatAlert(req.getIsTribeChatAlert() != null ? req.getIsTribeChatAlert() : this.isTribeChatAlert)
                .isReactionAlert(req.getIsReactionAlert() != null ? req.getIsReactionAlert() : this.isReactionAlert)
                .build();
    }

    // 이전 설정과 비교해 바뀐 항목만 "항목: 이전 -> 이후" 형태로 반환
    public List<String> getDiff(UserSetting prev) {
        List<String> changes = new ArrayList<>();

        compareAndAdd(changes, "서비스 알림", prev.getIsServiceAlert(), this.isServiceAlert);
        compareAndAdd(changes, "계정 보안 알림", prev.getIsSecurityAlert(), this.isSecurityAlert);
        compareAndAdd(changes, "추천 알림", prev.getIsRecommendAlert(), this.isRecommendAlert);
        compareAndAdd(changes, "Recap 알림", prev.getIsRecapAlert(), this.isRecapAlert);
        compareAndAdd(changes, "트라이브 생성 알림", prev.getIsTribeCreateAlert(), this.isTribeCreateAlert);
        compareAndAdd(changes, "트라이브 채팅 알림", prev.getIsTribeChatAlert(), this.isTribeChatAlert);
        compareAndAdd(changes, "반응 알림", prev.getIsReactionAlert(), this.isReactionAlert);

        return changes;
    }

    private void compareAndAdd(List<String> changes, String fieldName, Boolean oldVal, Boolean newVal) {
        if (oldVal != null && !oldVal.equals(newVal)) {
            changes.add(String.format("%s: %s -> %s", fieldName, oldVal, newVal));
        }
    }
}
