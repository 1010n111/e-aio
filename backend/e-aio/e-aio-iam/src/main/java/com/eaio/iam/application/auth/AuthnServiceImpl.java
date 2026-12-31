package com.eaio.iam.application.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.crypto.CryptUtils;
import com.eaio.iam.api.AuthnApi;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.ChangePasswordCmd;
import com.eaio.iam.api.dto.LoginCmd;
import com.eaio.iam.api.dto.MfaEnrollDTO;
import com.eaio.iam.api.dto.RefreshCmd;
import com.eaio.iam.api.dto.SsoExchangeCmd;
import com.eaio.iam.api.dto.TokenDTO;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.application.saml2.Saml2SsoService;
import com.eaio.iam.api.LoginAuditEvent;
import com.eaio.iam.infrastructure.persistence.entity.AuthRefreshToken;
import com.eaio.iam.infrastructure.persistence.entity.AuthSession;
import com.eaio.iam.infrastructure.persistence.entity.LoginAttempt;
import com.eaio.iam.infrastructure.persistence.entity.MfaRecoveryCode;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.entity.UserOrg;
import com.eaio.iam.infrastructure.persistence.entity.UserPasswordHistory;
import com.eaio.iam.infrastructure.persistence.mapper.AuthRefreshTokenMapper;
import com.eaio.iam.infrastructure.persistence.mapper.AuthSessionMapper;
import com.eaio.iam.infrastructure.persistence.mapper.LoginAttemptMapper;
import com.eaio.iam.infrastructure.persistence.mapper.MfaRecoveryCodeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserOrgMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserPasswordHistoryMapper;
import com.eaio.iam.infrastructure.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuthnServiceImpl implements AuthnApi {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String DUMMY_BCRYPT_HASH =
            "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";
    private final Map<String, PendingChallenge> challenges = new ConcurrentHashMap<>();
    private final Map<Long, List<String>> pendingRecoveryCodes = new ConcurrentHashMap<>();
    private final Map<String, Long> usedTotp = new ConcurrentHashMap<>();
    private volatile String dummyHash;
    @Value("${eaio.iam.login.captcha.enabled:false}")
    private boolean captchaEnabled;
    @Value("${eaio.iam.session.max-per-user:5}")
    private int maxSessionsPerUser = 5;

    private final SysUserMapper userMapper;
    private final UserOrgMapper userOrgMapper;
    private final AuthSessionMapper sessionMapper;
    private final AuthRefreshTokenMapper refreshTokenMapper;
    private final LoginAttemptMapper loginAttemptMapper;
    private final UserPasswordHistoryMapper passwordHistoryMapper;
    private final MfaRecoveryCodeMapper mfaRecoveryCodeMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final IdGenerator idGenerator;
    private final int maxFailCount;
    private final Duration lockDuration;
    private final Duration refreshTtl;
    private final int passwordExpireDays;
    private final int passwordMinLength;
    private final int passwordHistorySize;

    @Autowired(required = false)
    private ApplicationEventPublisher eventPublisher;

    @Lazy
    @Autowired
    private Saml2SsoService saml2SsoService;

    public AuthnServiceImpl(SysUserMapper userMapper, UserOrgMapper userOrgMapper,
                            AuthSessionMapper sessionMapper, AuthRefreshTokenMapper refreshTokenMapper,
                            LoginAttemptMapper loginAttemptMapper, UserPasswordHistoryMapper passwordHistoryMapper,
                            MfaRecoveryCodeMapper mfaRecoveryCodeMapper, PasswordEncoder passwordEncoder,
                            JwtService jwtService, IdGenerator idGenerator,
                            @Value("${eaio.iam.login.max-fail:5}") int maxFailCount,
                            @Value("${eaio.iam.login.lock-minutes:15}") long lockMinutes,
                            @Value("${eaio.iam.jwt.refresh-ttl:14d}") Duration refreshTtl,
                            @Value("${eaio.iam.password.expire-days:90}") int passwordExpireDays,
                            @Value("${eaio.iam.password.min-length:10}") int passwordMinLength,
                            @Value("${eaio.iam.password.history-size:5}") int passwordHistorySize) {
        this.userMapper = userMapper;
        this.userOrgMapper = userOrgMapper;
        this.sessionMapper = sessionMapper;
        this.refreshTokenMapper = refreshTokenMapper;
        this.loginAttemptMapper = loginAttemptMapper;
        this.passwordHistoryMapper = passwordHistoryMapper;
        this.mfaRecoveryCodeMapper = mfaRecoveryCodeMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.idGenerator = idGenerator;
        this.maxFailCount = maxFailCount;
        this.lockDuration = Duration.ofMinutes(lockMinutes);
        this.refreshTtl = refreshTtl;
        this.passwordExpireDays = passwordExpireDays;
        this.passwordMinLength = passwordMinLength;
        this.passwordHistorySize = passwordHistorySize;
    }

    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenDTO login(LoginCmd cmd) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, cmd.username()).eq(SysUser::getDeleted, false).last("LIMIT 1"));
        Instant now = Instant.now();
        if (user == null) {
            simulatePasswordVerification(cmd.password());
            validateCaptchaIfNeeded(cmd);
            recordAttempt(cmd.username(), null, null, "FAIL", "USER_NOT_FOUND");
            throw new BusinessException(IamErrorCode.LOGIN_FAILED);
        }
        if ("SERVICE".equals(user.getUserType())) {
            throw new BusinessException(IamErrorCode.SERVICE_ACCOUNT_LOGIN_FORBIDDEN);
        }
        if (!"ACTIVE".equals(user.getStatus())) {
            recordAttempt(cmd.username(), user.getId(), cmd.orgId(), "FAIL", "ACCOUNT_DISABLED");
            throw new BusinessException(IamErrorCode.ACCOUNT_DISABLED);
        }
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            recordAttempt(cmd.username(), user.getId(), cmd.orgId(), "FAIL", "ACCOUNT_LOCKED");
            throw new BusinessException(IamErrorCode.ACCOUNT_LOCKED);
        }
        validateCaptchaIfNeeded(cmd);
        if (user.getPasswordHash() == null || !passwordEncoder.matches(cmd.password(), user.getPasswordHash())) {
            int fails = (user.getFailCount() == null ? 0 : user.getFailCount()) + 1;
            LambdaUpdateWrapper<SysUser> update = new LambdaUpdateWrapper<SysUser>()
                    .eq(SysUser::getId, user.getId())
                    .set(SysUser::getFailCount, fails)
                    .set(SysUser::getUpdatedAt, now);
            if (fails >= maxFailCount) {
                update.set(SysUser::getLockedUntil, now.plus(lockDuration));
            }
            userMapper.update(null, update);
            recordAttempt(cmd.username(), user.getId(), cmd.orgId(), "FAIL", "BAD_PASSWORD");
            throw new BusinessException(IamErrorCode.LOGIN_FAILED);
        }
        Long orgId = resolveOrg(user.getId(), cmd.orgId());
        if (orgId == null) {
            throw new BusinessException(IamErrorCode.TENANT_CONTEXT_INVALID);
        }
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getFailCount, 0)
                .set(SysUser::getLockedUntil, null)
                .set(SysUser::getLastLoginAt, now)
                .set(SysUser::getUpdatedAt, now));
        recordAttempt(cmd.username(), user.getId(), orgId, "SUCCESS", null);
        if (Boolean.TRUE.equals(user.getMfaEnabled())) {
            String challengeId = UUID.randomUUID().toString();
            challenges.put(challengeId, new PendingChallenge(user.getId(), orgId,
                    cmd.device() == null ? "web" : cmd.device(), now.plus(Duration.ofMinutes(5)), 0));
            return new TokenDTO(null, null, "Bearer", 0L, orgId, true, challengeId);
        }
        return issueTokens(user, orgId, cmd.device() == null ? "web" : cmd.device(), now);
    }

    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenDTO refresh(RefreshCmd cmd) {
        String hash = sha256(cmd.refreshToken());
        AuthRefreshToken token = refreshTokenMapper.selectOne(new LambdaQueryWrapper<AuthRefreshToken>()
                .eq(AuthRefreshToken::getTokenHash, hash).last("LIMIT 1"));
        if (token == null) {
            throw new BusinessException(IamErrorCode.REFRESH_TOKEN_INVALID);
        }
        Instant now = Instant.now();
        if (token.getUsedAt() != null || !"ACTIVE".equals(token.getStatus())) {
            revokeFamily(token.getFamilyId(), now);
            throw new BusinessException(IamErrorCode.REFRESH_TOKEN_INVALID);
        }
        if (token.getExpiresAt() != null && !token.getExpiresAt().isAfter(now)) {
            throw new BusinessException(IamErrorCode.REFRESH_TOKEN_INVALID);
        }
        AuthSession session = sessionMapper.selectById(token.getSessionId());
        if (session == null || !"ACTIVE".equals(session.getStatus())
                || (session.getExpiresAt() != null && !session.getExpiresAt().isAfter(now))) {
            throw new BusinessException(IamErrorCode.TOKEN_INVALID);
        }
        SysUser user = userMapper.selectById(session.getUserId());
        if (user == null || !"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException(IamErrorCode.ACCOUNT_DISABLED);
        }
        if (passwordExpired(user, now)) {
            throw new BusinessException(IamErrorCode.PASSWORD_EXPIRED);
        }
        Long orgId = cmd.orgId() != null ? cmd.orgId() : session.getOrgId();
        if (cmd.orgId() != null) {
            long membership = userOrgMapper.selectCount(new LambdaQueryWrapper<UserOrg>()
                    .eq(UserOrg::getUserId, session.getUserId()).eq(UserOrg::getOrgId, cmd.orgId())
                    .eq(UserOrg::getStatus, "ACTIVE").eq(UserOrg::getDeleted, false));
            if (membership == 0) {
                throw new BusinessException(IamErrorCode.TENANT_CONTEXT_INVALID);
            }
        }
        String newRaw = randomToken();
        String newHash = sha256(newRaw);
        int rotated = refreshTokenMapper.update(null, new LambdaUpdateWrapper<AuthRefreshToken>()
                .eq(AuthRefreshToken::getId, token.getId())
                .eq(AuthRefreshToken::getStatus, "ACTIVE")
                .isNull(AuthRefreshToken::getUsedAt)
                .set(AuthRefreshToken::getUsedAt, now)
                .set(AuthRefreshToken::getRotatedTo, newHash));
        if (rotated == 0) {
            AuthRefreshToken latest = refreshTokenMapper.selectById(token.getId());
            if (latest != null && (latest.getUsedAt() != null || !"ACTIVE".equals(latest.getStatus()))) {
                revokeFamily(token.getFamilyId(), now);
                throw new BusinessException(IamErrorCode.REFRESH_TOKEN_INVALID);
            }
        }
        AuthRefreshToken next = new AuthRefreshToken();
        next.setId(idGenerator.nextId());
        next.setSessionId(session.getId());
        next.setFamilyId(token.getFamilyId());
        next.setTokenHash(newHash);
        next.setParentHash(hash);
        next.setIssuedAt(now);
        next.setExpiresAt(now.plus(refreshTtl));
        next.setStatus("ACTIVE");
        next.setCreatedAt(now);
        next.setCreatedBy(user.getId());
        refreshTokenMapper.insert(next);
        sessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                .eq(AuthSession::getId, session.getId())
                .set(AuthSession::getOrgId, orgId)
                .set(AuthSession::getLastSeenAt, now)
                .set(AuthSession::getExpiresAt, now.plus(refreshTtl)));
        int version = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        String access = jwtService.issue(user.getId(), orgId, session.getSid(), version, null,
                List.of("refresh"), "access", "openid profile");
        return new TokenDTO(access, newRaw, "Bearer", jwtService.accessTtlSeconds(), orgId, false, null);
    }

    @Override
    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        AuthRefreshToken token = refreshTokenMapper.selectOne(new LambdaQueryWrapper<AuthRefreshToken>()
                .eq(AuthRefreshToken::getTokenHash, sha256(refreshToken)).last("LIMIT 1"));
        if (token == null) {
            return;
        }
        Instant now = Instant.now();
        sessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                .eq(AuthSession::getId, token.getSessionId())
                .set(AuthSession::getStatus, "REVOKED")
                .set(AuthSession::getRevokedReason, "LOGOUT")
                .set(AuthSession::getUpdatedAt, now));
        revokeFamily(token.getFamilyId(), now);
        AuthSession session = sessionMapper.selectById(token.getSessionId());
        publishLogin(session == null ? null : session.getUserId(), null, "LOGOUT", "SUCCESS", null,
                session == null ? null : session.getSid());
    }

    @Override
    @Transactional
    public void revoke(long userId) {
        Instant now = Instant.now();
        SysUser user = userMapper.selectById(userId);
        if (user == null || Boolean.TRUE.equals(user.getDeleted())) {
            throw new BusinessException(IamErrorCode.USER_NOT_FOUND);
        }
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, userId)
                .setSql("token_version = token_version + 1")
                .set(SysUser::getUpdatedAt, now));
        sessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                .eq(AuthSession::getUserId, userId).eq(AuthSession::getStatus, "ACTIVE")
                .set(AuthSession::getStatus, "REVOKED")
                .set(AuthSession::getRevokedReason, "USER_REVOKE")
                .set(AuthSession::getUpdatedAt, now));
    }

    @Override
    @Transactional
    public MfaEnrollDTO mfaEnroll(long userId) {
        SysUser user = requireUser(userId);
        String secret = Totp.generateSecret();
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, userId)
                .set(SysUser::getMfaSecret, encryptMfaSecret(secret))
                .set(SysUser::getMfaSecretKid, "v1")
                .set(SysUser::getUpdatedAt, Instant.now()));
        List<String> recoveryCodes = new ArrayList<>();
        Instant now = Instant.now();
        for (int i = 0; i < 8; i++) {
            String code = String.format("%08d", RANDOM.nextInt(100_000_000));
            recoveryCodes.add(code);
            MfaRecoveryCode row = new MfaRecoveryCode();
            row.setId(idGenerator.nextId());
            row.setUserId(userId);
            row.setCodeHash(sha256(code));
            row.setCreatedAt(now);
            row.setCreatedBy(userId);
            mfaRecoveryCodeMapper.insert(row);
        }
        String uri = "otpauth://totp/e-aio:" + user.getUsername() + "?secret=" + secret
                + "&issuer=e-aio";
        pendingRecoveryCodes.put(userId, List.copyOf(recoveryCodes));
        return new MfaEnrollDTO(secret, uri, List.of());
    }

    @Override
    @Transactional
    public void mfaVerify(long userId, String totpCode) {
        SysUser user = requireUser(userId);
        if (!Totp.verify(decryptMfaSecret(user.getMfaSecret()), totpCode)
                || !consumeTotp(userId, totpCode)) {
            throw new BusinessException(IamErrorCode.MFA_VERIFY_FAILED);
        }
        Instant now = Instant.now();
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, userId)
                .set(SysUser::getMfaEnabled, true)
                .set(SysUser::getMfaEnrolledAt, now)
                .set(SysUser::getUpdatedAt, now));
    }

    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenDTO mfaVerifyChallenge(String mfaChallengeId, String totpCode, String device) {
        PendingChallenge challenge = mfaChallengeId == null ? null : challenges.get(mfaChallengeId);
        Instant now = Instant.now();
        if (challenge == null || !challenge.expiresAt().isAfter(now)) {
            if (mfaChallengeId != null) {
                challenges.remove(mfaChallengeId);
            }
            throw new BusinessException(IamErrorCode.MFA_VERIFY_FAILED);
        }
        SysUser user = userMapper.selectById(challenge.userId());
        if (user == null || Boolean.TRUE.equals(user.getDeleted()) || !"ACTIVE".equals(user.getStatus())) {
            challenges.remove(mfaChallengeId);
            throw new BusinessException(IamErrorCode.ACCOUNT_DISABLED);
        }
        if (!verifySecondFactor(user, totpCode)) {
            int failures = challenge.failures() + 1;
            if (failures >= 3) {
                challenges.remove(mfaChallengeId);
            } else {
                challenges.put(mfaChallengeId, new PendingChallenge(challenge.userId(), challenge.orgId(),
                        challenge.device(), challenge.expiresAt(), failures));
            }
            throw new BusinessException(IamErrorCode.MFA_VERIFY_FAILED);
        }
        challenges.remove(mfaChallengeId);
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, user.getId())
                .set(SysUser::getUpdatedAt, now));
        return issueTokens(user, challenge.orgId(), device == null ? challenge.device() : device, now,
                "PASSWORD", List.of("pwd", "otp"), "openid profile");
    }

    @Override
    @Transactional
    public List<String> mfaEnrollConfirm(long userId, String totpCode) {
        SysUser user = requireUser(userId);
        if (!Totp.verify(decryptMfaSecret(user.getMfaSecret()), totpCode)
                || !consumeTotp(userId, totpCode)) {
            throw new BusinessException(IamErrorCode.MFA_VERIFY_FAILED);
        }
        Instant now = Instant.now();
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, userId)
                .set(SysUser::getMfaEnabled, true)
                .set(SysUser::getMfaEnrolledAt, now)
                .set(SysUser::getUpdatedAt, now));
        List<String> codes = pendingRecoveryCodes.remove(userId);
        return codes == null ? List.of() : codes;
    }

    @Override
    @Transactional
    public void mfaReset(long userId, String reason) {
        SysUser user = requireUser(userId);
        Instant now = Instant.now();
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, userId)
                .set(SysUser::getMfaEnabled, false)
                .set(SysUser::getMfaSecret, null)
                .set(SysUser::getMfaEnrolledAt, null)
                .set(SysUser::getUpdatedAt, now));
        mfaRecoveryCodeMapper.delete(new LambdaQueryWrapper<MfaRecoveryCode>()
                .eq(MfaRecoveryCode::getUserId, userId));
        pendingRecoveryCodes.remove(userId);
    }

    @Override
    @Transactional
    public void changePassword(long userId, String oldPassword, String newPassword) {
        SysUser user = requireUser(userId);
        if (user.getPasswordHash() == null || !passwordEncoder.matches(oldPassword, user.getPasswordHash())) {
            throw new BusinessException(IamErrorCode.PASSWORD_POLICY_VIOLATION, "原密码不正确");
        }
        validatePassword(newPassword, passwordMinLength);
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new BusinessException(IamErrorCode.PASSWORD_POLICY_VIOLATION, "新密码不能与原密码相同");
        }
        List<UserPasswordHistory> recent = passwordHistoryMapper.selectList(new LambdaQueryWrapper<UserPasswordHistory>()
                .eq(UserPasswordHistory::getUserId, userId)
                .orderByDesc(UserPasswordHistory::getCreatedAt)
                .last("LIMIT " + Math.max(1, passwordHistorySize)));
        for (UserPasswordHistory item : recent) {
            if (item.getPasswordHash() != null && passwordEncoder.matches(newPassword, item.getPasswordHash())) {
                throw new BusinessException(IamErrorCode.PASSWORD_POLICY_VIOLATION, "新密码不能与最近使用过的密码相同");
            }
        }
        Instant now = Instant.now();
        String encoded = passwordEncoder.encode(newPassword);
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, userId)
                .set(SysUser::getPasswordHash, encoded)
                .set(SysUser::getPasswordUpdatedAt, now)
                .set(SysUser::getMustChangePassword, false)

                .set(SysUser::getUpdatedAt, now));
        UserPasswordHistory history = new UserPasswordHistory();
        history.setId(idGenerator.nextId());
        history.setUserId(userId);
        history.setPasswordHash(encoded);
        history.setCreatedAt(now);
        history.setCreatedBy(userId);
        passwordHistoryMapper.insert(history);
        String currentSid = TenantContextHolder.get() == null ? null : TenantContextHolder.get().sessionId();
        List<AuthSession> sessions = sessionMapper.selectList(new LambdaQueryWrapper<AuthSession>()
                .eq(AuthSession::getUserId, userId).eq(AuthSession::getStatus, "ACTIVE"));
        for (AuthSession session : sessions) {
            if (currentSid != null && currentSid.equals(session.getSid())) {
                continue;
            }
            sessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                    .eq(AuthSession::getId, session.getId())
                    .set(AuthSession::getStatus, "REVOKED")
                    .set(AuthSession::getRevokedReason, "PASSWORD_CHANGED")
                    .set(AuthSession::getUpdatedAt, now));
        }
    }

    @Override
    public void changePassword(long userId, ChangePasswordCmd cmd) {
        changePassword(userId, cmd.oldPassword(), cmd.newPassword());
    }

    public static void validatePassword(String password) {
        validatePassword(password, 10);
    }

    private static void validatePassword(String password, int minLength) {
        if (password == null || password.length() < minLength || password.length() > 64
                || !password.matches(".*[A-Za-z].*") || !password.matches(".*\\d.*")) {
            throw new BusinessException(IamErrorCode.PASSWORD_POLICY_VIOLATION);
        }
    }

    private TokenDTO issueTokens(SysUser user, Long orgId, String device, Instant now) {
        return issueTokens(user, orgId, device, now, "PASSWORD", List.of("pwd"), "openid profile");
    }

    public TokenDTO issueSsoTokens(SysUser user) {
        Instant now = Instant.now();
        Long orgId = resolveOrg(user.getId(), null);
        TokenDTO result = issueTokens(user, orgId, "web", now, "SAML2", List.of("saml"), "openid profile",
                Map.of("auth_time", now.getEpochSecond(), "acr", "urn:eaio:saml2"));
        publishLogin(user.getId(), user.getUsername(), "SSO", "SUCCESS", null, null);
        return result;
    }

    @Override
    public TokenDTO exchangeSsoCode(SsoExchangeCmd cmd) {
        return saml2SsoService.exchangeSsoCode(cmd);
    }

    private TokenDTO issueTokens(SysUser user, Long orgId, String device, Instant now,
                                 String loginType, List<String> amr, String scope) {
        return issueTokens(user, orgId, device, now, loginType, amr, scope, null);
    }

    private TokenDTO issueTokens(SysUser user, Long orgId, String device, Instant now,
                                 String loginType, List<String> amr, String scope,
                                 Map<String, Object> extraClaims) {
        boolean restricted = !"CLIENT".equals(loginType) && passwordExpired(user, now);
        if (restricted) {
            scope = "pwd_change";
        }
        String sid = UUID.randomUUID().toString();
        String familyId = UUID.randomUUID().toString();
        String refreshRaw = randomToken();
        String refreshHash = sha256(refreshRaw);
        int version = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        AuthSession session = new AuthSession();
        session.setId(idGenerator.nextId());
        session.setSid(sid);
        session.setUserId(user.getId());
        session.setOrgId(orgId);
        session.setRefreshFamilyId(familyId);
        session.setLoginType(loginType);
        session.setDevice(device);
        session.setStatus("ACTIVE");
        session.setLastSeenAt(now);
        session.setExpiresAt(restricted ? now.plusSeconds(jwtService.accessTtlSeconds()) : now.plus(refreshTtl));
        session.setCreatedAt(now);
        session.setCreatedBy(user.getId());
        session.setUpdatedAt(now);
        session.setUpdatedBy(user.getId());
        session.setVersion(0);
        session.setDeleted(false);
        sessionMapper.insert(session);
        if (!restricted) {
            AuthRefreshToken token = new AuthRefreshToken();
            token.setId(idGenerator.nextId());
            token.setSessionId(session.getId());
            token.setFamilyId(familyId);
            token.setTokenHash(refreshHash);
            token.setIssuedAt(now);
            token.setExpiresAt(now.plus(refreshTtl));
            token.setStatus("ACTIVE");
            token.setCreatedAt(now);
            token.setCreatedBy(user.getId());
            refreshTokenMapper.insert(token);
        }
        String access = jwtService.issue(user.getId(), orgId, sid, version, null, amr, "access", scope, extraClaims);
        enforceSessionLimit(user.getId(), now);
        TokenDTO result = new TokenDTO(access, restricted ? null : refreshRaw, "Bearer",
                jwtService.accessTtlSeconds(), orgId, false, null);
        if (restricted) {
            throw new BusinessException(IamErrorCode.PASSWORD_EXPIRED,
                    IamErrorCode.PASSWORD_EXPIRED.getMessage(), result);
        }
        return result;
    }

    private boolean passwordExpired(SysUser user, Instant now) {
        return Boolean.TRUE.equals(user.getMustChangePassword())
                || (user.getPasswordUpdatedAt() != null
                && user.getPasswordUpdatedAt().plus(Duration.ofDays(passwordExpireDays)).isBefore(now));
    }

    @Override
    @Transactional
    public TokenDTO issueOAuth2Code(long userId, Long orgId, String scope) {
        SysUser user = requireUser(userId);
        if (!"ACTIVE".equals(user.getStatus())) {
            throw new BusinessException(IamErrorCode.ACCOUNT_DISABLED);
        }
        if (orgId != null && !Boolean.TRUE.equals(user.getSuperAdmin())) {
            long count = userOrgMapper.selectCount(new LambdaQueryWrapper<UserOrg>()
                    .eq(UserOrg::getUserId, userId).eq(UserOrg::getOrgId, orgId)
                    .eq(UserOrg::getStatus, "ACTIVE").eq(UserOrg::getDeleted, false));
            if (count == 0) {
                throw new BusinessException(IamErrorCode.TENANT_CONTEXT_INVALID);
            }
        }
        return issueTokens(user, orgId, "oauth2", Instant.now(), "OAUTH2", List.of("pwd"),
                scope == null || scope.isBlank() ? "openid profile" : scope);
    }

    @Override
    @Transactional
    public TokenDTO clientCredentials(String clientId, String clientSecret) {
        SysUser user = findServiceClient(clientId, clientSecret);
        if (user == null) {
            throw new BusinessException(IamErrorCode.LOGIN_FAILED);
        }
        Long orgId = resolveOrg(user.getId(), null);
        return issueTokens(user, orgId, "client", Instant.now(), "CLIENT",
                List.of("client_credentials"), "openid profile");
    }

    @Override
    public boolean validateClient(String clientId, String clientSecret) {
        return findServiceClient(clientId, clientSecret) != null;
    }

    private SysUser findServiceClient(String clientId, String clientSecret) {
        if (clientId == null || clientId.isBlank() || clientSecret == null || clientSecret.isBlank()) {
            return null;
        }
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, clientId).eq(SysUser::getUserType, "SERVICE")
                .eq(SysUser::getDeleted, false).last("LIMIT 1"));
        if (user == null || !"ACTIVE".equals(user.getStatus()) || user.getPasswordHash() == null
                || !passwordEncoder.matches(clientSecret, user.getPasswordHash())) {
            return null;
        }
        return user;
    }

    private Long resolveOrg(long userId, Long requestedOrgId) {
        List<UserOrg> orgs = userOrgMapper.selectList(new LambdaQueryWrapper<UserOrg>()
                .eq(UserOrg::getUserId, userId).eq(UserOrg::getStatus, "ACTIVE")
                .eq(UserOrg::getDeleted, false).orderByDesc(UserOrg::getIsPrimary));
        if (orgs.isEmpty()) {
            return null;
        }
        if (requestedOrgId != null) {
            return orgs.stream().filter(o -> requestedOrgId.equals(o.getOrgId()))
                    .map(UserOrg::getOrgId).findFirst().orElse(null);
        }
        return orgs.getFirst().getOrgId();
    }

    private void revokeFamily(String familyId, Instant now) {
        List<AuthRefreshToken> tokens = refreshTokenMapper.selectList(new LambdaQueryWrapper<AuthRefreshToken>()
                .eq(AuthRefreshToken::getFamilyId, familyId));
        for (AuthRefreshToken row : tokens) {
            if (row.getSessionId() != null) {
                sessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                        .eq(AuthSession::getId, row.getSessionId())
                        .set(AuthSession::getStatus, "REVOKED")
                        .set(AuthSession::getRevokedReason, "REFRESH_REUSE")
                        .set(AuthSession::getUpdatedAt, now));
            }
        }
        refreshTokenMapper.update(null, new LambdaUpdateWrapper<AuthRefreshToken>()
                .eq(AuthRefreshToken::getFamilyId, familyId)
                .eq(AuthRefreshToken::getStatus, "ACTIVE")
                .set(AuthRefreshToken::getStatus, "REVOKED"));
    }

    private void simulatePasswordVerification(String rawPassword) {
        String hash = dummyHash;
        if (hash == null) {
            String encoded = passwordEncoder.encode("eaio-dummy-password");
            hash = encoded == null || encoded.isBlank() ? DUMMY_BCRYPT_HASH : encoded;
            dummyHash = hash;
        }
        passwordEncoder.matches(rawPassword == null ? "" : rawPassword, hash);
    }

    private void validateCaptchaIfNeeded(LoginCmd cmd) {
        boolean provided = (cmd.captchaId() != null && !cmd.captchaId().isBlank())
                || (cmd.captcha() != null && !cmd.captcha().isBlank());
        if (!captchaEnabled && !provided) {
            return;
        }
        if (!CaptchaStore.verifyAndConsume(cmd.captchaId(), cmd.captcha())) {
            throw new BusinessException(IamErrorCode.CAPTCHA_INVALID);
        }
    }

    private void enforceSessionLimit(long userId, Instant now) {
        int limit = maxSessionsPerUser;
        if (limit <= 0) {
            return;
        }
        List<AuthSession> active = sessionMapper.selectList(new LambdaQueryWrapper<AuthSession>()
                .eq(AuthSession::getUserId, userId).eq(AuthSession::getStatus, "ACTIVE")
                .eq(AuthSession::getDeleted, false)
                .orderByAsc(AuthSession::getLastSeenAt).orderByAsc(AuthSession::getId));
        if (active == null || active.size() <= limit) {
            return;
        }
        for (int i = 0; i < active.size() - limit; i++) {
            AuthSession stale = active.get(i);
            sessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                    .eq(AuthSession::getId, stale.getId())
                    .set(AuthSession::getStatus, "REVOKED")
                    .set(AuthSession::getRevokedReason, "SESSION_LIMIT")
                    .set(AuthSession::getUpdatedAt, now));
            refreshTokenMapper.update(null, new LambdaUpdateWrapper<AuthRefreshToken>()
                    .eq(AuthRefreshToken::getSessionId, stale.getId())
                    .eq(AuthRefreshToken::getStatus, "ACTIVE")
                    .set(AuthRefreshToken::getStatus, "REVOKED"));
        }
    }

    private String encryptMfaSecret(String secret) {
        return secret == null ? null : CryptUtils.encrypt(secret, "v1", fieldKey("v1"));
    }

    private String decryptMfaSecret(String stored) {
        if (stored == null) {
            return null;
        }
        if (!CryptUtils.isEncrypted(stored)) {
            return stored;
        }
        return CryptUtils.decrypt(stored, this::fieldKey);
    }

    private SecretKeySpec fieldKey(String kid) {
        return CryptUtils.resolveKey(kid);
    }

    private boolean consumeTotp(long userId, String code) {
        long nowMillis = System.currentTimeMillis();
        String key = userId + ":" + code;
        Long until = usedTotp.get(key);
        if (until != null && until > nowMillis) {
            return false;
        }
        usedTotp.entrySet().removeIf(e -> e.getValue() <= nowMillis);
        usedTotp.put(key, nowMillis + 90_000L);
        return true;
    }

    private boolean consumeRecoveryCode(long userId, String code) {
        if (code == null || code.length() != 8) {
            return false;
        }
        String hash = sha256(code);
        MfaRecoveryCode row = mfaRecoveryCodeMapper.selectOne(new LambdaQueryWrapper<MfaRecoveryCode>()
                .eq(MfaRecoveryCode::getUserId, userId)
                .eq(MfaRecoveryCode::getCodeHash, hash)
                .isNull(MfaRecoveryCode::getUsedAt)
                .last("LIMIT 1"));
        if (row == null) {
            return false;
        }
        int updated = mfaRecoveryCodeMapper.update(null, new LambdaUpdateWrapper<MfaRecoveryCode>()
                .eq(MfaRecoveryCode::getId, row.getId())
                .isNull(MfaRecoveryCode::getUsedAt)
                .set(MfaRecoveryCode::getUsedAt, Instant.now()));
        return updated == 1;
    }

    private boolean verifySecondFactor(SysUser user, String code) {
        if (code == null || code.isBlank()) {
            return false;
        }
        if (code.length() == 8) {
            return consumeRecoveryCode(user.getId(), code);
        }
        return Totp.verify(decryptMfaSecret(user.getMfaSecret()), code)
                && consumeTotp(user.getId(), code);
    }

    private void recordAttempt(String username, Long userId, Long orgId, String result, String reason) {
        LoginAttempt attempt = new LoginAttempt();
        attempt.setId(idGenerator.nextId());
        attempt.setUsername(username);
        attempt.setUserId(userId);
        attempt.setOrgId(orgId);
        attempt.setResult(result);
        attempt.setReason(reason);
        attempt.setCreatedAt(Instant.now());
        loginAttemptMapper.insert(attempt);
        publishLogin(userId, username, "PASSWORD", "SUCCESS".equals(result) ? "SUCCESS" : "FAILURE",
                reason, null);
    }

    private void publishLogin(Long userId, String username, String loginType, String result, String reason,
            String sessionId) {
        if (eventPublisher == null) {
            return;
        }
        HttpServletRequest request = currentRequest();
        String ip = null;
        String userAgent = null;
        String device = null;
        if (request != null) {
            userAgent = request.getHeader("User-Agent");
            String forwarded = request.getHeader("X-Forwarded-For");
            ip = forwarded == null || forwarded.isBlank() ? request.getRemoteAddr()
                    : forwarded.split(",")[0].trim();
            device = request.getHeader("X-Device-Id");
        }
        eventPublisher.publishEvent(new LoginAuditEvent(UUID.randomUUID().toString(), Instant.now(), username, userId,
                loginType, result, reason, ip, device, sessionId, MDC.get("traceId"), userAgent));
    }

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    private SysUser requireUser(long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || Boolean.TRUE.equals(user.getDeleted())) {
            throw new BusinessException(IamErrorCode.USER_NOT_FOUND);
        }
        return user;
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }

    private record PendingChallenge(long userId, Long orgId, String device, Instant expiresAt, int failures) {
    }
}
