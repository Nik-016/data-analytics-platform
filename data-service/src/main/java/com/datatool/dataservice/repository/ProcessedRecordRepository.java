package com.datatool.dataservice.repository;

import com.datatool.dataservice.domain.DataProcessingJob;
import com.datatool.dataservice.domain.ProcessedRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Repository for {@link ProcessedRecord}s. */
@Repository
public interface ProcessedRecordRepository extends JpaRepository<ProcessedRecord, Long> {

    List<ProcessedRecord> findByJobOrderByIdAsc(DataProcessingJob job);

    /** First N stored records, for the job-detail sample preview. */
    List<ProcessedRecord> findTop20ByJobOrderByIdAsc(DataProcessingJob job);
}
