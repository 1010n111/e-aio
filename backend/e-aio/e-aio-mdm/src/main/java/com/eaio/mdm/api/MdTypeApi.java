package com.eaio.mdm.api;

import java.util.List;
import java.util.Optional;

import com.eaio.mdm.api.dto.MdAttributeDTO;
import com.eaio.mdm.api.dto.MdAttributeSaveCmd;
import com.eaio.mdm.api.dto.MdCategorySaveCmd;
import com.eaio.mdm.api.dto.MdCategoryTreeDTO;
import com.eaio.mdm.api.dto.MdCodeRuleDTO;
import com.eaio.mdm.api.dto.MdCodeRuleSaveCmd;
import com.eaio.mdm.api.dto.MdTypeDTO;
import com.eaio.mdm.api.dto.MdTypeSaveCmd;

public interface MdTypeApi {

    Optional<MdTypeDTO> getType(String typeCode);

    List<MdTypeDTO> listTypes(boolean includeDisabled);

    List<MdAttributeDTO> listAttributes(String typeCode);

    Optional<MdCodeRuleDTO> getCodeRule(String typeCode);

    MdCodeRuleDTO saveCodeRule(MdCodeRuleSaveCmd cmd);

    MdCategoryTreeDTO categoryTree(String typeCode);

    long saveType(MdTypeSaveCmd cmd);

    void setTypeStatus(String typeCode, boolean enabled);

    long saveAttribute(MdAttributeSaveCmd cmd);

    void deleteAttribute(String typeCode, String attrCode);

    long saveCategory(MdCategorySaveCmd cmd);

    void deleteCategory(long categoryId);
}
