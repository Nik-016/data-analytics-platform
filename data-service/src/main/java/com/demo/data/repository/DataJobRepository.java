package com.demo.data.repository;

import com.demo.data.entity.DataJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * DataJob repository. Method names derive the SQL automatically:
 *   findByUploadedByOrderByIdDesc(user) -> SELECT ... WHERE uploaded_by=? ORDER BY id DESC
 */
public interface DataJobRepository extends JpaRepository<DataJob, Long> {

    List<DataJob> findByUploadedByOrderByIdDesc(String uploadedBy);
}
