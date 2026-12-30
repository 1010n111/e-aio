package com.eaio.oa.api;

import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.oa.api.dto.ExternalTodoCmd;
import com.eaio.oa.api.dto.TodoCountDTO;
import com.eaio.oa.api.dto.TodoDTO;
import com.eaio.oa.api.dto.TodoQuery;

public interface TodoApi {

    PageResult<TodoDTO> getMyTodos(TodoQuery query);

    List<TodoCountDTO> getCounts();

    long createExternal(ExternalTodoCmd cmd);

    void complete(String sourceType, String sourceId);

    void cancel(String sourceType, String sourceId);
}
