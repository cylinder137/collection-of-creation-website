package com.zaowuji.back.controller;

import com.zaowuji.back.common.ApiResponse;
import com.zaowuji.back.common.BizException;
import com.zaowuji.back.config.DeveloperAuthInterceptor;
import com.zaowuji.back.dto.DevLoginParams;
import com.zaowuji.back.dto.DevReapplyParams;
import com.zaowuji.back.dto.DevRegisterParams;
import com.zaowuji.back.dto.ProductSaveParams;
import com.zaowuji.back.entity.Product;
import com.zaowuji.back.service.DeveloperService;
import com.zaowuji.back.vo.DevLoginVO;
import com.zaowuji.back.vo.DeveloperVO;
import com.zaowuji.back.vo.ProductVO;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 开发者接口：
 * 公开：POST /api/developer/register（提交认证申请）、POST /api/developer/login
 * 鉴权（/api/developer/**，Bearer 令牌 + 认证通过态核验，由 DeveloperAuthInterceptor 保护）：
 * - GET  /api/developer/me            当前开发者信息（认证状态/拒绝原因）
 * - POST /api/developer/reapply       被拒后重新提交申请
 * - GET  /api/developer/products      我的产品（含下架）
 * - POST /api/developer/products      新建产品（归属自己，默认上架）
 * - PUT  /api/developer/products/{id} 更新产品（仅自己名下）
 * - PATCH /api/developer/products/{id}/status  上架/下架（仅自己名下）
 * - DELETE /api/developer/products/{id} 删除产品（仅自己名下，有订单/激活码关联时拒绝）
 * - POST /api/developer/upload        上传封面/安装包（>90MB 走管理员代传，防 CF 隧道限制）
 */
@RestController
@RequestMapping("/api/developer")
public class DeveloperController {

    /** Cloudflare 隧道单请求体上限约 100MB，开发者公网上传留 10% 余量 */
    private static final long MAX_PUBLIC_UPLOAD_BYTES = 90L * 1024 * 1024;
    private static final String ADMIN_QQ = "3254328344";
    private static final Set<String> COVER_EXTS = Set.of("png", "jpg", "jpeg", "webp", "gif", "svg");
    private static final Set<String> PACKAGE_EXTS = Set.of("exe", "msi", "zip", "7z");

    private final DeveloperService developerService;
    private final Path uploadRoot;

