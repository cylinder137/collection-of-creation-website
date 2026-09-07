package com.zaowuji.back.config;

import com.zaowuji.back.common.ApiResponse;
import com.zaowuji.back.entity.Developer;
import com.zaowuji.back.mapper.DeveloperMapper;
import com.zaowuji.back.util.DeveloperTokenUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 开发者接口鉴权拦截器：/api/developer/**（除 register/login 公开外）
 * 每次请求两步核验：
 * 1. 验签 Authorization: Bearer &lt;token&gt;（无状态令牌，HMAC 签名 + 过期时间）
 * 2. 回库确认开发者账号仍然存在（防止令牌有效期内账号被删后继续操作）
 * <p>
 * 认证状态（0待审/1通过/2拒绝）不在此拦截：待审与被拒账号也需要登录后
 * 查看审核状态、拒绝原因或重新提交申请（me/reapply）；涉及产品/上传等
 * 写操作的"必须已认证"校验下沉到 DeveloperService.ensureApproved。
 */
@Component
public class DeveloperAuthInterceptor implements HandlerInterceptor {

    public static final String ATTR_DEVELOPER_ID = "developerId";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final DeveloperMapper developerMapper;

    @Value("${zaowuji.dev-secret}")
    private String devSecret;

    public DeveloperAuthInterceptor(DeveloperMapper developerMapper) {
        this.developerMapper = developerMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                             Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String auth = request.getHeader("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) {
            return reject(response, 401, "未登录或登录已过期");
        }
        Long devId = DeveloperTokenUtil.verify(auth.substring(7), devSecret);
        if (devId == null) {
            return reject(response, 401, "登录已过期，请重新登录");
        }
        Developer dev = developerMapper.selectById(devId);
        if (dev == null) {
            return reject(response, 401, "开发者账号不存在");
        }
        request.setAttribute(ATTR_DEVELOPER_ID, devId);
        return true;
    }

    private boolean reject(HttpServletResponse response, int status, String message) throws Exception {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(
                ApiResponse.error(status, message)));
        return false;
    }
}
