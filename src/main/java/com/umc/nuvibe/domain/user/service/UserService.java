package com.umc.nuvibe.domain.user.service;

import com.umc.nuvibe.domain.user.dto.request.UserRequest;
import com.umc.nuvibe.domain.user.dto.response.UserNicknameUpdateRes;
import com.umc.nuvibe.domain.user.dto.response.UserSettingUpdateRes;

public interface UserService {
    UserNicknameUpdateRes updateUserNickname(Long userId, String nickname);
    void reissuePassword(Long userId, UserRequest.ReissuePasswordReq request);
    UserSettingUpdateRes updateSetting(Long userId, UserRequest.UserSettingReq request);
}
