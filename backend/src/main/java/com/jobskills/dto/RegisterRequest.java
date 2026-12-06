package com.jobskills.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * The registration payload, and the update payload the profile screens reuse.
 *
 * <p>The lengths below are the PostgreSQL column sizes from the Flyway
 * migrations, not invented limits: {@code users.email} and the name columns are
 * VARCHAR(255), {@code contact_number} is VARCHAR(20), the short labels are
 * VARCHAR(50-100) and the descriptions are TEXT. Without them an over-long value
 * reached the column, failed its constraint and was reported as a
 * duplicate-sounding conflict instead of a field error the user can fix.
 *
 * <p>Fields marked required on the registration forms are also required by
 * {@code UserService.register} (which answers 400 with the field name). The
 * profile update path stays partial on purpose: it only writes what it is given.
 */
@Data
public class RegisterRequest {

    @NotBlank(message = "Email is required")
    @Email(message = "Enter a valid email address")
    @Size(max = 254, message = "Email must be 254 characters or fewer")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 6, max = 100, message = "Password must be between 6 and 100 characters")
    private String password;

    @Size(max = 20)
    private String userType; // "JOB_SEEKER" or "EMPLOYER"

    // Job Seeker fields
    @Size(max = 255)
    private String fullName;
    @Size(max = 20)
    private String contactNumber;
    @Size(max = 50)
    private String municipality;
    @Size(max = 100)
    private String barangay;
    @Size(max = 100)
    private String educationLevel;
    @Size(max = 100)
    private String courseField;
    @Size(max = 2000)
    private String skills;
    @Size(max = 2000)
    private String workExperience;
    @Size(max = 2000)
    private String certifications;
    @Size(max = 50)
    private String employmentTypePreference;
    @Size(max = 50)
    private String preferredWorkSchedule;
    @Size(max = 50)
    private String availability;
    @DecimalMax(value = "99999999.99", message = "Salary must be 99,999,999.99 or less")
    private Double expectedSalaryMin;
    @DecimalMax(value = "99999999.99", message = "Salary must be 99,999,999.99 or less")
    private Double expectedSalaryMax;
    @Size(max = 255)
    private String profilePhoto;

    // Employer fields
    @Size(max = 255)
    private String businessName;
    @Size(max = 255)
    private String employerName;
    @Size(max = 100)
    private String businessType;
    @Size(max = 2000)
    private String businessAddress;
    @Size(max = 2000)
    private String businessDescription;
}
