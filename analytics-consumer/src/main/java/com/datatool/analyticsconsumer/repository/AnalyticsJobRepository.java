package com.datatool.analyticsconsumer.repository;

import com.datatool.analyticsconsumer.domain.AnalyticsJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Repository for {@link AnalyticsJob}s. */
@Repository
public interface AnalyticsJobRepository extends JpaRepository<AnalyticsJob, Long> {

    Optional<AnalyticsJob> findByJobId(String jobId);

    List<AnalyticsJob> findByOwnerUsernameOrderByCreatedAtDesc(String ownerUsername);
}
