package com.datatool.dataservice.repository;

import com.datatool.dataservice.domain.DataProcessingJob;
import com.datatool.dataservice.domain.InvalidRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Repository for {@link InvalidRecord}s. */
@Repository
public interface InvalidRecordRepository extends JpaRepository<InvalidRecord, Long> {

    List<InvalidRecord> findByJobOrderByIdAsc(DataProcessingJob job);
}
