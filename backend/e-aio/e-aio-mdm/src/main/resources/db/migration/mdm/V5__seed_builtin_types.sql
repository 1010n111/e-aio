-- P1-7 mdm V5：内置 5 个主数据类型、14 个属性、3 条编码规则种子（ON CONFLICT DO NOTHING）。
-- 反向 SQL：DELETE FROM eaio_mdm.md_code_rule WHERE id IN (2001,2002,2003); DELETE FROM eaio_mdm.md_attribute WHERE id BETWEEN 1001 AND 1043; DELETE FROM eaio_mdm.md_type WHERE id BETWEEN 1 AND 5;（仅开发/测试；生产按 ADR-0002 前滚修复）
INSERT INTO eaio_mdm.md_type
    (id, code, name, description, maintain_scope, approval_required, dedup_enabled, dedup_keys, code_rule_enabled, status, created_by)
VALUES
    (1, 'material', '物料', '物料主数据（内置示例类型）', 'ORG_AND_SUB', TRUE, TRUE, '["spec","unit"]'::jsonb, TRUE, 'ENABLED', 0),
    (2, 'customer', '客户', '客户主数据', 'ORG', TRUE, TRUE, '["tax_no"]'::jsonb, TRUE, 'ENABLED', 0),
    (3, 'supplier', '供应商', '供应商主数据', 'ORG', TRUE, TRUE, '["tax_no"]'::jsonb, TRUE, 'ENABLED', 0),
    (4, 'account_subject', '会计科目', '会计科目主数据（集团统一维护）', 'GLOBAL', FALSE, FALSE, '[]'::jsonb, FALSE, 'ENABLED', 0),
    (5, 'bank_account', '银行账户', '银行账户主数据', 'ORG', TRUE, FALSE, '[]'::jsonb, FALSE, 'ENABLED', 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO eaio_mdm.md_attribute
    (id, type_id, type_code, attr_code, name, data_type, required, unique_flag, editable, validation, sensitive, indexed, sort_order, status, created_by)
VALUES
    (1001, 1, 'material', 'spec', '规格', 'STRING', TRUE, FALSE, TRUE, '{}'::jsonb, FALSE, TRUE, 10, 'ENABLED', 0),
    (1002, 1, 'material', 'unit', '单位', 'STRING', TRUE, FALSE, TRUE, '{}'::jsonb, FALSE, TRUE, 20, 'ENABLED', 0),
    (1003, 1, 'material', 'barcode', '条码', 'STRING', FALSE, TRUE, TRUE, '{}'::jsonb, FALSE, TRUE, 30, 'ENABLED', 0),
    (1004, 1, 'material', 'brand', '品牌', 'STRING', FALSE, FALSE, TRUE, '{}'::jsonb, FALSE, FALSE, 40, 'ENABLED', 0),
    (1011, 2, 'customer', 'tax_no', '税号', 'STRING', FALSE, TRUE, TRUE, '{}'::jsonb, FALSE, TRUE, 10, 'ENABLED', 0),
    (1012, 2, 'customer', 'contact', '联系人', 'STRING', FALSE, FALSE, TRUE, '{}'::jsonb, FALSE, FALSE, 20, 'ENABLED', 0),
    (1013, 2, 'customer', 'phone', '电话', 'STRING', FALSE, FALSE, TRUE, '{}'::jsonb, TRUE, FALSE, 30, 'ENABLED', 0),
    (1021, 3, 'supplier', 'tax_no', '税号', 'STRING', FALSE, TRUE, TRUE, '{}'::jsonb, FALSE, TRUE, 10, 'ENABLED', 0),
    (1022, 3, 'supplier', 'contact', '联系人', 'STRING', FALSE, FALSE, TRUE, '{}'::jsonb, FALSE, FALSE, 20, 'ENABLED', 0),
    (1031, 4, 'account_subject', 'subject_type', '科目类型', 'ENUM', TRUE, FALSE, TRUE,
     '{"enumValues":["ASSET","LIABILITY","EQUITY","COST","PROFIT_LOSS"]}'::jsonb, FALSE, TRUE, 10, 'ENABLED', 0),
    (1032, 4, 'account_subject', 'direction', '余额方向', 'ENUM', TRUE, FALSE, TRUE,
     '{"enumValues":["DEBIT","CREDIT"]}'::jsonb, FALSE, TRUE, 20, 'ENABLED', 0),
    (1041, 5, 'bank_account', 'bank_name', '开户行', 'STRING', TRUE, FALSE, TRUE, '{}'::jsonb, FALSE, FALSE, 10, 'ENABLED', 0),
    (1042, 5, 'bank_account', 'account_no', '账号', 'STRING', TRUE, FALSE, TRUE, '{}'::jsonb, TRUE, FALSE, 20, 'ENABLED', 0),
    (1043, 5, 'bank_account', 'currency', '币种', 'STRING', TRUE, FALSE, TRUE, '{}'::jsonb, FALSE, FALSE, 30, 'ENABLED', 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO eaio_mdm.md_code_rule
    (id, type_id, type_code, pattern, prefix, date_format, seq_length, seq_start, seq_step, allow_manual, status, created_by)
VALUES
    (2001, 1, 'material', '{PREFIX}{YYYYMM}{SEQ:4}', 'MAT', 'YYYYMM', 4, 1, 1, TRUE, 'ENABLED', 0),
    (2002, 2, 'customer', '{PREFIX}{YYYYMM}{SEQ:4}', 'CUS', 'YYYYMM', 4, 1, 1, TRUE, 'ENABLED', 0),
    (2003, 3, 'supplier', '{PREFIX}{YYYYMM}{SEQ:4}', 'SUP', 'YYYYMM', 4, 1, 1, TRUE, 'ENABLED', 0)
ON CONFLICT (id) DO NOTHING;
