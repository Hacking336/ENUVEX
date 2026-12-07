package com.jobskills.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {
    @NotBlank(message = "Email is required")
    @Email(message = "Enter a valid email address")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 6, max = 100, message = "Password must be between 6 and 100 characters")
    private String password;

    private String userType; // "JOB_SEEKER" or "EMPLOYER"

    // Job Seeker fields
    private String fullName;
    private String contactNumber;
    private String municipality;
    private String barangay;
    private String educationLevel;
    private String courseField;
    private String skills;
    private String workExperience;
    private String certifications;
    private String employmentTypePreference;
    private String preferredWorkSchedule;
    private String availability;
    private Double expectedSalaryMin;
    private Double expectedSalaryMax;
    private String profilePhoto;

    // Employer fields
    @Size(max = 255)
    private String businessName;
    private String employerName;
    private String businessType;
    private String businessAddress;
    private String businessDescription;
}