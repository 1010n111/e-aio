package com.eaio.iam.application.person;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.EmployeeApi;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.EmployeeDTO;
import com.eaio.iam.api.dto.EmployeeQuery;
import com.eaio.iam.api.dto.EmployeeSaveCmd;
import com.eaio.iam.application.context.TenantContextHolder;
import com.eaio.iam.application.event.OutboxWriter;
import com.eaio.iam.infrastructure.persistence.entity.Employee;
import com.eaio.iam.infrastructure.persistence.entity.EmployeeSensitive;
import com.eaio.iam.infrastructure.persistence.entity.UserOrg;
import com.eaio.iam.infrastructure.persistence.mapper.EmployeeMapper;
import com.eaio.iam.infrastructure.persistence.mapper.EmployeeSensitiveMapper;
import com.eaio.iam.infrastructure.persistence.mapper.UserOrgMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class EmployeeServiceImpl implements EmployeeApi {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final EmployeeMapper employeeMapper;
    private final EmployeeSensitiveMapper sensitiveMapper;
    private final UserOrgMapper userOrgMapper;
    private final IdGenerator idGenerator;
    private final OutboxWriter outboxWriter;
    private final SecretKeySpec key;

    public EmployeeServiceImpl(EmployeeMapper employeeMapper, EmployeeSensitiveMapper sensitiveMapper,
                               UserOrgMapper userOrgMapper, IdGenerator idGenerator,
                               OutboxWriter outboxWriter,
                               @Value("${eaio.iam.employee-key:}") String configuredKey) {
        this.employeeMapper = employeeMapper;
        this.sensitiveMapper = sensitiveMapper;
        this.userOrgMapper = userOrgMapper;
        this.idGenerator = idGenerator;
        this.outboxWriter = outboxWriter;
        String material = configuredKey == null || configuredKey.isBlank()
                ? "e-aio-local-dev-employee-key" : configuredKey;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(material.getBytes(StandardCharsets.UTF_8));
            this.key = new SecretKeySpec(digest, "AES");
        } catch (Exception ex) {
            throw new IllegalStateException("初始化员工敏感字段密钥失败", ex);
        }
    }

    @Override
    public Optional<EmployeeDTO> getByUserId(long userId) {
        Employee employee = employeeMapper.selectOne(new LambdaQueryWrapper<Employee>()
                .eq(Employee::getUserId, userId).eq(Employee::getDeleted, false).last("LIMIT 1"));
        return employee == null ? Optional.empty() : Optional.of(toDto(employee));
    }

    @Override
    public PageResult<EmployeeDTO> getPage(EmployeeQuery query) {
        int pageNum = Math.max(1, query == null ? 1 : query.pageNum());
        int pageSize = Math.min(200, Math.max(1, query == null ? 20 : query.pageSize()));
        LambdaQueryWrapper<Employee> wrapper = new LambdaQueryWrapper<Employee>()
                .eq(Employee::getDeleted, false);
        if (query != null) {
            if (query.keyword() != null && !query.keyword().isBlank()) {
                wrapper.and(w -> w.like(Employee::getName, query.keyword())
                        .or().like(Employee::getEmployeeNo, query.keyword())
                        .or().like(Employee::getWorkEmail, query.keyword())
                        .or().like(Employee::getWorkPhone, query.keyword()));
            }
            if (query.status() != null && !query.status().isBlank()) {
                wrapper.eq(Employee::getStatus, query.status());
            }
            if (query.orgId() != null) {
                List<Long> userIds = userOrgMapper.selectList(new LambdaQueryWrapper<UserOrg>()
                                .eq(UserOrg::getOrgId, query.orgId()).eq(UserOrg::getDeleted, false)).stream()
                        .map(UserOrg::getUserId).distinct().toList();
                if (userIds.isEmpty()) {
                    return PageResult.from(pageNum, pageSize, 0L, List.of());
                }
                wrapper.in(Employee::getUserId, userIds);
            }
            if (query.orderBy() != null && !query.orderBy().isBlank()) {
                if ("employeeNo".equals(query.orderBy())) {
                    wrapper.orderByAsc(Employee::getEmployeeNo);
                } else if ("name".equals(query.orderBy())) {
                    wrapper.orderByAsc(Employee::getName);
                } else if ("hireDate".equals(query.orderBy())) {
                    wrapper.orderByDesc(Employee::getHireDate);
                } else {
                    wrapper.orderByAsc(Employee::getId);
                }
            } else {
                wrapper.orderByAsc(Employee::getId);
            }
        }
        Page<Employee> page = employeeMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        return PageResult.from(pageNum, pageSize, page.getTotal(),
                page.getRecords().stream().map(this::toDto).toList());
    }

    @Override
    @Transactional
    public void up(EmployeeSaveCmd cmd) {
        if (cmd == null || (cmd.id() == null && cmd.userId() == null)) {
            throw new BusinessException(IamErrorCode.EMPLOYEE_NOT_FOUND);
        }
        Employee employee = cmd.id() != null
                ? employeeMapper.selectById(cmd.id())
                : employeeMapper.selectOne(new LambdaQueryWrapper<Employee>()
                        .eq(Employee::getUserId, cmd.userId()).eq(Employee::getDeleted, false).last("LIMIT 1"));
        Instant now = Instant.now();
        Long operator = TenantContextHolder.get() == null ? null : TenantContextHolder.get().userId();
        boolean create = employee == null;
        if (create) {
            if (cmd.userId() == null) {
                throw new BusinessException(IamErrorCode.USER_NOT_FOUND);
            }
            employee = new Employee();
            employee.setId(idGenerator.nextId());
            employee.setUserId(cmd.userId());
            employee.setCreatedAt(now);
            employee.setCreatedBy(operator);
            employee.setVersion(0);
            employee.setDeleted(false);
        }
        if (cmd.employeeNo() != null && !cmd.employeeNo().isBlank()) {
            long duplicate = employeeMapper.selectCount(new LambdaQueryWrapper<Employee>()
                    .eq(Employee::getEmployeeNo, cmd.employeeNo())
                    .ne(!create, Employee::getId, employee.getId())
                    .eq(Employee::getDeleted, false));
            if (duplicate > 0) {
                throw new BusinessException(IamErrorCode.EMPLOYEE_NO_DUPLICATED);
            }
            employee.setEmployeeNo(cmd.employeeNo());
        }
        if (cmd.name() != null) {
            employee.setName(cmd.name());
        }
        if (cmd.hireDate() != null && !cmd.hireDate().isBlank()) {
            employee.setHireDate(LocalDate.parse(cmd.hireDate()));
        }
        if (cmd.leaveDate() != null) {
            employee.setLeaveDate(cmd.leaveDate());
        }
        if (cmd.employmentType() != null) {
            employee.setEmploymentType(cmd.employmentType());
        }
        if (cmd.status() != null) {
            employee.setStatus(cmd.status());
        }
        employee.setUpdatedAt(now);
        employee.setUpdatedBy(operator);
        if (create) {
            employeeMapper.insert(employee);
        } else {
            employeeMapper.updateById(employee);
        }
        if ((cmd.idCard() != null && !cmd.idCard().isBlank())
                || (cmd.bankAccount() != null && !cmd.bankAccount().isBlank()) || cmd.bankName() != null) {
            saveSensitive(employee.getId(), cmd, operator, now);
        }
        publishChanged(employee, create ? "CREATE" : "UPDATE", operator, now);
    }

    private void saveSensitive(Long employeeId, EmployeeSaveCmd cmd, Long operator, Instant now) {
        EmployeeSensitive sensitive = sensitiveMapper.selectOne(new LambdaQueryWrapper<EmployeeSensitive>()
                .eq(EmployeeSensitive::getEmployeeId, employeeId).eq(EmployeeSensitive::getDeleted, false)
                .last("LIMIT 1"));
        boolean create = sensitive == null;
        if (create) {
            sensitive = new EmployeeSensitive();
            sensitive.setId(idGenerator.nextId());
            sensitive.setEmployeeId(employeeId);
            sensitive.setCreatedAt(now);
            sensitive.setCreatedBy(operator);
            sensitive.setVersion(0);
            sensitive.setDeleted(false);
        }
        if (cmd.idCard() != null && !cmd.idCard().isBlank()) {
            String hash = sha256(cmd.idCard());
            long duplicate = sensitiveMapper.selectCount(new LambdaQueryWrapper<EmployeeSensitive>()
                    .eq(EmployeeSensitive::getIdCardHash, hash)
                    .ne(!create, EmployeeSensitive::getId, sensitive.getId())
                    .eq(EmployeeSensitive::getDeleted, false));
            if (duplicate > 0) {
                throw new BusinessException(IamErrorCode.ID_CARD_DUPLICATED);
            }
            sensitive.setIdCardHash(hash);
            sensitive.setIdCardCipher(encrypt(cmd.idCard()));
            sensitive.setKid("v1");
        }
        if (cmd.bankAccount() != null && !cmd.bankAccount().isBlank()) {
            sensitive.setBankAccountCipher(encrypt(cmd.bankAccount()));
        }
        if (cmd.bankName() != null) {
            sensitive.setBankName(cmd.bankName());
        }
        sensitive.setUpdatedAt(now);
        sensitive.setUpdatedBy(operator);
        if (create) {
            sensitiveMapper.insert(sensitive);
        } else {
            sensitiveMapper.updateById(sensitive);
        }
    }

    private EmployeeDTO toDto(Employee e) {
        EmployeeSensitive sensitive = sensitiveMapper.selectOne(new LambdaQueryWrapper<EmployeeSensitive>()
                .eq(EmployeeSensitive::getEmployeeId, e.getId()).eq(EmployeeSensitive::getDeleted, false)
                .last("LIMIT 1"));
        String idCardMasked = sensitive == null ? null : mask(decrypt(sensitive.getIdCardCipher()));
        String bankMasked = sensitive == null ? null : mask(decrypt(sensitive.getBankAccountCipher()));
        return new EmployeeDTO(e.getId(), e.getUserId(), e.getEmployeeNo(), e.getName(), e.getGender(),
                e.getBirthDate(), e.getHireDate(), e.getLeaveDate(), e.getEmploymentType(), e.getStatus(),
                e.getWorkEmail(), e.getWorkPhone(), idCardMasked, bankMasked);
    }

    private void publishChanged(Employee employee, String changeType, Long operator, Instant now) {
        Long orgId = TenantContextHolder.get() == null ? null : TenantContextHolder.get().orgId();
        String payload = "{\"eventId\":" + OutboxWriter.quote(java.util.UUID.randomUUID().toString())
                + ",\"employeeId\":" + employee.getId() + ",\"userId\":" + employee.getUserId()
                + ",\"changeType\":" + OutboxWriter.quote(changeType)
                + ",\"orgId\":" + (orgId == null ? "null" : orgId)
                + ",\"positionId\":null,\"effectiveDate\":"
                + (employee.getHireDate() == null ? "null" : OutboxWriter.quote(employee.getHireDate().toString()))
                + ",\"operatorId\":" + (operator == null ? "null" : operator)
                + ",\"occurredAt\":" + OutboxWriter.quote(now.toString()) + "}";
        outboxWriter.publish("EmployeeChangedEvent", "EMPLOYEE", String.valueOf(employee.getId()),
                payload, orgId, operator);
    }

    private String encrypt(String value) {
        if (value == null) {
            return null;
        }
        try {
            byte[] iv = new byte[12];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
            byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception ex) {
            throw new IllegalStateException("敏感字段加密失败", ex);
        }
    }

    private String decrypt(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            byte[] combined = Base64.getDecoder().decode(value);
            byte[] iv = new byte[12];
            System.arraycopy(combined, 0, iv, 0, 12);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(combined, 12, combined.length - 12), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            return null;
        }
    }

    private static String mask(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (value.length() <= 4) {
            return "****";
        }
        int head = value.length() > 8 ? 3 : 1;
        return value.substring(0, head) + "*".repeat(value.length() - head - 4)
                + value.substring(value.length() - 4);
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
