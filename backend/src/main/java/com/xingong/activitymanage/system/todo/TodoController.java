package com.xingong.activitymanage.system.todo;

import com.xingong.activitymanage.common.annotation.RequiresRole;
import com.xingong.activitymanage.common.result.Result;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/todo")
public class TodoController {
    private final TodoService service;
    public TodoController(TodoService service){this.service=service;}

    @GetMapping("/list")
    @RequiresRole(value={"ADMIN","ACTIVITY_OWNER"},activityAdmin=true,finance=true)
    public Result<?> list(@ModelAttribute TodoQuery query){return Result.success(service.list(query));}

    @GetMapping("/statistics")
    @RequiresRole(value={"ADMIN","ACTIVITY_OWNER"},activityAdmin=true,finance=true)
    public Result<?> statistics(@ModelAttribute TodoQuery query){return Result.success(service.statistics(query));}
}
