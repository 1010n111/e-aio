-- P1-7 mdm V1：创建 eaio_mdm Schema。
-- 反向 SQL：DROP SCHEMA IF EXISTS eaio_mdm CASCADE;（仅开发/测试；生产按 ADR-0002 前滚修复）
CREATE SCHEMA IF NOT EXISTS eaio_mdm;
COMMENT ON SCHEMA eaio_mdm IS 'e-aio 主数据管理（mdm）模块 Schema';
