package com.campus.erp.application;

import java.math.BigDecimal;

/**
 * 修改草稿的请求体。
 *
 * 对应前端 PUT /api/applications/{id} 的 JSON：
 *   {"purpose":"买硬盘（改）","requestedAmount":150.00}
 *
 * 注意两点：
 *   1. 没有 projectId —— 草稿的所属项目不允许改
 *   2. 没有 applicantId —— 申请人更不能改
 *
 * 需求文档第 34 行：「提交后不能直接改原金额、用途、项目或申请人」，
 * 反过来说，草稿阶段这三样里只有用途和金额可以改。
 */
public class UpdateDraftRequest {

    private String purpose;
    private BigDecimal requestedAmount;

    public String getPurpose() {
        return purpose;
    }

    public void setPurpose(String purpose) {
        this.purpose = purpose;
    }

    public BigDecimal getRequestedAmount() {
        return requestedAmount;
    }

    public void setRequestedAmount(BigDecimal requestedAmount) {
        this.requestedAmount = requestedAmount;
    }
}
