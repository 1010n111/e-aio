package com.eaio.oa.todo;

import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.oa.api.dto.ExternalTodoCmd;
import com.eaio.oa.api.dto.TodoCountDTO;
import com.eaio.oa.api.dto.TodoDTO;
import com.eaio.oa.api.dto.TodoQuery;
import com.eaio.oa.api.dto.TodoSourceCmd;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/oa/todo")
@ConditionalOnProperty(name = "spring.datasource.url")
public class TodoController {

    private final TodoAggregator todoAggregator;

    public TodoController(TodoAggregator todoAggregator) {
        this.todoAggregator = todoAggregator;
    }

    @PostMapping("/GetMy")
    @PreAuthorize("hasAuthority('oa:todo:list')")
    public PageResult<TodoDTO> getMy(@RequestBody(required = false) TodoQuery query) {
        return todoAggregator.getMyTodos(query);
    }

    @PostMapping("/GetCounts")
    @PreAuthorize("hasAuthority('oa:todo:list')")
    public List<TodoCountDTO> getCounts() {
        return todoAggregator.getCounts();
    }

    @PostMapping("/CreateExternal")
    @PreAuthorize("hasAuthority('oa:todo:create')")
    public long createExternal(@RequestBody ExternalTodoCmd cmd) {
        return todoAggregator.createExternal(cmd);
    }

    @PostMapping("/Complete")
    @PreAuthorize("hasAuthority('oa:todo:complete')")
    public void complete(@RequestBody TodoSourceCmd cmd) {
        todoAggregator.complete(cmd.sourceType(), cmd.sourceId());
    }

    @PostMapping("/Cancel")
    @PreAuthorize("hasAuthority('oa:todo:cancel')")
    public void cancel(@RequestBody TodoSourceCmd cmd) {
        todoAggregator.cancel(cmd.sourceType(), cmd.sourceId());
    }
}
