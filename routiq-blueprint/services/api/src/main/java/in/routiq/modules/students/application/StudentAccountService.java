package in.routiq.modules.students.application;

import in.routiq.common.DomainException;
import in.routiq.config.RoutiqProperties;
import in.routiq.modules.auth.domain.AuthenticatedStudent;
import in.routiq.modules.auth.domain.EmailDomainPolicy;
import in.routiq.modules.students.domain.StudentProfileRecord;
import in.routiq.modules.students.domain.StudentRecord;
import in.routiq.modules.students.infrastructure.StudentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service managing verified student onboarding, profiles, and private preferences.
 */
@Service
public class StudentAccountService {

    private static final Set<String> ALLOWED_GROUP_PREFERENCES = Set.of("MIXED", "WOMEN_ONLY", "MEN_ONLY");

    private final StudentRepository studentRepository;
    private final RoutiqProperties properties;
    private final Clock clock;

    public StudentAccountService(
        StudentRepository studentRepository,
        RoutiqProperties properties,
        Clock clock
    ) {
        this.studentRepository = studentRepository;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public StudentRecord requireActiveStudent(AuthenticatedStudent principal) {
        if (!EmailDomainPolicy.isAllowed(principal.universityEmail(), properties.auth().allowedEmailDomains())) {
            throw new DomainException(
                "DOMAIN_NOT_ALLOWED",
                "Only verified @kiit.ac.in student emails are allowed",
                HttpStatus.FORBIDDEN
            );
        }

        StudentRecord student = studentRepository.findByFirebaseUid(principal.firebaseUid())
            .orElseGet(() -> studentRepository.createStudentWithDefaultProfile(
                principal.firebaseUid(),
                principal.universityEmail(),
                Instant.now(clock)
            ));

        if (!"ACTIVE".equals(student.status())) {
            throw new DomainException("ACCOUNT_RESTRICTED", "Student account is not active", HttpStatus.FORBIDDEN);
        }
        return student;
    }

    @Transactional
    public StudentMeView getMe(AuthenticatedStudent principal) {
        StudentRecord student = requireActiveStudent(principal);
        StudentProfileRecord profile = studentRepository.findProfile(student.id());
        return new StudentMeView(student, profile);
    }

    @Transactional
    public StudentMeView updateProfile(
        AuthenticatedStudent principal,
        String displayName,
        String avatarRef,
        Boolean acceptTerms
    ) {
        StudentRecord student = requireActiveStudent(principal);
        Instant acceptedAt = Boolean.TRUE.equals(acceptTerms) ? Instant.now(clock) : null;
        String cleanName = displayName != null && !displayName.isBlank() ? displayName.trim() : null;
        String cleanAvatar = avatarRef != null && !avatarRef.isBlank() ? avatarRef.trim() : null;

        studentRepository.updateProfile(student.id(), cleanName, cleanAvatar, acceptedAt);

        StudentRecord refreshed = studentRepository.findByFirebaseUid(principal.firebaseUid()).orElseThrow();
        StudentProfileRecord profile = studentRepository.findProfile(refreshed.id());
        return new StudentMeView(refreshed, profile);
    }

    @Transactional(readOnly = true)
    public StudentProfileRecord getPreferences(AuthenticatedStudent principal) {
        StudentRecord student = requireActiveStudent(principal);
        return studentRepository.findProfile(student.id());
    }

    @Transactional
    public StudentProfileRecord updatePreferences(
        AuthenticatedStudent principal,
        String genderOptional,
        String groupPreference,
        Integer preferredWheelerCount,
        String privacyFlagsJson
    ) {
        StudentRecord student = requireActiveStudent(principal);
        String normalizedPref = groupPreference == null ? "MIXED" : groupPreference.trim().toUpperCase();
        if (!ALLOWED_GROUP_PREFERENCES.contains(normalizedPref)) {
            throw new DomainException("VALIDATION_FAILED", "Unsupported group preference", HttpStatus.BAD_REQUEST);
        }
        if (preferredWheelerCount != null && (preferredWheelerCount < 2 || preferredWheelerCount > 8)) {
            throw new DomainException("VALIDATION_FAILED", "preferredWheelerCount must be between 2 and 8", HttpStatus.BAD_REQUEST);
        }
        String cleanGender = (genderOptional == null || genderOptional.isBlank()) ? null : genderOptional.trim();
        studentRepository.updatePreferences(student.id(), cleanGender, normalizedPref, preferredWheelerCount, privacyFlagsJson);
        return studentRepository.findProfile(student.id());
    }

    /**
     * Combined view of verified student identity and profile for the authenticated owner.
     */
    public record StudentMeView(StudentRecord student, StudentProfileRecord profile) {
    }
}
