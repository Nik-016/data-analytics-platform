package com.datatool.dataservice.service;

import com.datatool.dataservice.domain.DataProcessingJob;
import com.datatool.dataservice.domain.InvalidRecord;
import com.datatool.dataservice.domain.ProcessedRecord;
import com.datatool.dataservice.repository.DataProcessingJobRepository;
import com.datatool.dataservice.repository.InvalidRecordRepository;
import com.datatool.dataservice.repository.ProcessedRecordRepository;
import com.datatool.dataservice.service.CsvProcessingService.InvalidRow;
import com.datatool.dataservice.service.CsvProcessingService.ProcessedRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Persists the processed and invalid rows of a job inside ONE transaction, so a
 * job's records are committed atomically (all-or-nothing). Kept in a separate
 * bean from {@link DataProcessingService} so Spring's transaction proxy actually
 * intercepts the call (self-invocation would bypass it).
 *
 * <p>The job is attached as a lightweight Hibernate proxy reference
 * ({@code getReferenceById}) rather than the detached entity the caller holds,
 * so persisting rows only writes the foreign key without re-fetching the job.
 */
@Service
public class DataRecordPersistenceService {

    private final DataProcessingJobRepository jobRepository;
    private final ProcessedRecordRepository processedRecordRepository;
    private final InvalidRecordRepository invalidRecordRepository;

    public DataRecordPersistenceService(DataProcessingJobRepository jobRepository,
                                        ProcessedRecordRepository processedRecordRepository,
                                        InvalidRecordRepository invalidRecordRepository) {
        this.jobRepository = jobRepository;
        this.processedRecordRepository = processedRecordRepository;
        this.invalidRecordRepository = invalidRecordRepository;
    }

    @Transactional
    public void persist(DataProcessingJob job, List<ProcessedRow> valid, List<InvalidRow> invalid) {
        DataProcessingJob reference = jobRepository.getReferenceById(job.getId());
        if (!valid.isEmpty()) {
            List<ProcessedRecord> records = valid.stream()
                    .map(p -> new ProcessedRecord(reference, p.rowNumber(), p.data()))
                    .toList();
            processedRecordRepository.saveAll(records);
        }
        if (!invalid.isEmpty()) {
            List<InvalidRecord> records = invalid.stream()
                    .map(i -> new InvalidRecord(reference, i.rowNumber(), i.rawData(), i.errors()))
                    .toList();
            invalidRecordRepository.saveAll(records);
        }
    }
}
