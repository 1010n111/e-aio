package com.eaio.mdm.infrastructure.web;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.eaio.common.api.PageResult;
import com.eaio.mdm.api.MaintainScope;
import com.eaio.mdm.api.MdAttrDataType;
import com.eaio.mdm.api.MdChangeStatus;
import com.eaio.mdm.api.MdChangeType;
import com.eaio.mdm.api.MdCodeRuleStatus;
import com.eaio.mdm.api.MdInstanceStatus;
import com.eaio.mdm.api.MdOperation;
import com.eaio.mdm.api.MdVisibility;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.api.dto.MdAttributeDTO;
import com.eaio.mdm.api.dto.MdAttributeDelCmd;
import com.eaio.mdm.api.dto.MdAttributeQuery;
import com.eaio.mdm.api.dto.MdAttributeSaveCmd;
import com.eaio.mdm.api.dto.MdCategoryDTO;
import com.eaio.mdm.api.dto.MdCategoryIdCmd;
import com.eaio.mdm.api.dto.MdCategorySaveCmd;
import com.eaio.mdm.api.dto.MdCategoryTreeDTO;
import com.eaio.mdm.api.dto.MdCodeRuleDTO;
import com.eaio.mdm.api.dto.MdCodeRuleSaveCmd;
import com.eaio.mdm.api.dto.MdTypeCodeCmd;
import com.eaio.mdm.api.dto.MdTypeCodeQuery;
import com.eaio.mdm.api.dto.MdTypeDTO;
import com.eaio.mdm.api.dto.MdTypeQuery;
import com.eaio.mdm.api.dto.MdTypeSaveCmd;
import com.eaio.mdm.application.config.MdmTypeConfigService;
import com.eaio.common.exception.BusinessException;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/mdm")
@ConditionalOnProperty(name = "spring.datasource.url")
public class MdmConfigController {

    private final MdmTypeConfigService configService;

    public MdmConfigController(MdmTypeConfigService configService) {
        this.configService = configService;
    }

    @PostMapping("/type/GetPage")
    @PreAuthorize("hasAuthority('mdm:type:list')")
    public PageResult<MdTypeDTO> typePage(@RequestBody(required = false) MdTypeQuery query) {
        return configService.typePage(query);
    }

    @PostMapping("/type/Get")
    @PreAuthorize("hasAuthority('mdm:type:view')")
    public MdTypeDTO getType(@Valid @RequestBody MdTypeCodeCmd cmd) {
        return configService.getType(cmd.code())
                .orElseThrow(() -> new BusinessException(MdmErrorCode.MDM_TYPE_NOT_FOUND));
    }

    @PostMapping("/type/Add")
    @PreAuthorize("hasAuthority('mdm:type:add')")
    public MdTypeDTO addType(@Valid @RequestBody MdTypeSaveCmd cmd) {
        configService.saveType(cmd);
        return configService.getType(cmd.code())
                .orElseThrow(() -> new BusinessException(MdmErrorCode.MDM_TYPE_NOT_FOUND));
    }

    @PostMapping("/type/Up")
    @PreAuthorize("hasAuthority('mdm:type:up')")
    public MdTypeDTO updateType(@Valid @RequestBody MdTypeSaveCmd cmd) {
        configService.saveType(cmd);
        return configService.getType(cmd.code())
                .orElseThrow(() -> new BusinessException(MdmErrorCode.MDM_TYPE_NOT_FOUND));
    }

    @PostMapping("/type/Disable")
    @PreAuthorize("hasAuthority('mdm:type:up')")
    public MdTypeDTO disableType(@Valid @RequestBody MdTypeCodeCmd cmd) {
        configService.setTypeStatus(cmd.code(), false);
        return configService.getType(cmd.code())
                .orElseThrow(() -> new BusinessException(MdmErrorCode.MDM_TYPE_NOT_FOUND));
    }

    @PostMapping("/type/Enable")
    @PreAuthorize("hasAuthority('mdm:type:up')")
    public MdTypeDTO enableType(@Valid @RequestBody MdTypeCodeCmd cmd) {
        configService.setTypeStatus(cmd.code(), true);
        return configService.getType(cmd.code())
                .orElseThrow(() -> new BusinessException(MdmErrorCode.MDM_TYPE_NOT_FOUND));
    }

