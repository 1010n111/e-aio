package com.eaio.audit.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.eaio.audit.api.AuditErrorCode;
import com.eaio.audit.api.ExportFormat;
import com.eaio.audit.api.dto.AuditEventQuery;
import com.eaio.audit.infrastructure.persistence.entity.AuditEventEntity;
import com.eaio.audit.infrastructure.persistence.mapper.AuditEventMapper;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.platform.api.ExcelApi;
import com.eaio.platform.api.FileApi;
import com.eaio.platform.api.dto.FileDTO;
import com.eaio.platform.api.dto.FileUploadCmd;
import com.eaio.platform.api.dto.FileUrlDTO;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AuditExportServiceTest {

    private ExcelApi excelApi;
    private FileApi fileApi;
    private AuditEventMapper eventMapper;
    private AuditExportService service;

    @BeforeEach
    void setUp() {
        excelApi = mock(ExcelApi.class);
        fileApi = mock(FileApi.class);
        eventMapper = mock(AuditEventMapper.class);
        service = new AuditExportService(excelApi, fileApi, new AuditEventExportRows(eventMapper));
        when(eventMapper.selectPage(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(List.of(event()), List.of());
        when(fileApi.upload(any())).thenReturn(file());
        when(fileApi.getUrl(anyLong(), anyInt())).thenReturn(new FileUrlDTO(1001L,
                "https://files.example/audit/1001?token=t", Instant.now().plusSeconds(300), "local"));
    }

    @Test
    @DisplayName("CSV 导出：同一查询分页取数，经 FileApi 上传并返回下载 URL，列与 XLSX 白名单一致")
    void csvExportUploadsViaFileApiAndReturnsUrl() throws Exception {
        String url = service.submit(query(), "测试导出", ExportFormat.CSV);

        assertThat(url).isEqualTo("https://files.example/audit/1001?token=t");
        ArgumentCaptor<FileUploadCmd> captor = ArgumentCaptor.forClass(FileUploadCmd.class);
        verify(fileApi).upload(captor.capture());
        FileUploadCmd cmd = captor.getValue();
        assertThat(cmd.fileName()).endsWith(".csv");
        assertThat(cmd.contentType()).contains("csv");
        assertThat(cmd.bizType()).isEqualTo("audit.event.export");
        String content = new String(cmd.content().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(content).contains(
                "发生时间,操作人,操作人ID,组织ID,模块,动作,对象类型,对象ID,摘要,结果,IP,追踪ID,链序,行哈希");
        assertThat(content).contains(
                "2026-12-30T01:02:03Z,张三,7,9,audit,EXPORT,audit_event,42,\"导出,测试\",SUCCESS,10.0.0.1,t-1,3,abc");
        verify(fileApi).getUrl(1001L, 300);
        verify(excelApi, never()).export(any());
    }

    @Test
    @DisplayName("JSONL 导出：每行一条白名单记录，经 FileApi 上传并返回下载 URL")
    void jsonlExportUploadsViaFileApiAndReturnsUrl() throws Exception {
        String url = service.submit(query(), "测试导出", ExportFormat.JSONL);

        assertThat(url).isEqualTo("https://files.example/audit/1001?token=t");
        ArgumentCaptor<FileUploadCmd> captor = ArgumentCaptor.forClass(FileUploadCmd.class);
        verify(fileApi).upload(captor.capture());
        FileUploadCmd cmd = captor.getValue();
        assertThat(cmd.fileName()).endsWith(".jsonl");
        assertThat(cmd.contentType()).isEqualTo("application/x-ndjson");
        String content = new String(cmd.content().readAllBytes(), StandardCharsets.UTF_8);
        String[] lines = content.split("\r?\n");
        assertThat(lines).hasSize(1);
        Map<String, Object> row = JsonUtils.toMap(lines[0]);
        assertThat(row).containsEntry("operatorName", "张三")
                .containsEntry("summary", "导出,测试")
                .containsEntry("rowHash", "abc")
                .containsEntry("chainSeq", "3");
        verify(fileApi).getUrl(1001L, 300);
        verify(excelApi, never()).export(any());
    }

    @Test
    @DisplayName("非法格式（null）返回 audit 段错误码且不触发文件上传或 Excel 任务")
    void illegalFormatRejectedWithAuditErrorCode() {
        assertThatThrownBy(() -> service.submit(query(), "r", null))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode())
                        .isEqualTo(AuditErrorCode.AUDIT_QUERY_RANGE_TOO_LARGE.getCode())
                        .isBetween(22000, 22999));
        verify(fileApi, never()).upload(any());
        verify(excelApi, never()).export(any());
    }

    @Test
    @DisplayName("XLSX 仍走 ExcelApi 异步导出任务，不经过 FileApi 同步上传")
    void xlsxStillUsesExcelApi() {
        when(excelApi.export(any())).thenReturn("task-xlsx-1");

        String taskId = service.submit(query(), "r", ExportFormat.XLSX);

        assertThat(taskId).isEqualTo("task-xlsx-1");
        verify(excelApi).export(any());
        verify(fileApi, never()).upload(any());
    }

    private static AuditEventQuery query() {
        return new AuditEventQuery(Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2026-12-30T00:00:00Z"), null, null, null, null, null, null, null, null, null,
                null, null, null, null, 1, 1000, "occurred_at", "ASC");
    }

    private static AuditEventEntity event() {
        AuditEventEntity entity = new AuditEventEntity();
        entity.setOccurredAt(Instant.parse("2026-12-30T01:02:03Z"));
        entity.setOperatorName("张三");
        entity.setOperatorId(7L);
        entity.setOrgId(9L);
        entity.setModule("audit");
        entity.setAction("EXPORT");
        entity.setObjectType("audit_event");
        entity.setObjectId("42");
        entity.setSummary("导出,测试");
        entity.setResult("SUCCESS");
        entity.setIp("10.0.0.1");
        entity.setTraceId("t-1");
        entity.setChainSeq(3L);
        entity.setRowHash("abc");
        return entity;
    }

    private static FileDTO file() {
        return new FileDTO(1001L, "audit-event-export.csv", "csv", "text/csv", 123L, "sha256", "local",
                1L, 1L, "UPLOAD", Instant.now(), 0, "");
    }
}
