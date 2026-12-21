package com.eaio.iam.application.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.AuthnApi;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.ChangePasswordCmd;
import com.eaio.iam.api.dto.LoginCmd;
import com.eaio.iam.api.dto.MfaEnrollDTO;
import com.eaio.iam.api.dto.RefreshCmd;
import com.eaio.iam.api.dto.TokenDTO;
import com.eaio.iam.application.context.TenantContextHolder;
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
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    private static final int MAX_FAIL_COUNT = 5;
    private static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    private static final Duration REFRESH_TTL = Duration.ofDays(14);
    private static final SecureRandom RANDOM = new SecureRandom();
    private final Map<String, PendingChallenge> challenges = new ConcurrentHashMap<>();
    private final Map<Long, List<String>> pendingRecoveryCodes = new ConcurrentHashMap<>();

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

    public AuthnServiceImpl(SysUserMapper userMapper, UserOrgMapper userOrgMapper,
                            AuthSessionMapper sessionMapper, AuthRefreshTokenMapper refreshTokenMapper,
                            LoginAttemptMapper loginAttemptMapper, UserPasswordHistoryMapper passwordHistoryMapper,
                            MfaRecoveryCodeMapper mfaRecoveryCodeMapper, PasswordEncoder passwordEncoder,
                            JwtService jwtService, IdGenerator idGenerator) {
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
    }

    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public TokenDTO login(LoginCmd cmd) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, cmd.username()).eq(SysUser::getDeleted, false).last("LIMIT 1"));
        Instant now = Instant.now();
        if (user == null) {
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
        if (user.getPasswordHash() == null || !passwordEncoder.matches(cmd.password(), user.getPasswordHash())) {
            int fails = (user.getFailCount() == null ? 0 : user.getFailCount()) + 1;
            LambdaUpdateWrapper<SysUser> update = new LambdaUpdateWrapper<SysUser>()
                    .eq(SysUser::getId, user.getId())
                    .set(SysUser::getFailCount, fails)
                    .set(SysUser::getUpdatedAt, now);
            if (fails >= MAX_FAIL_COUNT) {
                update.set(SysUser::getLockedUntil, now.plus(LOCK_DURATION));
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
        if (user.getPasswordUpdatedAt() != null
                && user.getPasswordUpdatedAt().plus(Duration.ofDays(90)).isBefore(now)) {
            throw new BusinessException(IamErrorCode.PASSWORD_EXPIRED);
        }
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
    @Transactional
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
        refreshTokenMapper.update(null, new LambdaUpdateWrapper<AuthRefreshToken>()
                .eq(AuthRefreshToken::getId, token.getId())
                .set(AuthRefreshToken::getUsedAt, now)
                .set(AuthRefreshToken::getRotatedTo, newHash));
        AuthRefreshToken next = new AuthRefreshToken();
        next.setId(idGenerator.nextId());
        next.setSessionId(session.getId());
        next.setFamilyId(token.getFamilyId());
        next.setTokenHash(newHash);
        next.setParentHash(hash);
        next.setIssuedAt(now);
        next.setExpiresAt(now.plus(REFRESH_TTL));
        next.setStatus("ACTIVE");
        next.setCreatedAt(now);
        next.setCreatedBy(user.getId());
        refreshTokenMapper.insert(next);
        sessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                .eq(AuthSession::getId, session.getId())
                .set(AuthSession::getOrgId, orgId)
                .set(AuthSession::getLastSeenAt, now)
                .set(AuthSession::getExpiresAt, now.plus(REFRESH_TTL)));
        int version = user.getTokenVersion() == null ? 0 : user.getTokenVersion();
        String access = jwtService.issue(user.getId(), orgId, session.getSid(), version);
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
    }

    @Override
    @Transactional
    public void revoke(long userId) {
        Instant now = Instant.now();
        SysUser user = userMapper.selectById(userId);
        if (user == null || Boolean.TRUE.equals(user.getDeleted())) {
            throw new BusinessException(IamErrorCode.USER_NOT_FOUND);
        }
        int nextVersion = (user.getTokenVersion() == null ? 0 : user.getTokenVersion()) + 1;
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, userId).set(SysUser::getTokenVersion, nextVersion)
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
                .set(SysUser::getMfaSecret, secret)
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
        if (!Totp.verify(user.getMfaSecret(), totpCode)) {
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
        if (!Totp.verify(user.getMfaSecret(), totpCode)) {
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
        return issueTokens(user, challenge.orgId(), device == null ? challenge.device() : device, now);
    }

    @Override
    @Transactional
    public List<String> mfaEnrollConfirm(long userId, String totpCode) {
        SysUser user = requireUser(userId);
        if (!Totp.verify(user.getMfaSecret(), totpCode)) {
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
        validatePassword(newPassword);
        Instant now = Instant.now();
        String encoded = passwordEncoder.encode(newPassword);
        int nextVersion = (user.getTokenVersion() == null ? 0 : user.getTokenVersion()) + 1;
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, userId)
                .set(SysUser::getPasswordHash, encoded)
                .set(SysUser::getPasswordUpdatedAt, now)
                .set(SysUser::getMustChangePassword, false)
                .set(SysUser::getTokenVersion, nextVersion)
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
        if (password == null || password.length() < 8 || password.length() > 64
                || !password.matches(".*[A-Za-z].*") || !password.matches(".*\\d.*")) {
            throw new BusinessException(IamErrorCode.PASSWORD_POLICY_VIOLATION);
        }
    }

    private TokenDTO issueTokens(SysUser user, Long orgId, String device, Instant now) {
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
        session.setLoginType("PASSWORD");
        session.setDevice(device);
        session.setStatus("ACTIVE");
        session.setLastSeenAt(now);
        session.setExpiresAt(now.plus(REFRESH_TTL));
        session.setCreatedAt(now);
        session.setCreatedBy(user.getId());
        session.setUpdatedAt(now);
        session.setUpdatedBy(user.getId());
        session.setVersion(0);
        session.setDeleted(false);
        sessionMapper.insert(session);
        AuthRefreshToken token = new AuthRefreshToken();
        token.setId(idGenerator.nextId());
        token.setSessionId(session.getId());
        token.setFamilyId(familyId);
        token.setTokenHash(refreshHash);
        token.setIssuedAt(now);
        token.setExpiresAt(now.plus(REFRESH_TTL));
        token.setStatus("ACTIVE");
        token.setCreatedAt(now);
        token.setCreatedBy(user.getId());
        refreshTokenMapper.insert(token);
        String access = jwtService.issue(user.getId(), orgId, sid, version);
        return new TokenDTO(access, refreshRaw, "Bearer", jwtService.accessTtlSeconds(), orgId, false, null);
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
