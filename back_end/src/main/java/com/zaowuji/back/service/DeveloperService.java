package com.zaowuji.back.service;

import com.zaowuji.back.common.BizException;
import com.zaowuji.back.dto.DevRegisterParams;
import com.zaowuji.back.dto.DevReapplyParams;
import com.zaowuji.back.entity.Developer;
import com.zaowuji.back.entity.Product;
import com.zaowuji.back.mapper.DeveloperMapper;
import com.zaowuji.back.mapper.ProductMapper;
import com.zaowuji.back.util.DeveloperTokenUtil;
import com.zaowuji.back.vo.DevLoginVO;
import com.zaowuji.back.vo.DeveloperVO;
import com.zaowuji.back.vo.ProductVO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 开发者服务：认证申请、登录、审核、以及开发者产品的归属校验与增改删。
 * <p>
 * 认证状态机：0待审核 →（管理员通过）1已通过 /（管理员拒绝）2已拒绝
 *            2 可修改资料重新提交 → 回到 0
 * 已通过（status=1）才能登录与操作产品；状态变更后旧令牌立即失效（拦截器回库核验）。
 */
@Service
public class DeveloperService {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9_]{3,20}$");

    private final DeveloperMapper developerMapper;
    private final ProductMapper productMapper;
    private final ProductService productService;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Value("${zaowuji.dev-secret}")
    private String devSecret;

    public DeveloperService(DeveloperMapper developerMapper, ProductMapper productMapper,
                            ProductService productService) {
        this.developerMapper = developerMapper;
        this.productMapper = productMapper;
        this.productService = productService;
    }

    // ==================== 认证申请 / 登录 ====================

    /** 提交认证申请（注册）。username 唯一；密码 BCrypt 落库；状态 0 待审核。 */
    public DeveloperVO register(DevRegisterParams params) {
        String username = params.getUsername() == null ? "" : params.getUsername().trim();
        String password = params.getPassword() == null ? "" : params.getPassword();
        String nickname = params.getNickname() == null ? "" : params.getNickname().trim();
        String contact = params.getContact() == null ? "" : params.getContact().trim();
        String intro = params.getIntro() == null ? "" : params.getIntro().trim();

        if (!USERNAME_PATTERN.matcher(username).matches()) {
            throw new BizException("登录名仅允许 3-20 位字母/数字/下划线");
        }
        if (password.length() < 6 || password.length() > 64) {
            throw new BizException("密码长度需在 6-64 位之间");
        }
        if (nickname.isEmpty()) {
            throw new BizException("请填写开发者署名（将展示在产品页）");
        }
        if (contact.isEmpty()) {
            throw new BizException("请填写联系方式，便于管理员与你沟通");
        }
        if (intro.isEmpty()) {
            throw new BizException("请填写申请说明（想上架什么软件、大概介绍）");
        }
        if (developerMapper.selectByUsername(username) != null) {
            throw new BizException("该登录名已被占用，请换一个");
        }

        Developer dev = new Developer();
        dev.setUsername(username);
        dev.setPassword(passwordEncoder.encode(password));
        dev.setNickname(nickname);
        dev.setContact(contact);
        dev.setIntro(intro);
        dev.setStatus(0);
        developerMapper.insert(dev);
        return toVO(dev);
    }

    /** 登录：认证通过（1）进入工作台；待审（0）/被拒（2）也可登录查看状态与原因 */
    public DevLoginVO login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            throw new BizException("登录名和密码不能为空");
        }
        Developer dev = developerMapper.selectByUsername(username.trim());
        if (dev == null || !passwordEncoder.matches(password, dev.getPassword())) {
            throw new BizException("登录名或密码错误");
        }
        DevLoginVO vo = new DevLoginVO();
        vo.setToken(DeveloperTokenUtil.issue(dev.getId(), devSecret));
        vo.setNickname(dev.getNickname());
        return vo;
    }

    /** 当前开发者信息（登录态/查看审核状态用，未通过认证也能看自己的状态与原因） */
    public DeveloperVO me(Long devId) {
        Developer dev = requireById(devId);
        return toVO(dev);
    }

    /** 被拒后修改资料重新提交（仅 status=2 可操作，回到待审核） */
    public DeveloperVO reapply(Long devId, DevReapplyParams params) {
        Developer dev = requireById(devId);
        if (dev.getStatus() == null || dev.getStatus() != 2) {
            throw new BizException("仅被拒绝的申请可以重新提交");
        }
        String nickname = params.getNickname() == null ? "" : params.getNickname().trim();
        String contact = params.getContact() == null ? "" : params.getContact().trim();
        String intro = params.getIntro() == null ? "" : params.getIntro().trim();
        if (nickname.isEmpty() || contact.isEmpty() || intro.isEmpty()) {
            throw new BizException("署名、联系方式、申请说明均不能为空");
        }
        dev.setNickname(nickname);
        dev.setContact(contact);
        dev.setIntro(intro);
        developerMapper.reapply(dev);
        return toVO(requireById(devId));
    }

    // ==================== 管理员审核 ====================

    /** 全部开发者（待审核优先，管理后台用） */
    public List<DeveloperVO> list() {
        return developerMapper.selectAll().stream().map(this::toVO).toList();
    }

    /** 审核通过 */
    public DeveloperVO approve(Long devId) {
        Developer dev = requireById(devId);
        if (dev.getStatus() != null && dev.getStatus() == 1) {
            throw new BizException("该申请已通过审核");
        }
        developerMapper.updateReview(devId, 1, null);
        return toVO(requireById(devId));
    }

    /** 审核拒绝（填原因，展示给申请人） */
    public DeveloperVO reject(Long devId, String reason) {
        Developer dev = requireById(devId);
        if (dev.getStatus() != null && dev.getStatus() == 2) {
            throw new BizException("该申请已被拒绝");
        }
        if (reason == null || reason.isBlank()) {
            throw new BizException("请填写拒绝原因");
        }
        if (reason.length() > 200) {
            throw new BizException("拒绝原因过长（最多 200 字）");
        }
        developerMapper.updateReview(devId, 2, reason.trim());
        return toVO(requireById(devId));
    }

    // ==================== 开发者产品（归属强校验） ====================

    /** 我的全部产品（含下架） */
    public List<ProductVO> listMyProducts(Long devId) {
        return productMapper.selectByDeveloperId(devId).stream()
                .map(productService::toPublicVO)
                .toList();
    }

    /** 新建产品（归属当前开发者；创建即上架 status=1，管理员可随时下架违规产品） */
    public ProductVO createProduct(Long devId, Product input) {
        requireApproved(devId);
        input.setDeveloperId(devId);
        if (input.getStatus() == null) {
            input.setStatus(1);
        }
        return productService.create(input);
    }

    /** 更新产品（仅限自己的产品） */
    public ProductVO updateProduct(Long devId, Long id, Product input) {
        requireApproved(devId);
        Product exist = productService.getById(id);
        if (!devId.equals(exist.getDeveloperId())) {
            throw new BizException(403, "只能操作自己名下的产品");
        }
        input.setId(id);
        return productService.update(id, input);
    }

    /** 上架 / 下架（仅限自己的产品） */
    public ProductVO updateProductStatus(Long devId, Long id, Integer status) {
        requireApproved(devId);
        Product exist = productService.getById(id);
        if (!devId.equals(exist.getDeveloperId())) {
            throw new BizException(403, "只能操作自己名下的产品");
        }
        return productService.updateStatus(id, status);
    }

    /** 删除产品（仅限自己的产品；有订单/激活码关联时后端拒绝） */
    public void deleteProduct(Long devId, Long id) {
        requireApproved(devId);
        Product exist = productService.getById(id);
        if (!devId.equals(exist.getDeveloperId())) {
            throw new BizException(403, "只能操作自己名下的产品");
        }
        productService.delete(id);
    }

    // ==================== 内部 ====================

    private Developer requireById(Long devId) {
        Developer dev = developerMapper.selectById(devId);
        if (dev == null) {
            throw new BizException(404, "开发者不存在");
        }
        return dev;
    }

    /** 公开供 Controller 复用：必须是认证已通过的开发者 */
    public void ensureApproved(Long devId) {
        requireApproved(devId);
    }

    private void requireApproved(Long devId) {
        Developer dev = requireById(devId);
        if (dev.getStatus() == null || dev.getStatus() != 1) {
            throw new BizException(403, "开发者认证未通过，无法执行该操作");
        }
    }

    private DeveloperVO toVO(Developer dev) {
        DeveloperVO vo = new DeveloperVO();
        vo.setId(dev.getId());
        vo.setUsername(dev.getUsername());
        vo.setNickname(dev.getNickname());
        vo.setContact(dev.getContact());
        vo.setIntro(dev.getIntro());
        vo.setStatus(dev.getStatus());
        vo.setRejectReason(dev.getRejectReason());
        vo.setReviewedAt(dev.getReviewedAt());
        vo.setCreatedAt(dev.getCreatedAt());
        if (dev.getId() != null) {
            vo.setProductCount(productMapper.countByDeveloperId(dev.getId()));
        }
        return vo;
    }
}
