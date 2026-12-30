package com.eaio.oa.kb;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class KbCategoryPathsTest {

    @Test
    void rootPathStartsWithSlashId() {
        assertThat(KbCategoryPaths.buildPath(0L, null, 12L)).isEqualTo("/12");
        assertThat(KbCategoryPaths.buildPath(null, null, 12L)).isEqualTo("/12");
    }

    @Test
    void childPathAppendsIdToParentPath() {
        assertThat(KbCategoryPaths.buildPath(12L, "/12", 34L)).isEqualTo("/12/34");
    }

    @Test
    void replacePrefixRefreshesDescendantPath() {
        String refreshed = KbCategoryPaths.replacePrefix("/1/2", "/9", "/1/2/3/4");
        assertThat(refreshed).isEqualTo("/9/3/4");
    }
}
