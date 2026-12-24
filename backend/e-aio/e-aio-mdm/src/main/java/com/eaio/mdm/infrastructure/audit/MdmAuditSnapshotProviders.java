package com.eaio.mdm.infrastructure.audit;

import java.util.LinkedHashMap;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.audit.api.AuditSnapshotProvider;
import com.eaio.mdm.domain.config.MdAttribute;
import com.eaio.mdm.domain.config.MdCategory;
import com.eaio.mdm.domain.config.MdCodeRule;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.domain.instance.MdChange;
import com.eaio.mdm.domain.instance.MdInstance;
import com.eaio.mdm.application.instance.MdmInstanceValidator;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdChangeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCategoryMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCodeRuleMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdInstanceMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdTypeMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

public final class MdmAuditSnapshotProviders {

    private MdmAuditSnapshotProviders() {
    }

    @Component
    @ConditionalOnProperty(name = "spring.datasource.url")
    public static class TypeSnapshotProvider implements AuditSnapshotProvider {

        private final MdTypeMapper mapper;

        public TypeSnapshotProvider(MdTypeMapper mapper) {
            this.mapper = mapper;
        }

        @Override
        public String objectType() {
            return "mdm_type";
        }

        @Override
        public Object snapshot(String objectId) {
            if (objectId == null || objectId.isBlank()) {
                return null;
            }
            MdType row = mapper.selectOne(new LambdaQueryWrapper<MdType>().eq(MdType::getCode, objectId));
            if (row == null) {
                return null;
            }
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("code", row.getCode());
            map.put("name", row.getName());
            map.put("description", row.getDescription());
            map.put("maintainScope", row.getMaintainScope());
            map.put("approvalRequired", row.getApprovalRequired());
            map.put("dedupEnabled", row.getDedupEnabled());
            map.put("dedupKeys", row.getDedupKeys());
            map.put("codeRuleEnabled", row.getCodeRuleEnabled());
            map.put("status", row.getStatus());
            return map;
        }
    }

    @Component
    @ConditionalOnProperty(name = "spring.datasource.url")
    public static class AttributeSnapshotProvider implements AuditSnapshotProvider {

        private final MdAttributeMapper mapper;

        public AttributeSnapshotProvider(MdAttributeMapper mapper) {
            this.mapper = mapper;
        }

        @Override
        public String objectType() {
            return "mdm_attribute";
        }

        @Override
        public Object snapshot(String objectId) {
            if (objectId == null) {
                return null;
            }
            int sep = objectId.indexOf(':');
            if (sep <= 0 || sep == objectId.length() - 1) {
                return null;
            }
            String typeCode = objectId.substring(0, sep);
            String attrCode = objectId.substring(sep + 1);
            MdAttribute row = mapper.selectOne(new LambdaQueryWrapper<MdAttribute>()
                    .eq(MdAttribute::getTypeCode, typeCode)
                    .eq(MdAttribute::getAttrCode, attrCode));
            if (row == null) {
                return null;
            }
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("typeCode", row.getTypeCode());
            map.put("attrCode", row.getAttrCode());
            map.put("name", row.getName());
            map.put("dataType", row.getDataType());
            map.put("required", row.getRequired());
            map.put("uniqueFlag", row.getUniqueFlag());
            map.put("editable", row.getEditable());
            map.put("sensitive", row.getSensitive());
            map.put("indexed", row.getIndexed());
            map.put("defaultValue", row.getDefaultValue());
            map.put("validation", row.getValidation());
            map.put("sortOrder", row.getSortOrder());
            map.put("unit", row.getUnit());
            map.put("status", row.getStatus());
            return map;
        }
    }

    @Component
    @ConditionalOnProperty(name = "spring.datasource.url")
    public static class CategorySnapshotProvider implements AuditSnapshotProvider {

        private final MdCategoryMapper mapper;

        public CategorySnapshotProvider(MdCategoryMapper mapper) {
            this.mapper = mapper;
        }

        @Override
        public String objectType() {
            return "mdm_category";
        }

        @Override
        public Object snapshot(String objectId) {
            if (objectId == null || objectId.isBlank()) {
                return null;
            }
            long id;
            try {
                id = Long.parseLong(objectId);
            } catch (NumberFormatException e) {
                return null;
            }
            MdCategory row = mapper.selectById(id);
            if (row == null) {
                return null;
            }
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", row.getId());
            map.put("typeCode", row.getTypeCode());
            map.put("parentId", row.getParentId());
            map.put("code", row.getCode());
            map.put("name", row.getName());
            map.put("path", row.getPath());
            map.put("sortOrder", row.getSortOrder());
            map.put("status", row.getStatus());
            return map;
        }
    }

