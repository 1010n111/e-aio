package com.eaio.audit.application;

import com.eaio.audit.api.dto.ChainVerifyCmd;
import com.eaio.audit.api.dto.ChainVerifyResultDTO;
import com.eaio.audit.config.AuditProperties;
import com.eaio.audit.infrastructure.persistence.entity.ChainRootEntity;
import com.eaio.audit.infrastructure.persistence.mapper.ChainRootMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditChainVerifyServiceTest {

    private AuditChainService chainService;
    private ChainRootMapper rootMapper;
    private AuditProperties properties;
    private AuditChainVerifyService service;

    @BeforeEach
    void setUp() {
        chainService = mock(AuditChainService.class);
        rootMapper = mock(ChainRootMapper.class);
        properties = new AuditProperties();
        service = new AuditChainVerifyService(chainService, rootMapper, properties);
    }

    @Test
    void firstRunVerifiesFromSequenceOneToTail() {
        when(rootMapper.findLatestVerified("GLOBAL")).thenReturn(null);
        when(chainService.tailSeq("GLOBAL")).thenReturn(100L);
        ChainVerifyResultDTO result = mock(ChainVerifyResultDTO.class);
        when(result.checkedRows()).thenReturn(100L);
        when(chainService.verify(any(ChainVerifyCmd.class))).thenReturn(result);

        long checked = service.verifyIncremental("GLOBAL");

        assertThat(checked).isEqualTo(100L);
        ArgumentCaptor<ChainVerifyCmd> captor = ArgumentCaptor.forClass(ChainVerifyCmd.class);
        verify(chainService).verify(captor.capture());
        assertThat(captor.getValue().chainKey()).isEqualTo("GLOBAL");
        assertThat(captor.getValue().fromSeq()).isEqualTo(1L);
        assertThat(captor.getValue().toSeq()).isEqualTo(100L);
        assertThat(captor.getValue().fullRecalc()).isTrue();
    }

    @Test
    void resumesAfterLastVerifiedRoot() {
        ChainRootEntity root = new ChainRootEntity();
        root.setToSeq(40L);
        root.setVerified(true);
        when(rootMapper.findLatestVerified("GLOBAL")).thenReturn(root);
        when(chainService.tailSeq("GLOBAL")).thenReturn(120L);
        ChainVerifyResultDTO result = mock(ChainVerifyResultDTO.class);
        when(result.checkedRows()).thenReturn(80L);
        when(chainService.verify(any(ChainVerifyCmd.class))).thenReturn(result);

        service.verifyIncremental("GLOBAL");

        ArgumentCaptor<ChainVerifyCmd> captor = ArgumentCaptor.forClass(ChainVerifyCmd.class);
        verify(chainService).verify(captor.capture());
        assertThat(captor.getValue().fromSeq()).isEqualTo(41L);
        assertThat(captor.getValue().toSeq()).isEqualTo(120L);
    }

    @Test
    void skipsWhenNoNewRowsSinceLastRoot() {
        ChainRootEntity root = new ChainRootEntity();
        root.setToSeq(100L);
        root.setVerified(true);
        when(rootMapper.findLatestVerified("GLOBAL")).thenReturn(root);
        when(chainService.tailSeq("GLOBAL")).thenReturn(100L);

        assertThat(service.verifyIncremental("GLOBAL")).isZero();
        verify(chainService, never()).verify(any());
    }

    @Test
    void verifyAllCoversConfiguredChainsAndContinuesAfterFailure() {
        when(rootMapper.findLatestVerified(anyString())).thenReturn(null);
        when(chainService.tailSeq(anyString())).thenReturn(1L);
        ChainVerifyResultDTO ok = mock(ChainVerifyResultDTO.class);
        when(ok.checkedRows()).thenReturn(1L);
        when(chainService.verify(any(ChainVerifyCmd.class))).thenAnswer(invocation -> {
            ChainVerifyCmd cmd = invocation.getArgument(0);
            if ("GLOBAL".equals(cmd.chainKey())) {
                throw new IllegalStateException("chain broken");
            }
            return ok;
        });

        long total = service.verifyAll();

        assertThat(total).isEqualTo(3L);
        verify(chainService).verify(argThatChain("LOGIN:GLOBAL"));
        verify(chainService).verify(argThatChain("PERM:GLOBAL"));
        verify(chainService).verify(argThatChain("FIN:GLOBAL"));
    }

    private static ChainVerifyCmd argThatChain(String chainKey) {
        return org.mockito.ArgumentMatchers.argThat(cmd -> chainKey.equals(cmd.chainKey()));
    }
}
