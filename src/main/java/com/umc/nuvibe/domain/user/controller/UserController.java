package com.umc.nuvibe.domain.user.controller;

import com.umc.nuvibe.domain.user.dto.request.UserRequest;
import com.umc.nuvibe.domain.user.dto.response.UserNicknameUpdateRes;
import com.umc.nuvibe.domain.user.dto.response.UserSettingUpdateRes;
import com.umc.nuvibe.domain.user.service.UserService;
import com.umc.nuvibe.global.apiPayLoad.response.Response;
import com.umc.nuvibe.global.apiPayLoad.result.UserResultCode;
import com.umc.nuvibe.global.security.annotation.AuthUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Tag(name = "User", description = "회원 정보 API")
public class UserController {

    private final UserService userService;

    @PatchMapping("/nickname")
    @Operation(summary = "닉네임 수정", description = "유저의 닉네임을 수정합니다.")
    public Response<UserNicknameUpdateRes> updateUserNickname(
            @AuthUser Long userId,
            @RequestBody @Valid UserRequest.NicknameUpdateReq request) {
        UserNicknameUpdateRes response = userService.updateUserNickname(userId, request.getNickname());
        return Response.ok(UserResultCode.USER_NICKNAME_UPDATE_OK, response);
    }

    @PatchMapping("/password")
    @Operation(summary = "비밀번호 재설정", description = "유저의 비밀번호를 재설정합니다. 사용자의 현재 비번 확인 후 이 api 호출하시면 됩니다.")
    public Response<String> reissuePassword(
            @AuthUser Long userId,
            @RequestBody @Valid UserRequest.ReissuePasswordReq request) {
        userService.reissuePassword(userId, request);
        return Response.ok(UserResultCode.USER_PASSWORD_REISSUE_OK, "비밀번호가 재설정되었습니다.");
    }

    @PatchMapping("/settings")
    @Operation(summary = "유저 설정 변경", description = "유저의 알림 설정을 변경합니다.")
    public Response<UserSettingUpdateRes> updateSetting(
            @AuthUser Long userId,
            @RequestBody @Valid UserRequest.UserSettingReq request) {
        UserSettingUpdateRes response = userService.updateSetting(userId, request);
        return Response.ok(UserResultCode.USER_SETTING_UPDATE_OK, response);
    }
}
