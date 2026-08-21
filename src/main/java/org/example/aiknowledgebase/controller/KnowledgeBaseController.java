package org.example.aiknowledgebase.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.example.aiknowledgebase.common.Result;
import org.example.aiknowledgebase.dto.KnowledgeBaseCreateRequest;
import org.example.aiknowledgebase.dto.KnowledgeBaseUpdateRequest;
import org.example.aiknowledgebase.entity.KnowledgeBase;
import org.example.aiknowledgebase.service.KnowledgeBaseService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/knowledge-bases")
public class KnowledgeBaseController {
    private final KnowledgeBaseService kbService;

    public KnowledgeBaseController(KnowledgeBaseService kbService) {
        this.kbService = kbService;
    }

    @PostMapping
    public Result<KnowledgeBase> create(@Valid @RequestBody KnowledgeBaseCreateRequest request,
                                        HttpServletRequest httpRequest) {
        KnowledgeBase kb = new KnowledgeBase();
        kb.setName(request.name());
        kb.setDescription(request.description());
        return Result.success(kbService.create(kb, currentUserId(httpRequest)));
    }

    @GetMapping("/{id}")
    public Result<KnowledgeBase> getById(@PathVariable Long id, HttpServletRequest request) {
        return Result.success(kbService.getById(id, currentUserId(request)));
    }

    @GetMapping
    public Result<Page<KnowledgeBase>> list(HttpServletRequest request,
                                            @RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "10") int size) {
        return Result.success(kbService.listByUserId(currentUserId(request), page, size));
    }

    @PutMapping
    public Result<KnowledgeBase> update(@Valid @RequestBody KnowledgeBaseUpdateRequest request,
                                        HttpServletRequest httpRequest) {
        KnowledgeBase kb = new KnowledgeBase();
        kb.setId(request.id());
        kb.setName(request.name());
        kb.setDescription(request.description());
        return Result.success(kbService.update(kb, currentUserId(httpRequest)));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id, HttpServletRequest request) {
        kbService.delete(id, currentUserId(request));
        return Result.success();
    }

    private Long currentUserId(HttpServletRequest request) {
        return (Long) request.getAttribute("userId");
    }
}
