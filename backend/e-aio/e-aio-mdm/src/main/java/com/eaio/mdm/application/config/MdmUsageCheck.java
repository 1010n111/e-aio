package com.eaio.mdm.application.config;

import javax.sql.DataSource;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class MdmUsageCheck {

    private final JdbcTemplate jdbcTemplate;

    public MdmUsageCheck(ObjectProvider<DataSource> dataSources) {
        DataSource dataSource = dataSources.getIfAvailable();
        this.jdbcTemplate = dataSource == null ? null : new JdbcTemplate(dataSource);
    }

    public boolean typeHasInstances(long typeId) {
        if (tableExists("eaio_mdm.md_instance") && count(
                "select count(*) from eaio_mdm.md_instance where deleted = false and type_id = ?", typeId) > 0) {
            return true;
        }
        return tableExists("eaio_mdm.md_change") && count(
                "select count(*) from eaio_mdm.md_change where type_id = ?", typeId) > 0;
    }

    public boolean attributeHasInstances(long typeId, String attrCode) {
        if (tableExists("eaio_mdm.md_instance") && count(
                "select count(*) from eaio_mdm.md_instance where deleted = false and type_id = ? and attrs ? ?",
                typeId, attrCode) > 0) {
            return true;
        }
        return tableExists("eaio_mdm.md_change") && count(
                "select count(*) from eaio_mdm.md_change where type_id = ? "
                        + "and (before_json ? ? or after_json ? ?)",
                typeId, attrCode, attrCode) > 0;
    }

    public boolean categoryHasInstances(long categoryId) {
        return tableExists("eaio_mdm.md_instance") && count(
                "select count(*) from eaio_mdm.md_instance where deleted = false and category_id = ?",
                categoryId) > 0;
    }

    private boolean tableExists(String table) {
        if (jdbcTemplate == null) {
            return false;
        }
        try {
            String resolved = jdbcTemplate.queryForObject("select to_regclass(?)", String.class, table);
            return resolved != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private long count(String sql, Object... args) {
        try {
            Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
            return value == null ? 0L : value;
        } catch (RuntimeException e) {
            return 0L;
        }
    }
}
