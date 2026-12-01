package com.jobskills;

import com.jobskills.dto.JobPostRequest;
import com.jobskills.model.AuditLog;
import com.jobskills.model.EmployerProfile;
import com.jobskills.model.JobPost;
import com.jobskills.model.User;
import com.jobskills.model.enums.JobCategory;
import com.jobskills.model.enums.ModerationStatus;
import com.jobskills.model.enums.Municipality;
import com.jobskills.model.enums.UserType;
import com.jobskills.model.enums.VerificationStatus;
import com.jobskills.repository.ApplicationStatusHistoryRepository;
import com.jobskills.repository.AuditLogRepository;
import com.jobskills.repository.EmployerProfileRepository;
import com.jobskills.repository.JobApplicationRepository;
import com.jobskills.repository.JobPostRepository;
import com.jobskills.repository.JobSeekerProfileRepository;
import com.jobskills.repository.SavedJobRepository;
import com.jobskills.repository.UserRepository;
import com.jobskills.service.GeoService;
import com.jobskills.service.JobService;
import com.jobskills.service.MatchingEngine;
import com.jobskills.service.NotificationService;
import com.jobskills.service.SuspiciousListingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Automatic approval of postings that need no human judgement, with every
 * repository mocked so no database is needed.
 *
 * <p>The rule is narrow on purpose: a posting is published without review only
 * when the employer is already verified and no moderation rule flagged it.
 */
class JobAutoApprovalTest {

    private JobPostRepository jobPosts;
    private EmployerProfileRepository employers;
    private JobSeekerProfileRepository seekers;
    private NotificationService notifications;
    private SuspiciousListingService suspicious;
    private GeoService geo;
    private AuditLogRepository auditLogs;
    private UserRepository users;
    private JobService service;

    private EmployerProfile employer;

    @BeforeEach
    void setUp() {
        jobPosts = Mockito.mock(JobPostRepository.class);
        employers = Mockito.mock(EmployerProfileRepository.class);
        seekers = Mockito.mock(JobSeekerProfileRepository.class);
        notifications = Mockito.mock(NotificationService.class);
        suspicious = Mockito.mock(SuspiciousListingService.class);
        geo = Mockito.mock(GeoService.class);
        auditLogs = Mockito.mock(AuditLogRepository.class);
        users = Mockito.mock(UserRepository.class);

        service = new JobService(
            jobPosts,
            employers,
            seekers,
            Mockito.mock(JobApplicationRepository.class),
            Mockito.mock(SavedJobRepository.class),
            Mockito.mock(MatchingEngine.class),
            geo,
            Mockito.mock(ApplicationStatusHistoryRepository.class),
            notifications,
            suspicious,
            auditLogs,
            users);

        User admin = new User();
        admin.setId(1L);
        admin.setUserType(UserType.ADMIN);
        when(users.findFirstByUserType(UserType.ADMIN)).thenReturn(Optional.of(admin));

        User employerAccount = new User();
        employerAccount.setId(2L);
        employerAccount.setUserType(UserType.EMPLOYER);

        employer = new EmployerProfile();
        employer.setId(7L);
        employer.setBusinessName("Cebu Trading Corp");
        employer.setContactNumber("09171234567");
        employer.setUser(employerAccount);
        employer.setVerificationStatus(VerificationStatus.VERIFIED);

        when(geo.validate(any(), any(), any(), any(), any(), any()))
            .thenReturn(new GeoService.ResolvedLocation(null, null, null));

        when(employers.findById(7L)).thenReturn(Optional.of(employer));
        when(jobPosts.save(any(JobPost.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(suspicious.evaluate(any(JobPost.class))).thenReturn(List.of());
        when(suspicious.hasOpenFlags(any(JobPost.class))).thenReturn(false);
        when(seekers.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        when(notifications.notify(any(User.class), anyString(), anyString(), anyString(),
            anyString(), anyString(), anyLong(), anyString())).thenReturn(true);
    }

    private JobPostRequest request() {
        JobPostRequest request = new JobPostRequest();
        request.setJobTitle("Accounting Staff");
        request.setJobCategory(JobCategory.ACCOUNTING_FINANCE);
        request.setJobDescription("Prepare monthly financial statements and support the annual audit.");
        request.setResponsibilities("Reconcile the daily cash count and file the monthly returns.");
        request.setMunicipality(Municipality.DAET);
        request.setActive(true);
        return request;
    }

    private void setAutoApprove(boolean enabled) {
        ReflectionTestUtils.setField(service, "autoApproveCleanPosts", enabled);
    }

    @Test
    @DisplayName("a clean posting from a verified employer is approved on submission")
    void cleanPostingIsApproved() {
        setAutoApprove(true);

        JobPost created = service.createJob(7L, request());

        assertThat(created.getModerationStatus()).isEqualTo(ModerationStatus.APPROVED);
        ArgumentCaptor<AuditLog> audit = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogs).save(audit.capture());
        assertThat(audit.getValue().getActionType()).isEqualTo("JOB_POST_AUTO_APPROVED");
        assertThat(audit.getValue().getPreviousState()).isEqualTo(ModerationStatus.PENDING_REVIEW.name());
        assertThat(audit.getValue().getNewState()).isEqualTo(ModerationStatus.APPROVED.name());
        assertThat(audit.getValue().getReason()).contains("Approved automatically");
    }

    @Test
    @DisplayName("a posting with an open moderation flag still waits for a person")
    void flaggedPostingStaysPending() {
        setAutoApprove(true);
        when(suspicious.hasOpenFlags(any(JobPost.class))).thenReturn(true);

        JobPost created = service.createJob(7L, request());

        assertThat(created.getModerationStatus()).isEqualTo(ModerationStatus.PENDING_REVIEW);
        verify(auditLogs, never()).save(any(AuditLog.class));
    }

    @Test
    @DisplayName("a posting from an unverified employer still waits for a person")
    void unverifiedEmployerStaysPending() {
        setAutoApprove(true);
        employer.setVerificationStatus(VerificationStatus.PENDING);

        JobPost created = service.createJob(7L, request());

        assertThat(created.getModerationStatus()).isEqualTo(ModerationStatus.PENDING_REVIEW);
        verify(auditLogs, never()).save(any(AuditLog.class));
    }

    @Test
    @DisplayName("automatic approval can be switched off and then nothing publishes itself")
    void disabledAutoApprovalKeepsManualReview() {
        setAutoApprove(false);

        JobPost created = service.createJob(7L, request());

        assertThat(created.getModerationStatus()).isEqualTo(ModerationStatus.PENDING_REVIEW);
        verify(auditLogs, never()).save(any(AuditLog.class));
    }

    @Test
    @DisplayName("an already approved posting is not approved twice")
    void approvedPostingIsNotRebuilt() {
        setAutoApprove(true);
        JobPost approved = new JobPost();
        approved.setId(20L);
        approved.setEmployer(employer);
        approved.setModerationStatus(ModerationStatus.APPROVED);

        assertThat(service.autoApproveIfClean(approved)).isFalse();
        verify(auditLogs, never()).save(any(AuditLog.class));
    }
}
