package com.eaio.oa.kb;

public final class KbArticleStateMachine {

    public static final String DRAFT = "DRAFT";
    public static final String PUBLISHED = "PUBLISHED";
    public static final String ARCHIVED = "ARCHIVED";

    private KbArticleStateMachine() {
    }

    public static boolean canPublish(String from) {
        return DRAFT.equals(from) || ARCHIVED.equals(from);
    }

    public static boolean canArchive(String from) {
        return DRAFT.equals(from) || PUBLISHED.equals(from);
    }
}
