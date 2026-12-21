package com.eaio.iam.api.dto;

import java.util.List;

public record UserSaveCmd(
        Long id,
        String username,
        String nickname,
        String realName,
        String mobile,
        String email,
        List<UserOrgCmd> orgs,
        String remark) {
}
