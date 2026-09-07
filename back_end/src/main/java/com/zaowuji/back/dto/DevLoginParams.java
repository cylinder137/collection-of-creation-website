package com.zaowuji.back.dto;

import lombok.Data;

/**
 * 开发者登录入参
 */
@Data
public class DevLoginParams {
    private String username;
    private String password;
}
