package com.eaio.oa.kb;

public final class KbCategoryPaths {

    private KbCategoryPaths() {
    }

    public static String buildPath(Long parentId, String parentPath, long id) {
        if (parentId == null || parentId == 0L) {
            return "/" + id;
        }
        return parentPath + "/" + id;
    }

    public static String replacePrefix(String oldPath, String newPath, String childPath) {
        return newPath + childPath.substring(oldPath.length());
    }
}
