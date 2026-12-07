package com.umc.nuvibe.domain.user.service;

import com.umc.nuvibe.domain.notification.event.NotificationEvent;
import com.umc.nuvibe.domain.notification.vo.NotificationType;
import com.umc.nuvibe.domain.user.dto.request.UserRequest;
import com.umc.nuvibe.domain.user.dto.response.UserNicknameUpdateRes;
import com.umc.nuvibe.domain.user.dto.response.UserSettingUpdateRes;
import com.umc.nuvibe.domain.user.entity.User;
import com.umc.nuvibe.domain.user.repository.UserRepository;
import com.umc.nuvibe.domain.user.vo.UserSetting;
import com.umc.nuvibe.global.apiPayLoad.error.AuthErrorCode;
import com.umc.nuvibe.global.apiPayLoad.error.UserErrorCode;
import com.umc.nuvibe.global.apiPayLoad.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private static final long NICKNAME_UPDATE_INTERVAL_DAYS = 14;

    private static final Pattern PASSWORD_PATTERN =
            Pattern.compile("^(?=.*[a-zA-Z])(?=.*\\d)(?=.*\\W).{8,20}$");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Override
    @Transactional
    public UserNicknameUpdateRes updateUserNickname(Long userId, String nickname) {
        User user = findUser(userId);
        LocalDateTime now = LocalDateTime.now(clock);

        // 마지막 변경일로부터 14일이 지나야 다시 바꿀 수 있다
        LocalDateTime lastUpdated = user.getLastNicknameUpdatedDate();
        if (lastUpdated != null) {
            LocalDate nextAvailableDate = lastUpdated.toLocalDate().plusDays(NICKNAME_UPDATE_INTERVAL_DAYS);
            if (nextAvailableDate.isAfter(now.toLocalDate())) {
                throw new BusinessException(UserErrorCode.NICKNAME_UPDATE_RESTRICTED,
                        Map.of("nextAvailableDate", nextAvailableDate.toString()));
            }
        }

        String newNickname = nickname.trim();
        user.updateNickname(newNickname, now);

        // 커밋 이후 닉네임 변경 알림 (NOTI-11)
        eventPublisher.publishEvent(NotificationEvent.of(userId, NotificationType.NOTI_11, null, null, null));

        return new UserNicknameUpdateRes(newNickname);
    }

    @Override
    @Transactional
    public void reissuePassword(Long userId, UserRequest.ReissuePasswordReq request) {
        validatePassword(request.getPassword(), request.getConfirmPassword());

        User user = findUser(userId);
        user.updatePassword(passwordEncoder.encode(request.getPassword()));

        // 커밋 이후 비밀번호 변경 알림 (NOTI-10)
        eventPublisher.publishEvent(NotificationEvent.of(userId, NotificationType.NOTI_10, null, null, null));
    }

    @Override
    @Transactional
    public UserSettingUpdateRes updateSetting(Long userId, UserRequest.UserSettingReq request) {
        User user = findUser(userId);

        UserSetting oldSetting = user.getSetting() != null ? user.getSetting() : UserSetting.createDefault();
        UserSetting newSetting = oldSetting.update(request);
        user.updateSetting(newSetting);

        List<String> changes = newSetting.getDiff(oldSetting);
        return new UserSettingUpdateRes(newSetting, changes);
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
    }

    private void validatePassword(String password, String confirmPassword) {
        if (!PASSWORD_PATTERN.matcher(password).matches()) {
            throw new BusinessException(AuthErrorCode.INVALID_PASSWORD_FORMAT);
        }

        if (!password.equals(confirmPassword)) {
            throw new BusinessException(AuthErrorCode.CONFIRM_PASSWORD_MISMATCH);
        }
    }
}
