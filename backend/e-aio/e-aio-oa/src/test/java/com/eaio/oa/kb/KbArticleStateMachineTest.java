package com.eaio.oa.kb;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class KbArticleStateMachineTest {

    @Test
    void publishAllowedFromDraftAndArchivedOnly() {
        assertThat(KbArticleStateMachine.canPublish(KbArticleStateMachine.DRAFT)).isTrue();
        assertThat(KbArticleStateMachine.canPublish(KbArticleStateMachine.ARCHIVED)).isTrue();
        assertThat(KbArticleStateMachine.canPublish(KbArticleStateMachine.PUBLISHED)).isFalse();
        assertThat(KbArticleStateMachine.canPublish(null)).isFalse();
    }

    @Test
    void archiveAllowedFromDraftAndPublishedOnly() {
        assertThat(KbArticleStateMachine.canArchive(KbArticleStateMachine.DRAFT)).isTrue();
        assertThat(KbArticleStateMachine.canArchive(KbArticleStateMachine.PUBLISHED)).isTrue();
        assertThat(KbArticleStateMachine.canArchive(KbArticleStateMachine.ARCHIVED)).isFalse();
    }
}
