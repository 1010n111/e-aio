package com.eaio.platform.infrastructure.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.Result;
import com.eaio.common.exception.BusinessException;
import com.eaio.platform.api.PlatformErrorCode;
import com.eaio.platform.api.dto.FileDelCmd;
import com.eaio.platform.api.dto.FileDTO;
import com.eaio.platform.application.FileAppService;
import com.eaio.platform.application.file.FileDownloadResource;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

class FileControllerTest {

    private static final String DOWNLOAD = "/platform/file/Download";
    private static final String GET_URL = "/platform/file/GetUrl";

    private FileAppService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(FileAppService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new FileController(service))
                .setControllerAdvice(new BusinessFailureAdvice())
                .build();
    }

    @Test
    @DisplayName("下载：响应头四条齐备、Content-Type 取库值、文件名按 RFC 5987 编码")
    void downloadSetsMandatoryHeaders() throws Exception {
        when(service.getMeta(1L)).thenReturn(dto(1L, "年度报告.pdf", "application/pdf"));
        when(service.download(any())).thenReturn(new FileDownloadResource("年度报告.pdf", 3L,
                new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8))));

        mockMvc.perform(post(DOWNLOAD).contentType(MediaType.APPLICATION_JSON).content("{\"fileId\":1}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "private, no-store"))
                .andExpect(header().string("Content-Disposition", Matchers.allOf(
                        Matchers.startsWith("attachment; "),
                        Matchers.containsString("filename*=UTF-8''%E5%B9%B4%E5%BA%A6%E6%8A%A5%E5%91%8A.pdf"))))
                .andExpect(content().bytes("abc".getBytes(StandardCharsets.UTF_8)));

        verify(service).requireVisible(1L);
        verify(service).auditDownload(any());
    }

    @Test
    @DisplayName("下载被拒：20017（文件级）而不是 10403，且不返回文件内容、不打开流")
    void deniedDownloadReturnsFileLevelCode() throws Exception {
        doThrow(new BusinessException(PlatformErrorCode.FILE_ACCESS_DENIED, "无权访问该文件：fileId=1"))
                .when(service).requireVisible(1L);

        mockMvc.perform(post(DOWNLOAD).contentType(MediaType.APPLICATION_JSON).content("{\"fileId\":1}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(PlatformErrorCode.FILE_ACCESS_DENIED.getCode()));

        verify(service, never()).download(any());
    }

    @Test
    @DisplayName("预签名下载：GET 路径校验签名（20016），缺失 exp/sig 同样 20016")
    void presignedDownloadRequiresSignature() throws Exception {
        doThrow(new BusinessException(PlatformErrorCode.FILE_SIGNATURE_INVALID, "下载签名无效或已过期"))
                .when(service).requireValidPresign(anyLong(), any(), any());

        mockMvc.perform(get(DOWNLOAD).param("fileId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(PlatformErrorCode.FILE_SIGNATURE_INVALID.getCode()));
        mockMvc.perform(get(DOWNLOAD).param("fileId", "1").param("exp", "1").param("sig", "ff"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(PlatformErrorCode.FILE_SIGNATURE_INVALID.getCode()));
        verify(service, never()).download(any());
    }

    @Test
    @DisplayName("GetUrl：先判可见性再签（判定失败 → 20017，不签发链接）")
    void getUrlChecksVisibilityBeforeSigning() throws Exception {
        doThrow(new BusinessException(PlatformErrorCode.FILE_ACCESS_DENIED, "无权访问该文件：fileId=1"))
                .when(service).requireVisible(1L);

        mockMvc.perform(post(GET_URL).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileId\":1,\"expireSeconds\":600}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(PlatformErrorCode.FILE_ACCESS_DENIED.getCode()));

        verify(service, never()).getUrl(anyLong(), anyInt());
    }

    @Test
    @DisplayName("Del：版本过期由应用服务判定（10003 原样透出），控制器不再自己比对")
    void deleteDelegatesVersionCheck() throws Exception {
        doThrow(new BusinessException(ErrorCode.DATA_CONFLICT, "文件已被他人修改（version 过期）：fileId=1"))
                .when(service).del(any(FileDelCmd.class));

        mockMvc.perform(post("/platform/file/Del").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileId\":1,\"version\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.DATA_CONFLICT.getCode()));
        verify(service).requireVisible(1L);
    }

    @Test
    @DisplayName("Del：不可见文件返回 20017 且不进入删除服务")
    void deleteChecksVisibilityBeforeMutation() throws Exception {
        doThrow(new BusinessException(PlatformErrorCode.FILE_ACCESS_DENIED, "无权访问该文件：fileId=1"))
                .when(service).requireVisible(1L);

        mockMvc.perform(post("/platform/file/Del").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileId\":1,\"version\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(PlatformErrorCode.FILE_ACCESS_DENIED.getCode()));

        verify(service, never()).del(any(FileDelCmd.class));
    }

    @Test
    @DisplayName("Del：缺 fileId/version 是参数校验失败（10000），不是 10500")
    void deleteValidatesRequiredFields() throws Exception {
        mockMvc.perform(post("/platform/file/Del").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAM_INVALID.getCode()));
    }

    @Test
    @DisplayName("绑定：bizType 为空/文件列表为空都是 10000（在控制器入参校验就拦下）")
    void bindValidatesRequiredFields() throws Exception {
        mockMvc.perform(post("/platform/file/Bind").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bizType\":\" \",\"bizId\":1,\"fileIds\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(ErrorCode.PARAM_INVALID.getCode()));
        verify(service, never()).bind(any());
    }

    private static FileDTO dto(long id, String name, String contentType) {
        return new FileDTO(id, name, "pdf", contentType, 3L, "abc", "LOCAL", 7L, 9L, "UPLOAD",
                java.time.Instant.parse("2026-01-01T00:00:00Z"), 0, null);
    }

    @RestControllerAdvice
    static class BusinessFailureAdvice {

        @ExceptionHandler(BusinessException.class)
        Result<Void> handle(BusinessException e) {
            return Result.fail(e.getCode(), e.getMessage());
        }

        @ExceptionHandler({org.springframework.web.bind.MethodArgumentNotValidException.class,
                org.springframework.web.bind.MissingServletRequestParameterException.class,
                org.springframework.http.converter.HttpMessageNotReadableException.class})
        Result<Void> handleBadRequest(Exception e) {
            return Result.fail(ErrorCode.PARAM_INVALID);
        }
    }
}
