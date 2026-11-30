package com.campus.erp.application;

import com.campus.erp.auth.CurrentUser;
import com.campus.erp.common.BizException;
import com.campus.erp.project.Project;
import com.campus.erp.project.ProjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * 申请单业务层 —— 系统的大脑。
 *
 * 五个操作遵循同一个模子：
 *   ① 查：把要用的数据全部查出来
 *   ② 判：身份 → 角色 → 项目归属 → 状态 → 内容 → 金额
 *   ③ 改：动钱 → 改状态 → 写日志
 *
 * 整个方法包在 @Transactional 里：任何一步失败，三步写入全部回滚。
 *
 * 【D7 关键变化】
 *   操作人不再由前端传 id，而是从登录会话取到的 CurrentUser。
 *   前端无法冒充别人，因为它拿不到别人的会话。
 */
@Service
public class ApplicationService {

    private final ApplicationMapper applicationMapper;
    private final ProjectMapper projectMapper;
    private final OperationLogMapper operationLogMapper;

    public ApplicationService(ApplicationMapper applicationMapper,
                              ProjectMapper projectMapper,
                              OperationLogMapper operationLogMapper) {
        this.applicationMapper = applicationMapper;
        this.projectMapper = projectMapper;
        this.operationLogMapper = operationLogMapper;
    }

    // ============================================================
    // 新建草稿：不占经费，只是先把想法记下来
    // 谁可以：该项目的成员
    // 返回：新申请单的 id
    // ============================================================
    @Transactional
    public Long create(CurrentUser user, Long projectId, String purpose, BigDecimal requestedAmount) {

        Project project = requireProject(projectId);

        // ① 必须是项目成员
        if (projectMapper.countMembership(projectId, user.getId()) == 0) {
            throw new BizException(403, "你不在该项目中，无法发起申请");
        }
        // ② 用途
        if (purpose == null || purpose.trim().isEmpty()) {
            throw new BizException("用途不能为空");
        }
        // ③ 金额
        if (requestedAmount == null || requestedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException("申请金额必须大于 0");
        }
        if (requestedAmount.scale() > 2) {
            throw new BizException("申请金额最多两位小数");
        }

        FundApplication app = new FundApplication();
        app.setProjectId(projectId);
        app.setApplicantId(user.getId());          // ← 申请人只能是本人
        app.setPurpose(purpose.trim());
        app.setRequestedAmount(requestedAmount);
        app.setStatus(ApplicationStatus.DRAFT);

        // 注意：草稿不冻结经费，所以这里完全不碰 project 表
        applicationMapper.insert(app);
        return app.getId();
    }

    // ============================================================
    // 查询可见的申请列表
    // 规则（docs/02）：成员只能看自己的；老师、财务可看所负责项目的全部
    // 且都必须是该项目成员
    // ============================================================
    public java.util.List<FundApplication> listVisible(Long projectId, CurrentUser user) {

        if (projectMapper.countMembership(projectId, user.getId()) == 0) {
            throw new BizException(403, "你不在该项目中，无权查看");
        }

        // 老师与财务需要看全项目才能审批/结算
        if (user.isTeacher() || user.isFinance()) {
            return applicationMapper.findByProjectId(projectId);
        }

        // 成员（含管理员默认）只能看自己的
        return applicationMapper.findByProjectIdAndApplicant(projectId, user.getId());
    }

    // ============================================================
    // 查询单张申请的详情，同样要按角色校验可见性
    // ============================================================
    public FundApplication getDetail(Long applicationId, CurrentUser user) {

        FundApplication app = requireApplication(applicationId);

        if (projectMapper.countMembership(app.getProjectId(), user.getId()) == 0) {
            throw new BizException(403, "你不在该项目中，无权查看");
        }
        // 本人可看自己的
        if (app.getApplicantId().equals(user.getId())) {
            return app;
        }
        // 老师、财务需要看别人的单子才能审批/结算
        if (user.isTeacher() || user.isFinance()) {
            return app;
        }
        throw new BizException(403, "无权查看他人的申请详情");
    }

