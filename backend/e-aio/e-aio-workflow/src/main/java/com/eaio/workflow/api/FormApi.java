package com.eaio.workflow.api;

import com.eaio.common.api.PageResult;
import com.eaio.workflow.api.dto.FormDataDTO;
import com.eaio.workflow.api.dto.FormTemplateDTO;
import com.eaio.workflow.api.dto.FormTemplateQuery;
import com.eaio.workflow.api.dto.FormTemplateSaveCmd;
import com.eaio.workflow.api.dto.FormValidationResult;

public interface FormApi {

    FormTemplateDTO getTemplate(long templateId);

    PageResult<FormTemplateDTO> getPage(FormTemplateQuery query);

    FormTemplateDTO save(FormTemplateSaveCmd cmd);

    FormTemplateDTO publish(long templateId);

    void archive(long templateId);

    FormDataDTO getData(long instanceId, String nodeKey);

    FormValidationResult validate(long templateId, java.util.Map<String, Object> data);
}
