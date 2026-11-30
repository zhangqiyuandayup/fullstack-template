package com.campus.erp.admin;

import com.campus.erp.auth.CurrentUser;
import com.campus.erp.common.BizException;
import com.campus.erp.member.MemberMapper;
import com.campus.erp.project.Project;
import com.campus.erp.project.ProjectMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * 管理员基础配置。
 *
 * 目前只做一件事：建账号 + 把它加入项目。
 *
 * 为什么不做"建项目"：
 *   docs/02 第 69 行写明「总预算由初始数据给定，基础版本不做预算调整」，
 *   项目是预先存在的，不需要在系统里新建。
 *
 * 为什么"建账号"和"加入项目"必须一起做：
 *   新账号如果不属于任何项目，登录后所有业务接口都会返回 403（他不在项目里），
 *   等于建了一个用不了的账号。所以两件事放在一个事务里。
 */
@Service
public class AdminService {

    /** 允许的角色，与数据库 member.role 的 CHECK 约束保持一致 */
    private static final Set<String> ALLOWED_ROLES =
            Set.of("MEMBER", "TEACHER", "FINANCE", "ADMIN");

    /** 用户名规则：字母开头，3~20 位字母数字下划线 */
    private static final String USERNAME_PATTERN = "^[a-zA-Z][a-zA-Z0-9_]{2,19}$";

    private final MemberMapper memberMapper;
    private final ProjectMapper projectMapper;
    private final PasswordEncoder passwordEncoder;

    public AdminService(MemberMapper memberMapper,
                        ProjectMapper projectMapper,
                        PasswordEncoder passwordEncoder) {
        this.memberMapper = memberMapper;
        this.projectMapper = projectMapper;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 建账号并加入项目。
     *
     * @return 新成员的 id
     */
    @Transactional
    public Long createMember(CurrentUser operator, CreateMemberRequest request) {

        // ① 权限：只有管理员能建号
        if (!"ADMIN".equals(operator.getRole())) {
            throw new BizException(403, "只有管理员可以创建账号");
        }

        // ② 用户名
        String username = request.getUsername() == null ? "" : request.getUsername().trim();
        if (username.isEmpty()) {
            throw new BizException("用户名不能为空");
        }
        if (!username.matches(USERNAME_PATTERN)) {
            throw new BizException("用户名需以字母开头，3~20 位字母、数字或下划线");
        }
        if (memberMapper.countByUsername(username) > 0) {
            throw new BizException("用户名已被占用，请换一个");
        }

        // ③ 姓名
        String displayName = request.getDisplayName() == null ? "" : request.getDisplayName().trim();
        if (displayName.isEmpty()) {
            throw new BizException("姓名不能为空");
        }

        // ④ 密码
        String password = request.getPassword();
        if (password == null || password.length() < 6) {
            throw new BizException("密码至少 6 位");
        }

        // ⑤ 角色
        String role = request.getRole();
        if (role == null || !ALLOWED_ROLES.contains(role)) {
            throw new BizException("角色必须是 MEMBER、TEACHER、FINANCE 或 ADMIN");
        }

        // ⑥ 项目必须存在
        if (request.getProjectId() == null) {
            throw new BizException("请选择要加入的项目");
        }
        Project project = projectMapper.findById(request.getProjectId());
        if (project == null) {
            throw new BizException("项目不存在：" + request.getProjectId());
        }

        // ⑦ 密码转哈希后入库（数据库里永远不存明文）
        String passwordHash = passwordEncoder.encode(password);
        memberMapper.insert(username, displayName, passwordHash, role);
        Long newMemberId = memberMapper.findIdByUsername(username);

        // ⑧ 加入项目
        projectMapper.addMember(request.getProjectId(), newMemberId);

        return newMemberId;
    }
}
