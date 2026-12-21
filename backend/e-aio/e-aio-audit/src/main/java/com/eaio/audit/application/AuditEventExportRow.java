package com.eaio.audit.application;

import org.apache.fesod.sheet.annotation.ExcelProperty;

public class AuditEventExportRow {
    @ExcelProperty("发生时间")
    private String occurredAt;
    @ExcelProperty("操作人")
    private String operatorName;
    @ExcelProperty("操作人ID")
    private String operatorId;
    @ExcelProperty("组织ID")
    private String orgId;
    @ExcelProperty("模块")
    private String module;
    @ExcelProperty("动作")
    private String action;
    @ExcelProperty("对象类型")
    private String objectType;
    @ExcelProperty("对象ID")
    private String objectId;
    @ExcelProperty("摘要")
    private String summary;
    @ExcelProperty("结果")
    private String result;
    @ExcelProperty("IP")
    private String ip;
    @ExcelProperty("追踪ID")
    private String traceId;
    @ExcelProperty("链序")
    private String chainSeq;
    @ExcelProperty("行哈希")
    private String rowHash;

    public AuditEventExportRow() {
    }

    public AuditEventExportRow(String occurredAt, String operatorName, String operatorId, String orgId,
            String module, String action, String objectType, String objectId, String summary, String result,
            String ip, String traceId, String chainSeq, String rowHash) {
        this.occurredAt = occurredAt;
        this.operatorName = operatorName;
        this.operatorId = operatorId;
        this.orgId = orgId;
        this.module = module;
        this.action = action;
        this.objectType = objectType;
        this.objectId = objectId;
        this.summary = summary;
        this.result = result;
        this.ip = ip;
        this.traceId = traceId;
        this.chainSeq = chainSeq;
        this.rowHash = rowHash;
    }

    public String getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(String occurredAt) {
        this.occurredAt = occurredAt;
    }

    public String getOperatorName() {
        return operatorName;
    }

    public void setOperatorName(String operatorName) {
        this.operatorName = operatorName;
    }

    public String getOperatorId() {
        return operatorId;
    }

    public void setOperatorId(String operatorId) {
        this.operatorId = operatorId;
    }

    public String getOrgId() {
        return orgId;
    }

    public void setOrgId(String orgId) {
        this.orgId = orgId;
    }

    public String getModule() {
        return module;
    }

    public void setModule(String module) {
        this.module = module;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getObjectType() {
        return objectType;
    }

    public void setObjectType(String objectType) {
        this.objectType = objectType;
    }

    public String getObjectId() {
        return objectId;
    }

    public void setObjectId(String objectId) {
        this.objectId = objectId;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public String getIp() {
        return ip;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public String getChainSeq() {
        return chainSeq;
    }

    public void setChainSeq(String chainSeq) {
        this.chainSeq = chainSeq;
    }

    public String getRowHash() {
        return rowHash;
    }

    public void setRowHash(String rowHash) {
        this.rowHash = rowHash;
    }
}
