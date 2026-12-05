package com.datatool.dataservice.repository;

import com.datatool.dataservice.domain.DataProcessingJob;
import com.datatool.dataservice.domain.GeneratedReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Repository for {@link GeneratedReport}s. */
@Repository
public interface GeneratedReportRepository extends JpaRepository<GeneratedReport, Long> {

    List<GeneratedReport> findByJobOrderByIdDesc(DataProcessingJob job);

    Optional<GeneratedReport> findByIdAndJob(Long id, DataProcessingJob job);
}
