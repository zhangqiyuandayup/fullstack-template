package com.campus.erp.admin;

/**
 * 管理员建账号的请求体。
 *
 * 对应前端 POST /api/admin/members 的 JSON：
 *   {"username":"zhangsan","displayName":"张三","password":"abc123",
 *    "role":"MEMBER","projectId":1}
 *
 * 为什么要带 projectId：
 *   新建的账号必须加入某个项目，否则登录后什么都看不到。
 *   所以"建账号"和"加入项目"是同一件事的两半，放在一个事务里。
 */
public class CreateMemberRequest {

    private String username;
    private String displayName;
    private String password;
    private String role;
    private Long projectId;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public Long getProjectId() {
        return projectId;
    }

    public void setProjectId(Long projectId) {
        this.projectId = projectId;
    }
}
