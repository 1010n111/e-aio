package com.eaio.audit.application;

import com.eaio.audit.api.AuditErrorCode;
import com.eaio.audit.api.ExportFormat;
import com.eaio.audit.api.dto.AuditEventQuery;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.platform.api.ExcelApi;
import com.eaio.platform.api.FileApi;
import com.eaio.platform.api.dto.ExcelExportCmd;
import com.eaio.platform.api.dto.FileDTO;
import com.eaio.platform.api.dto.FileUploadCmd;
import com.eaio.platform.api.dto.FileUrlDTO;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditExportService {

    public static final String BIZ_TYPE = "audit_event_export";
    public static final String FILE_BIZ_TYPE = "audit.event.export";
    private static final int URL_EXPIRE_SECONDS = 300;

    private final ExcelApi excelApi;
    private final FileApi fileApi;
    private final AuditEventExportRows exportRows;

    public AuditExportService(ExcelApi excelApi, FileApi fileApi, AuditEventExportRows exportRows) {
        this.excelApi = excelApi;
        this.fileApi = fileApi;
        this.exportRows = exportRows;
    }

    public String submit(AuditEventQuery query, String reason, ExportFormat format) {
        if (format == null) {
            throw new BusinessException(AuditErrorCode.AUDIT_QUERY_RANGE_TOO_LARGE, "不支持的导出格式");
        }
        if (format == ExportFormat.XLSX) {
            return submitXlsx(query, reason);
        }
        if (format == ExportFormat.CSV) {
            return submitCsv(query);
        }
        if (format == ExportFormat.JSONL) {
            return submitJsonl(query);
        }
        throw new BusinessException(AuditErrorCode.AUDIT_QUERY_RANGE_TOO_LARGE, "仅支持 XLSX/CSV/JSONL 导出");
    }

    private String submitXlsx(AuditEventQuery query, String reason) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("from", query.from() == null ? null : query.from().toEpochMilli());
        payload.put("to", query.to() == null ? null : query.to().toEpochMilli());
        payload.put("operatorIds", query.operatorIds());
        payload.put("orgIds", query.orgIds());
        payload.put("modules", query.modules());
        payload.put("actions", query.actions());
        payload.put("objectType", query.objectType());
        payload.put("objectId", query.objectId());
        payload.put("result", query.result());
        payload.put("traceId", query.traceId());
        payload.put("keyword", query.keyword());
        payload.put("chainKey", query.chainKey());
        payload.put("reason", reason);
        return excelApi.export(new ExcelExportCmd(BIZ_TYPE, null, JsonUtils.toJson(payload)));
    }

    private String submitCsv(AuditEventQuery query) {
        List<AuditEventExportRow> rows = exportRows.stream(query).toList();
        StringBuilder body = new StringBuilder();
        body.append(String.join(",", AuditEventExportRows.headers())).append("\r\n");
        for (AuditEventExportRow row : rows) {
            body.append(AuditEventExportRows.values(row).stream()
                    .map(AuditExportService::csvCell)
                    .collect(Collectors.joining(",")))
                    .append("\r\n");
        }
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        String fileName = "audit-event-export-" + Instant.now().toEpochMilli() + ".csv";
        return uploadAndReturnUrl(fileName, "text/csv;charset=UTF-8", bytes);
    }

    private String submitJsonl(AuditEventQuery query) {
        List<AuditEventExportRow> rows = exportRows.stream(query).toList();
        StringBuilder body = new StringBuilder();
        for (AuditEventExportRow row : rows) {
            body.append(JsonUtils.toJson(row)).append('\n');
        }
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        String fileName = "audit-event-export-" + Instant.now().toEpochMilli() + ".jsonl";
        return uploadAndReturnUrl(fileName, "application/x-ndjson", bytes);
    }

    private String uploadAndReturnUrl(String fileName, String contentType, byte[] bytes) {
        FileDTO file = fileApi.upload(new FileUploadCmd(fileName, contentType, (long) bytes.length,
                new ByteArrayInputStream(bytes), FILE_BIZ_TYPE, null));
        FileUrlDTO url = fileApi.getUrl(file.id(), URL_EXPIRE_SECONDS);
        if (url == null || url.url() == null || url.url().isBlank()) {
            throw new BusinessException(AuditErrorCode.AUDIT_QUERY_RANGE_TOO_LARGE, "审计导出文件下载地址生成失败");
        }
        return url.url();
    }

    private static String csvCell(String value) {
        String cell = value == null ? "" : value;
        if (cell.contains(",") || cell.contains("\"") || cell.contains("\n") || cell.contains("\r")) {
            return '"' + cell.replace("\"", "\"\"") + '"';
        }
        return cell;
    }

    static Instant instant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number n) {
            return Instant.ofEpochMilli(n.longValue());
        }
        return Instant.ofEpochMilli(Long.parseLong(value.toString()));
    }
}
