package com.demo.data.repository;

import com.demo.data.entity.DataRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** DataRecord repository. findByJobId gives us all rows for one upload. */
public interface DataRecordRepository extends JpaRepository<DataRecord, Long> {

    List<DataRecord> findByJobId(Long jobId);
}
