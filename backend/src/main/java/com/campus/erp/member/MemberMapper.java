package com.campus.erp.member;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 成员数据访问接口（Mapper）。
 *
 * 这里只写两样东西：方法签名 + SQL。
 * MyBatis 负责：
 *   1. 生成 PreparedStatement（用 #{} 是占位符，防 SQL 注入）
 *   2. 把结果集的列映射到 Member 的字段
 *   3. 借连接、还连接
 *   4. 把 SQLException 转成 Spring 的异常
 *
 * 注意：SELECT 里不查 password_hash，从源头避免泄露。
 */
@Mapper
public interface MemberMapper {

    @Select("""
            SELECT id,
                   username,
                   display_name,
                   role,
                   created_at
            FROM member
            ORDER BY id
            """)
    List<Member> findAll();

    /** 某个项目里的成员（老师、财务查看各自项目范围时用） */
    @Select("""
            SELECT m.id,
                   m.username,
                   m.display_name,
                   m.role,
                   m.created_at
            FROM member m
            JOIN project_member pm ON pm.member_id = m.id
            WHERE pm.project_id = #{projectId}
            ORDER BY m.id
            """)
    List<Member> findByProjectId(@Param("projectId") Long projectId);

    /** 用户名是否已被占用 */
    @Select("SELECT COUNT(*) FROM member WHERE username = #{username}")
    int countByUsername(@Param("username") String username);

    /**
     * 新增成员。
     * 密码以哈希形式传入（由 Service 用 BCrypt 生成），这里不接触明文。
     */
    @Insert("""
            INSERT INTO member (username, display_name, password_hash, role)
            VALUES (#{username}, #{displayName}, #{passwordHash}, #{role})
            """)
    int insert(@Param("username") String username,
               @Param("displayName") String displayName,
               @Param("passwordHash") String passwordHash,
               @Param("role") String role);

    /** 插入后按用户名取回自增 id */
    @Select("SELECT id FROM member WHERE username = #{username}")
    Long findIdByUsername(@Param("username") String username);
}
