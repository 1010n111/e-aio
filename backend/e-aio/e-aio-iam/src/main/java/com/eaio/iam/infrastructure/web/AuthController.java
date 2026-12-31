package com.eaio.iam.infrastructure.web;

import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.AuthnApi;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.ChangePasswordCmd;
import com.eaio.iam.api.dto.LoginCmd;
import com.eaio.iam.api.dto.LogoutCmd;
import com.eaio.iam.api.dto.MfaEnrollDTO;
import com.eaio.iam.api.dto.MfaEnrollConfirmCmd;
import com.eaio.iam.api.dto.MfaResetCmd;
import com.eaio.iam.api.dto.MfaVerifyCmd;
import com.eaio.iam.api.dto.RefreshCmd;
import com.eaio.iam.api.dto.SsoExchangeCmd;
import com.eaio.iam.api.dto.SsoProviderDTO;
import com.eaio.iam.api.dto.TokenDTO;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.iam.application.auth.CaptchaStore;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.application.idp.IdpServiceImpl;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;


@RestController
@RequestMapping("/iam/auth")
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuthController {

    private final AuthnApi authnApi;
    private final UserApi userApi;
    private final IdpServiceImpl idpService;

    public AuthController(AuthnApi authnApi, UserApi userApi, IdpServiceImpl idpService) {
        this.authnApi = authnApi;
        this.userApi = userApi;
        this.idpService = idpService;
    }

    @PostMapping("/Login")
    public TokenDTO login(@Valid @RequestBody LoginCmd cmd) {
        return authnApi.login(cmd);
    }

    @PostMapping("/Refresh")
    public TokenDTO refresh(@Valid @RequestBody RefreshCmd cmd) {
        return authnApi.refresh(cmd);
    }

    @PostMapping("/Logout")
    @PreAuthorize("isAuthenticated()")
    public void logout(@Valid @RequestBody LogoutCmd cmd) {
        authnApi.logout(cmd.refreshToken());
    }

    @PostMapping("/ChangePassword")
    @PreAuthorize("isAuthenticated()")
    public void changePassword(@Valid @RequestBody ChangePasswordCmd cmd) {
        authnApi.changePassword(currentUserId(), cmd);
    }

    @PostMapping("/MfaEnroll")
    @PreAuthorize("isAuthenticated()")
    public MfaEnrollDTO mfaEnroll() {
        return authnApi.mfaEnroll(currentUserId());
    }

    @PostMapping("/MfaVerify")
    public TokenDTO mfaVerify(@Valid @RequestBody MfaVerifyCmd cmd) {
        return authnApi.mfaVerifyChallenge(cmd.mfaChallengeId(), cmd.totpCode(), cmd.device());
    }

    @PostMapping("/MfaEnrollConfirm")
    @PreAuthorize("isAuthenticated()")
    public List<String> mfaEnrollConfirm(@Valid @RequestBody MfaEnrollConfirmCmd cmd) {
        return authnApi.mfaEnrollConfirm(currentUserId(), cmd.totpCode());
    }

    @PostMapping("/MfaReset")
    @PreAuthorize("hasAuthority('iam:user:mfa')")
    public void mfaReset(@Valid @RequestBody MfaResetCmd cmd) {
        authnApi.mfaReset(cmd.userId(), cmd.reason());
    }

    @PostMapping("/Captcha")
    public Map<String, String> captcha() {
        int code = 1000 + new SecureRandom().nextInt(9000);
        String svg = "<svg xmlns='http://www.w3.org/2000/svg' width='100' height='36'>"
                + "<rect width='100%' height='100%' fill='#f5f7fa'/>"
                + "<text x='12' y='26' font-size='22' fill='#333'>" + code + "</text></svg>";
        String image = "data:image/svg+xml;base64,"
                + Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8));
        String captchaId = UUID.randomUUID().toString();
        CaptchaStore.put(captchaId, String.valueOf(code));
        return Map.of("captchaId", captchaId, "image", image, "expiresIn", "120");
    }

    @PostMapping("/SsoProviders")
    public List<SsoProviderDTO> ssoProviders() {
        return idpService.enabledSsoProviders();
    }

    @PostMapping("/SsoExchange")
    public TokenDTO ssoExchange(@Valid @RequestBody SsoExchangeCmd cmd) {
        return authnApi.exchangeSsoCode(cmd);
    }

    @PostMapping("/Profile")
    @PreAuthorize("isAuthenticated()")
    public UserDTO profile() {
        return userApi.get(currentUserId()).orElseThrow(() -> new BusinessException(IamErrorCode.USER_NOT_FOUND));
    }

    private static long currentUserId() {
        if (TenantContextHolder.get() == null) {
            throw new BusinessException(IamErrorCode.TOKEN_INVALID);
        }
        return TenantContextHolder.get().userId();
    }
}
