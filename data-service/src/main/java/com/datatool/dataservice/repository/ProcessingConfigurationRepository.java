package com.datatool.dataservice.repository;

import com.datatool.dataservice.domain.ProcessingConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Repository for saved {@link ProcessingConfiguration}s. */
@Repository
public interface ProcessingConfigurationRepository extends JpaRepository<ProcessingConfiguration, Long> {

    List<ProcessingConfiguration> findByOwnerUsernameOrderByNameAsc(String ownerUsername);

    boolean existsByNameAndOwnerUsername(String name, String ownerUsername);
}
