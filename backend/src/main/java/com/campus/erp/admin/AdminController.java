package com.campus.erp.admin;

import com.campus.erp.auth.CurrentUser;
import com.campus.erp.common.Result;
import com.campus.erp.common.SessionUtils;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员接口。
 *
 * POST /api/admin/members   建账号并加入项目（仅 ADMIN）
 *
 * 注意：这里没有任何"查看申请、审批、结算"的接口。
 * 按 docs/02 第 47 行「管理员……不自动拥有业务查看、审批或结算权限」，
 * 管理员即使调那些接口，也会被 Service 里的角色校验拦下（403）。
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @PostMapping("/members")
    public Result<Long> createMember(@RequestBody CreateMemberRequest request, HttpSession session) {
        CurrentUser user = SessionUtils.requireUser(session);
        return Result.ok(adminService.createMember(user, request));
    }
}
