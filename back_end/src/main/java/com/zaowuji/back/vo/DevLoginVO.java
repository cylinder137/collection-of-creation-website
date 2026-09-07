package com.zaowuji.back.vo;

import lombok.Data;

/**
 * 开发者登录返回
 */
@Data
public class DevLoginVO {
    /** 无状态令牌：后续请求放 Authorization: Bearer <token> */
    private String token;
    /** 开发者署名 */
    private String nickname;
}
