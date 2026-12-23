package com.eaio.it;

import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/mdm/it-permission")
class MdmPermissionGuardTestController {

    @PostMapping("/type-add")
    @PreAuthorize("hasAuthority('mdm:type:add')")
    public Map<String, Object> typeAdd() {
        return Map.of("ok", true);
    }
}
