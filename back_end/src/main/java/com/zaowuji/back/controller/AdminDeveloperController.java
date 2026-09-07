package com.zaowuji.back.controller;

import com.zaowuji.back.common.ApiResponse;
import com.zaowuji.back.service.DeveloperService;
import com.zaowuji.back.vo.DeveloperVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 开发者认证管理接口（/api/admin/**，Bearer 令牌保护）：
 * - GET  /api/admin/developers            全部开发者（待审核优先）
 * - POST /api/admin/developers/{id}/approve  审核通过
 * - POST /api/admin/developers/{id}/reject   审核拒绝（附原因）
 */
@RestController
@RequestMapping("/api/admin/developers")
public class AdminDeveloperController {

    private final DeveloperService developerService;

    public AdminDeveloperController(DeveloperService developerService) {
        this.developerService = developerService;
    }

    /** 全部开发者（含待审核申请） */
    @GetMapping
    public ApiResponse<List<DeveloperVO>> list() {
        return ApiResponse.ok(developerService.list());
    }

    /** 审核通过 */
    @PostMapping("/{id}/approve")
    public ApiResponse<DeveloperVO> approve(@PathVariable Long id) {
        return ApiResponse.ok(developerService.approve(id));
    }

    /** 审核拒绝 */
    @PostMapping("/{id}/reject")
    public ApiResponse<DeveloperVO> reject(@PathVariable Long id,
                                           @RequestBody(required = false) Map<String, String> body) {
        String reason = body == null ? null : body.get("reason");
        return ApiResponse.ok(developerService.reject(id, reason));
    }
}
