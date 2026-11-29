package com.umc.nuvibe.domain.user;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.umc.nuvibe.domain.user.entity.User;
import com.umc.nuvibe.domain.user.repository.EmailVerificationTokenRepository;
import com.umc.nuvibe.domain.user.repository.UserRepository;
import com.umc.nuvibe.domain.user.vo.VerificationType;
import com.umc.nuvibe.global.scheduler.EmailTokenCleanupScheduler;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
class AuthVerificationIntegrationTests {

    private static final String PASSWORD = "Password123!";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository userRepository;
    @Autowired EmailVerificationTokenRepository tokenRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired EmailTokenCleanupScheduler cleanupScheduler;

    @MockitoBean JavaMailSender mailSender;
    @MockitoBean Clock clock;

    private final AtomicReference<Instant> now = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        now.set(Instant.now());
        given(clock.instant()).willAnswer(inv -> now.get());
        given(clock.getZone()).willReturn(ZoneId.of("Asia/Seoul"));
        given(mailSender.createMimeMessage()).willAnswer(inv -> new MimeMessage((Session) null));
    }

    @Test
    void 이메일_인증을_마쳐야_회원가입할_수_있다() throws Exception {
        String email = newEmail();

        // 인증 없이 가입 시도
        signUp(email).andExpect(jsonPath("$.code").value("MAIL008"));

        postJson("/api/auth/verify-code/send", Map.of("email", email))
                .andExpect(jsonPath("$.code").value("USER005"));
        verify(mailSender, times(1)).send(any(MimeMessage.class));

        postJson("/api/auth/verify-code/confirm", Map.of("email", email, "code", "000000"))
                .andExpect(jsonPath("$.code").value("MAIL006"));
        postJson("/api/auth/verify-code/confirm", Map.of("email", email, "code", codeOf(email, VerificationType.JOIN)))
                .andExpect(jsonPath("$.code").value("USER013"));

        signUp(email).andExpect(jsonPath("$.code").value("USER001"));
        assertThat(userRepository.existsByEmail(email)).isTrue();
        // 가입이 끝난 인증 토큰은 정리된다
        assertThat(tokenRepository.findByEmailAndVerificationType(email, VerificationType.JOIN)).isEmpty();

        // 이미 가입된 이메일은 코드 발송 불가
        postJson("/api/auth/verify-code/send", Map.of("email", email))
                .andExpect(jsonPath("$.code").value("AUTH010"));
    }

    @Test
    void 인증_코드는_5분이_지나면_만료된다() throws Exception {
        String email = newEmail();
        postJson("/api/auth/verify-code/send", Map.of("email", email));
        String code = codeOf(email, VerificationType.JOIN);

        advance(Duration.ofMinutes(6));

        postJson("/api/auth/verify-code/confirm", Map.of("email", email, "code", code))
                .andExpect(jsonPath("$.code").value("MAIL007"));
    }

    @Test
    void 인증을_마치면_30분_안에_가입하면_되고_이후에는_정리된다() throws Exception {
        String email = newEmail();
        postJson("/api/auth/verify-code/send", Map.of("email", email));
        postJson("/api/auth/verify-code/confirm", Map.of("email", email, "code", codeOf(email, VerificationType.JOIN)));

        // 코드 유효시간(5분)이 지나도 인증 완료 상태는 유지
        advance(Duration.ofMinutes(20));
        cleanupScheduler.cleanupExpiredTokens();
        assertThat(tokenRepository.findByEmailAndVerificationType(email, VerificationType.JOIN)).isPresent();

        advance(Duration.ofMinutes(11));
        signUp(email).andExpect(jsonPath("$.code").value("MAIL007"));
        cleanupScheduler.cleanupExpiredTokens();
        assertThat(tokenRepository.findByEmailAndVerificationType(email, VerificationType.JOIN)).isEmpty();
    }

    @Test
    void 메일_발송에_실패하면_MAIL004를_응답한다() throws Exception {
        willThrow(new MailSendException("smtp down")).given(mailSender).send(any(MimeMessage.class));

        postJson("/api/auth/verify-code/send", Map.of("email", newEmail()))
                .andExpect(jsonPath("$.code").value("MAIL004"));
    }

    @Test
    void 비밀번호_초기화() throws Exception {
        String email = newEmail();
        saveUser(email);
        String oldRefresh = login(email, PASSWORD).path("refreshToken").asText();

        // 가입되지 않은 이메일
        postJson("/api/auth/password-reset/send-code", Map.of("email", newEmail()))
                .andExpect(jsonPath("$.code").value("USER001"));

        String newPassword = "NewPassword456!";
        Map<String, Object> resetBody = new HashMap<>(Map.of(
                "email", email, "code", "000000", "newPassword", newPassword, "confirmPassword", newPassword));

        // 코드 인증 전에는 초기화 불가
        postJson("/api/auth/password-reset", resetBody).andExpect(jsonPath("$.code").value("MAIL008"));

        postJson("/api/auth/password-reset/send-code", Map.of("email", email))
                .andExpect(jsonPath("$.code").value("USER005"));
        String code = codeOf(email, VerificationType.PASSWORD_RESET);
        postJson("/api/auth/password-reset/verify-code", Map.of("email", email, "code", code))
                .andExpect(jsonPath("$.code").value("USER013"));

        resetBody.put("code", code);
        resetBody.put("confirmPassword", "Different789!");
        postJson("/api/auth/password-reset", resetBody).andExpect(jsonPath("$.code").value("AUTH008"));

        resetBody.put("confirmPassword", newPassword);
        postJson("/api/auth/password-reset", resetBody).andExpect(jsonPath("$.code").value("USER011"));

        User user = userRepository.findByEmail(email).orElseThrow();
        assertThat(passwordEncoder.matches(newPassword, user.getPassword())).isTrue();
        // 기존 세션 무효화, 사용한 코드 삭제
        assertThat(user.getRefreshToken()).isNull();
        assertThat(tokenRepository.findByEmailAndVerificationType(email, VerificationType.PASSWORD_RESET)).isEmpty();
        reissue(oldRefresh).andExpect(jsonPath("$.code").value("AUTH002"));

        postJson("/api/auth/login", Map.of("email", email, "password", PASSWORD))
                .andExpect(jsonPath("$.code").value("AUTH011"));
        login(email, newPassword);
    }

    @Test
    void 토큰_재발급은_최신_리프레시_토큰으로만_된다() throws Exception {
        String email = newEmail();
        saveUser(email);
        JsonNode tokens = login(email, PASSWORD);
        String refresh = tokens.path("refreshToken").asText();

        // 액세스 토큰으로는 재발급 불가
        reissue(tokens.path("accessToken").asText()).andExpect(jsonPath("$.code").value("AUTH002"));

        // 같은 초에 발급되면 토큰 문자열이 같아지므로 1초 넘게 띄운다
        Thread.sleep(1100);
        String body = reissue(refresh)
                .andExpect(jsonPath("$.code").value("USER015"))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String newRefresh = mapper.readTree(body).path("data").path("refreshToken").asText();
        assertThat(newRefresh).isNotEqualTo(refresh);
        assertThat(userRepository.findByEmail(email).orElseThrow().getRefreshToken()).isEqualTo(newRefresh);

        // 이미 사용한 리프레시 토큰은 다시 쓸 수 없다
        reissue(refresh).andExpect(jsonPath("$.code").value("AUTH002"));
    }

    @Test
    void 현재_비밀번호_확인() throws Exception {
        String email = newEmail();
        saveUser(email);
        String access = login(email, PASSWORD).path("accessToken").asText();

        mvc.perform(post("/api/auth/check-password").header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("password", PASSWORD))))
                .andExpect(jsonPath("$.code").value("USER010"));
        mvc.perform(post("/api/auth/check-password").header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("password", "Wrong123!"))))
                .andExpect(jsonPath("$.code").value("AUTH011"));
    }

    private ResultActions signUp(String email) throws Exception {
        return postJson("/api/auth/sign-up", Map.of("name", "test", "nickname", "nick",
                "email", email, "password", PASSWORD, "confirmPassword", PASSWORD));
    }

    private JsonNode login(String email, String password) throws Exception {
        String body = postJson("/api/auth/login", Map.of("email", email, "password", password))
                .andExpect(jsonPath("$.code").value("USER002"))
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).path("data");
    }

    private ResultActions reissue(String token) throws Exception {
        return mvc.perform(post("/api/auth/reissue").header("Authorization", "Bearer " + token));
    }

    private ResultActions postJson(String url, Object body) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)));
    }

    private String codeOf(String email, VerificationType type) {
        return tokenRepository.findByEmailAndVerificationType(email, type).orElseThrow().getVerificationCode();
    }

    private void saveUser(String email) {
        userRepository.save(User.createLocalUser("name", "nick", email, passwordEncoder.encode(PASSWORD)));
    }

    private void advance(Duration duration) {
        now.updateAndGet(instant -> instant.plus(duration));
    }

    private String newEmail() {
        return UUID.randomUUID().toString().substring(0, 8) + "@auth.test";
    }
}
