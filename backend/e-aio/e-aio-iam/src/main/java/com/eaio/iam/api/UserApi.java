package com.eaio.iam.api;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.iam.api.dto.UserQuery;
import com.eaio.iam.api.dto.UserSaveCmd;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserApi {
    Optional<UserDTO> get(long userId);
    Optional<UserDTO> getByUsername(String username);
    PageResult<UserDTO> getPage(UserQuery query);
    long add(UserSaveCmd cmd);
    void up(UserSaveCmd cmd);
    void del(long userId);
    void disable(long userId, boolean disabled, String reason);
    void unlock(long userId, String reason);
    String resetPassword(long userId);
    List<UserBriefDTO> batchGet(Collection<Long> userIds);
}
