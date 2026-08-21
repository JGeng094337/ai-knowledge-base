package org.example.aiknowledgebase.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.servlet.http.HttpServletRequest;
import org.example.aiknowledgebase.common.Result;
import org.example.aiknowledgebase.entity.Document;
import org.example.aiknowledgebase.service.DocumentService;
import org.example.aiknowledgebase.service.DocumentLifecycleService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {
    /**
     * 1.字段注入：先创建对象，再由Spring把依赖填进字段。（不能使用final/不能传入测试对象）
     *  @Autowired
     *  private UserService userService;
     *
     *
     * 2.构造器注入：Spring必须先准备好依赖，才能创建对象（能使用final/能传入测试对象）
     *  private final DocumentService documentService;
     *  @Autowired      //可不写
     *  public DocumentController(DocumentService documentService) {
     *     this.documentService = documentService;
     *  }
     */

    private final DocumentService documentService;
    private final DocumentLifecycleService documentLifecycleService;

    public DocumentController(DocumentService documentService,
                              DocumentLifecycleService documentLifecycleService) {
        this.documentService = documentService;
        this.documentLifecycleService = documentLifecycleService;
    }

    @PostMapping("/upload")
    public Result<Document> upload(@RequestParam("file") MultipartFile file,
                                   @RequestParam Long kbId,
                                   HttpServletRequest request) {
        return Result.success(documentService.create(file, kbId, currentUserId(request)));
    }

    @GetMapping
    public Result<Page<Document>> listByKbId(@RequestParam Long kbId,
                                             @RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "10") int size,
                                             HttpServletRequest request) {
        return Result.success(documentService.listByKbId(kbId, currentUserId(request), page, size));
    }

    @DeleteMapping("/{id}")
    public Result<Void> deleteById(@PathVariable Long id, HttpServletRequest request) {
        documentLifecycleService.deleteDocument(id, currentUserId(request));
        return Result.success();
    }

    private Long currentUserId(HttpServletRequest request) {
        return (Long) request.getAttribute("userId");
    }
}
