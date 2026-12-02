package com.datatool.dataservice.repository;

import com.datatool.dataservice.domain.DataProcessingJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Repository for {@link DataProcessingJob}s. */
@Repository
public interface DataProcessingJobRepository extends JpaRepository<DataProcessingJob, Long> {

    Optional<DataProcessingJob> findByJobId(String jobId);

    List<DataProcessingJob> findByOwnerUsernameOrderByCreatedAtDesc(String ownerUsername);
}
