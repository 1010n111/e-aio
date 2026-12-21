package com.eaio.iam.application.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.infrastructure.persistence.entity.OrgNode;
import com.eaio.iam.infrastructure.persistence.entity.OrgNodePath;
import com.eaio.iam.infrastructure.persistence.entity.SysUser;
import com.eaio.iam.infrastructure.persistence.entity.UserOrg;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.OrgNodePathMapper;
import com.eaio.iam.infrastructure.persistence.mapper.SysUserMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserOrgMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@Order(Ordered.LOWEST_PRECEDENCE)
@ConditionalOnProperty(name = "spring.datasource.url")
public class BootstrapAdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminInitializer.class);
    private static final String ENV_PASSWORD = "EAIO_IAM_BOOTSTRAP_ADMIN_PASSWORD";

    private final SysUserMapper userMapper;
    private final OrgNodeMapper orgNodeMapper;
    private final OrgNodePathMapper orgNodePathMapper;
    private final UserOrgMapper userOrgMapper;
    private final PasswordEncoder passwordEncoder;
    private final IdGenerator idGenerator;

    public BootstrapAdminInitializer(SysUserMapper userMapper, OrgNodeMapper orgNodeMapper,
                                     OrgNodePathMapper orgNodePathMapper, UserOrgMapper userOrgMapper,
                                     PasswordEncoder passwordEncoder, IdGenerator idGenerator) {
        this.userMapper = userMapper;
        this.orgNodeMapper = orgNodeMapper;
        this.orgNodePathMapper = orgNodePathMapper;
        this.userOrgMapper = userOrgMapper;
        this.passwordEncoder = passwordEncoder;
        this.idGenerator = idGenerator;
    }

    @Override
    public void run(ApplicationArguments args) {
        String password = System.getenv(ENV_PASSWORD);
        if (password == null || password.isBlank()) {
            return;
        }
        if (password.length() < 10) {
            throw new IllegalStateException(ENV_PASSWORD + " 长度至少 10 位");
        }
        long existing = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, "admin").eq(SysUser::getDeleted, false));
        if (existing > 0) {
            return;
        }
        Instant now = Instant.now();
        OrgNode root = orgNodeMapper.selectOne(new LambdaQueryWrapper<OrgNode>()
                .isNull(OrgNode::getParentId).eq(OrgNode::getDeleted, false)
                .orderByAsc(OrgNode::getId).last("LIMIT 1"));
        if (root == null) {
            root = new OrgNode();
            root.setId(idGenerator.nextId());
            root.setCode("ROOT");
            root.setName("总公司");
            root.setNodeType("GROUP");
            root.setPath("/" + root.getId() + "/");
            root.setLevel(0);
            root.setSortOrder(0);
            root.setLifecycle("ACTIVE");
            root.setCreatedAt(now);
            root.setUpdatedAt(now);
            root.setVersion(0);
            root.setDeleted(false);
            orgNodeMapper.insert(root);
            OrgNodePath self = new OrgNodePath();
            self.setAncestorId(root.getId());
            self.setDescendantId(root.getId());
            self.setDepth(0);
            orgNodePathMapper.insert(self);
        }
        SysUser admin = new SysUser();
        admin.setId(idGenerator.nextId());
        admin.setUsername("admin");
        admin.setNickname("系统管理员");
        admin.setUserType("PERSON");
        admin.setStatus("ACTIVE");
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setPasswordUpdatedAt(now);
        admin.setMustChangePassword(true);
        admin.setMfaEnabled(false);
        admin.setSource("LOCAL");
        admin.setSuperAdmin(true);
        admin.setTokenVersion(0);
        admin.setFailCount(0);
        admin.setCreatedAt(now);
        admin.setUpdatedAt(now);
        admin.setVersion(0);
        admin.setDeleted(false);
        userMapper.insert(admin);
        UserOrg membership = new UserOrg();
        membership.setId(idGenerator.nextId());
        membership.setUserId(admin.getId());
        membership.setOrgId(root.getId());
        membership.setIsPrimary(true);
        membership.setStatus("ACTIVE");
        membership.setCreatedAt(now);
        membership.setUpdatedAt(now);
        membership.setVersion(0);
        membership.setDeleted(false);
        userOrgMapper.insert(membership);
        log.info("已初始化首个超级管理员 admin（组织 {}），首次登录需修改口令", root.getId());
    }
}
