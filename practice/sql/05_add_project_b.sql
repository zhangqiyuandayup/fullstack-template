-- ============================================================
-- 05 追加第二个项目，用于演示"项目范围"
-- ============================================================
-- 目的：
--   1. 演示成员可以同时属于多个项目（小林、王老师）
--   2. 演示财务不在某个项目时，无法结算该项目的申请（李财务不在项目 2）
--   3. 演示老师只能审批自己负责项目的申请
--
-- 只在第一次执行；重复执行会插入两条同名项目，请先确认 project 表已有几个项目。
--
-- 执行方式（--default-character-set 必须加，否则中文报 1366）：
--   mysql -u root -p --default-character-set=utf8mb4 -e "source practice/sql/05_add_project_b.sql"

USE campus_erp;

-- 1. 新增项目 2
INSERT INTO project (name, total_budget, available, frozen, used)
VALUES ('设备采购项目 B', 2000.00, 2000.00, 0.00, 0.00);

-- 2. 拿到刚插入的项目 id
SET @pid = LAST_INSERT_ID();

-- 3. 配置成员关系：小林(1)、王老师(2) 加入项目 2；李财务(3) 和 admin(4) 不加入
--    这样才能演示：
--      · 王老师能审批项目 2 的申请
--      · 李财务在项目 2 里结算会被拒绝（她不在这个项目）
INSERT INTO project_member (project_id, member_id) VALUES
    (@pid, 1),
    (@pid, 2);

-- 4. 确认结果
SELECT '--- 项目列表 ---' AS info;
SELECT id, name, total_budget, available, frozen, used FROM project ORDER BY id;

SELECT '--- 项目成员关系 ---' AS info;
SELECT pm.project_id, p.name AS project_name, pm.member_id, m.display_name, m.role
FROM project_member pm
JOIN project p ON p.id = pm.project_id
JOIN member m ON m.id = pm.member_id
ORDER BY pm.project_id, pm.member_id;
