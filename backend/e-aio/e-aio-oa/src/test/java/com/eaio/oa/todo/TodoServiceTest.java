package com.eaio.oa.todo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.ExternalTodoCmd;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TodoServiceTest {

    private TodoMapper todoMapper;
    private IdGenerator idGenerator;
    private UserApi userApi;
    private TenantCtxProvider tenantCtxProvider;
    private TodoService service;

    @BeforeEach
    void setUp() {
        todoMapper = mock(TodoMapper.class);
        idGenerator = mock(IdGenerator.class);
        userApi = mock(UserApi.class);
        tenantCtxProvider = mock(TenantCtxProvider.class);
        service = new TodoService(todoMapper, idGenerator, userApi, tenantCtxProvider);
    }

    @Test
    void createIsIdempotentPerUserAndSource() {
        Todo existing = todo(1L, 100L, "SCHEDULE", "s:1", "remind", "PENDING");
        when(todoMapper.selectOne(any())).thenReturn(existing);

        long id = service.create(100L, "SCHEDULE", "s:1", "remind", null, null, null, null, null, null);

        assertThat(id).isEqualTo(1L);
        verify(todoMapper, never()).insert(any(Todo.class));
    }

    @Test
    void createRejectsIllegalSource() {
        assertThatThrownBy(() -> service.create(100L, "BOGUS", "x", "title", null, null, null, null, null, null))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.TODO_SOURCE_INVALID.getCode());
    }

    @Test
    void createExternalOnlyAcceptsExternalSources() {
        ExternalTodoCmd cmd = new ExternalTodoCmd(100L, "SCHEDULE", "1", "t", null, null, null, null, null, null);
        assertThatThrownBy(() -> service.createExternal(cmd))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.TODO_SOURCE_INVALID.getCode());
    }

    @Test
    void createExternalRejectsUnknownUser() {
        when(userApi.get(100L)).thenReturn(java.util.Optional.empty());
        ExternalTodoCmd cmd = new ExternalTodoCmd(100L, "EXTERNAL", "ext-1", "t", null, null, null, null, null, null);
        assertThatThrownBy(() -> service.createExternal(cmd))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.TODO_SOURCE_INVALID.getCode());
    }

    @Test
    void createExternalCreatesTodo() {
        when(userApi.get(100L)).thenReturn(java.util.Optional.of(
                new UserDTO(100L, "u", "u", "u", null, null, "EMPLOYEE", "ENABLED", false, false, "LOCAL",
                        null, null, null, java.util.List.of())));
        when(todoMapper.selectOne(any())).thenReturn(null);
        when(idGenerator.nextId()).thenReturn(555L);
        ExternalTodoCmd cmd = new ExternalTodoCmd(100L, "EXTERNAL", "ext-1", "t", null, null, null, null, null, null);

        assertThat(service.createExternal(cmd)).isEqualTo(555L);
        verify(todoMapper).insert(any(Todo.class));
    }

    @Test
    void completeMovesPendingToDone() {
        Todo todo = todo(1L, 100L, "SCHEDULE", "s:1", "remind", "PENDING");
        when(todoMapper.selectOne(any())).thenReturn(todo);

        service.completeForUser(100L, "SCHEDULE", "s:1");

        assertThat(todo.getStatus()).isEqualTo("DONE");
        assertThat(todo.getCompletedAt()).isNotNull();
        verify(todoMapper).updateById(todo);
    }

    @Test
    void completeIsIdempotentWhenAlreadyDone() {
        Todo todo = todo(1L, 100L, "SCHEDULE", "s:1", "remind", "DONE");
        when(todoMapper.selectOne(any())).thenReturn(todo);

        service.completeForUser(100L, "SCHEDULE", "s:1");

        verify(todoMapper, never()).updateById(any(Todo.class));
    }

    @Test
    void cancelRejectsDoneTodo() {
        Todo todo = todo(1L, 100L, "SCHEDULE", "s:1", "remind", "DONE");
        when(todoMapper.selectOne(any())).thenReturn(todo);

        assertThatThrownBy(() -> service.cancelForUser(100L, "SCHEDULE", "s:1"))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.TODO_STATUS_INVALID.getCode());
    }

    @Test
    void missingTodoReturnsNotFoundAndOtherOwnerReturnsAccessDenied() {
        when(todoMapper.selectOne(any())).thenReturn(null);
        when(todoMapper.selectCount(any())).thenReturn(0L);
        assertThatThrownBy(() -> service.completeForUser(100L, "DOC", "d:1"))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.TODO_NOT_FOUND.getCode());

        when(todoMapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> service.completeForUser(100L, "DOC", "d:1"))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.TODO_ACCESS_DENIED.getCode());
    }

    private static Todo todo(Long id, Long userId, String sourceType, String sourceId, String title, String status) {
        Todo todo = new Todo();
        todo.setId(id);
        todo.setUserId(userId);
        todo.setSourceType(sourceType);
        todo.setSourceId(sourceId);
        todo.setTitle(title);
        todo.setStatus(status);
        todo.setCreatedAt(Instant.now());
        return todo;
    }
}
