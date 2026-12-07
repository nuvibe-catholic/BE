package com.umc.nuvibe.domain.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.umc.nuvibe.domain.notification.entity.Notification;
import com.umc.nuvibe.domain.notification.repository.NotificationRepository;
import com.umc.nuvibe.domain.notification.vo.NotificationType;
import com.umc.nuvibe.domain.user.entity.User;
import com.umc.nuvibe.domain.user.repository.UserRepository;
import com.umc.nuvibe.domain.user.vo.AuthProvider;
import com.umc.nuvibe.global.security.jwt.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
class UserIntegrationTests {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository userRepository;
    @Autowired NotificationRepository notificationRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JwtTokenProvider jwtTokenProvider;

    @MockitoBean Clock clock;

    private final AtomicReference<Instant> now = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        now.set(Instant.now());
        given(clock.instant()).willAnswer(inv -> now.get());
        given(clock.getZone()).willReturn(SEOUL);
    }

    @Test
    void 닉네임은_14일에_한_번만_바꿀_수_있다() throws Exception {
        User user = saveUser();

        patchJson("/api/users/nickname", user, Map.of("nickname", "  새닉네임 "))
                .andExpect(jsonPath("$.code").value("USER008"))
                .andExpect(jsonPath("$.data.nickname").value("새닉네임"));
        assertThat(userRepository.findById(user.getId()).orElseThrow().getNickname()).isEqualTo("새닉네임");

        // 13일 뒤에는 막히고, 다음 변경 가능일을 함께 내려준다
        LocalDate firstChange = LocalDate.ofInstant(now.get(), SEOUL);
        advance(Duration.ofDays(13));
        patchJson("/api/users/nickname", user, Map.of("nickname", "또바꿈"))
                .andExpect(jsonPath("$.code").value("USER002"))
                .andExpect(jsonPath("$.data.nextAvailableDate").value(firstChange.plusDays(14).toString()));

        advance(Duration.ofDays(1));
        patchJson("/api/users/nickname", user, Map.of("nickname", "또바꿈"))
                .andExpect(jsonPath("$.code").value("USER008"));

        // 닉네임 변경 알림 (NOTI-11)
        assertThat(awaitNotifications(user, 2))
                .extracting(Notification::getType)
                .containsOnly(NotificationType.NOTI_11);
    }

    @Test
    void 비밀번호를_변경하면_새_비밀번호로만_로그인된다() throws Exception {
        User user = saveUser();

        patchJson("/api/users/password", user, Map.of("password", "short", "confirmPassword", "short"))
                .andExpect(jsonPath("$.code").value("AUTH007"));
        patchJson("/api/users/password", user, Map.of("password", "NewPassword1!", "confirmPassword", "Other1234!"))
                .andExpect(jsonPath("$.code").value("AUTH008"));

        patchJson("/api/users/password", user, Map.of("password", "NewPassword1!", "confirmPassword", "NewPassword1!"))
                .andExpect(jsonPath("$.code").value("USER011"));

        String saved = userRepository.findById(user.getId()).orElseThrow().getPassword();
        assertThat(passwordEncoder.matches("NewPassword1!", saved)).isTrue();
        assertThat(passwordEncoder.matches("Password123!", saved)).isFalse();

        // 비밀번호 변경 알림 (NOTI-10)
        assertThat(awaitNotifications(user, 1))
                .extracting(Notification::getType)
                .containsExactly(NotificationType.NOTI_10);
    }

    @Test
    void 알림_설정은_보낸_항목만_바뀌고_변경_내역을_돌려준다() throws Exception {
        User user = saveUser();

        patchJson("/api/users/settings", user, Map.of("isSecurityAlert", false, "isRecapAlert", true))
                .andExpect(jsonPath("$.code").value("USER012"))
                .andExpect(jsonPath("$.data.setting.isSecurityAlert").value(false))
                .andExpect(jsonPath("$.data.setting.isServiceAlert").value(true))
                .andExpect(jsonPath("$.data.changes", hasSize(1)))
                .andExpect(jsonPath("$.data.changes[0]").value("계정 보안 알림: true -> false"));

        // 보안 알림을 끄면 비밀번호 변경 알림이 쌓이지 않는다
        patchJson("/api/users/password", user, Map.of("password", "NewPassword1!", "confirmPassword", "NewPassword1!"))
                .andExpect(jsonPath("$.code").value("USER011"));
        Thread.sleep(500);
        assertThat(notificationRepository.findByUserIdOrderByCreatedAtDesc(user.getId())).isEmpty();
    }

    private ResultActions patchJson(String url, User user, Object body) throws Exception {
        return mvc.perform(patch(url)
                .header("Authorization", "Bearer " + jwtTokenProvider.createAccessToken(user, AuthProvider.LOCAL))
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)));
    }

    private List<Notification> awaitNotifications(User user, int expected) throws InterruptedException {
        List<Notification> found = List.of();
        for (int i = 0; i < 50; i++) {
            found = notificationRepository.findByUserIdOrderByCreatedAtDesc(user.getId());
            if (found.size() >= expected) {
                break;
            }
            Thread.sleep(100);
        }
        return found;
    }

    private void advance(Duration duration) {
        now.updateAndGet(instant -> instant.plus(duration));
    }

    private User saveUser() {
        String id = UUID.randomUUID().toString().substring(0, 8);
        return userRepository.save(User.createLocalUser("name", "nick" + id, id + "@user.test",
                passwordEncoder.encode("Password123!")));
    }
}
