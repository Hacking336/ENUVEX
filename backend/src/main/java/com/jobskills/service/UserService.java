package com.jobskills.service;

import com.jobskills.dto.AuthResponse;
import com.jobskills.dto.RegisterRequest;
import com.jobskills.exception.DuplicateEmailException;
import com.jobskills.model.*;
import com.jobskills.model.enums.*;
import com.jobskills.repository.*;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final JobSeekerProfileRepository seekerRepository;
    private final EmployerProfileRepository employerRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UploadedFileRepository uploadedFileRepository;
    private final NotificationService notificationService;

    /**
     * Secret that unlocks the name-only administrator sign-in ("admin" /
     * "admin++"). Empty means the shortcut is disabled and administrators sign
     * in with their email and password like every other account. It must never
     * have a built-in default: a default in the repository is a public key to
     * the highest privilege account.
     */
    @org.springframework.beans.factory.annotation.Value("${jsm.admin.access-code:}")
    private String adminAccessCode;

    /** Labels the registration forms send, mapped to the business type enum. */
    private static final Map<String, BusinessType> BUSINESS_TYPE_LABELS = Map.ofEntries(
        Map.entry("retail/store", BusinessType.RETAIL_STORE),
        Map.entry("restaurant/food service", BusinessType.RESTAURANT_FOOD_SERVICE),
        Map.entry("hospitality/tourism", BusinessType.HOSPITALITY),
        Map.entry("office/administrative", BusinessType.OFFICE_ADMINISTRATION),
        Map.entry("healthcare/medical", BusinessType.HEALTHCARE),
        Map.entry("education/training", BusinessType.EDUCATION),
        Map.entry("construction/engineering", BusinessType.CONSTRUCTION),
        Map.entry("agriculture/farming", BusinessType.AGRICULTURE),
        Map.entry("fisheries/aquaculture", BusinessType.FISHERIES),
        Map.entry("manufacturing/production", BusinessType.MANUFACTURING),
        Map.entry("logistics/transportation", BusinessType.LOGISTICS_DELIVERY),
        Map.entry("automotive/repair", BusinessType.AUTOMOTIVE),
        Map.entry("security/services", BusinessType.SECURITY),
        Map.entry("it/technology", BusinessType.IT_TECHNOLOGY),
        Map.entry("sales/marketing", BusinessType.OTHER),
        Map.entry("other", BusinessType.OTHER)
    );

    @Transactional
    public AuthResponse register(RegisterRequest request, MultipartFile profilePhoto, MultipartFile logo) {
        String email = normalizeEmail(request.getEmail());
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateEmailException();
        }

        UserType userType = parseUserType(request.getUserType());

        User user = User.builder()
            .email(email)
            .passwordHash(passwordEncoder.encode(request.getPassword()))
            .userType(userType)
            .build();
        user = saveNewUser(user);

        if (userType == UserType.JOB_SEEKER) {
            // The fields registration marks with an asterisk are required here too,
            // so an API client that skips the browser cannot store a profile the
            // forms present as mandatory (contact, location, skills, preferences).
            JobSeekerProfile profile = JobSeekerProfile.builder()
                .user(user)
                .fullName(requireText(request.getFullName(), "fullName"))
                .contactNumber(requireText(request.getContactNumber(), "contactNumber"))
                .municipality(parseMunicipality(request.getMunicipality(), true))
                .barangay(requireText(request.getBarangay(), "barangay"))
                .educationLevel(requireEducationLevel(request.getEducationLevel()))
                .courseField(request.getCourseField())
                .skills(requireText(request.getSkills(), "skills"))
                .workExperience(requireText(request.getWorkExperience(), "workExperience"))
                .certifications(request.getCertifications())
                .employmentTypePreference(requireEmploymentType(request.getEmploymentTypePreference()))
                .preferredWorkSchedule(requireWorkSchedule(request.getPreferredWorkSchedule()))
                .availability(requireAvailability(request.getAvailability()))
                .expectedSalaryMin(requireAmount(request.getExpectedSalaryMin(), "expectedSalaryMin"))
                .expectedSalaryMax(toAmount(request.getExpectedSalaryMax()))
                .build();

            if (profilePhoto != null && !profilePhoto.isEmpty()) {
                profile.setProfilePhoto(saveFile(profilePhoto));
            }

            seekerRepository.save(profile);
            return new AuthResponse(
                jwtService.generateToken(user),
                jwtService.generateRefreshToken(user),
                "JOB_SEEKER",
                profile.getFullName(),
                false,
                user.getId()
            );
        }

        // Same rule as the seeker branch: what the form marks required is required.
        EmployerProfile profile = EmployerProfile.builder()
            .user(user)
            .businessName(requireText(request.getBusinessName(), "businessName"))
            .employerName(requireText(request.getEmployerName(), "employerName"))
            .contactNumber(requireText(request.getContactNumber(), "contactNumber"))
            .businessType(parseBusinessType(request.getBusinessType()))
            .municipality(parseMunicipality(request.getMunicipality(), true))
            .barangay(requireText(request.getBarangay(), "barangay"))
            .businessAddress(requireText(request.getBusinessAddress(), "businessAddress"))
            .businessDescription(requireText(request.getBusinessDescription(), "businessDescription"))
            .build();

        if (logo != null && !logo.isEmpty()) {
            profile.setLogo(saveFile(logo));
        }

        employerRepository.save(profile);

        // A new employer account is an admin verification request; admin accounts
        // are the only recipients, and one notice per employer is enough.
        Long employerUserId = user.getId();
        String businessName = profile.getBusinessName();
        userRepository.findByUserType(UserType.ADMIN).forEach(admin ->
            notificationService.notify(admin, NotificationService.EMPLOYER_VERIFICATION,
                "Employer verification request",
                businessName + " registered as an employer and may need verification.",
                "/admin/employers.html", "USER", employerUserId,
                "employer-" + employerUserId + "-verification"));

        return new AuthResponse(
            jwtService.generateToken(user),
            jwtService.generateRefreshToken(user),
            "EMPLOYER",
            profile.getBusinessName(),
            false,
            user.getId()
        );
    }

    /**
     * Inserts the new account, translating only the email UNIQUE violation into
     * the duplicate-email conflict. Two requests that pass the pre-check at the
     * same moment end here, and the loser must get the same 409 as an ordinary
     * duplicate instead of a generic database conflict. Any other constraint
     * failure is rethrown untouched.
     */
    private User saveNewUser(User user) {
        try {
            return userRepository.save(user);
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            if (isEmailUniquenessViolation(e)) {
                throw new DuplicateEmailException();
            }
            throw e;
        }
    }

    private boolean isEmailUniquenessViolation(org.springframework.dao.DataIntegrityViolationException e) {
        String message = e.getMostSpecificCause() != null
            ? e.getMostSpecificCause().getMessage()
            : e.getMessage();
        if (message == null) {
            return false;
        }
        String lower = message.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("users_email_key")
            || (lower.contains("duplicate key") && lower.contains("email"));
    }

    @Transactional
    public AuthResponse login(String email, String password) {
        String normalizedEmail = normalizeEmail(email);

        // "admin" / "admin++" is an administrator shortcut, not a free pass: the
        // account it resolves to is only signed in when the caller also presents
        // the access code configured in JSM_ADMIN_ACCESS_CODE. Without that
        // variable the shortcut is refused, so a public deployment can never be
        // taken over by typing a known name.
        boolean isAdminNameLogin = normalizedEmail.equals("admin") || normalizedEmail.equals("admin++");

        User user;
        if (isAdminNameLogin) {
            if (adminAccessCode == null || adminAccessCode.isBlank()) {
                throw new IllegalArgumentException(
                    "Administrator sign-in with a name is disabled. Sign in with your admin email and password.");
            }
            if (!accessCodeMatches(adminAccessCode, password)) {
                throw new IllegalArgumentException("Invalid admin credentials");
            }

            // The seeded admin account uses a real email, so resolve it by role
            // unless the typed name happens to match an account's email.
            user = userRepository.findByEmail(normalizedEmail)
                .orElseGet(() -> userRepository.findFirstByUserType(UserType.ADMIN)
                    .orElseThrow(() -> new IllegalArgumentException("Invalid admin credentials")));

            if (user.getUserType() != UserType.ADMIN) {
                throw new IllegalArgumentException("Invalid admin credentials");
            }

            if (!user.isActive()) {
                throw new IllegalArgumentException("This admin account has been deactivated");
            }
        } else {
            // Normal login: user + password required
            user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new IllegalArgumentException("Invalid credentials"));

            if (!passwordEncoder.matches(password, user.getPasswordHash())) {
                throw new IllegalArgumentException("Invalid credentials");
            }

            if (!user.isActive()) {
                throw new IllegalArgumentException("This account has been deactivated");
            }
        }

        String name = user.getUserType() == UserType.JOB_SEEKER
            ? seekerRepository.findByUserId(user.getId()).map(JobSeekerProfile::getFullName).orElse(user.getEmail())
            : employerRepository.findByUserId(user.getId()).map(EmployerProfile::getBusinessName).orElse(user.getEmail());

        return new AuthResponse(
            jwtService.generateToken(user),
            jwtService.generateRefreshToken(user),
            user.getUserType().name(),
            name,
            user.isVerified(),
            user.getId()
        );
    }

    public JobSeekerProfile getJobSeekerProfile(Long userId) {
        return seekerRepository.findByUserId(userId)
            .orElseThrow(() -> new IllegalArgumentException("Profile not found"));
    }

    public EmployerProfile getEmployerProfile(Long userId) {
        return employerRepository.findByUserId(userId)
            .orElseThrow(() -> new IllegalArgumentException("Profile not found"));
    }

    @Transactional
    public JobSeekerProfile updateJobSeekerProfile(Long userId, RegisterRequest request, MultipartFile photo) {
        JobSeekerProfile profile = getJobSeekerProfile(userId);

        if (request.getFullName() != null) profile.setFullName(request.getFullName());
        if (request.getContactNumber() != null) profile.setContactNumber(request.getContactNumber());
        if (request.getMunicipality() != null) profile.setMunicipality(parseMunicipality(request.getMunicipality(), true));
        if (request.getBarangay() != null) profile.setBarangay(request.getBarangay());
        if (request.getEducationLevel() != null) profile.setEducationLevel(parseEducationLevel(request.getEducationLevel()));
        if (request.getCourseField() != null) profile.setCourseField(request.getCourseField());
        if (request.getSkills() != null) profile.setSkills(request.getSkills());
        if (request.getWorkExperience() != null) profile.setWorkExperience(request.getWorkExperience());
        if (request.getCertifications() != null) profile.setCertifications(request.getCertifications());
        if (request.getEmploymentTypePreference() != null) {
            profile.setEmploymentTypePreference(parseEmploymentType(request.getEmploymentTypePreference()));
        }
        if (request.getPreferredWorkSchedule() != null) {
            profile.setPreferredWorkSchedule(parseWorkSchedule(request.getPreferredWorkSchedule()));
        }
        if (request.getAvailability() != null) profile.setAvailability(parseAvailability(request.getAvailability()));
        if (request.getExpectedSalaryMin() != null) {
            profile.setExpectedSalaryMin(toAmount(request.getExpectedSalaryMin()));
        }
        if (request.getExpectedSalaryMax() != null) {
            profile.setExpectedSalaryMax(toAmount(request.getExpectedSalaryMax()));
        }

        if (photo != null && !photo.isEmpty()) {
            profile.setProfilePhoto(saveFile(photo));
        }

        return seekerRepository.save(profile);
    }

    @Transactional
    public EmployerProfile updateEmployerProfile(Long userId, RegisterRequest request, MultipartFile logo) {
        EmployerProfile profile = getEmployerProfile(userId);

        if (request.getBusinessName() != null) profile.setBusinessName(request.getBusinessName());
        if (request.getEmployerName() != null) profile.setEmployerName(request.getEmployerName());
        if (request.getContactNumber() != null) profile.setContactNumber(request.getContactNumber());
        if (request.getBusinessType() != null) profile.setBusinessType(parseBusinessType(request.getBusinessType()));
        if (request.getMunicipality() != null) profile.setMunicipality(parseMunicipality(request.getMunicipality(), true));
        if (request.getBarangay() != null) profile.setBarangay(request.getBarangay());
        if (request.getBusinessAddress() != null) profile.setBusinessAddress(request.getBusinessAddress());
        if (request.getBusinessDescription() != null) profile.setBusinessDescription(request.getBusinessDescription());

        if (logo != null && !logo.isEmpty()) {
            profile.setLogo(saveFile(logo));
        }

        return employerRepository.save(profile);
    }

    public int calculateProfileCompletion(JobSeekerProfile profile) {
        int completed = 0;
        int total = 12;

        if (profile.getFullName() != null && !profile.getFullName().isEmpty()) completed++;
        if (profile.getContactNumber() != null && !profile.getContactNumber().isEmpty()) completed++;
        if (profile.getMunicipality() != null) completed++;
        if (profile.getBarangay() != null && !profile.getBarangay().isEmpty()) completed++;
        if (profile.getEducationLevel() != null) completed++;
        if (profile.getCourseField() != null && !profile.getCourseField().isEmpty()) completed++;
        if (profile.getSkills() != null && !profile.getSkills().isEmpty()) completed++;
        if (profile.getWorkExperience() != null && !profile.getWorkExperience().isEmpty()) completed++;
        if (profile.getCertifications() != null && !profile.getCertifications().isEmpty()) completed++;
        if (profile.getEmploymentTypePreference() != null) completed++;
        if (profile.getAvailability() != null) completed++;
        if (profile.getExpectedSalaryMin() != null) completed++;

        return (completed * 100) / total;
    }

    // ---- input parsing -----------------------------------------------------
    // Every value the client sends is checked once, here. Bad input produces a
    // clear 400 message instead of a null column that breaks another screen later.

    private UserType parseUserType(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("userType is required: JOB_SEEKER or EMPLOYER");
        }
        UserType type;
        try {
            type = UserType.valueOf(normalizeEnum(raw));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid userType: " + raw + ". Must be JOB_SEEKER or EMPLOYER.");
        }
        // Registration may never create an admin. Admins are seeded or created
        // by an existing admin, never by the public endpoint.
        if (type != UserType.JOB_SEEKER && type != UserType.EMPLOYER) {
            throw new IllegalArgumentException("Self-registration is only allowed as JOB_SEEKER or EMPLOYER.");
        }
        return type;
    }

    private Municipality parseMunicipality(String raw, boolean required) {
        if (raw == null || raw.isBlank()) {
            if (required) {
                throw new IllegalArgumentException("municipality is required: Basud, Daet, Vinzons or Labo");
            }
            return null;
        }
        try {
            return Municipality.valueOf(normalizeEnum(raw));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown municipality: " + raw + ". Use Basud, Daet, Vinzons or Labo.");
        }
    }

    private EducationLevel parseEducationLevel(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return EducationLevel.valueOf(normalizeEnum(raw));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown educationLevel: " + raw
                + ". Use No Formal Education, Elementary Graduate, High School Graduate,"
                + " Vocational/Technical, College Graduate or Post Graduate.");
        }
    }

    private EmploymentType parseEmploymentType(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return EmploymentType.valueOf(normalizeEnum(raw));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown employmentType: " + raw);
        }
    }

    private WorkSchedule parseWorkSchedule(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return WorkSchedule.valueOf(normalizeEnum(raw));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown work schedule: " + raw);
        }
    }

    private Availability parseAvailability(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Availability.valueOf(normalizeEnum(raw));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown availability: " + raw);
        }
    }

    private EducationLevel requireEducationLevel(String raw) {
        EducationLevel value = parseEducationLevel(raw);
        if (value == null) throw new IllegalArgumentException("educationLevel is required");
        return value;
    }

    private EmploymentType requireEmploymentType(String raw) {
        EmploymentType value = parseEmploymentType(raw);
        if (value == null) throw new IllegalArgumentException("employmentTypePreference is required");
        return value;
    }

    private WorkSchedule requireWorkSchedule(String raw) {
        WorkSchedule value = parseWorkSchedule(raw);
        if (value == null) throw new IllegalArgumentException("preferredWorkSchedule is required");
        return value;
    }

    private Availability requireAvailability(String raw) {
        Availability value = parseAvailability(raw);
        if (value == null) throw new IllegalArgumentException("availability is required");
        return value;
    }

    private BigDecimal requireAmount(Double amount, String field) {
        if (amount == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        if (amount < 0) {
            throw new IllegalArgumentException(field + " cannot be negative");
        }
        return BigDecimal.valueOf(amount);
    }

    private BusinessType parseBusinessType(String raw) {
        String value = requireText(raw, "businessType");
        BusinessType mapped = BUSINESS_TYPE_LABELS.get(value.toLowerCase().replace(" / ", "/"));
        if (mapped != null) return mapped;
        try {
            return BusinessType.valueOf(normalizeEnum(value));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown businessType: " + raw);
        }
    }

    private String normalizeEnum(String raw) {
        return raw.trim().toUpperCase().replace(" ", "_").replace("-", "_").replace("/", "_");
    }

    /** Length-safe comparison so the access code cannot be guessed byte by byte. */
    private boolean constantTimeEquals(String expected, String supplied) {
        if (supplied == null) {
            return false;
        }
        return java.security.MessageDigest.isEqual(
            expected.getBytes(java.nio.charset.StandardCharsets.UTF_8),
            supplied.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /**
     * Compares a submitted access code with the configured one, tolerating the
     * whitespace a copy-and-paste brings along (a trailing newline from a file)
     * and letter case. The code is a long random string, so that tolerance costs
     * no meaningful entropy, and the comparison stays constant time.
     */
    private boolean accessCodeMatches(String expected, String supplied) {
        if (expected == null || expected.isBlank() || supplied == null) {
            return false;
        }
        String wanted = expected.trim().toUpperCase(java.util.Locale.ROOT);
        String given = supplied.trim().toUpperCase(java.util.Locale.ROOT);
        return java.security.MessageDigest.isEqual(
            wanted.getBytes(java.nio.charset.StandardCharsets.UTF_8),
            given.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("email is required");
        }
        return email.trim().toLowerCase();
    }

    private String requireText(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return raw.trim();
    }

    private BigDecimal toAmount(Double amount) {
        return amount == null ? null : BigDecimal.valueOf(amount);
    }

    private String saveFile(MultipartFile file) {
        // Guard against oversized uploads even if the client skips its own checks.
        // Files are persisted in PostgreSQL, so cap the size before reading bytes.
        if (file.getSize() > 5L * 1024 * 1024) {
            throw new IllegalArgumentException("Uploaded file must be 5MB or smaller");
        }
        if (file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty");
        }
        byte[] data;
        try {
            data = file.getBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read uploaded file", e);
        }
        // Validate the actual file contents, not the browser-supplied MIME type,
        // which can be missing, wrong or spoofed. Derive the canonical type from
        // the file's magic bytes so null/mismatched Content-Types that still carry
        // a valid image are accepted, and non-images disguised as images are not.
        String contentType = detectImageContentType(data);
        if (contentType == null) {
            throw new IllegalArgumentException("Uploaded file must be an image");
        }
        String original = file.getOriginalFilename() == null ? "upload" : file.getOriginalFilename();
        // Keep only the file name, never any directory part the client sent.
        String base = Paths.get(original).getFileName().toString().replaceAll("[^A-Za-z0-9._-]", "_");
        String filename = UUID.randomUUID() + "_" + base;
        // Stored in PostgreSQL, not on disk: the container filesystem is
        // wiped on every restart and spin-down on managed hosts.
        uploadedFileRepository.save(UploadedFile.builder()
            .filename(filename)
            .contentType(contentType)
            .sizeBytes(data.length > Integer.MAX_VALUE ? Integer.MAX_VALUE : data.length)
            .data(data)
            .build());
        return filename;
    }

    /**
     * Detects an image's content type from its magic bytes instead of trusting
     * the client-provided MIME type. Returns null for anything that is not a
     * recognised raster image (PNG, JPEG, GIF, WEBP). SVG is deliberately not
     * accepted because it can carry executable script.
     */
    private static String detectImageContentType(byte[] data) {
        if (data == null || data.length < 12) {
            return null;
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (data[0] == (byte) 0x89 && data[1] == 0x50 && data[2] == 0x4E && data[3] == 0x47
            && data[4] == 0x0D && data[5] == 0x0A && data[6] == 0x1A && data[7] == 0x0A) {
            return "image/png";
        }
        // JPEG: FF D8 FF
        if (data[0] == (byte) 0xFF && data[1] == (byte) 0xD8 && data[2] == (byte) 0xFF) {
            return "image/jpeg";
        }
        // GIF: "GIF87a" / "GIF89a"
        if (data[0] == 0x47 && data[1] == 0x49 && data[2] == 0x46 && data[3] == 0x38
            && (data[4] == 0x37 || data[4] == 0x39) && data[5] == 0x61) {
            return "image/gif";
        }
        // WEBP: "RIFF" .... "WEBP"
        if (data[0] == 0x52 && data[1] == 0x49 && data[2] == 0x46 && data[3] == 0x46
            && data[8] == 0x57 && data[9] == 0x45 && data[10] == 0x42 && data[11] == 0x50) {
            return "image/webp";
        }
        return null;
    }
}
