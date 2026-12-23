package com.eaio.mdm.infrastructure.audit;

import java.util.LinkedHashMap;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.audit.api.AuditSnapshotProvider;
import com.eaio.mdm.domain.config.MdAttribute;
import com.eaio.mdm.domain.config.MdCategory;
import com.eaio.mdm.domain.config.MdCodeRule;
import com.eaio.mdm.domain.config.MdType;
import com.eaio.mdm.infrastructure.persistence.mapper.MdAttributeMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCategoryMapper;
import com.eaio.mdm.infrastructure.persistence.mapper.MdCodeRuleMapper;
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
            map.put("defaultValue", row.getDefaultValue());
            map.put("validation", row.getValidation());
            map.put("sortOrder", row.getSortOrder());
            map.put("unit", row.getUnit());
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
}