    @PostMapping("/type/Del")
    @PreAuthorize("hasAuthority('mdm:type:del')")
    public void deleteType(@Valid @RequestBody MdTypeCodeCmd cmd) {
        configService.deleteType(cmd.code());
    }

    @PostMapping("/attribute/GetPage")
    @PreAuthorize("hasAuthority('mdm:attribute:list')")
    public PageResult<MdAttributeDTO> attributePage(@Valid @RequestBody MdAttributeQuery query) {
        return configService.attributePage(query);
    }

    @PostMapping("/attribute/Add")
    @PreAuthorize("hasAuthority('mdm:attribute:add')")
    public MdAttributeDTO addAttribute(@Valid @RequestBody MdAttributeSaveCmd cmd) {
        configService.saveAttribute(cmd);
        return configService.getAttribute(cmd.typeCode(), cmd.attrCode());
    }

    @PostMapping("/attribute/Up")
    @PreAuthorize("hasAuthority('mdm:attribute:up')")
    public MdAttributeDTO updateAttribute(@Valid @RequestBody MdAttributeSaveCmd cmd) {
        configService.saveAttribute(cmd);
        return configService.getAttribute(cmd.typeCode(), cmd.attrCode());
    }

    @PostMapping("/attribute/Del")
    @PreAuthorize("hasAuthority('mdm:attribute:del')")
    public void deleteAttribute(@Valid @RequestBody MdAttributeDelCmd cmd) {
        configService.deleteAttribute(cmd.typeCode(), cmd.attrCode());
    }

    @PostMapping("/category/Tree")
    @PreAuthorize("hasAuthority('mdm:category:list')")
    public MdCategoryTreeDTO categoryTree(@Valid @RequestBody MdTypeCodeQuery query) {
        return configService.categoryTree(query.typeCode());
    }

    @PostMapping("/category/Add")
    @PreAuthorize("hasAuthority('mdm:category:add')")
    public MdCategoryDTO addCategory(@Valid @RequestBody MdCategorySaveCmd cmd) {
        long id = configService.saveCategory(cmd);
        return configService.getCategory(id);
    }

    @PostMapping("/category/Up")
    @PreAuthorize("hasAuthority('mdm:category:up')")
    public MdCategoryDTO updateCategory(@Valid @RequestBody MdCategorySaveCmd cmd) {
        long id = configService.saveCategory(cmd);
        return configService.getCategory(id);
    }

    @PostMapping("/category/Del")
    @PreAuthorize("hasAuthority('mdm:category:del')")
    public void deleteCategory(@Valid @RequestBody MdCategoryIdCmd cmd) {
        configService.deleteCategory(cmd.id());
    }

    @PostMapping("/codeRule/Get")
    @PreAuthorize("hasAuthority('mdm:code:view')")
    public MdCodeRuleDTO getCodeRule(@Valid @RequestBody MdTypeCodeQuery query) {
        return configService.getCodeRule(query.typeCode()).orElse(null);
    }

    @PostMapping("/codeRule/Save")
    @PreAuthorize("hasAuthority('mdm:code:save')")
    public MdCodeRuleDTO saveCodeRule(@Valid @RequestBody MdCodeRuleSaveCmd cmd) {
        return configService.saveCodeRule(cmd);
    }

    @PostMapping("/meta/Enums")
    @PreAuthorize("isAuthenticated()")
    public Map<String, List<String>> metaEnums() {
        Map<String, List<String>> enums = new LinkedHashMap<>();
        enums.put("MaintainScope", names(MaintainScope.values()));
        enums.put("MdVisibility", names(MdVisibility.values()));
        enums.put("MdInstanceStatus", names(MdInstanceStatus.values()));
        enums.put("MdChangeStatus", names(MdChangeStatus.values()));
        enums.put("MdChangeType", names(MdChangeType.values()));
        enums.put("MdOperation", names(MdOperation.values()));
        enums.put("MdAttrDataType", names(MdAttrDataType.values()));
        enums.put("MdCodeRuleStatus", names(MdCodeRuleStatus.values()));
        return enums;
    }

    private static List<String> names(Enum<?>[] values) {
        return Arrays.stream(values).map(Enum::name).toList();
    }
}