    // ============================================================
    // 修改草稿：只改用途与申请金额，不动经费
    // 谁可以：申请人本人，且状态必须是草稿
    // ============================================================
    @Transactional
    public void updateDraft(Long applicationId, CurrentUser user,
                            String purpose, java.math.BigDecimal requestedAmount) {

        FundApplication app = requireApplication(applicationId);

        // ① 身份：只能改自己的
        if (!app.getApplicantId().equals(user.getId())) {
            throw new BizException(403, "只能修改自己发起的申请");
        }
        // ② 状态：只有草稿能改（需求第 34 行：提交后不能直接改原金额、用途）
        if (app.getStatus() != ApplicationStatus.DRAFT) {
            throw new BizException("只有草稿可以修改；已提交的申请不能直接改金额或用途");
        }
        // ③ 用途
        if (purpose == null || purpose.trim().isEmpty()) {
            throw new BizException("用途不能为空");
        }
        // ④ 金额
        if (requestedAmount == null || requestedAmount.compareTo(java.math.BigDecimal.ZERO) <= 0) {
            throw new BizException("申请金额必须大于 0");
        }
        if (requestedAmount.scale() > 2) {
            throw new BizException("申请金额最多两位小数");
        }

        int rows = applicationMapper.updateDraft(applicationId, purpose.trim(), requestedAmount);
        if (rows == 0) {
            // 极少见：判断与更新之间状态被别处改了
            throw new BizException("申请状态已变化，请刷新后重试");
        }
    }

    // ============================================================
    // 提交：草稿 → 待审批，冻结经费
    // 谁可以：申请人本人
    // ============================================================
    @Transactional
    public void submit(Long applicationId, CurrentUser user) {

        FundApplication app = requireApplication(applicationId);
        Project project = requireProject(app.getProjectId());

        // ① 身份：只能提交自己的
        if (!app.getApplicantId().equals(user.getId())) {
            throw new BizException(403, "只能提交自己发起的申请");
        }
        // ② 状态
        if (app.getStatus() != ApplicationStatus.DRAFT) {
            throw new BizException("只有草稿可以提交");
        }
        // ③ 用途
        String purpose = app.getPurpose();
        if (purpose == null || purpose.trim().isEmpty()) {
            throw new BizException("用途不能为空");
        }
        // ④ 金额
        BigDecimal amount = app.getRequestedAmount();
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException("申请金额必须大于 0");
        }
        if (amount.scale() > 2) {
            throw new BizException("申请金额最多两位小数");
        }
        // ⑤ 余额
        if (project.getAvailable().compareTo(amount) < 0) {
            throw new BizException("可用经费不足，当前可用 " + project.getAvailable() + " 元");
        }
        // ⑥ 必须存在合法审批人：否则钱冻进去没人能批，会一直卡在冻结里
        if (projectMapper.countAvailableApprovers(project.getId(), app.getApplicantId()) == 0) {
            throw new BizException("该项目没有可用的审批人（需要一位属于本项目、且不是你本人的老师），请联系管理员配置");
        }

