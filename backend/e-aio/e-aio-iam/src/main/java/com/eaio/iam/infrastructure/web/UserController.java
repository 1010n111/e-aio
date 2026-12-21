package com.eaio.iam.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.SimpleIdCmd;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.iam.api.dto.UserDisableCmd;
import com.eaio.iam.api.dto.UserQuery;
import com.eaio.iam.api.dto.UserResetPwdCmd;
import com.eaio.iam.api.dto.UserSaveCmd;
import com.eaio.iam.api.dto.UserUnlockCmd;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/iam/user")
@ConditionalOnProperty(name = "spring.datasource.url")
public class UserController {

    private final UserApi userApi;

    public UserController(UserApi userApi) {
        this.userApi = userApi;
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('iam:user:list')")
    public UserDTO get(@Valid @RequestBody SimpleIdCmd cmd) {
        return userApi.get(cmd.id()).orElse(null);
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('iam:user:list')")
    public PageResult<UserDTO> getPage(@RequestBody(required = false) UserQuery query) {
        return userApi.getPage(query);
    }

    @PostMapping("/Add")
    @PreAuthorize("hasAuthority('iam:user:add')")
    public long add(@Valid @RequestBody UserSaveCmd cmd) {
        return userApi.add(cmd);
    }

    @PostMapping("/Up")
    @PreAuthorize("hasAuthority('iam:user:up')")
    public void up(@Valid @RequestBody UserSaveCmd cmd) {
        userApi.up(cmd);
    }

    @PostMapping("/Del")
    @PreAuthorize("hasAuthority('iam:user:del')")
    public void del(@Valid @RequestBody SimpleIdCmd cmd) {
        userApi.del(cmd.id());
    }

    @PostMapping("/Disable")
    @PreAuthorize("hasAuthority('iam:user:disable')")
    public void disable(@Valid @RequestBody UserDisableCmd cmd) {
        userApi.disable(cmd.userId(), cmd.disabled(), cmd.reason());
    }

    @PostMapping("/Unlock")
    @PreAuthorize("hasAuthority('iam:user:disable')")
    public void unlock(@Valid @RequestBody UserUnlockCmd cmd) {
        userApi.unlock(cmd.userId(), cmd.reason());
    }

    @PostMapping("/ResetPassword")
    @PreAuthorize("hasAuthority('iam:user:resetPwd')")
    public String resetPassword(@Valid @RequestBody UserResetPwdCmd cmd) {
        return userApi.resetPassword(cmd.userId());
    }

    @PostMapping("/BatchGet")
    @PreAuthorize("hasAuthority('iam:user:list')")
    public List<UserBriefDTO> batchGet(@RequestBody List<Long> ids) {
        return userApi.batchGet(ids);
    }
}
