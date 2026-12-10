package com.datatool.analyticsconsumer.service;

import com.datatool.analyticsconsumer.dto.AnalyticsJobResponse;
import com.datatool.analyticsconsumer.dto.CreateAnalyticsJobRequest;
import com.datatool.analyticsconsumer.repository.AnalyticsJobRepository;
import com.datatool.shared.exception.BadRequestException;
import com.datatool.shared.exception.ConflictException;
import com.datatool.shared.storage.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link AnalyticsJobService}: duplicate prevention, unknown-type
 * rejection, and that a valid create persists a QUEUED job + dispatches it.
 */
@ExtendWith(MockitoExtension.class)
class AnalyticsJobServiceTest {

    @Mock AnalyticsJobRepository repository;
    @Mock AnalyticsOrchestrator orchestrator;
    @Mock StorageService storageService;

    private AnalyticsJobService service;

    @BeforeEach
    void setUp() {
        service = new AnalyticsJobService(repository, orchestrator, storageService);
    }

    @Test
    void duplicateActiveJobIsRejectedAndNotDispatched() {
        when(repository.countActiveDuplicates(anyString(), anyString(), anyString(), any())).thenReturn(1L);

        assertThatThrownBy(() -> service.create(
                new CreateAnalyticsJobRequest("dj-1", "GENERATE_REPORT"), "alice", "Bearer x"))
                .isInstanceOf(ConflictException.class);

        verify(orchestrator, never()).execute(anyString(), anyString());
    }

    @Test
    void unknownTypeIsRejectedBeforeAnyPersistence() {
        assertThatThrownBy(() -> service.create(
                new CreateAnalyticsJobRequest("dj-1", "BOGUS"), "alice", "Bearer x"))
                .isInstanceOf(BadRequestException.class);
        verify(repository, never()).save(any());
        verify(orchestrator, never()).execute(anyString(), anyString());
    }

    @Test
    void createPersistsQueuedJobAndDispatches() {
        when(repository.countActiveDuplicates(anyString(), anyString(), anyString(), any())).thenReturn(0L);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AnalyticsJobResponse res = service.create(
                new CreateAnalyticsJobRequest("dj-1", null), "alice", "Bearer x");

        assertThat(res.status()).isEqualTo("QUEUED");
        assertThat(res.type()).isEqualTo("GENERATE_REPORT");
        assertThat(res.platform()).isNull();
        verify(orchestrator).execute(anyString(), eq("Bearer x"));
    }
}
