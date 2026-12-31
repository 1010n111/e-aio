package com.eaio.iam.api;

import com.eaio.iam.api.dto.ChangePasswordCmd;
import com.eaio.iam.api.dto.LoginCmd;
import com.eaio.iam.api.dto.MfaEnrollDTO;
import com.eaio.iam.api.dto.RefreshCmd;
import com.eaio.iam.api.dto.SsoExchangeCmd;
import com.eaio.iam.api.dto.TokenDTO;
import java.util.List;

public interface AuthnApi {
    TokenDTO login(LoginCmd cmd);
    TokenDTO refresh(RefreshCmd cmd);
    void logout(String refreshToken);
    void revoke(long userId);
    MfaEnrollDTO mfaEnroll(long userId);
    void mfaVerify(long userId, String totpCode);
    default TokenDTO mfaVerifyChallenge(String mfaChallengeId, String totpCode, String device) {
        throw new UnsupportedOperationException();
    }
    default List<String> mfaEnrollConfirm(long userId, String totpCode) {
        throw new UnsupportedOperationException();
    }
    default void mfaReset(long userId, String reason) {
        throw new UnsupportedOperationException();
    }
    void changePassword(long userId, String oldPassword, String newPassword);
    default void changePassword(long userId, ChangePasswordCmd cmd) {
        changePassword(userId, cmd.oldPassword(), cmd.newPassword());
    }
    default TokenDTO issueOAuth2Code(long userId, Long orgId, String scope) {
        throw new UnsupportedOperationException();
    }
    default TokenDTO clientCredentials(String clientId, String clientSecret) {
        throw new UnsupportedOperationException();
    }
    default TokenDTO exchangeSsoCode(SsoExchangeCmd cmd) {
        throw new UnsupportedOperationException();
    }
    default boolean validateClient(String clientId, String clientSecret) {
        return false;
    }
}
