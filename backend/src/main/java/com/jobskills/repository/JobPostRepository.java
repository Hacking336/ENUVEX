package com.jobskills.repository;

import com.jobskills.model.JobPost;
import com.jobskills.model.enums.JobCategory;
import com.jobskills.model.enums.ModerationStatus;
import com.jobskills.model.enums.Municipality;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface JobPostRepository extends JpaRepository<JobPost, Long>, JpaSpecificationExecutor<JobPost> {
    Optional<JobPost> findById(Long id);
    List<JobPost> findByIsActiveTrue();
    List<JobPost> findByMunicipality(Municipality municipality);
    List<JobPost> findByJobCategory(JobCategory category);
    List<JobPost> findByEmployerId(Long employerId);
    long countByIsActiveTrue();
    long countByMunicipality(Municipality municipality);
    long countByJobCategory(JobCategory category);
    long countByModerationStatus(ModerationStatus moderationStatus);
    Page<JobPost> findByModerationStatus(ModerationStatus moderationStatus, Pageable pageable);
    List<JobPost> findByModerationStatus(ModerationStatus moderationStatus);
    List<JobPost> findByEmployerIdAndModerationStatus(Long employerId, ModerationStatus moderationStatus);
    long countByEmployerId(Long employerId);

    /**
     * Moderation totals in one trip. The dashboard used to ask for each status
     * separately, and every one of those counts is a full round trip.
     */
    @Query("select j.moderationStatus, count(j) from JobPost j group by j.moderationStatus")
    List<Object[]> countGroupedByModerationStatus();

    /** Posts per municipality in one trip, instead of one count per municipality. */
    @Query("select j.municipality, count(j) from JobPost j group by j.municipality")
    List<Object[]> countGroupedByMunicipality();
}