package com.eaio.oa.kb;

import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.eaio.oa.api.dto.KbChangeStatusCmd;
import com.eaio.oa.api.dto.KbDTO;
import com.eaio.oa.api.dto.KbDTOPageQuery;
import com.eaio.oa.api.dto.KbSaveCmd;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/oa/kb")
@ConditionalOnProperty(name = "spring.datasource.url")
public class KbController {

    private static final ObjectMapper LENIENT_MAPPER = new ObjectMapper();

    private final KbService kbService;

    public KbController(KbService kbService) {
        this.kbService = kbService;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('oa:kb:list')")
    public PageResult<KbDTO> getPage(@RequestBody(required = false) String body) {
        return kbService.page(parsePageQuery(body));
    }

    private static KbDTOPageQuery parsePageQuery(String body) {
        if (body == null || body.isBlank()) {
            return new KbDTOPageQuery(null, 0, 0);
        }
        try {
            JsonNode node = LENIENT_MAPPER.readTree(body);
            if (node == null || node.isNull()) {
                return new KbDTOPageQuery(null, 0, 0);
            }
            if (!node.isObject()) {
                throw new BusinessException(ErrorCode.PARAM_INVALID);
            }
            JsonNode keyword = node.get("keyword");
            return new KbDTOPageQuery(keyword == null || keyword.isNull() ? null : keyword.asText(),
                    intOrZero(node.get("pageNum")), intOrZero(node.get("pageSize")));
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
    }

    private static int intOrZero(JsonNode value) {
        if (value == null || value.isNull() || value.isMissingNode()) {
            return 0;
        }
        if (value.isNumber()) {
            return value.asInt();
        }
        try {
            return Integer.parseInt(value.asText().trim());
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    @PostMapping("/Save")
    @PreAuthorize("hasAnyAuthority('oa:kb:create','oa:kb:edit')")
    public KbDTO save(@RequestBody KbSaveCmd cmd) {
        return kbService.save(cmd);
    }

    @PostMapping("/ChangeStatus")
    @PreAuthorize("hasAuthority('oa:kb:edit')")
    public KbDTO changeStatus(@RequestBody KbChangeStatusCmd cmd) {
        return kbService.changeStatus(cmd);
    }
}
