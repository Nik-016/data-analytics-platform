package com.datatool.analyticsconsumer.repository;

import com.datatool.analyticsconsumer.domain.AnalyticsJob;
import com.datatool.shared.enums.AnalyticsJobStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Repository for {@link AnalyticsJob}s. */
@Repository
public interface AnalyticsJobRepository extends JpaRepository<AnalyticsJob, Long> {

    Optional<AnalyticsJob> findByJobId(String jobId);

    List<AnalyticsJob> findByOwnerUsernameOrderByCreatedAtDesc(String ownerUsername);

    /**
     * Duplicate prevention: count in-flight jobs for the same owner / data job /
     * type. The orchestrator rejects a new request while a non-terminal one
     * exists (returns 409 Conflict).
     */
    @Query("SELECT COUNT(j) FROM AnalyticsJob j "
            + "WHERE j.ownerUsername = :owner "
            + "AND j.targetDataJobId = :dataJobId "
            + "AND j.type = :type "
            + "AND j.status IN :active")
    long countActiveDuplicates(@Param("owner") String owner,
                               @Param("dataJobId") String dataJobId,
                               @Param("type") String type,
                               @Param("active") Collection<AnalyticsJobStatus> active);
}