    @Component
    @ConditionalOnProperty(name = "spring.datasource.url")
    public static class CodeRuleSnapshotProvider implements AuditSnapshotProvider {

        private final MdCodeRuleMapper mapper;

        public CodeRuleSnapshotProvider(MdCodeRuleMapper mapper) {
            this.mapper = mapper;
        }

        @Override
        public String objectType() {
            return "mdm_code_rule";
        }

        @Override
        public Object snapshot(String objectId) {
            if (objectId == null || objectId.isBlank()) {
                return null;
            }
            MdCodeRule row = mapper.selectOne(new LambdaQueryWrapper<MdCodeRule>()
                    .eq(MdCodeRule::getTypeCode, objectId));
            if (row == null) {
                return null;
            }
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("typeCode", row.getTypeCode());
            map.put("pattern", row.getPattern());
            map.put("prefix", row.getPrefix());
            map.put("dateFormat", row.getDateFormat());
            map.put("seqLength", row.getSeqLength());
            map.put("seqStart", row.getSeqStart());
            map.put("seqStep", row.getSeqStep());
            map.put("allowManual", row.getAllowManual());
            map.put("status", row.getStatus());
            return map;
        }
    }

    @Component
    @ConditionalOnProperty(name = "spring.datasource.url")
    public static class InstanceSnapshotProvider implements AuditSnapshotProvider {

        private final MdInstanceMapper mapper;
        private final MdAttributeMapper attributeMapper;

        public InstanceSnapshotProvider(MdInstanceMapper mapper, MdAttributeMapper attributeMapper) {
            this.mapper = mapper;
            this.attributeMapper = attributeMapper;
        }

        @Override
        public String objectType() {
            return "mdm_instance";
        }

        @Override
        public Object snapshot(String objectId) {
            if (objectId == null || objectId.isBlank()) {
                return null;
            }
            long id;
            try {
                id = Long.parseLong(objectId);
            } catch (NumberFormatException e) {
                return null;
            }
            MdInstance row = mapper.selectById(id);
            if (row == null) {
                return null;
            }
            Map<String, Object> attrs = row.getAttrs() == null || row.getAttrs().isBlank()
                    ? new LinkedHashMap<>() : new LinkedHashMap<>(com.eaio.common.json.JsonUtils.toMap(row.getAttrs()));
            java.util.List<MdAttribute> definitions = attributeMapper.selectList(
                    new LambdaQueryWrapper<MdAttribute>().eq(MdAttribute::getTypeId, row.getTypeId()));
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", row.getId());
            map.put("typeCode", row.getTypeCode());
            map.put("code", row.getCode());
            map.put("name", row.getName());
            map.put("categoryId", row.getCategoryId());
            map.put("orgId", row.getOrgId());
            map.put("visibility", row.getVisibility());
            map.put("status", row.getStatus());
            map.put("attributes", MdmInstanceValidator.mask(attrs, definitions));
            map.put("version", row.getVersion());
            return map;
        }
    }

    @Component
    @ConditionalOnProperty(name = "spring.datasource.url")
    public static class ChangeSnapshotProvider implements AuditSnapshotProvider {

        private final MdChangeMapper mapper;

        public ChangeSnapshotProvider(MdChangeMapper mapper) {
            this.mapper = mapper;
        }

        @Override
        public String objectType() {
            return "mdm_change";
        }

        @Override
        public Object snapshot(String objectId) {
            if (objectId == null || objectId.isBlank()) {
                return null;
            }
            long id;
            try {
                id = Long.parseLong(objectId);
            } catch (NumberFormatException e) {
                return null;
            }
            MdChange row = mapper.selectById(id);
            if (row == null) {
                return null;
            }
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", row.getId());
            map.put("typeCode", row.getTypeCode());
            map.put("instanceId", row.getInstanceId());
            map.put("changeType", row.getChangeType());
            map.put("beforeJson", row.getBeforeJson());
            map.put("afterJson", row.getAfterJson());
            map.put("status", row.getStatus());
            map.put("reason", row.getReason());
            map.put("approvalInstanceId", row.getApprovalInstanceId());
            map.put("applicantId", row.getApplicantId());
            map.put("orgId", row.getOrgId());
            map.put("appliedAt", row.getAppliedAt());
            map.put("version", row.getVersion());
            map.put("createdAt", row.getCreatedAt());
            return map;
        }
    }
}
