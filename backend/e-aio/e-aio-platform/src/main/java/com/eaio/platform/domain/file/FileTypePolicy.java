package com.eaio.platform.domain.file;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

import com.eaio.common.exception.BusinessException;
import com.eaio.platform.api.PlatformErrorCode;
import com.eaio.platform.api.dto.FileUploadCmd;
import com.eaio.platform.application.param.ParamContextProvider;
import com.eaio.platform.application.param.ParamResolver;
import com.eaio.platform.domain.param.ParamContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class FileTypePolicy {

    public static final String MAX_SIZE_KEY = "platform.file.max-size";

    public static final String ALLOWED_EXT_KEY = "platform.file.allowed-ext";

    public static final long DEFAULT_MAX_SIZE = 52_428_800L;

    public static final String DEFAULT_ALLOWED_EXT =
            "jpg,jpeg,png,gif,webp,bmp,pdf,doc,docx,xls,xlsx,ppt,pptx,txt,csv,jsonl,zip,7z";

    private static final long SIZE_UNKNOWN = FileUploadCmd.SIZE_UNKNOWN;

    private static final Logger log = LoggerFactory.getLogger(FileTypePolicy.class);

    private final ParamResolver params;
    private final ParamContextProvider contexts;

    public FileTypePolicy(ParamResolver params, ParamContextProvider contexts) {
        this.params = params;
        this.contexts = contexts;
    }

    public long maxSizeBytes() {
        String raw = params.resolveOrDefault(MAX_SIZE_KEY, String.valueOf(DEFAULT_MAX_SIZE), ParamContext.systemOnly())
                .value();
        try {
            long parsed = Long.parseLong(raw.trim());
            return parsed > 0 ? parsed : DEFAULT_MAX_SIZE;
        } catch (NumberFormatException e) {
            log.warn("参数 {} 不是合法字节数，回落默认值 {}：value={}", MAX_SIZE_KEY, DEFAULT_MAX_SIZE, raw);
            return DEFAULT_MAX_SIZE;
        }
    }

    public Set<String> allowedExtensions() {
        String raw = params.resolveOrDefault(ALLOWED_EXT_KEY, DEFAULT_ALLOWED_EXT, ParamContext.systemOnly()).value();
        Set<String> allowed = new LinkedHashSet<>();
        for (String item : raw.split(",")) {
            String ext = item.trim().toLowerCase(Locale.ROOT);
            if (!ext.isEmpty()) {
                allowed.add(ext);
            }
        }
        return allowed;
    }

    public boolean isAllowedExtension(String extension) {
        return !FileNames.NO_EXTENSION.equals(extension) && allowedExtensions().contains(extension);
    }

    public String validateUpload(FileUploadCmd cmd) {
        long maxSize = maxSizeBytes();
        Long declared = cmd.size();
        if (declared != null && declared != SIZE_UNKNOWN && declared > maxSize) {
            throw new BusinessException(PlatformErrorCode.FILE_TOO_LARGE,
                    "文件超过大小上限：" + declared + " > " + maxSize);
        }
        String extension = FileNames.extensionOf(cmd.fileName());
        if (!isAllowedExtension(extension)) {
            throw new BusinessException(PlatformErrorCode.FILE_TYPE_NOT_ALLOWED,
                    "文件类型不在白名单：" + (extension.isEmpty() ? "(无扩展名)" : extension));
        }
        return extension;
    }
}