        projectMapper.freeze(project.getId(), amount);
        applicationMapper.updateStatus(applicationId, ApplicationStatus.PENDING_L1);
        operationLogMapper.insert(applicationId, user.getId(), "SUBMIT", null);
    }

    // ============================================================
    // 批准：待审批 → 已批准，减额部分立即释放
    // 谁可以：该项目里的老师，且不能审批自己的申请
    // ============================================================
    @Transactional
    public void approve(Long applicationId, CurrentUser user, BigDecimal approvedAmount) {

        FundApplication app = requireApplication(applicationId);
        Project project = requireProject(app.getProjectId());

        requireTeacherOfProject(project.getId(), user);
        requireNotSelf(app, user, "审批");

        if (app.getStatus() != ApplicationStatus.PENDING_L1) {
            throw new BizException("只有待审批的申请可以批准");
        }
        if (approvedAmount == null || approvedAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException("批准金额必须大于 0；不同意请使用拒绝");
        }
        if (approvedAmount.scale() > 2) {
            throw new BizException("批准金额最多两位小数");
        }
        if (approvedAmount.compareTo(app.getRequestedAmount()) > 0) {
            throw new BizException("批准金额不能超过申请金额 " + app.getRequestedAmount() + " 元");
        }

        // 减额差额立即释放：冻结里只保留批准金额
        BigDecimal diff = app.getRequestedAmount().subtract(approvedAmount);
        if (diff.compareTo(BigDecimal.ZERO) > 0) {
            projectMapper.release(project.getId(), diff);
        }

        applicationMapper.approve(applicationId, approvedAmount, ApplicationStatus.APPROVED);
        operationLogMapper.insert(applicationId, user.getId(), "APPROVE", null);
    }

    // ============================================================
    // 拒绝：待审批 → 已拒绝，释放全部冻结
    // 谁可以：该项目里的老师，且不能拒绝自己的申请
    // ============================================================
    @Transactional
    public void reject(Long applicationId, CurrentUser user, String reason) {

        FundApplication app = requireApplication(applicationId);
        Project project = requireProject(app.getProjectId());

        requireTeacherOfProject(project.getId(), user);
        requireNotSelf(app, user, "审批");

        if (app.getStatus() != ApplicationStatus.PENDING_L1) {
            throw new BizException("只有待审批的申请可以拒绝");
        }
        if (reason == null || reason.trim().isEmpty()) {
            throw new BizException("拒绝原因必填");
        }

        projectMapper.release(project.getId(), app.getRequestedAmount());
        applicationMapper.updateStatus(applicationId, ApplicationStatus.REJECTED);
        operationLogMapper.insert(applicationId, user.getId(), "REJECT", reason);
    }

    // ============================================================
    // 取消：待审批 / 已批准 → 已取消
    // 谁可以：申请人本人
    // 释放的是【剩余冻结】：待审批=申请额，已批准=批准额
    // ============================================================
    @Transactional
    public void cancel(Long applicationId, CurrentUser user, String reason) {

        FundApplication app = requireApplication(applicationId);
        Project project = requireProject(app.getProjectId());

        if (!app.getApplicantId().equals(user.getId())) {
            throw new BizException(403, "只能取消自己发起的申请");
        }
        if (reason == null || reason.trim().isEmpty()) {
            throw new BizException("取消原因必填");
        }

        BigDecimal toRelease;
        if (app.getStatus() == ApplicationStatus.PENDING_L1) {
            toRelease = app.getRequestedAmount();
        } else if (app.getStatus() == ApplicationStatus.APPROVED) {
            toRelease = app.getApprovedAmount();
        } else {
            throw new BizException("只有待审批或已批准的申请可以取消");
        }

        projectMapper.release(project.getId(), toRelease);
        applicationMapper.updateStatus(applicationId, ApplicationStatus.CANCELED);
        operationLogMapper.insert(applicationId, user.getId(), "CANCEL", reason);
    }

    // ============================================================
    // 结算：已批准 → 已结算
    // 谁可以：该项目里的财务
    // 金额变化：冻结清零，实际花费进已使用，剩余回可用
    // ============================================================
    @Transactional
    public void settle(Long applicationId, CurrentUser user, BigDecimal actualAmount) {

        FundApplication app = requireApplication(applicationId);
        Project project = requireProject(app.getProjectId());

        if (!user.isFinance()) {
            throw new BizException(403, "只有财务可以结算");
        }
        if (projectMapper.countMembership(project.getId(), user.getId()) == 0) {
            throw new BizException(403, "你不在该项目中，无权结算");
        }

        if (app.getStatus() != ApplicationStatus.APPROVED) {
            throw new BizException("只有已批准的申请可以结算");
        }
        if (actualAmount == null || actualAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException("实际花费不能为负数（可以是 0）");
        }
        if (actualAmount.scale() > 2) {
            throw new BizException("实际花费最多两位小数");
        }
        if (actualAmount.compareTo(app.getApprovedAmount()) > 0) {
            throw new BizException("实际花费不能超过批准金额 " + app.getApprovedAmount() + " 元");
        }

        projectMapper.settle(project.getId(), app.getApprovedAmount(), actualAmount);
        applicationMapper.settle(applicationId, actualAmount, ApplicationStatus.SETTLED);
        operationLogMapper.insert(applicationId, user.getId(), "SETTLE", null);
    }

    // ============================================================
    // 权限辅助
    // ============================================================

    /** 必须是老师，且必须属于该项目 */
    private void requireTeacherOfProject(Long projectId, CurrentUser user) {
        if (!user.isTeacher()) {
            throw new BizException(403, "只有老师可以审批");
        }
        if (projectMapper.countMembership(projectId, user.getId()) == 0) {
            throw new BizException(403, "你不在该项目中，无权审批");
        }
    }

    /** 不能处理自己发起的申请 */
    private void requireNotSelf(FundApplication app, CurrentUser user, String actionName) {
        if (app.getApplicantId().equals(user.getId())) {
            throw new BizException(403, "不能" + actionName + "自己发起的申请");
        }
    }

    // ============================================================
    // 查询辅助：查不到就报错，避免后续空指针
    // ============================================================
    private FundApplication requireApplication(Long applicationId) {
        FundApplication app = applicationMapper.findById(applicationId);
        if (app == null) {
            throw new BizException("申请单不存在：" + applicationId);
        }
        return app;
    }

    private Project requireProject(Long projectId) {
        Project project = projectMapper.findById(projectId);
        if (project == null) {
            throw new BizException("项目不存在：" + projectId);
        }
        return project;
    }
}