    public DeveloperController(DeveloperService developerService,
                               @Value("${zaowuji.upload-dir:./uploads}") String uploadDir) {
        this.developerService = developerService;
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    // ==================== 公开 ====================

    /** 提交开发者认证申请 */
    @PostMapping("/register")
    public ApiResponse<DeveloperVO> register(@RequestBody DevRegisterParams params) {
        return ApiResponse.ok(developerService.register(params));
    }

    /** 登录（仅认证通过的开发者可登录） */
    @PostMapping("/login")
    public ApiResponse<DevLoginVO> login(@RequestBody DevLoginParams params) {
        return ApiResponse.ok(developerService.login(
                params.getUsername(), params.getPassword()));
    }

    // ==================== 鉴权 ====================

    private Long currentDevId(HttpServletRequest request) {
        return (Long) request.getAttribute(DeveloperAuthInterceptor.ATTR_DEVELOPER_ID);
    }

    /** 当前开发者信息（认证状态、拒绝原因等；未通过认证也可查看） */
    @GetMapping("/me")
    public ApiResponse<DeveloperVO> me(HttpServletRequest request) {
        return ApiResponse.ok(developerService.me(currentDevId(request)));
    }

    /** 被拒后修改资料重新提交 */
    @PostMapping("/reapply")
    public ApiResponse<DeveloperVO> reapply(HttpServletRequest request,
                                            @RequestBody DevReapplyParams params) {
        return ApiResponse.ok(developerService.reapply(currentDevId(request), params));
    }

    // ==================== 我的产品 ====================

    @GetMapping("/products")
    public ApiResponse<List<ProductVO>> myProducts(HttpServletRequest request) {
        return ApiResponse.ok(developerService.listMyProducts(currentDevId(request)));
    }

    @PostMapping("/products")
    public ApiResponse<ProductVO> createProduct(HttpServletRequest request,
                                                @RequestBody ProductSaveParams params) {
        return ApiResponse.ok(developerService.createProduct(
                currentDevId(request), toEntity(params)));
    }

    @PutMapping("/products/{id}")
    public ApiResponse<ProductVO> updateProduct(HttpServletRequest request,
                                                @PathVariable Long id,
                                                @RequestBody ProductSaveParams params) {
        return ApiResponse.ok(developerService.updateProduct(
                currentDevId(request), id, toEntity(params)));
    }

    @PatchMapping("/products/{id}/status")
    public ApiResponse<ProductVO> updateProductStatus(HttpServletRequest request,
                                                      @PathVariable Long id,
                                                      @RequestBody Map<String, Integer> body) {
        Integer status = body == null ? null : body.get("status");
        return ApiResponse.ok(developerService.updateProductStatus(
                currentDevId(request), id, status));
    }

    @DeleteMapping("/products/{id}")
    public ApiResponse<Void> deleteProduct(HttpServletRequest request, @PathVariable Long id) {
        developerService.deleteProduct(currentDevId(request), id);
        return ApiResponse.ok();
    }

    // ==================== 文件上传（开发者自助） ====================

    /**
     * 上传文件（封面图 cover / 收款码 qr / 安装包 package）。
     * 公网经 Cloudflare 隧道，单请求体 >100MB 会被拒；此处 >90MB 直接拦截并引导联系管理员
     * （管理员在本机 localhost:8082 后台上传不受限，可代为维护产品安装包）。
     */
    @PostMapping("/upload")
    public ApiResponse<Map<String, String>> upload(HttpServletRequest request,
                                                   @RequestParam("file") MultipartFile file,
                                                   @RequestParam(value = "kind", defaultValue = "cover") String kind) {
        // 上传是产品经营动作：必须是认证已通过的开发者
        developerService.ensureApproved((Long) request.getAttribute(DeveloperAuthInterceptor.ATTR_DEVELOPER_ID));
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择要上传的文件");
        }
        boolean isPackage = "package".equalsIgnoreCase(kind) || "exe".equalsIgnoreCase(kind);
        boolean isQr = "qr".equalsIgnoreCase(kind) || "payqr".equalsIgnoreCase(kind);
        if (isPackage && file.getSize() > MAX_PUBLIC_UPLOAD_BYTES) {
            throw new BizException("安装包超过 90MB（公网隧道限制），请加管理员 QQ "
                    + ADMIN_QQ + "，由管理员在本机后台上传代你发布");
        }
        Set<String> allowExts = isPackage ? PACKAGE_EXTS : COVER_EXTS;
        String ext = extOf(file.getOriginalFilename());
        if (!allowExts.contains(ext)) {
            throw new BizException("不支持的文件类型 ." + ext + "，仅允许：" + String.join("/", allowExts));
        }
        String dir = isPackage ? "package" : (isQr ? "qr" : "cover");
        try {
            Path targetDir = uploadRoot.resolve(dir);
            Files.createDirectories(targetDir);
            String name = UUID.randomUUID().toString().replace("-", "") + "." + ext;
            file.transferTo(targetDir.resolve(name).toFile());
            return ApiResponse.ok(Map.of("url", "/uploads/" + dir + "/" + name));
        } catch (IOException e) {
            throw new BizException("文件保存失败：" + e.getMessage());
        }
    }

    // ==================== 内部 ====================

    private Product toEntity(ProductSaveParams params) {
        Product p = new Product();
        p.setName(params.getName());
        p.setCode(params.getCode() == null ? null : params.getCode().trim());
        p.setDescription(params.getDescription());
        p.setVersion(params.getVersion());
        p.setCoverUrl(params.getCoverUrl());
        p.setPayQrUrl(params.getPayQrUrl());
        p.setDownloadUrl(params.getDownloadUrl());
        if (params.getPrice() != null) {
            p.setPrice((int) Math.round(params.getPrice() * 100));
        }
        p.setStatus(params.getStatus());
        p.setSort(params.getSort());
        return p;
    }

    private String extOf(String filename) {
        if (filename == null) {
            return "";
        }
        int i = filename.lastIndexOf('.');
        return i < 0 ? "" : filename.substring(i + 1).toLowerCase(Locale.ROOT);
    }
}
