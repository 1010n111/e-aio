package com.eaio.platform.api;

import java.util.stream.Stream;

public interface ExcelExportHandler {

    String bizType();

    Class<?> rowType();

    Stream<?> rows(ExportContext context);

    default String fileName() {
        return bizType() + ".xlsx";
    }
}
